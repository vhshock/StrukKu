package com.example.data.model

enum class TransactionType(
    val label: String,
    val receiptLabel: String,
    val destinationLabel: String,
    val accountLabel: String,
    val recipientLabel: String,
    val suggestedProviders: List<String>
) {
    TRANSFER(
        label = "Transfer",
        receiptLabel = "TRANSFER DANA",
        destinationLabel = "Bank / E-Wallet Tujuan",
        accountLabel = "Nomor Rekening / Tujuan",
        recipientLabel = "Nama Penerima",
        suggestedProviders = listOf("BRI", "BCA", "Mandiri", "BNI", "BSI", "SeaBank", "Bank Jago", "CIMB Niaga", "BTN")
    ),
    TARIK_TUNAI(
        label = "Tarik Tunai",
        receiptLabel = "TARIK TUNAI",
        destinationLabel = "Bank / Kartu Asal",
        accountLabel = "Nomor Rekening / Kartu",
        recipientLabel = "Nama Pelanggan",
        suggestedProviders = listOf("BRI", "BCA", "Mandiri", "BNI", "BSI", "DANA", "LinkAja")
    ),
    TOP_UP(
        label = "Top Up",
        receiptLabel = "TOP UP SALDO",
        destinationLabel = "E-Wallet / Produk",
        accountLabel = "Nomor HP / ID Tujuan",
        recipientLabel = "Nama Pelanggan",
        suggestedProviders = listOf("DANA", "OVO", "GoPay", "ShopeePay", "LinkAja", "Maxim", "Grab", "Pulsa/Data")
    ),
    PEMBAYARAN(
        label = "Pembayaran",
        receiptLabel = "PEMBAYARAN TAGIHAN",
        destinationLabel = "Jenis Tagihan / Penyedia",
        accountLabel = "ID Pelanggan / Nomor Tagihan",
        recipientLabel = "Nama Pelanggan",
        suggestedProviders = listOf("PLN Token", "PLN Pascabayar", "PDAM", "BPJS Kesehatan", "IndiHome", "Cicilan/Multifinance", "PBB")
    );

    companion object {
        fun fromName(name: String): TransactionType =
            entries.firstOrNull { it.name == name } ?: TRANSFER
    }
}

enum class PaperWidth(
    val widthMm: Int,
    val maxColumns: Int,
    val label: String
) {
    MM_58(widthMm = 58, maxColumns = 32, label = "58 mm (32 kolom)"),
    MM_80(widthMm = 80, maxColumns = 48, label = "80 mm (48 kolom)");

    companion object {
        fun fromMm(mm: Int): PaperWidth =
            if (mm == 80) MM_80 else MM_58
    }
}
