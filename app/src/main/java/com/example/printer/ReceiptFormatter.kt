package com.example.printer

import com.example.data.local.StoreProfileEntity
import com.example.data.local.TransactionEntity
import com.example.data.model.PaperWidth
import com.example.data.model.TransactionType
import com.example.util.FormatUtils
import java.io.ByteArrayOutputStream

enum class LineAlign {
    LEFT, CENTER, RIGHT
}

data class ReceiptLine(
    val text: String,
    val align: LineAlign = LineAlign.LEFT,
    val isBold: Boolean = false,
    val isLarge: Boolean = false
)

object ReceiptFormatter {
    const val AGENT_DISCLAIMER = "Struk dari agen, bukan bukti resmi bank"

    fun buildTransactionLines(
        tx: TransactionEntity,
        store: StoreProfileEntity,
        paperWidth: PaperWidth
    ): List<ReceiptLine> {
        val cols = paperWidth.maxColumns
        val divider = "-".repeat(cols)
        val doubleDivider = "=".repeat(cols)
        val type = TransactionType.fromName(tx.type)
        val storeName = store.storeName.trim().ifEmpty {
            tx.storeNameSnapshot.ifEmpty { "Konter Agen" }
        }

        val lines = mutableListOf<ReceiptLine>()

        // Header Toko
        wrapText(storeName.uppercase(), cols).forEach {
            lines.add(ReceiptLine(it, align = LineAlign.CENTER, isBold = true, isLarge = true))
        }
        if (store.address.isNotBlank()) {
            wrapText(store.address.trim(), cols).forEach {
                lines.add(ReceiptLine(it, align = LineAlign.CENTER))
            }
        }
        if (store.phone.isNotBlank()) {
            lines.add(ReceiptLine("HP/WA: ${store.phone.trim()}", align = LineAlign.CENTER))
        }

        lines.add(ReceiptLine(doubleDivider, align = LineAlign.CENTER))
        lines.add(ReceiptLine(type.receiptLabel, align = LineAlign.CENTER, isBold = true))
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))

        // Detail Waktu & Referensi
        lines.add(ReceiptLine(keyValue("Tanggal", FormatUtils.formatDateTime(tx.timestampMillis), cols)))
        lines.add(ReceiptLine(keyValue("No. Ref", tx.referenceNumber, cols)))
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))

        // Detail Transaksi
        lines.addAll(keyValueWrapped("Tujuan", tx.providerName, cols))
        if (tx.recipientName.isNotBlank()) {
            lines.addAll(keyValueWrapped("Nama", tx.recipientName, cols))
        }
        if (tx.accountNumber.isNotBlank()) {
            lines.addAll(keyValueWrapped("No. Rek/ID", tx.accountNumber, cols))
        }

        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))

        // Rincian Biaya
        lines.add(ReceiptLine(keyValue("Nominal", FormatUtils.formatRupiah(tx.nominal), cols)))
        lines.add(ReceiptLine(keyValue("Biaya Admin", FormatUtils.formatRupiah(tx.adminFee), cols)))
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))
        lines.add(
            ReceiptLine(
                text = keyValue("TOTAL BAYAR", FormatUtils.formatRupiah(tx.totalAmount), cols),
                isBold = true,
                isLarge = true
            )
        )
        lines.add(ReceiptLine(doubleDivider, align = LineAlign.CENTER))

        // Catatan Kaki & Disclaimer Wajib
        if (store.footerNote.isNotBlank()) {
            wrapText(store.footerNote.trim(), cols).forEach {
                lines.add(ReceiptLine(it, align = LineAlign.CENTER))
            }
            lines.add(ReceiptLine("", align = LineAlign.CENTER))
        }

        wrapText(AGENT_DISCLAIMER, cols).forEach {
            lines.add(ReceiptLine(it, align = LineAlign.CENTER, isBold = true))
        }

        return lines
    }

    fun buildTestPrintLines(
        store: StoreProfileEntity,
        paperWidth: PaperWidth
    ): List<ReceiptLine> {
        val cols = paperWidth.maxColumns
        val divider = "-".repeat(cols)
        val storeName = store.storeName.trim().ifEmpty { "Konter Agen" }
        val lines = mutableListOf<ReceiptLine>()

        wrapText(storeName.uppercase(), cols).forEach {
            lines.add(ReceiptLine(it, align = LineAlign.CENTER, isBold = true, isLarge = true))
        }
        if (store.address.isNotBlank()) {
            wrapText(store.address.trim(), cols).forEach {
                lines.add(ReceiptLine(it, align = LineAlign.CENTER))
            }
        }
        if (store.phone.isNotBlank()) {
            lines.add(ReceiptLine("HP/WA: ${store.phone.trim()}", align = LineAlign.CENTER))
        }
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))
        lines.add(ReceiptLine("TES CETAK PRINTER", align = LineAlign.CENTER, isBold = true))
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))
        lines.add(ReceiptLine(keyValue("Aplikasi", "StrukKu", cols)))
        lines.add(ReceiptLine(keyValue("Ukuran Kertas", "${paperWidth.widthMm} mm", cols)))
        lines.add(ReceiptLine(keyValue("Lebar Karakter", "$cols kolom", cols)))
        lines.add(ReceiptLine(keyValue("Waktu Tes", FormatUtils.formatDateTime(System.currentTimeMillis()), cols)))
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))
        lines.add(ReceiptLine("1234567890".repeat(cols / 10).take(cols), align = LineAlign.LEFT))
        lines.add(ReceiptLine("Printer terhubung dengan baik.", align = LineAlign.CENTER, isBold = true))
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))
        wrapText(AGENT_DISCLAIMER, cols).forEach {
            lines.add(ReceiptLine(it, align = LineAlign.CENTER, isBold = true))
        }
        return lines
    }

    fun buildDailyRecapLines(
        dateKey: String,
        transactions: List<TransactionEntity>,
        store: StoreProfileEntity,
        paperWidth: PaperWidth
    ): List<ReceiptLine> {
        val cols = paperWidth.maxColumns
        val divider = "-".repeat(cols)
        val doubleDivider = "=".repeat(cols)
        val storeName = store.storeName.trim().ifEmpty { "Konter Agen" }
        val totalNominal = transactions.sumOf { it.nominal }
        val totalAdmin = transactions.sumOf { it.adminFee }
        val totalAll = transactions.sumOf { it.totalAmount }

        val lines = mutableListOf<ReceiptLine>()
        wrapText(storeName.uppercase(), cols).forEach {
            lines.add(ReceiptLine(it, align = LineAlign.CENTER, isBold = true, isLarge = true))
        }
        lines.add(ReceiptLine("REKAP TRANSAKSI HARIAN", align = LineAlign.CENTER, isBold = true))
        lines.add(ReceiptLine(FormatUtils.formatReadableDate(dateKey), align = LineAlign.CENTER))
        lines.add(ReceiptLine(doubleDivider, align = LineAlign.CENTER))
        lines.add(ReceiptLine(keyValue("Jumlah Transaksi", "${transactions.size} trx", cols), isBold = true))
        lines.add(ReceiptLine(keyValue("Total Nominal", FormatUtils.formatRupiah(totalNominal), cols)))
        lines.add(ReceiptLine(keyValue("Total Biaya Admin", FormatUtils.formatRupiah(totalAdmin), cols)))
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))
        lines.add(ReceiptLine(keyValue("TOTAL PERPUTARAN", FormatUtils.formatRupiah(totalAll), cols), isBold = true))
        lines.add(ReceiptLine(divider, align = LineAlign.CENTER))

        TransactionType.entries.forEach { type ->
            val subset = transactions.filter { it.type == type.name }
            if (subset.isNotEmpty()) {
                lines.add(ReceiptLine("${type.label} (${subset.size}x)", isBold = true))
                lines.add(ReceiptLine(keyValue("  Nominal", FormatUtils.formatRupiah(subset.sumOf { it.nominal }), cols)))
                lines.add(ReceiptLine(keyValue("  Admin", FormatUtils.formatRupiah(subset.sumOf { it.adminFee }), cols)))
            }
        }

        lines.add(ReceiptLine(doubleDivider, align = LineAlign.CENTER))
        wrapText(AGENT_DISCLAIMER, cols).forEach {
            lines.add(ReceiptLine(it, align = LineAlign.CENTER, isBold = true))
        }
        return lines
    }

    fun toEscPosBytes(lines: List<ReceiptLine>): ByteArray {
        val out = ByteArrayOutputStream()
        // ESC @ : Initialize printer
        out.write(byteArrayOf(0x1B, 0x40))
        // ESC t 0 : Select character code table PC437
        out.write(byteArrayOf(0x1B, 0x74, 0x00))

        for (line in lines) {
            // Alignment: ESC a n (0=left, 1=center, 2=right)
            val alignByte = when (line.align) {
                LineAlign.LEFT -> 0x00
                LineAlign.CENTER -> 0x01
                LineAlign.RIGHT -> 0x02
            }.toByte()
            out.write(byteArrayOf(0x1B, 0x61, alignByte))

            // Bold: ESC E n
            out.write(byteArrayOf(0x1B, 0x45, if (line.isBold) 0x01 else 0x00))

            // Size: GS ! n (0x01 = double height for emphasis while preserving line column width)
            out.write(byteArrayOf(0x1D, 0x21, if (line.isLarge) 0x01 else 0x00))

            val asciiText = sanitizeAscii(line.text)
            out.write(asciiText.toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0x0A))
        }

        // Reset formatting & feed paper
        out.write(byteArrayOf(0x1D, 0x21, 0x00))
        out.write(byteArrayOf(0x1B, 0x45, 0x00))
        out.write(byteArrayOf(0x1B, 0x61, 0x00))
        // Feed 4 lines before cut
        out.write(byteArrayOf(0x1B, 0x64, 0x04))
        // GS V 66 0 (partial cut if supported; ignored safely by printers without cutter)
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))

        return out.toByteArray()
    }

    private fun keyValue(label: String, value: String, cols: Int): String {
        val cleanLabel = label.trim()
        val cleanValue = value.trim()
        val spaceCount = cols - cleanLabel.length - cleanValue.length
        return if (spaceCount >= 1) {
            cleanLabel + " ".repeat(spaceCount) + cleanValue
        } else {
            val maxValLen = (cols - cleanLabel.length - 1).coerceAtLeast(4)
            val clippedVal = if (cleanValue.length > maxValLen) cleanValue.take(maxValLen) else cleanValue
            val spaces = (cols - cleanLabel.length - clippedVal.length).coerceAtLeast(1)
            cleanLabel + " ".repeat(spaces) + clippedVal
        }
    }

    private fun keyValueWrapped(label: String, value: String, cols: Int): List<ReceiptLine> {
        val cleanLabel = label.trim()
        val cleanValue = value.trim()
        return if (cleanLabel.length + 1 + cleanValue.length <= cols) {
            listOf(ReceiptLine(keyValue(cleanLabel, cleanValue, cols)))
        } else {
            val result = mutableListOf<ReceiptLine>()
            result.add(ReceiptLine("$cleanLabel:", isBold = false))
            wrapText(cleanValue, cols - 2).forEach { chunk ->
                result.add(ReceiptLine("  $chunk"))
            }
            result
        }
    }

    private fun wrapText(text: String, maxWidth: Int): List<String> {
        if (text.length <= maxWidth) return listOf(text)
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            if (word.length > maxWidth) {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                    current = StringBuilder()
                }
                var idx = 0
                while (idx < word.length) {
                    val end = (idx + maxWidth).coerceAtMost(word.length)
                    lines.add(word.substring(idx, end))
                    idx = end
                }
            } else if (current.isEmpty()) {
                current.append(word)
            } else if (current.length + 1 + word.length <= maxWidth) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }
        return lines
    }

    private fun sanitizeAscii(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(if (ch.code in 32..126) ch else ' ')
        }
        return sb.toString()
    }
}
