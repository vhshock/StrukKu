package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.StoreProfileEntity
import com.example.data.local.StrukKuDatabase
import com.example.data.local.StrukKuRepository
import com.example.data.local.TransactionEntity
import com.example.data.model.PaperWidth
import com.example.data.model.TransactionType
import com.example.ocr.ReceiptOcrScanner
import com.example.printer.BluetoothDeviceInfo
import com.example.printer.BluetoothPrinterManager
import com.example.printer.PrintResult
import com.example.printer.ReceiptFormatter
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class TransactionFormState(
    val timestampMillis: Long = System.currentTimeMillis(),
    val type: TransactionType = TransactionType.TRANSFER,
    val providerName: String = "BRI",
    val recipientName: String = "",
    val accountNumber: String = "",
    val nominalInput: String = "",
    val adminFeeInput: String = "5000",
    val referenceNumber: String = FormatUtils.generateReferenceNumber(),
    val validationError: String? = null
) {
    val nominal: Long get() = FormatUtils.parseNumericInput(nominalInput)
    val adminFee: Long get() = FormatUtils.parseNumericInput(adminFeeInput)
    val totalAmount: Long get() = nominal + adminFee
}

data class ScanStrukUiState(
    val isScanning: Boolean = false,
    val hasResult: Boolean = false,
    val scannedImageUri: Uri? = null,
    val detectedSourceApp: String = "",
    val type: TransactionType = TransactionType.TRANSFER,
    val providerName: String = "",
    val recipientName: String = "",
    val accountNumber: String = "",
    val nominalInput: String = "",
    val adminFeeInput: String = "5000",
    val referenceNumber: String = "",
    val rawOcrText: String = "",
    val errorMessage: String? = null
) {
    val nominal: Long get() = FormatUtils.parseNumericInput(nominalInput)
    val adminFee: Long get() = FormatUtils.parseNumericInput(adminFeeInput)
    val totalAmount: Long get() = nominal + adminFee
}

enum class HistoryDateFilter(val label: String) {
    SEMUA("Semua"),
    HARI_INI("Hari Ini"),
    KEMARIN("Kemarin"),
    TUJUH_HARI("7 Hari"),
    TANGGAL_PILIHAN("Pilih Tgl")
}

data class HistoryUiState(
    val searchQuery: String = "",
    val dateFilter: HistoryDateFilter = HistoryDateFilter.SEMUA,
    val selectedDateKey: String = FormatUtils.todayDateKey(),
    val selectedType: TransactionType? = null
)

data class TypeRecap(
    val type: TransactionType,
    val count: Int,
    val totalNominal: Long,
    val totalAdmin: Long
)

data class DailyRecapUiState(
    val dateKey: String = FormatUtils.todayDateKey(),
    val transactionCount: Int = 0,
    val totalNominal: Long = 0L,
    val totalAdmin: Long = 0L,
    val totalTurnover: Long = 0L,
    val breakdowns: List<TypeRecap> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList()
)

