package com.example.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ReceiptOcrScanner(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun scanUri(uri: Uri): Result<ParsedReceiptData> = withContext(Dispatchers.IO) {
        runCatching {
            val image = loadOptimizedInputImage(uri)
            val visionText = recognize(image)
            val normalizedText = reconstructRows(visionText)
            ReceiptOcrParser.parse(normalizedText.ifBlank { visionText.text })
        }
    }

    private fun loadOptimizedInputImage(uri: Uri): InputImage {
        val preparedBitmap = runCatching { decodeAndScaleBitmap(uri) }.getOrNull()
        return if (preparedBitmap != null) {
            InputImage.fromBitmap(preparedBitmap, 0)
        } else {
            InputImage.fromFilePath(context, uri)
        }
    }

    private fun decodeAndScaleBitmap(uri: Uri): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOptions) }
        val srcWidth = boundsOptions.outWidth
        val srcHeight = boundsOptions.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) return null

        // Downsample huge camera photos (> 2400px) so decoding stays fast & sharp
        var inSampleSize = 1
        val maxDim = maxOf(srcWidth, srcHeight)
        while (maxDim / inSampleSize > 2400) {
            inSampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBitmap = openStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOptions)
        } ?: return null

        val rotatedBitmap = applyExifOrientationIfAvailable(uri, rawBitmap)

        // Upscale low-res/WhatsApp-compressed screenshots so small account digits & names read accurately
        val minTargetWidth = 1280
        return if (rotatedBitmap.width < minTargetWidth) {
            val scale = (minTargetWidth.toFloat() / rotatedBitmap.width.toFloat()).coerceAtMost(2.2f)
            val targetW = (rotatedBitmap.width * scale).toInt()
            val targetH = (rotatedBitmap.height * scale).toInt()
            Bitmap.createScaledBitmap(rotatedBitmap, targetW, targetH, true).also {
                if (it !== rotatedBitmap) rotatedBitmap.recycle()
            }
        } else {
            rotatedBitmap
        }
    }

    private fun applyExifOrientationIfAvailable(uri: Uri, bitmap: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return bitmap
        val orientation = runCatching {
            openStream(uri)?.use { stream ->
                val exif = android.media.ExifInterface(stream)
                exif.getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: return bitmap

        val degrees = when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    private fun openStream(uri: Uri): InputStream? =
        context.contentResolver.openInputStream(uri)

    private suspend fun recognize(image: InputImage): Text =
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { ex ->
                    if (cont.isActive) cont.resumeWithException(ex)
                }
        }

    /**
     * Groups ML Kit OCR lines that sit at the same vertical position into single left-to-right rows
     * so two-column m-banking receipts ("Label" on left, "Value" on right) stay paired together.
     */
    private fun reconstructRows(visionText: Text): String {
        val allLines = visionText.textBlocks
            .flatMap { it.lines }
            .filter { it.boundingBox != null && it.text.isNotBlank() }
            .sortedBy { it.boundingBox!!.centerY() }

        if (allLines.isEmpty()) return visionText.text

        val rows = mutableListOf<MutableList<Text.Line>>()
        for (line in allLines) {
            val box = line.boundingBox!!
            val lineHeight = box.height().coerceAtLeast(16)
            val matchingRow = rows.lastOrNull { row ->
                val refBox = row.first().boundingBox!!
                val tolerance = maxOf(lineHeight, refBox.height()) * 0.85f
                kotlin.math.abs(box.centerY() - refBox.centerY()) <= tolerance
            }
            if (matchingRow != null) {
                matchingRow.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }

        return rows.joinToString("\n") { row ->
            row.sortedBy { it.boundingBox!!.left }
                .joinToString(" : ") { it.text.trim() }
        }
    }
}
