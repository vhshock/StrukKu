package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.StoreProfileEntity
import com.example.data.local.TransactionEntity
import com.example.data.model.PaperWidth
import com.example.printer.LineAlign
import com.example.printer.ReceiptFormatter
import com.example.printer.ReceiptLine
import java.io.File
import java.io.FileOutputStream

object ReceiptShareHelper {

    fun renderReceiptBitmap(
        tx: TransactionEntity,
        store: StoreProfileEntity,
        paperWidth: PaperWidth
    ): Bitmap {
        val lines = ReceiptFormatter.buildTransactionLines(tx, store, paperWidth)
        val widthPx = if (paperWidth == PaperWidth.MM_80) 860 else 640
        val horizontalPadding = 36f
        val topPadding = 44f
        val bottomPadding = 48f

        val normalSize = if (paperWidth == PaperWidth.MM_80) 20f else 22f
        val largeSize = if (paperWidth == PaperWidth.MM_80) 26f else 28f

        val normalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18181B")
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textSize = normalSize
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = normalSize
        }
        val largePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B6E4F")
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = largeSize
        }

        val lineSpacingNormal = normalSize * 1.48f
        val lineSpacingLarge = largeSize * 1.45f

        var totalHeight = topPadding + bottomPadding
        lines.forEach { line ->
            totalHeight += if (line.isLarge) lineSpacingLarge else lineSpacingNormal
        }

        val bitmap = Bitmap.createBitmap(widthPx, totalHeight.toInt().coerceAtLeast(300), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#FFFDF8"))

        // Top subtle border stripe
        val accentPaint = Paint().apply { color = Color.parseColor("#0B6E4F") }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), 10f, accentPaint)

        var y = topPadding
        for (line in lines) {
            val paint = when {
                line.isLarge -> largePaint
                line.isBold -> boldPaint
                else -> normalPaint
            }
            val lineHeight = if (line.isLarge) lineSpacingLarge else lineSpacingNormal
            y += lineHeight * 0.78f

            val textWidth = paint.measureText(line.text)
            val x = when (line.align) {
                LineAlign.LEFT -> horizontalPadding
                LineAlign.CENTER -> ((widthPx - textWidth) / 2f).coerceAtLeast(horizontalPadding)
                LineAlign.RIGHT -> (widthPx - horizontalPadding - textWidth).coerceAtLeast(horizontalPadding)
            }
            canvas.drawText(line.text, x, y, paint)
            y += lineHeight * 0.22f
        }

        return bitmap
    }

    fun shareReceiptAsImage(
        context: Context,
        tx: TransactionEntity,
        store: StoreProfileEntity,
        paperWidth: PaperWidth
    ): Result<Unit> {
        return runCatching {
            val bitmap = renderReceiptBitmap(tx, store, paperWidth)
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val safeRef = tx.referenceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val file = File(dir, "struk_$safeRef.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = getUri(context, file)
            launchShareIntent(
                context = context,
                uri = uri,
                mimeType = "image/png",
                chooserTitle = "Bagikan Struk (Gambar)"
            )
        }
    }

    fun shareReceiptAsPdf(
        context: Context,
        tx: TransactionEntity,
        store: StoreProfileEntity,
        paperWidth: PaperWidth
    ): Result<Unit> {
        return runCatching {
            val lines = ReceiptFormatter.buildTransactionLines(tx, store, paperWidth)
            val pageWidth = if (paperWidth == PaperWidth.MM_80) 420 else 320
            val horizontalPadding = 20f
            val normalSize = 11f
            val largeSize = 14f
            val lineHeightNormal = 17f
            val lineHeightLarge = 22f

            var contentHeight = 56f
            lines.forEach { line ->
                contentHeight += if (line.isLarge) lineHeightLarge else lineHeightNormal
            }

            val pdf = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(
                pageWidth,
                contentHeight.toInt().coerceAtLeast(240),
                1
            ).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            canvas.drawColor(Color.WHITE)

            val normalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textSize = normalSize
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textSize = normalSize
            }
            val largePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textSize = largeSize
            }

            var y = 26f
            for (line in lines) {
                val paint = when {
                    line.isLarge -> largePaint
                    line.isBold -> boldPaint
                    else -> normalPaint
                }
                val lh = if (line.isLarge) lineHeightLarge else lineHeightNormal
                y += lh * 0.78f
                val tw = paint.measureText(line.text)
                val x = when (line.align) {
                    LineAlign.LEFT -> horizontalPadding
                    LineAlign.CENTER -> ((pageWidth - tw) / 2f).coerceAtLeast(horizontalPadding)
                    LineAlign.RIGHT -> (pageWidth - horizontalPadding - tw).coerceAtLeast(horizontalPadding)
                }
                canvas.drawText(line.text, x, y, paint)
                y += lh * 0.22f
            }

            pdf.finishPage(page)

            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val safeRef = tx.referenceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val file = File(dir, "struk_$safeRef.pdf")
            FileOutputStream(file).use { out ->
                pdf.writeTo(out)
            }
            pdf.close()

            val uri = getUri(context, file)
            launchShareIntent(
                context = context,
                uri = uri,
                mimeType = "application/pdf",
                chooserTitle = "Bagikan Struk (PDF)"
            )
        }
    }

    fun shareCsvExport(
        context: Context,
        transactions: List<TransactionEntity>,
        fileNameSuffix: String
    ): Result<Unit> {
        return runCatching {
            val csv = FormatUtils.buildCsvContent(transactions)
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "riwayat_strukku_$fileNameSuffix.csv")
            FileOutputStream(file).use { out ->
                // UTF-8 BOM for clean spreadsheet compatibility
                out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                out.write(csv.toByteArray(Charsets.UTF_8))
            }
            val uri = getUri(context, file)
            launchShareIntent(
                context = context,
                uri = uri,
                mimeType = "text/csv",
                chooserTitle = "Ekspor Riwayat Transaksi (CSV)"
            )
        }
    }

    private fun getUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    private fun launchShareIntent(
        context: Context,
        uri: Uri,
        mimeType: String,
        chooserTitle: String
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