data class PrinterUiState(
    val isBluetoothSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val hasPermissions: Boolean = false,
    val pairedDevices: List<BluetoothDeviceInfo> = emptyList(),
    val discoveredDevices: List<BluetoothDeviceInfo> = emptyList(),
    val isScanning: Boolean = false,
    val isPrinting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class StrukKuViewModel(application: Application) : AndroidViewModel(application) {

    private val database = StrukKuDatabase.getInstance(application)
    private val repository = StrukKuRepository(
        storeProfileDao = database.storeProfileDao(),
        transactionDao = database.transactionDao()
    )
    val bluetoothManager = BluetoothPrinterManager(application)
    private val ocrScanner = ReceiptOcrScanner(application)

    val storeProfile: StateFlow<StoreProfileEntity> = repository.storeProfile
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = StoreProfileEntity()
        )

    private val _formState = MutableStateFlow(TransactionFormState())
    val formState: StateFlow<TransactionFormState> = _formState.asStateFlow()

    private val _scanState = MutableStateFlow(ScanStrukUiState())
    val scanState: StateFlow<ScanStrukUiState> = _scanState.asStateFlow()

    private val _previewTransaction = MutableStateFlow<TransactionEntity?>(null)
    val previewTransaction: StateFlow<TransactionEntity?> = _previewTransaction.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryUiState())
    val historyFilter: StateFlow<HistoryUiState> = _historyFilter.asStateFlow()

    private val _recapDateKey = MutableStateFlow(FormatUtils.todayDateKey())

    private val _printerState = MutableStateFlow(PrinterUiState())
    val printerState: StateFlow<PrinterUiState> = _printerState.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    val filteredTransactions: StateFlow<List<TransactionEntity>> = combine(
        repository.allTransactions,
        _historyFilter
    ) { all, filter ->
        val todayKey = FormatUtils.todayDateKey()
        val yesterdayKey = FormatUtils.yesterdayDateKey()
        val sevenDaysAgoMs = FormatUtils.daysAgoMillis(6)
        val q = filter.searchQuery.trim().lowercase()

        all.filter { tx ->
            val matchesDate = when (filter.dateFilter) {
                HistoryDateFilter.SEMUA -> true
                HistoryDateFilter.HARI_INI -> tx.dateKey == todayKey
                HistoryDateFilter.KEMARIN -> tx.dateKey == yesterdayKey
                HistoryDateFilter.TUJUH_HARI -> tx.timestampMillis >= sevenDaysAgoMs
                HistoryDateFilter.TANGGAL_PILIHAN -> tx.dateKey == filter.selectedDateKey
            }
            val matchesType = filter.selectedType == null || tx.type == filter.selectedType.name
            val matchesQuery = if (q.isEmpty()) {
                true
            } else {
                tx.recipientName.lowercase().contains(q) ||
                    tx.providerName.lowercase().contains(q) ||
                    tx.accountNumber.lowercase().contains(q) ||
                    tx.referenceNumber.lowercase().contains(q)
            }
            matchesDate && matchesType && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val dailyRecap: StateFlow<DailyRecapUiState> = combine(
        repository.allTransactions,
        _recapDateKey
    ) { all, dateKey ->
        val dayTxs = all.filter { it.dateKey == dateKey }
        val breakdowns = TransactionType.entries.mapNotNull { type ->
            val subset = dayTxs.filter { it.type == type.name }
            if (subset.isEmpty()) null
            else TypeRecap(
                type = type,
                count = subset.size,
                totalNominal = subset.sumOf { it.nominal },
                totalAdmin = subset.sumOf { it.adminFee }
            )
        }
        val totalNominal = dayTxs.sumOf { it.nominal }
        val totalAdmin = dayTxs.sumOf { it.adminFee }
        DailyRecapUiState(
            dateKey = dateKey,
            transactionCount = dayTxs.size,
            totalNominal = totalNominal,
            totalAdmin = totalAdmin,
            totalTurnover = totalNominal + totalAdmin,
            breakdowns = breakdowns,
            transactions = dayTxs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DailyRecapUiState()
    )

    init {
        viewModelScope.launch {
            combine(
                bluetoothManager.discoveredDevices,
                bluetoothManager.isScanning
            ) { discovered, scanning ->
                discovered to scanning
            }.collect { (discovered, scanning) ->
                _printerState.update {
                    it.copy(
                        discoveredDevices = discovered,
                        isScanning = scanning
                    )
                }
            }
        }
        refreshBluetoothStatus()
    }

    override fun onCleared() {
        super.onCleared()
        bluetoothManager.stopDiscovery()
    }

    fun consumeNotice() {
        _uiNotice.value = null
    }

    fun postNotice(msg: String) {
        _uiNotice.value = msg
    }

    // --- Scan Struk M-Banking & E-Wallet ---

    fun createTempCameraUri(): Uri {
        val app = getApplication<Application>()
        val scanDir = File(app.cacheDir, "scans").apply { mkdirs() }
        val file = File(scanDir, "scan_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
    }

    fun resetScanState() {
        val currentAdmin = _formState.value.adminFeeInput.ifBlank { "5000" }
        _scanState.value = ScanStrukUiState(adminFeeInput = currentAdmin)
    }

    fun scanReceiptUri(uri: Uri) {
        val defaultAdmin = _scanState.value.adminFeeInput.ifBlank {
            _formState.value.adminFeeInput.ifBlank { "5000" }
        }
        _scanState.update {
            it.copy(
                isScanning = true,
                scannedImageUri = uri,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val localUri = cacheImageLocallyIfPossible(uri)
            _scanState.update { it.copy(scannedImageUri = localUri) }
            ocrScanner.scanUri(localUri)
                .onSuccess { parsed ->
                    val fallbackRef = parsed.referenceNumber.ifBlank {
                        FormatUtils.generateReferenceNumber()
                    }
                    val noTextFound = parsed.rawText.isBlank()
                    _scanState.value = ScanStrukUiState(
                        isScanning = false,
                        hasResult = true,
                        scannedImageUri = localUri,
                        detectedSourceApp = parsed.detectedSourceApp,
                        type = parsed.transactionType,
                        providerName = parsed.providerName.ifBlank {
                            parsed.transactionType.suggestedProviders.first()
                        },
                        recipientName = parsed.recipientName,
                        accountNumber = parsed.accountNumber,
                        nominalInput = if (parsed.nominal > 0L) parsed.nominal.toString() else "",
                        adminFeeInput = defaultAdmin,
                        referenceNumber = fallbackRef,
                        rawOcrText = parsed.rawText,
                        errorMessage = if (noTextFound) {
                            "Tidak ada teks yang terbaca pada gambar. Coba gambar struk yang lebih jelas atau isi manual di bawah."
                        } else null
                    )
                }
                .onFailure { ex ->
                    _scanState.update {
                        it.copy(
                            isScanning = false,
                            hasResult = false,
                            errorMessage = "Gagal memindai gambar: ${ex.localizedMessage ?: "format gambar tidak didukung"}"
                        )
                    }
                }
        }
    }

    private suspend fun cacheImageLocallyIfPossible(sourceUri: Uri): Uri = withContext(Dispatchers.IO) {
        runCatching {
            val app = getApplication<Application>()
            val scanDir = File(app.cacheDir, "scans").apply { mkdirs() }
            val destFile = File(scanDir, "shared_${System.currentTimeMillis()}.jpg")
            app.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (destFile.exists() && destFile.length() > 0L) {
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", destFile)
            } else {
                sourceUri
            }
        }.getOrDefault(sourceUri)
    }

    fun updateScanType(type: TransactionType) {
        _scanState.update { it.copy(type = type, errorMessage = null) }
    }

    fun updateScanProvider(value: String) {
        _scanState.update { it.copy(providerName = value, errorMessage = null) }
    }

    fun updateScanRecipient(value: String) {
        _scanState.update { it.copy(recipientName = value, errorMessage = null) }
    }

    fun updateScanAccount(value: String) {
        _scanState.update { it.copy(accountNumber = value, errorMessage = null) }
    }

    fun updateScanNominal(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(12)
        _scanState.update { it.copy(nominalInput = digits, errorMessage = null) }
    }

    fun updateScanAdminFee(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(9)
        _scanState.update { it.copy(adminFeeInput = digits, errorMessage = null) }
    }

    fun updateScanReference(value: String) {
        _scanState.update { it.copy(referenceNumber = value, errorMessage = null) }
    }

    fun applyScanToFormAndPreview(): Boolean {
        val s = _scanState.value
        val provider = s.providerName.trim()
        if (provider.isEmpty()) {
            _scanState.update { it.copy(errorMessage = "Isi nama bank / e-wallet tujuan terlebih dahulu.") }
            return false
        }
        if (s.nominal <= 0L) {
            _scanState.update { it.copy(errorMessage = "Masukkan nominal transaksi lebih dari Rp 0.") }
            return false
        }
        val now = System.currentTimeMillis()
        val ref = s.referenceNumber.trim().ifEmpty { FormatUtils.generateReferenceNumber(now) }

        _formState.value = TransactionFormState(
            timestampMillis = now,
            type = s.type,
            providerName = provider,
            recipientName = s.recipientName.trim(),
            accountNumber = s.accountNumber.trim(),
            nominalInput = s.nominal.toString(),
            adminFeeInput = s.adminFee.toString(),
            referenceNumber = ref,
            validationError = null
        )

        return preparePreviewFromForm()
    }

    fun applyScanToFormOnly() {
        val s = _scanState.value
        val now = System.currentTimeMillis()
        _formState.value = TransactionFormState(
            timestampMillis = now,
            type = s.type,
            providerName = s.providerName.trim().ifBlank { s.type.suggestedProviders.first() },
            recipientName = s.recipientName.trim(),
            accountNumber = s.accountNumber.trim(),
            nominalInput = s.nominalInput,
            adminFeeInput = s.adminFeeInput.ifBlank { "0" },
            referenceNumber = s.referenceNumber.trim().ifEmpty { FormatUtils.generateReferenceNumber(now) },
            validationError = null
        )
        _uiNotice.value = "Hasil scan dimasukkan ke form transaksi."
    }

    // --- Form Actions ---

    fun selectTransactionType(type: TransactionType) {
        _formState.update { current ->
            val nextProvider = if (current.providerName in TransactionType.entries.flatMap { it.suggestedProviders }) {
                type.suggestedProviders.first()
            } else {
                current.providerName.ifBlank { type.suggestedProviders.first() }
            }
            current.copy(
                type = type,
                providerName = nextProvider,
                validationError = null
            )
        }
    }

    fun updateProviderName(value: String) {
        _formState.update { it.copy(providerName = value, validationError = null) }
    }

    fun updateRecipientName(value: String) {
        _formState.update { it.copy(recipientName = value, validationError = null) }
    }

    fun updateAccountNumber(value: String) {
        _formState.update { it.copy(accountNumber = value, validationError = null) }
    }

    fun updateNominalInput(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(12)
        _formState.update { it.copy(nominalInput = digitsOnly, validationError = null) }
    }

    fun updateAdminFeeInput(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(9)
        _formState.update { it.copy(adminFeeInput = digitsOnly, validationError = null) }
    }

    fun updateReferenceNumber(value: String) {
        _formState.update { it.copy(referenceNumber = value, validationError = null) }
    }

    fun regenerateReferenceAndTime() {
        val now = System.currentTimeMillis()
        _formState.update {
            it.copy(
                timestampMillis = now,
                referenceNumber = FormatUtils.generateReferenceNumber(now)
            )
        }
    }

    fun resetFormForNewTransaction() {
        val now = System.currentTimeMillis()
        _formState.update { current ->
            TransactionFormState(
                timestampMillis = now,
                type = current.type,
                providerName = current.type.suggestedProviders.first(),
                recipientName = "",
                accountNumber = "",
                nominalInput = "",
                adminFeeInput = current.adminFeeInput.ifEmpty { "5000" },
                referenceNumber = FormatUtils.generateReferenceNumber(now),
                validationError = null
            )
        }
    }

    fun preparePreviewFromForm(): Boolean {
        val state = _formState.value
        val provider = state.providerName.trim()
        if (provider.isEmpty()) {
            _formState.update { it.copy(validationError = "Isi nama bank, e-wallet, atau tujuan transaksi.") }
            return false
        }
        if (state.nominal <= 0L) {
            _formState.update { it.copy(validationError = "Masukkan nominal transaksi lebih dari Rp 0.") }
            return false
        }
        val ref = state.referenceNumber.trim().ifEmpty {
            FormatUtils.generateReferenceNumber(state.timestampMillis)
        }
        val store = storeProfile.value
        val now = state.timestampMillis
        val tx = TransactionEntity(
            id = 0L,
            timestampMillis = now,
            dateKey = FormatUtils.toDateKey(now),
            type = state.type.name,
            providerName = provider,
            recipientName = state.recipientName.trim(),
            accountNumber = state.accountNumber.trim(),
            nominal = state.nominal,
            adminFee = state.adminFee,
            totalAmount = state.totalAmount,
            referenceNumber = ref,
            storeNameSnapshot = store.storeName.ifBlank { "Konter Agen" }
        )
        _previewTransaction.value = tx
        return true
    }

    fun openHistoryTransactionPreview(tx: TransactionEntity) {
        _previewTransaction.value = tx
    }

    fun savePreviewTransactionOnly(onSaved: (TransactionEntity) -> Unit = {}) {
        val tx = _previewTransaction.value ?: return
        viewModelScope.launch {
            val saved = ensureTransactionSaved(tx)
            _previewTransaction.value = saved
            _uiNotice.value = "Transaksi disimpan ke riwayat."
            onSaved(saved)
        }
    }

    private suspend fun ensureTransactionSaved(tx: TransactionEntity): TransactionEntity {
        return if (tx.id == 0L) {
            val newId = repository.saveTransaction(tx)
            tx.copy(id = newId)
        } else {
            tx
        }
    }

    // --- Store & Printer Settings ---

    fun saveStoreProfile(
        storeName: String,
        address: String,
        phone: String,
        footerNote: String
    ) {
        viewModelScope.launch {
            repository.saveStoreProfile(storeName, address, phone, footerNote)
            _uiNotice.value = "Profil toko berhasil disimpan."
        }
    }

    fun setPaperWidth(widthMm: Int) {
        viewModelScope.launch {
            repository.updatePaperWidth(widthMm)
        }
    }

    fun selectPrinter(device: BluetoothDeviceInfo) {
        viewModelScope.launch {
            repository.updateSelectedPrinter(device.name, device.address)
            _printerState.update {
                it.copy(
                    statusMessage = "Printer dipilih: ${device.name}",
                    errorMessage = null
                )
            }
        }
    }

    fun refreshBluetoothStatus() {
        val supported = bluetoothManager.isBluetoothSupported()
        val enabled = bluetoothManager.isBluetoothEnabled()
        val hasPerm = bluetoothManager.hasRequiredPermissions()
        val paired = if (supported && enabled && hasPerm) {
            bluetoothManager.getPairedPrinters()
        } else {
            emptyList()
        }
        _printerState.update {
            it.copy(
                isBluetoothSupported = supported,
                isBluetoothEnabled = enabled,
                hasPermissions = hasPerm,
                pairedDevices = paired
            )
        }
    }

    fun startPrinterScan() {
        refreshBluetoothStatus()
        val error = bluetoothManager.startDiscovery()
        if (error != null) {
            _printerState.update { it.copy(errorMessage = error, statusMessage = null) }
        } else {
            _printerState.update { it.copy(errorMessage = null, statusMessage = "Memindai printer Bluetooth di sekitar...") }
        }
    }

    fun stopPrinterScan() {
        bluetoothManager.stopDiscovery()
    }

    fun clearPrinterMessages() {
        _printerState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun printCurrentPreviewTransaction() {
        val tx = _previewTransaction.value ?: return
        val store = storeProfile.value
        val paperWidth = PaperWidth.fromMm(store.paperWidthMm)

        viewModelScope.launch {
            val savedTx = ensureTransactionSaved(tx)
            _previewTransaction.value = savedTx

            _printerState.update { it.copy(isPrinting = true, errorMessage = null, statusMessage = "Menghubungkan ke printer...") }
            val bytes = ReceiptFormatter.toEscPosBytes(
                ReceiptFormatter.buildTransactionLines(savedTx, store, paperWidth)
            )
            when (val result = bluetoothManager.printBytes(store.printerAddress, bytes)) {
                is PrintResult.Success -> {
                    _printerState.update {
                        it.copy(isPrinting = false, statusMessage = result.message, errorMessage = null)
                    }
                    _uiNotice.value = "Struk berhasil dicetak & disimpan!"
                }
                is PrintResult.Error -> {
                    _printerState.update {
                        it.copy(isPrinting = false, errorMessage = result.message, statusMessage = null)
                    }
                }
            }
        }
    }

    fun printTestReceipt() {
        val store = storeProfile.value
        val paperWidth = PaperWidth.fromMm(store.paperWidthMm)
        viewModelScope.launch {
            _printerState.update { it.copy(isPrinting = true, errorMessage = null, statusMessage = "Mengirim tes cetak...") }
            val bytes = ReceiptFormatter.toEscPosBytes(
                ReceiptFormatter.buildTestPrintLines(store, paperWidth)
            )
            when (val result = bluetoothManager.printBytes(store.printerAddress, bytes)) {
                is PrintResult.Success -> {
                    _printerState.update {
                        it.copy(isPrinting = false, statusMessage = "Tes cetak berhasil dikirim ke printer!", errorMessage = null)
                    }
                }
                is PrintResult.Error -> {
                    _printerState.update {
                        it.copy(isPrinting = false, errorMessage = result.message, statusMessage = null)
                    }
                }
            }
        }
    }

    fun printDailyRecap() {
        val recap = dailyRecap.value
        val store = storeProfile.value
        val paperWidth = PaperWidth.fromMm(store.paperWidthMm)
        viewModelScope.launch {
            _printerState.update { it.copy(isPrinting = true, errorMessage = null, statusMessage = "Mencetak rekap harian...") }
            val bytes = ReceiptFormatter.toEscPosBytes(
                ReceiptFormatter.buildDailyRecapLines(recap.dateKey, recap.transactions, store, paperWidth)
            )
            when (val result = bluetoothManager.printBytes(store.printerAddress, bytes)) {
                is PrintResult.Success -> {
                    _printerState.update {
                        it.copy(isPrinting = false, statusMessage = "Rekap harian berhasil dicetak!", errorMessage = null)
                    }
                    _uiNotice.value = "Rekap harian berhasil dicetak!"
                }
                is PrintResult.Error -> {
                    _printerState.update {
                        it.copy(isPrinting = false, errorMessage = result.message, statusMessage = null)
                    }
                    _uiNotice.value = result.message
                }
            }
        }
    }

    // --- History & Recap Actions ---

    fun updateSearchQuery(query: String) {
        _historyFilter.update { it.copy(searchQuery = query) }
    }

    fun updateDateFilter(filter: HistoryDateFilter) {
        _historyFilter.update { it.copy(dateFilter = filter) }
    }

    fun updateHistorySelectedDate(dateKey: String) {
        _historyFilter.update {
            it.copy(dateFilter = HistoryDateFilter.TANGGAL_PILIHAN, selectedDateKey = dateKey)
        }
    }

    fun updateHistoryTypeFilter(type: TransactionType?) {
        _historyFilter.update { it.copy(selectedType = type) }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            if (_previewTransaction.value?.id == id) {
                _previewTransaction.value = null
            }
            _uiNotice.value = "Transaksi dihapus dari riwayat."
        }
    }

    fun shiftRecapDate(deltaDays: Int) {
        _recapDateKey.update { FormatUtils.shiftDateKey(it, deltaDays) }
    }

    fun setRecapDate(dateKey: String) {
        _recapDateKey.value = dateKey
    }
}
