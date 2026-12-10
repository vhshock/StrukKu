package com.example.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StrukKuRepository(
    private val storeProfileDao: StoreProfileDao,
    private val transactionDao: TransactionDao
) {
    val storeProfile: Flow<StoreProfileEntity> = storeProfileDao.observeStoreProfile()
        .map { it ?: StoreProfileEntity() }

    val allTransactions: Flow<List<TransactionEntity>> = transactionDao.observeAllTransactions()

    fun observeTransactionsByDate(dateKey: String): Flow<List<TransactionEntity>> =
        transactionDao.observeTransactionsByDate(dateKey)

    suspend fun getStoreProfileOrDefault(): StoreProfileEntity =
        storeProfileDao.getStoreProfileOnce() ?: StoreProfileEntity()

    suspend fun saveStoreProfile(
        storeName: String,
        address: String,
        phone: String,
        footerNote: String
    ) {
        val current = getStoreProfileOrDefault()
        storeProfileDao.upsertStoreProfile(
            current.copy(
                id = 1,
                storeName = storeName.trim().ifEmpty { "Konter Agen" },
                address = address.trim(),
                phone = phone.trim(),
                footerNote = footerNote.trim()
            )
        )
    }

    suspend fun updatePaperWidth(widthMm: Int) {
        val current = getStoreProfileOrDefault()
        storeProfileDao.upsertStoreProfile(
            current.copy(id = 1, paperWidthMm = if (widthMm == 80) 80 else 58)
        )
    }

    suspend fun updateSelectedPrinter(name: String, address: String) {
        val current = getStoreProfileOrDefault()
        storeProfileDao.upsertStoreProfile(
            current.copy(
                id = 1,
                printerName = name,
                printerAddress = address
            )
        )
    }

    suspend fun saveTransaction(transaction: TransactionEntity): Long =
        transactionDao.insertTransaction(transaction)

    suspend fun getTransactionById(id: Long): TransactionEntity? =
        transactionDao.getTransactionById(id)

    suspend fun deleteTransaction(id: Long) =
        transactionDao.deleteTransactionById(id)
}
