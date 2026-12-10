package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "store_profile")
data class StoreProfileEntity(
    @PrimaryKey val id: Int = 1,
    val storeName: String = "Konter Berkah Jaya",
    val address: String = "",
    val phone: String = "",
    val footerNote: String = "Terima kasih telah bertransaksi. Simpan struk ini sebagai bukti transaksi agen.",
    val paperWidthMm: Int = 58,
    val printerName: String = "",
    val printerAddress: String = ""
)

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val dateKey: String,
    val type: String,
    val providerName: String,
    val recipientName: String,
    val accountNumber: String,
    val nominal: Long,
    val adminFee: Long,
    val totalAmount: Long,
    val referenceNumber: String,
    val storeNameSnapshot: String
)
