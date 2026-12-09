package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.round

enum class ReceiptStatus(val firestoreValue: String) {
    COLLECTED("COLLECTED"),
    TO_RETURN("TO_RETURN");

    companion object {
        fun fromString(raw: String?): ReceiptStatus =
            entries.firstOrNull { it.firestoreValue == raw } ?: COLLECTED
    }
}

@Keep
@IgnoreExtraProperties
data class MonthlyBatch(
    @DocumentId val id: String = "",
    val monthKey: String = "",
    val receivedReceiptsCount: Long = 0L,
    val commissionPercent: Double = 18.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Receipt(
    @DocumentId val id: String = "",
    val monthKey: String = "",
    val receiptNumber: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val clientAddress: String = "",
    val clientZone: String = "",
    val amount: Double = 0.0,
    val status: String = ReceiptStatus.COLLECTED.firestoreValue,
    val dueDateText: String = "",
    val notes: String = "",
    val scannedByAi: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): ReceiptStatus = ReceiptStatus.fromString(status)
}

@Keep
@IgnoreExtraProperties
data class ClientRecord(
    @DocumentId val id: String = "",
    val name: String = "",
    val normalizedName: String = "",
    val address: String = "",
    val zone: String = "",
    val phone: String = "",
    val routeOrder: Long = 0L,
    val preferredDay: String = "",
    val notes: String = "",
    val lastMonthKey: String = "",
    val lastAmount: Double = 0.0,
    val totalReceiptsCount: Long = 0L,
    val collectedCount: Long = 0L,
    val returnedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ScannedReceiptData(
    val clientName: String = "",
    val amount: Double = 0.0,
    val receiptNumber: String = "",
    val address: String = "",
    val zone: String = "",
    val dueDateText: String = "",
    val notes: String = ""
)

data class MonthlyCalculation(
    val monthKey: String,
    val commissionPercent: Double = 18.0,
    val totalCollected: Double = 0.0,
    val commissionAmount: Double = 0.0,
    val differenceToCompany: Double = 0.0,
    val toReturnAmount: Double = 0.0,
    val receivedCount: Int = 0,
    val collectedCount: Int = 0,
    val toReturnCount: Int = 0
) {
    val registeredCount: Int get() = collectedCount + toReturnCount
    val remainingCount: Int get() = receivedCount - registeredCount
    val isReconciled: Boolean get() = receivedCount > 0 && remainingCount == 0
    val hasExcess: Boolean get() = receivedCount > 0 && remainingCount < 0

    companion object {
        fun compute(
            monthKey: String,
            batch: MonthlyBatch?,
            receipts: List<Receipt>
        ): MonthlyCalculation {
            val pct = batch?.commissionPercent ?: 18.0
            var collectedTotal = 0.0
            var returnTotal = 0.0
            var collected = 0
            var toReturn = 0

            for (r in receipts) {
                when (r.parsedStatus()) {
                    ReceiptStatus.COLLECTED -> {
                        collectedTotal += r.amount
                        collected++
                    }
                    ReceiptStatus.TO_RETURN -> {
                        returnTotal += r.amount
                        toReturn++
                    }
                }
            }

            val roundedTotal = round2(collectedTotal)
            val commission = round2(roundedTotal * (pct / 100.0))
            val difference = round2(roundedTotal - commission)
            val roundedReturn = round2(returnTotal)

            return MonthlyCalculation(
                monthKey = monthKey,
                commissionPercent = pct,
                totalCollected = roundedTotal,
                commissionAmount = commission,
                differenceToCompany = difference,
                toReturnAmount = roundedReturn,
                receivedCount = (batch?.receivedReceiptsCount ?: 0L).toInt(),
                collectedCount = collected,
                toReturnCount = toReturn
            )
        }

        fun round2(value: Double): Double = round(value * 100.0) / 100.0
    }
}

object MonthUtils {
    private val spanishMonths = listOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    )

    fun currentMonthKey(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    fun formatMonthDisplay(monthKey: String): String {
        val parts = monthKey.split("-")
        if (parts.size != 2) return monthKey
        val year = parts[0].toIntOrNull() ?: return monthKey
        val monthIndex = (parts[1].toIntOrNull() ?: return monthKey) - 1
        if (monthIndex !in spanishMonths.indices) return monthKey
        return "${spanishMonths[monthIndex]} $year"
    }

    fun shiftMonth(monthKey: String, deltaMonths: Int): String {
        val parts = monthKey.split("-")
        if (parts.size != 2) return currentMonthKey()
        val year = parts[0].toIntOrNull() ?: return currentMonthKey()
        val month = (parts[1].toIntOrNull() ?: return currentMonthKey()) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(
            Locale.US,
            "%04d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1
        )
    }

    fun normalizeName(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    fun formatMoney(amount: Double): String {
        val symbols = DecimalFormatSymbols(Locale("es", "AR")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        val df = DecimalFormat("#,##0.00", symbols)
        return "$ ${df.format(amount)}"
    }

    fun parseUserAmount(raw: String): Double? {
        val cleaned = raw.trim()
            .replace("$", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null

        // Handle Argentine/Spanish format (12.500,50) or dot decimal (12500.50)
        val normalized = when {
            cleaned.contains(",") && cleaned.contains(".") -> {
                if (cleaned.lastIndexOf(",") > cleaned.lastIndexOf(".")) {
                    cleaned.replace(".", "").replace(",", ".")
                } else {
                    cleaned.replace(",", "")
                }
            }
            cleaned.contains(",") -> cleaned.replace(",", ".")
            else -> cleaned
        }
        return normalized.toDoubleOrNull()?.takeIf { it >= 0.0 && it <= 1_000_000_000.0 }
    }
}
