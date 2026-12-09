package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CollectionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchingUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Debés iniciar sesión con Google primero.")
        check(uid == expectedUserId) { "La sesión activa cambió; operación cancelada." }
        return uid
    }

    private fun userDoc(userId: String) = db.collection("users").document(userId)

    fun observeMonthlyBatch(userId: String, monthKey: String): Flow<MonthlyBatch?> = flow {
        val uid = requireMatchingUserId(userId)
        val path = "users/$uid/months/$monthKey"
        emitAll(
            userDoc(uid).collection("months").document(monthKey)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            MonthlyBatch::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logListenerError(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeReceiptsForMonth(userId: String, monthKey: String): Flow<List<Receipt>> = flow {
        val uid = requireMatchingUserId(userId)
        val path = "users/$uid/receipts"
        emitAll(
            userDoc(uid).collection("receipts")
                .whereEqualTo("monthKey", monthKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Receipt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logListenerError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeAllClients(userId: String): Flow<List<ClientRecord>> = flow {
        val uid = requireMatchingUserId(userId)
        val path = "users/$uid/clients"
        emitAll(
            userDoc(uid).collection("clients")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ClientRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logListenerError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private fun logListenerError(
        error: Throwable,
        uid: String,
        op: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    suspend fun saveMonthlyBatch(
        userId: String,
        monthKey: String,
        receivedReceiptsCount: Int,
        commissionPercent: Double = 18.0,
        notes: String = "",
        existsAlready: Boolean
    ): Result<Unit> {
        val path = "users/$userId/months/$monthKey"
        return try {
            val uid = requireMatchingUserId(userId)
            val safeCount = receivedReceiptsCount.coerceIn(0, 10000).toLong()
            val safePct = commissionPercent.coerceIn(0.0, 100.0)
            val safeNotes = notes.trim().take(300)
            val docRef = userDoc(uid).collection("months").document(monthKey)

            if (existsAlready) {
                val updateMap = mutableMapOf<String, Any>(
                    "receivedReceiptsCount" to safeCount,
                    "commissionPercent" to safePct,
                    "notes" to safeNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            } else {
                val createMap = mapOf(
                    "monthKey" to monthKey,
                    "receivedReceiptsCount" to safeCount,
                    "commissionPercent" to safePct,
                    "notes" to safeNotes,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existsAlready) OperationType.UPDATE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun addReceiptAndSyncClient(
        userId: String,
        monthKey: String,
        clientName: String,
        amount: Double,
        status: ReceiptStatus,
        receiptNumber: String,
        clientAddress: String,
        clientZone: String,
        dueDateText: String,
        notes: String,
        scannedByAi: Boolean,
        existingClients: List<ClientRecord>,
        explicitClientId: String = ""
    ): Result<String> {
        var activePath = "users/$userId/receipts"
        return try {
            val uid = requireMatchingUserId(userId)
            val cleanName = clientName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Ingresá el nombre del cliente." }
            val safeAmount = MonthlyCalculation.round2(amount.coerceIn(0.0, 1_000_000_000.0))
            val normalized = MonthUtils.normalizeName(cleanName)
            val cleanAddress = clientAddress.trim().take(200)
            val cleanZone = clientZone.trim().take(80)
            val cleanNumber = receiptNumber.trim().take(60)
            val cleanDue = dueDateText.trim().take(40)
            val cleanNotes = notes.trim().take(300)

            // 1. Find or create/update the client record automatically
            val clientsCol = userDoc(uid).collection("clients")
            val matchedClient = existingClients.firstOrNull {
                (explicitClientId.isNotBlank() && it.id == explicitClientId) ||
                    it.normalizedName == normalized
            }

            val resolvedClientId = if (matchedClient != null && matchedClient.id.isNotBlank()) {
                val clientRef = clientsCol.document(matchedClient.id)
                activePath = clientRef.path
                val updatedTotal = (matchedClient.totalReceiptsCount + 1L).coerceAtMost(100_000L)
                val updatedCollected = if (status == ReceiptStatus.COLLECTED) {
                    (matchedClient.collectedCount + 1L).coerceAtMost(100_000L)
                } else {
                    matchedClient.collectedCount
                }
                val updatedReturned = if (status == ReceiptStatus.TO_RETURN) {
                    (matchedClient.returnedCount + 1L).coerceAtMost(100_000L)
                } else {
                    matchedClient.returnedCount
                }
                val updateClientMap = mutableMapOf<String, Any>(
                    "lastMonthKey" to monthKey,
                    "lastAmount" to safeAmount,
                    "totalReceiptsCount" to updatedTotal,
                    "collectedCount" to updatedCollected,
                    "returnedCount" to updatedReturned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanAddress.isNotEmpty()) {
                    updateClientMap["address"] = cleanAddress
                }
                if (cleanZone.isNotEmpty()) {
                    updateClientMap["zone"] = cleanZone
                }
                clientRef.update(updateClientMap).await()
                matchedClient.id
            } else {
                val newClientRef = clientsCol.document()
                activePath = newClientRef.path
                val nextOrder = ((existingClients.maxOfOrNull { it.routeOrder } ?: 0L) + 1L)
                    .coerceIn(0L, 10_000L)
                val createClientMap = mapOf(
                    "name" to cleanName,
                    "normalizedName" to normalized,
                    "address" to cleanAddress,
                    "zone" to cleanZone,
                    "phone" to "",
                    "routeOrder" to nextOrder,
                    "preferredDay" to "",
                    "notes" to "",
                    "lastMonthKey" to monthKey,
                    "lastAmount" to safeAmount,
                    "totalReceiptsCount" to 1L,
                    "collectedCount" to if (status == ReceiptStatus.COLLECTED) 1L else 0L,
                    "returnedCount" to if (status == ReceiptStatus.TO_RETURN) 1L else 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                newClientRef.set(createClientMap).await()
                newClientRef.id
            }

            // 2. Save the receipt linked to resolvedClientId
            val receiptRef = userDoc(uid).collection("receipts").document()
            activePath = receiptRef.path
            val receiptPayload = mapOf(
                "monthKey" to monthKey,
                "receiptNumber" to cleanNumber,
                "clientId" to resolvedClientId,
                "clientName" to cleanName,
                "clientAddress" to cleanAddress,
                "clientZone" to cleanZone,
                "amount" to safeAmount,
                "status" to status.firestoreValue,
                "dueDateText" to cleanDue,
                "notes" to cleanNotes,
                "scannedByAi" to scannedByAi,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            receiptRef.set(receiptPayload).await()
            Result.success(receiptRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, activePath)
            Result.failure(e)
        }
    }

    suspend fun updateReceipt(
        userId: String,
        receiptId: String,
        monthKey: String,
        clientName: String,
        amount: Double,
        status: ReceiptStatus,
        receiptNumber: String,
        clientAddress: String,
        clientZone: String,
        dueDateText: String,
        notes: String
    ): Result<Unit> {
        val path = "users/$userId/receipts/$receiptId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(receiptId.isNotBlank()) { "Falta el identificador de la boleta." }
            val cleanName = clientName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Ingresá el nombre del cliente." }
            val safeAmount = MonthlyCalculation.round2(amount.coerceIn(0.0, 1_000_000_000.0))

            val updatePayload = mapOf(
                "monthKey" to monthKey,
                "receiptNumber" to receiptNumber.trim().take(60),
                "clientName" to cleanName,
                "clientAddress" to clientAddress.trim().take(200),
                "clientZone" to clientZone.trim().take(80),
                "amount" to safeAmount,
                "status" to status.firestoreValue,
                "dueDateText" to dueDateText.trim().take(40),
                "notes" to notes.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userDoc(uid).collection("receipts").document(receiptId).update(updatePayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReceiptStatus(
        userId: String,
        receiptId: String,
        newStatus: ReceiptStatus
    ): Result<Unit> {
        val path = "users/$userId/receipts/$receiptId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(receiptId.isNotBlank()) { "Falta el identificador de la boleta." }
            userDoc(uid).collection("receipts").document(receiptId).update(
                mapOf(
                    "status" to newStatus.firestoreValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReceipt(userId: String, receiptId: String): Result<Unit> {
        val path = "users/$userId/receipts/$receiptId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(receiptId.isNotBlank()) { "Falta el identificador de la boleta." }
            userDoc(uid).collection("receipts").document(receiptId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveClientProfile(
        userId: String,
        existingClientId: String?,
        name: String,
        address: String,
        zone: String,
        phone: String,
        routeOrder: Int,
        preferredDay: String,
        notes: String
    ): Result<Unit> {
        val path = if (existingClientId.isNullOrBlank()) {
            "users/$userId/clients"
        } else {
            "users/$userId/clients/$existingClientId"
        }
        return try {
            val uid = requireMatchingUserId(userId)
            val cleanName = name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Ingresá el nombre del cliente." }
            val normalized = MonthUtils.normalizeName(cleanName)
            val safeOrder = routeOrder.coerceIn(0, 10_000).toLong()

            val clientsCol = userDoc(uid).collection("clients")
            if (existingClientId.isNullOrBlank()) {
                val payload = mapOf(
                    "name" to cleanName,
                    "normalizedName" to normalized,
                    "address" to address.trim().take(200),
                    "zone" to zone.trim().take(80),
                    "phone" to phone.trim().take(40),
                    "routeOrder" to safeOrder,
                    "preferredDay" to preferredDay.trim().take(60),
                    "notes" to notes.trim().take(300),
                    "lastMonthKey" to "",
                    "lastAmount" to 0.0,
                    "totalReceiptsCount" to 0L,
                    "collectedCount" to 0L,
                    "returnedCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                clientsCol.document().set(payload).await()
            } else {
                val payload = mapOf(
                    "name" to cleanName,
                    "normalizedName" to normalized,
                    "address" to address.trim().take(200),
                    "zone" to zone.trim().take(80),
                    "phone" to phone.trim().take(40),
                    "routeOrder" to safeOrder,
                    "preferredDay" to preferredDay.trim().take(60),
                    "notes" to notes.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                clientsCol.document(existingClientId).update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingClientId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteClient(userId: String, clientId: String): Result<Unit> {
        val path = "users/$userId/clients/$clientId"
        return try {
            val uid = requireMatchingUserId(userId)
            require(clientId.isNotBlank()) { "Falta el identificador del cliente." }
            userDoc(uid).collection("clients").document(clientId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
