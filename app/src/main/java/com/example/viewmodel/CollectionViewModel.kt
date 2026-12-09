package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClientRecord
import com.example.data.CollectionRepository
import com.example.data.MonthUtils
import com.example.data.MonthlyBatch
import com.example.data.MonthlyCalculation
import com.example.data.Receipt
import com.example.data.ReceiptScannerService
import com.example.data.ReceiptStatus
import com.example.data.ScannedReceiptData
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "CollectionVM"
private const val STOP_TIMEOUT_MILLIS = 5000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DashboardData(
    val monthKey: String,
    val batch: MonthlyBatch?,
    val receipts: List<Receipt>,
    val clients: List<ClientRecord>,
    val calculation: MonthlyCalculation
)

sealed interface ScannerUiState {
    data object Idle : ScannerUiState
    data class Analyzing(val previewBitmap: Bitmap?) : ScannerUiState
    data class Scanned(
        val extracted: ScannedReceiptData,
        val previewBitmap: Bitmap?
    ) : ScannerUiState
    data class Error(
        val message: String,
        val previewBitmap: Bitmap?
    ) : ScannerUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionViewModel(
    private val repository: CollectionRepository,
    private val scannerService: ReceiptScannerService,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedMonthKey = MutableStateFlow(MonthUtils.currentMonthKey())
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _scannerState = MutableStateFlow<ScannerUiState>(ScannerUiState.Idle)
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val batchFlow = _selectedMonthKey.flatMapLatest { monthKey ->
        repository.observeMonthlyBatch(currentUserId, monthKey)
    }

    private val receiptsFlow = _selectedMonthKey.flatMapLatest { monthKey ->
        repository.observeReceiptsForMonth(currentUserId, monthKey)
    }

    private val clientsFlow = repository.observeAllClients(currentUserId)

    val dashboardState: StateFlow<UiState<DashboardData>> = combine(
        _selectedMonthKey,
        batchFlow,
        receiptsFlow,
        clientsFlow
    ) { monthKey, batch, receipts, clients ->
        val calc = MonthlyCalculation.compute(monthKey, batch, receipts)
        DashboardData(
            monthKey = monthKey,
            batch = batch,
            receipts = receipts,
            clients = clients,
            calculation = calc
        )
    }
        .map<DashboardData, UiState<DashboardData>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing collection data", rootError)
            emit(
                UiState.Error(
                    rootError.localizedMessage ?: "No se pudieron cargar los datos de cobranza."
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun previousMonth() {
        _selectedMonthKey.value = MonthUtils.shiftMonth(_selectedMonthKey.value, -1)
    }

    fun nextMonth() {
        _selectedMonthKey.value = MonthUtils.shiftMonth(_selectedMonthKey.value, 1)
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun resetScanner() {
        _scannerState.value = ScannerUiState.Idle
    }

    fun scanReceiptFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            var loadedBitmap: Bitmap? = null
            try {
                _scannerState.value = ScannerUiState.Analyzing(null)
                loadedBitmap = scannerService.loadScaledBitmap(context, uri)
                _scannerState.value = ScannerUiState.Analyzing(loadedBitmap)

                val extracted = scannerService.scanReceiptBitmap(loadedBitmap)
                _scannerState.value = ScannerUiState.Scanned(
                    extracted = extracted,
                    previewBitmap = loadedBitmap
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Receipt scanning timed out after fallback attempt", e)
                _scannerState.value = ScannerUiState.Error(
                    message = "La lectura tardó demasiado. Podés reintentar o completar los datos a mano.",
                    previewBitmap = loadedBitmap
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Receipt scanning failed", e)
                _scannerState.value = ScannerUiState.Error(
                    message = e.localizedMessage
                        ?: "No se pudo leer la foto automáticamente. Podés completar los datos a mano.",
                    previewBitmap = loadedBitmap
                )
            }
        }
    }

    fun saveReceivedReceiptsCount(count: Int, notes: String = "") {
        val currentData = (dashboardState.value as? UiState.Success)?.data
        val monthKey = _selectedMonthKey.value
        val existingBatch = currentData?.batch
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveMonthlyBatch(
                userId = currentUserId,
                monthKey = monthKey,
                receivedReceiptsCount = count,
                commissionPercent = existingBatch?.commissionPercent ?: 18.0,
                notes = notes.ifBlank { existingBatch?.notes.orEmpty() },
                existsAlready = existingBatch != null
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Guardado: $count boletas recibidas este mes."
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo guardar la cantidad."
                }
            )
        }
    }

    fun addReceipt(
        clientName: String,
        amount: Double,
        status: ReceiptStatus,
        receiptNumber: String,
        clientAddress: String,
        clientZone: String,
        dueDateText: String,
        notes: String,
        scannedByAi: Boolean,
        explicitClientId: String = "",
        onSuccess: () -> Unit
    ) {
        val currentClients = (dashboardState.value as? UiState.Success)?.data?.clients.orEmpty()
        val monthKey = _selectedMonthKey.value
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addReceiptAndSyncClient(
                userId = currentUserId,
                monthKey = monthKey,
                clientName = clientName,
                amount = amount,
                status = status,
                receiptNumber = receiptNumber,
                clientAddress = clientAddress,
                clientZone = clientZone,
                dueDateText = dueDateText,
                notes = notes,
                scannedByAi = scannedByAi,
                existingClients = currentClients,
                explicitClientId = explicitClientId
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Boleta guardada y cliente actualizado."
                    resetScanner()
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo guardar la boleta."
                }
            )
        }
    }

