package com.example.util

import com.example.data.local.TransactionEntity
import com.example.data.model.TransactionType
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.random.Random

object FormatUtils {
    private val indonesiaLocale = Locale("id", "ID")

    fun formatRupiah(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(indonesiaLocale)
        return "Rp ${formatter.format(amount)}"
    }

    fun formatRupiahPlain(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(indonesiaLocale)
        return formatter.format(amount)
    }

    fun formatDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", indonesiaLocale)
        return sdf.format(Date(millis))
    }

    fun formatTimeOnly(millis: Long): String {
        val sdf = SimpleDateFormat("HH:mm", indonesiaLocale)
        return sdf.format(Date(millis))
    }

    fun toDateKey(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }

    fun todayDateKey(): String = toDateKey(System.currentTimeMillis())

    fun yesterdayDateKey(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return toDateKey(cal.timeInMillis)
    }

    fun daysAgoMillis(days: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, -days)
        return cal.timeInMillis
    }

    fun shiftDateKey(dateKey: String, deltaDays: Int): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = parser.parse(dateKey) ?: Date()
        val cal = Calendar.getInstance().apply {
            time = date
            add(Calendar.DAY_OF_YEAR, deltaDays)
        }
        return toDateKey(cal.timeInMillis)
    }

    fun formatReadableDate(dateKey: String): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = parser.parse(dateKey) ?: return dateKey
        val formatter = SimpleDateFormat("EEEE, dd MMM yyyy", indonesiaLocale)
        return formatter.format(date)
    }

    fun generateReferenceNumber(millis: Long = System.currentTimeMillis()): String {
        val datePart = SimpleDateFormat("yyMMdd", Locale.US).format(Date(millis))
        val randomNum = Random.nextInt(1000, 9999)
        return "SK-$datePart-$randomNum"
    }

    fun parseNumericInput(raw: String): Long {
        val digits = raw.filter { it.isDigit() }
        return digits.toLongOrNull() ?: 0L
    }

    fun buildCsvContent(transactions: List<TransactionEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("Tanggal & Jam,No Referensi,Jenis Transaksi,Bank/E-Wallet,Nama Penerima,No Rekening/Tujuan,Nominal,Biaya Admin,Total,Nama Toko")
        transactions.forEach { tx ->
            val typeLabel = TransactionType.fromName(tx.type).label
            sb.appendLine(
                listOf(
                    csvCell(formatDateTime(tx.timestampMillis)),
                    csvCell(tx.referenceNumber),
                    csvCell(typeLabel),
                    csvCell(tx.providerName),
                    csvCell(tx.recipientName),
                    csvCell("'${tx.accountNumber}"),
                    tx.nominal.toString(),
                    tx.adminFee.toString(),
                    tx.totalAmount.toString(),
                    csvCell(tx.storeNameSnapshot)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun csvCell(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
