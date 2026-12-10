package com.example.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.StoreProfileEntity
import com.example.data.local.TransactionEntity
import com.example.data.model.PaperWidth
import com.example.printer.BluetoothPrinterManager
import com.example.printer.LineAlign
import com.example.printer.ReceiptFormatter
import com.example.ui.PrinterUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ReceiptInk
import com.example.ui.theme.ReceiptPaper
import com.example.util.ReceiptShareHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PratinjauStrukScreen(
    transaction: TransactionEntity?,
    storeProfile: StoreProfileEntity,
    printerState: PrinterUiState,
    bluetoothManager: BluetoothPrinterManager,
    onPaperWidthChange: (Int) -> Unit,
    onPrintClick: () -> Unit,
    onSaveOnlyClick: () -> Unit,
    onDeleteClick: (Long) -> Unit,
    onOpenPrinterSettings: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onShareError: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val paperWidth = PaperWidth.fromMm(storeProfile.paperWidthMm)

    val bluetoothEnableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshBluetooth()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshBluetooth()
        if (bluetoothManager.hasRequiredPermissions()) {
            if (bluetoothManager.isBluetoothEnabled()) {
                onPrintClick()
            } else {
                bluetoothEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pratinjau Struk") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("preview_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenPrinterSettings,
                        modifier = Modifier.testTag("preview_printer_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Atur Toko & Printer"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        if (transaction == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Tidak ada transaksi untuk ditampilkan.")
            }
            return@Scaffold
        }

        val lines = remember(transaction, storeProfile, paperWidth) {
            ReceiptFormatter.buildTransactionLines(transaction, storeProfile, paperWidth)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Pilihan Lebar Kertas 58mm / 80mm
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ukuran Kertas:",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaperWidth.entries.forEach { width ->
                            FilterChip(
                                selected = paperWidth == width,
                                onClick = { onPaperWidthChange(width.widthMm) },
                                label = { Text("${width.widthMm} mm") },
                                modifier = Modifier.testTag("paper_chip_${width.widthMm}")
                            )
                        }
                    }
                }

                // Tampilan Kertas Struk Thermal Realistis
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ReceiptPaper,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("receipt_preview_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        lines.forEach { line ->
                            val textAlign = when (line.align) {
                                LineAlign.LEFT -> TextAlign.Start
                                LineAlign.CENTER -> TextAlign.Center
                                LineAlign.RIGHT -> TextAlign.End
                            }
                            val fontSize = when {
                                line.isLarge && paperWidth == PaperWidth.MM_58 -> 15.sp
                                line.isLarge && paperWidth == PaperWidth.MM_80 -> 13.sp
                                paperWidth == PaperWidth.MM_80 -> 10.5.sp
                                else -> 12.sp
                            }
                            Text(
                                text = line.text.ifEmpty { " " },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (line.isBold || line.isLarge) FontWeight.Bold else FontWeight.Normal,
                                fontSize = fontSize,
                                lineHeight = fontSize * 1.35f,
                                color = ReceiptInk,
                                textAlign = textAlign,
                                softWrap = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Status / Error Bluetooth Printer
                if (printerState.errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = printerState.errorMessage,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            TextButton(onClick = onOpenPrinterSettings) {
                                Text("Buka Pengaturan Printer")
                            }
                        }
                    }
                } else if (printerState.statusMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = printerState.statusMessage,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                // Info Printer Terpilih
                Surface(
                    onClick = onOpenPrinterSettings,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Printer Aktif",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (storeProfile.printerName.isNotBlank()) {
                                    "${storeProfile.printerName} (${storeProfile.printerAddress})"
                                } else {
                                    "Belum dipilih — ketuk untuk pilih printer"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "Ubah",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Tombol Besar Cetak Bluetooth
                Button(
                    onClick = {
                        if (!bluetoothManager.isBluetoothSupported()) {
                            onShareError("Perangkat ini tidak mendukung Bluetooth.")
                        } else if (!bluetoothManager.hasRequiredPermissions()) {
                            permissionLauncher.launch(bluetoothManager.requiredPermissions())
                        } else if (!bluetoothManager.isBluetoothEnabled()) {
                            bluetoothEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        } else if (storeProfile.printerAddress.isBlank()) {
                            onOpenPrinterSettings()
                        } else {
                            onPrintClick()
                        }
                    },
                    enabled = !printerState.isPrinting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("print_bluetooth_button")
                ) {
                    if (printerState.isPrinting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("MENCETAK...", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Icon(imageVector = Icons.Default.Print, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (storeProfile.printerAddress.isBlank()) {
                                "PILIH PRINTER & CETAK"
                            } else {
                                "CETAK STRUK SEKARANG"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Tombol Bagikan Gambar & PDF
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            ReceiptShareHelper.shareReceiptAsImage(
                                context,
                                transaction,
                                storeProfile,
                                paperWidth
                            ).onFailure {
                                onShareError("Gagal membuat gambar struk: ${it.localizedMessage}")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("share_image_button")
                    ) {
                        Icon(imageVector = Icons.Default.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan Gambar")
                    }

                    OutlinedButton(
                        onClick = {
                            ReceiptShareHelper.shareReceiptAsPdf(
                                context,
                                transaction,
                                storeProfile,
                                paperWidth
                            ).onFailure {
                                onShareError("Gagal membuat PDF struk: ${it.localizedMessage}")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("share_pdf_button")
                    ) {
                        Icon(imageVector = Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan PDF")
                    }
                }

                // Simpan Saja atau Hapus
                if (transaction.id == 0L) {
                    OutlinedButton(
                        onClick = onSaveOnlyClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_only_button")
                    ) {
                        Icon(imageVector = Icons.Default.BookmarkAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan ke Riwayat Tanpa Cetak")
                    }
                } else {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("delete_from_preview_button")
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hapus Transaksi Ini")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showDeleteConfirm && transaction != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Transaksi?") },
            text = { Text("Transaksi ${transaction.referenceNumber} akan dihapus permanen dari riwayat perangkat.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteClick(transaction.id)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }
}