    fun updateReceipt(
        receiptId: String,
        clientName: String,
        amount: Double,
        status: ReceiptStatus,
        receiptNumber: String,
        clientAddress: String,
        clientZone: String,
        dueDateText: String,
        notes: String,
        onSuccess: () -> Unit
    ) {
        val monthKey = _selectedMonthKey.value
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateReceipt(
                userId = currentUserId,
                receiptId = receiptId,
                monthKey = monthKey,
                clientName = clientName,
                amount = amount,
                status = status,
                receiptNumber = receiptNumber,
                clientAddress = clientAddress,
                clientZone = clientZone,
                dueDateText = dueDateText,
                notes = notes
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Boleta actualizada."
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo actualizar la boleta."
                }
            )
        }
    }

    fun toggleReceiptStatus(receipt: Receipt) {
        val nextStatus = if (receipt.parsedStatus() == ReceiptStatus.COLLECTED) {
            ReceiptStatus.TO_RETURN
        } else {
            ReceiptStatus.COLLECTED
        }
        viewModelScope.launch {
            val result = repository.toggleReceiptStatus(
                userId = currentUserId,
                receiptId = receipt.id,
                newStatus = nextStatus
            )
            result.fold(
                onSuccess = {
                    val label = if (nextStatus == ReceiptStatus.COLLECTED) {
                        "Marcada como Cobrada"
                    } else {
                        "Marcada Para devolver"
                    }
                    _snackbarMessage.value = "$label (${receipt.clientName})"
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo cambiar el estado."
                }
            )
        }
    }

    fun deleteReceipt(receipt: Receipt) {
        viewModelScope.launch {
            val result = repository.deleteReceipt(currentUserId, receipt.id)
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Boleta eliminada."
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo eliminar la boleta."
                }
            )
        }
    }

    fun saveClientProfile(
        existingClientId: String?,
        name: String,
        address: String,
        zone: String,
        phone: String,
        routeOrder: Int,
        preferredDay: String,
        notes: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveClientProfile(
                userId = currentUserId,
                existingClientId = existingClientId,
                name = name,
                address = address,
                zone = zone,
                phone = phone,
                routeOrder = routeOrder,
                preferredDay = preferredDay,
                notes = notes
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = if (existingClientId == null) {
                        "Cliente agregado."
                    } else {
                        "Datos del cliente guardados."
                    }
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo guardar el cliente."
                }
            )
        }
    }

    fun deleteClient(client: ClientRecord) {
        viewModelScope.launch {
            val result = repository.deleteClient(currentUserId, client.id)
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Cliente eliminado."
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo eliminar el cliente."
                }
            )
        }
    }
}
