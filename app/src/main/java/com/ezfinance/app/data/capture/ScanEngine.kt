package com.ezfinance.app.data.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.ezfinance.app.data.repository.CaptureRepository
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Image decoding/normalisation for scan inputs (EXIF rotation, ≤2048px OCR downscale). */
object ScanImageIO {

    fun decodeNormalized(bytes: ByteArray): Bitmap? {
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val rotation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (rotation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return runCatching { Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true) }
            .getOrDefault(bitmap)
    }

    fun decodeNormalized(context: Context, uri: Uri): Bitmap? {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return null
        return decodeNormalized(bytes)
    }

    fun decodeNormalizedFile(file: File): Bitmap? =
        runCatching { decodeNormalized(file.readBytes()) }.getOrNull()

    fun downscale(bitmap: Bitmap, maxLongEdge: Int = 2048): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxLongEdge) return bitmap
        val scale = maxLongEdge.toFloat() / longest
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    fun saveJpeg(bitmap: Bitmap, file: File) {
        file.parentFile?.mkdirs()
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out) }
    }
}

/** ML Kit bundled Latin text recognition (offline). Task bridged without extra deps. */
class ScanEngine {

    suspend fun recognizeText(bitmap: Bitmap): String = suspendCancellableCoroutine { continuation ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        continuation.invokeOnCancellation { recognizer.close() }
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                recognizer.close()
                if (continuation.isActive) continuation.resume(text.text)
            }
            .addOnFailureListener { error ->
                recognizer.close()
                if (continuation.isActive) continuation.resumeWithException(error)
            }
    }
}

/** Shared scan pipeline for Inbox/share flows: OCR → parse → stage with thumb + original kept locally. */
suspend fun processScanBitmap(
    context: Context,
    capture: CaptureRepository,
    fullBitmap: Bitmap,
    takenAtMs: Long,
): Result<Unit> = runCatching {
    val ocrBitmap = ScanImageIO.downscale(fullBitmap, 2048)
    val text = ScanEngine().recognizeText(ocrBitmap)
    val result = parseScan(text.lines(), capturedAtMs = takenAtMs) ?: error("No amount found in that image")
    val key = takenAtMs.toString()
    val thumbFile = File(context.cacheDir, "scan_thumbs/$key.jpg")
    ScanImageIO.saveJpeg(ocrBitmap, thumbFile)
    val originalFile = File(context.cacheDir, "scan_images/$key.jpg")
    ScanImageIO.saveJpeg(fullBitmap, originalFile)
    capture.stage(
        sourceName = "scan",
        sender = "",
        body = text,
        timestampEpochMs = takenAtMs,
        parsed = result.parsed,
        thumbPath = thumbFile.absolutePath,
        originalPath = originalFile.absolutePath,
        dateIso = result.dateIso,
    ).getOrThrow()
    Unit
}
