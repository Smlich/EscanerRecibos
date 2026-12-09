package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "ReceiptScannerService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION = 1280

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class ReceiptScannerService {

    private val receiptSchema = Schema.obj(
        properties = mapOf(
            "clientName" to Schema.string(
                description = "Nombre completo del cliente o titular que figura en la boleta. Si no aparece claro, devolver cadena vacia."
            ),
            "amount" to Schema.double(
                description = "Importe total a cobrar en numeros (solo valor numerico, por ejemplo 15450.50). Si no se ve claro, devolver 0."
            ),
            "receiptNumber" to Schema.string(
                description = "Numero de boleta, recibo, factura o cupon si aparece visible."
            ),
            "address" to Schema.string(
                description = "Direccion o calle y numero del cliente si figura en la boleta."
            ),
            "zone" to Schema.string(
                description = "Barrio, localidad o zona del cliente si figura en la boleta."
            ),
            "dueDateText" to Schema.string(
                description = "Fecha de emision o vencimiento visible en la boleta (ej: 15/12/2026)."
            ),
            "notes" to Schema.string(
                description = "Detalle breve util de la boleta como servicio, cuota o periodo (maximo 120 caracteres)."
            )
        ),
        optionalProperties = listOf("receiptNumber", "address", "zone", "dueDateText", "notes")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = receiptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun scanReceiptBitmap(bitmap: Bitmap): ScannedReceiptData {
        val prompt = content {
            image(bitmap)
            text(
                "Analiza esta fotografia de una boleta o recibo de cobranza en español. " +
                    "Extrae con precision el nombre del cliente, el importe total a cobrar (numero decimal positivo), " +
                    "el numero de boleta/recibo, direccion, barrio/zona, fecha o vencimiento, y una nota corta si hay periodo o concepto. " +
                    "Si un campo opcional no es visible, dejalo vacio."
            )
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("No se pudo leer información de la imagen. Intentá sacar una foto más nítida.")
        }

        val json = JSONObject(jsonString)
        val rawAmount = json.optDouble("amount", 0.0)
        val safeAmount = if (rawAmount.isNaN() || rawAmount < 0.0) 0.0 else MonthlyCalculation.round2(rawAmount)

        return ScannedReceiptData(
            clientName = json.optString("clientName", "").trim().take(120),
            amount = safeAmount,
            receiptNumber = json.optString("receiptNumber", "").trim().take(60),
            address = json.optString("address", "").trim().take(200),
            zone = json.optString("zone", "").trim().take(80),
            dueDateText = json.optString("dueDateText", "").trim().take(40),
            notes = json.optString("notes", "").trim().take(250)
        )
    }

    suspend fun loadScaledBitmap(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver

        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: throw IllegalStateException("No se pudo abrir la fotografía seleccionada.")

        val origWidth = boundsOptions.outWidth
        val origHeight = boundsOptions.outHeight
        if (origWidth <= 0 || origHeight <= 0) {
            throw IllegalStateException("La imagen seleccionada no es válida.")
        }

        var inSampleSize = 1
        val maxOrig = max(origWidth, origHeight)
        while (maxOrig / inSampleSize > MAX_IMAGE_DIMENSION * 2) {
            inSampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: throw IllegalStateException("No se pudo procesar la fotografía.")

        val maxSide = max(decoded.width, decoded.height)
        if (maxSide <= MAX_IMAGE_DIMENSION) {
            decoded
        } else {
            val scale = MAX_IMAGE_DIMENSION.toFloat() / maxSide.toFloat()
            val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            if (scaled !== decoded) {
                decoded.recycle()
            }
            scaled
        }
    }
}
