package com.example

import com.example.data.local.StoreProfileEntity
import com.example.data.local.TransactionEntity
import com.example.data.model.PaperWidth
import com.example.data.model.TransactionType
import com.example.ocr.ReceiptOcrParser
import com.example.printer.ReceiptFormatter
import com.example.util.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrukKuUnitTest {

    @Test
    fun receiptIncludesStoreNameAndAgentDisclaimerForBothWidths() {
        val store = StoreProfileEntity(
            storeName = "Konter Amanah",
            address = "Jl. Sudirman 10",
            phone = "08123456789",
            footerNote = "Terima kasih"
        )
        val tx = TransactionEntity(
            id = 1L,
            timestampMillis = 1733740800000L,
            dateKey = "2024-12-09",
            type = TransactionType.TRANSFER.name,
            providerName = "BRI",
            recipientName = "Budi Santoso",
            accountNumber = "1234567890",
            nominal = 250000L,
            adminFee = 5000L,
            totalAmount = 255000L,
            referenceNumber = "SK-241209-1234",
            storeNameSnapshot = "Konter Amanah"
        )

        PaperWidth.entries.forEach { width ->
            val lines = ReceiptFormatter.buildTransactionLines(tx, store, width)
            val joined = lines.joinToString(" ") { it.text }
            assertTrue("Must contain store name", joined.contains("KONTER AMANAH"))
            assertTrue("Must contain agent disclaimer", joined.contains(ReceiptFormatter.AGENT_DISCLAIMER))
            assertTrue("Must contain total amount", joined.contains("255.000"))

            val escPos = ReceiptFormatter.toEscPosBytes(lines)
            assertTrue("ESC/POS output must start with ESC @", escPos[0] == 0x1B.toByte() && escPos[1] == 0x40.toByte())
        }
    }

    @Test
    fun csvExportFormatsColumnsCorrectly() {
        val tx = TransactionEntity(
            id = 1L,
            timestampMillis = 1733740800000L,
            dateKey = "2024-12-09",
            type = TransactionType.TOP_UP.name,
            providerName = "DANA",
            recipientName = "Siti Aminah",
            accountNumber = "081299988877",
            nominal = 100000L,
            adminFee = 2500L,
            totalAmount = 102500L,
            referenceNumber = "SK-241209-9999",
            storeNameSnapshot = "Konter Amanah"
        )
        val csv = FormatUtils.buildCsvContent(listOf(tx))
        assertTrue(csv.contains("Tanggal & Jam,No Referensi,Jenis Transaksi"))
        assertTrue(csv.contains("SK-241209-9999"))
        assertTrue(csv.contains("Top Up"))
        assertTrue(csv.contains("102500"))
    }

    @Test
    fun parseNumericInputStripsNonDigits() {
        assertEquals(150000L, FormatUtils.parseNumericInput("150.000"))
        assertEquals(0L, FormatUtils.parseNumericInput("abc"))
    }

    @Test
    fun ocrParserExtractsBrimoTransferFields() {
        val raw = """
            BRImo
            Transaksi Berhasil
            Nomor Referensi : 884512904412
            Bank Tujuan : BCA
            Nama Penerima : AHMAD FAUZI
            No. Rekening : 5210987654
            Nominal : Rp 350.000
            Biaya Admin : Rp 2.500
            Total : Rp 352.500
        """.trimIndent()

        val parsed = ReceiptOcrParser.parse(raw)
        assertEquals("BRI", parsed.detectedSourceApp)
        assertEquals(TransactionType.TRANSFER, parsed.transactionType)
        assertEquals("BCA", parsed.providerName)
        assertEquals("AHMAD FAUZI", parsed.recipientName)
        assertEquals("5210987654", parsed.accountNumber)
        assertEquals(350000L, parsed.nominal)
        assertEquals("884512904412", parsed.referenceNumber)
    }

    @Test
    fun ocrParserExtractsEwalletTopUpFields() {
        val raw = """
            DANA
            Top Up Berhasil
            ID Transaksi : 2026120911223344
            Tujuan : DANA
            Nomor Tujuan : 081234567890
            Nama Penerima : RINA WATI
            Jumlah : Rp 100.000
        """.trimIndent()

        val parsed = ReceiptOcrParser.parse(raw)
        assertEquals("DANA", parsed.detectedSourceApp)
        assertEquals(TransactionType.TOP_UP, parsed.transactionType)
        assertEquals("DANA", parsed.providerName)
        assertEquals("RINA WATI", parsed.recipientName)
        assertEquals("081234567890", parsed.accountNumber)
        assertEquals(100000L, parsed.nominal)
        assertEquals("2026120911223344", parsed.referenceNumber)
    }

    @Test
    fun ocrParserExtractsPlnPaymentFields() {
        val raw = """
            Livin' by Mandiri
            Pembayaran Berhasil
            PLN Token
            ID Pelanggan : 538112345678
            Nama : BUDI HARTO
            Nominal : Rp 200.000
            Biaya Layanan : Rp 3.000
            No. Ref : TRX99887766
        """.trimIndent()

        val parsed = ReceiptOcrParser.parse(raw)
        assertEquals("Mandiri", parsed.detectedSourceApp)
        assertEquals(TransactionType.PEMBAYARAN, parsed.transactionType)
        assertEquals("PLN Token", parsed.providerName)
        assertEquals("538112345678", parsed.accountNumber)
        assertEquals("BUDI HARTO", parsed.recipientName)
        assertEquals(200000L, parsed.nominal)
        assertEquals("TRX99887766", parsed.referenceNumber)
    }

    @Test
    fun ocrParserHandlesBrimoStackedSenderAndRecipientBlocks() {
        val raw = """
            BRImo
            Transaksi Berhasil
            Sumber Dana
            AGUS SETIAWAN
            BANK BRI • 1234 **** **** 5678
            Tujuan
            SITI AMINAH
            BANK BCA • 5210 9876 54
            Nominal
            Rp 500.000
            Biaya Admin
            Rp 2.500
            Nomor Referensi
            991122334455
        """.trimIndent()

        val parsed = ReceiptOcrParser.parse(raw)
        assertEquals("BRI", parsed.detectedSourceApp)
        assertEquals("BCA", parsed.providerName)
        assertEquals("SITI AMINAH", parsed.recipientName)
        assertEquals("5210987654", parsed.accountNumber)
        assertEquals(500000L, parsed.nominal)
        assertEquals("991122334455", parsed.referenceNumber)
    }

    @Test
    fun ocrParserHandlesBcaMTransferFormat() {
        val raw = """
            m-Transfer
            BERHASIL
            09/12 19:20:11
            KE 081234567890
            DEWI LESTARI
            Rp. 150.000,00
            BIAYA ADMIN Rp. 0,00
            NO REF 77112233
        """.trimIndent()

        val parsed = ReceiptOcrParser.parse(raw)
        assertEquals("BCA", parsed.detectedSourceApp)
        assertEquals("081234567890", parsed.accountNumber)
        assertEquals("DEWI LESTARI", parsed.recipientName)
        assertEquals(150000L, parsed.nominal)
        assertEquals("77112233", parsed.referenceNumber)
    }

    @Test
    fun ocrParserHandlesLivinAndTwoColumnRecipientWithoutExplicitNameLabel() {
        val raw = """
            Livin' by Mandiri
            Transfer Berhasil!
            No. Referensi : 20261209887766
            Dari Rekening : TABUNGAN NOW • 137000999888
            Rekening Tujuan
            HENDRA WIJAYA
            SeaBank • 901234567890
            Nominal Transfer : Rp 750.000
            Biaya Transaksi : Rp 2.500
        """.trimIndent()

        val parsed = ReceiptOcrParser.parse(raw)
        assertEquals("Mandiri", parsed.detectedSourceApp)
        assertEquals("SeaBank", parsed.providerName)
        assertEquals("HENDRA WIJAYA", parsed.recipientName)
        assertEquals("901234567890", parsed.accountNumber)
        assertEquals(750000L, parsed.nominal)
        assertEquals("20261209887766", parsed.referenceNumber)
    }
}
