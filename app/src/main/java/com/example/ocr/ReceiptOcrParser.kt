package com.example.ocr

import com.example.data.model.TransactionType

data class ParsedReceiptData(
    val detectedSourceApp: String = "",
    val transactionType: TransactionType = TransactionType.TRANSFER,
    val providerName: String = "",
    val recipientName: String = "",
    val accountNumber: String = "",
    val nominal: Long = 0L,
    val referenceNumber: String = "",
    val rawText: String = ""
)

object ReceiptOcrParser {

    private data class ProviderRule(
        val displayName: String,
        val keywords: List<String>
    )

    private val providerRules = listOf(
        ProviderRule("ShopeePay", listOf("shopeepay", "shopee pay")),
        ProviderRule("GoPay", listOf("gopay", "go-pay")),
        ProviderRule("DANA", listOf("dana", "dompet digital dana")),
        ProviderRule("OVO", listOf("ovo cash", "ovo points", "ovo")),
        ProviderRule("LinkAja", listOf("linkaja", "link aja")),
        ProviderRule("SeaBank", listOf("seabank", "sea bank")),
        ProviderRule("Bank Jago", listOf("bank jago", "jago")),
        ProviderRule("BSI", listOf("bank syariah indonesia", "bsi mobile", "byond", "bsi")),
        ProviderRule("Mandiri", listOf("bank mandiri", "livin", "mandiri")),
        ProviderRule("BCA", listOf("mybca", "bca mobile", "m-transfer", "bank central asia", "bca")),
        ProviderRule("BRI", listOf("brimo", "bank bri", "briva", "bri")),
        ProviderRule("BNI", listOf("wondr", "bni mobile", "bank bni", "bni")),
        ProviderRule("CIMB Niaga", listOf("cimb niaga", "octo mobile", "octo", "cimb")),
        ProviderRule("BTN", listOf("bank btn", "btn mobile", "btn")),
        ProviderRule("Permata", listOf("permata", "permatamobile")),
        ProviderRule("Danamon", listOf("danamon", "d-bank")),
        ProviderRule("PLN Token", listOf("token listrik", "stroom", "pln prabayar", "pln")),
        ProviderRule("PDAM", listOf("pdam", "air minum")),
        ProviderRule("BPJS Kesehatan", listOf("bpjs kesehatan", "bpjs"))
    )

    private val senderSectionMarkers = listOf(
        "sumber dana", "rekening sumber", "rek sumber", "pengirim",
        "nama pengirim", "dari rekening", "rekening asal"
    )

    private val destinationSectionMarkers = listOf(
        "rekening tujuan", "rek tujuan", "tujuan transfer", "penerima",
        "nama penerima", "bank tujuan", "dikirim ke", "transfer ke",
        "kirim ke", "tujuan", "data pelanggan", "informasi pelanggan"
    )

    private val nonDestinationSectionMarkers = listOf(
        "detail transaksi", "rincian transaksi", "rincian", "nominal",
        "biaya admin", "biaya transaksi", "biaya layanan", "total",
        "catatan", "keterangan", "nomor referensi", "no. ref", "id transaksi", "kode token"
    )

    private val nonNameWords = setOf(
        "berhasil", "sukses", "gagal", "pending", "selesai", "transaksi", "transfer",
        "m-transfer", "top up", "top-up", "topup", "pembayaran", "tarik tunai",
        "detail", "rincian", "nominal", "jumlah", "total", "biaya", "admin",
        "layanan", "referensi", "no ref", "no. ref", "nomor referensi", "id transaksi",
        "sumber dana", "rekening sumber", "pengirim", "penerima", "tujuan",
        "bank tujuan", "rekening tujuan", "nama penerima", "nama", "tanggal", "waktu",
        "jam", "wib", "wita", "wit", "rp", "idr", "gratis", "catatan", "keterangan",
        "metode", "bi-fast", "bifast", "online", "rtol", "skn", "saldo", "virtual account"
    )

    private val amountRegex = Regex(
        pattern = """(?i)(?:rp\.?|idr)?\s*(\d{1,3}(?:[.,]\d{3})+|\d{4,12})(?:[.,]\d{2})?(?:\s*,-)?"""
    )

    private val dateOrTimeRegex = Regex(
        pattern = """\b\d{1,2}[/-]\d{1,2}(?:[/-]\d{2,4})?\b|\b\d{1,2}:\d{2}(?::\d{2})?\b"""
    )

    fun parse(rawText: String): ParsedReceiptData {
        val lines = rawText
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (lines.isEmpty()) {
            return ParsedReceiptData(rawText = rawText)
        }

        val lowerFull = rawText.lowercase()
        val sourceApp = detectFirstProvider(lines.take(5).joinToString(" "))
            ?: detectFirstProvider(lowerFull)
            ?: ""

        val txType = detectTransactionType(lowerFull)
        val lineRoles = classifyLineSections(lines)
        val destinationProvider = detectDestinationProvider(lines, lineRoles) ?: sourceApp
        val referenceNumber = extractReferenceNumber(lines)
        val nominal = extractNominal(lines)
        val accountNumber = extractAccountNumber(lines, lineRoles, referenceNumber)
        val recipientName = extractRecipientName(lines, lineRoles, destinationProvider, accountNumber)

        return ParsedReceiptData(
            detectedSourceApp = sourceApp,
            transactionType = txType,
            providerName = destinationProvider,
            recipientName = recipientName,
            accountNumber = accountNumber,
            nominal = nominal,
            referenceNumber = referenceNumber,
            rawText = rawText
        )
    }

    private enum class SectionRole {
        HEADER, SENDER, DESTINATION, DETAILS
    }

    private fun classifyLineSections(lines: List<String>): List<SectionRole> {
        val roles = MutableList(lines.size) { SectionRole.HEADER }
        var current = SectionRole.HEADER

        for (i in lines.indices) {
            val lower = lines[i].lowercase()
            current = when {
                destinationSectionMarkers.any { lower.contains(it) } -> SectionRole.DESTINATION
                senderSectionMarkers.any { lower.contains(it) } -> SectionRole.SENDER
                nonDestinationSectionMarkers.any { lower.contains(it) } -> SectionRole.DETAILS
                else -> current
            }
            roles[i] = current
        }
        return roles
    }

    private fun detectTransactionType(lowerText: String): TransactionType {
        return when {
            lowerText.contains("tarik tunai") || lowerText.contains("penarikan") ->
                TransactionType.TARIK_TUNAI
            lowerText.contains("top up") || lowerText.contains("top-up") ||
                lowerText.contains("topup") || lowerText.contains("isi saldo") ->
                TransactionType.TOP_UP
            lowerText.contains("pembayaran") || lowerText.contains("tagihan") ||
                lowerText.contains("token listrik") || lowerText.contains("pln") ||
                lowerText.contains("bpjs") || lowerText.contains("pdam") ||
                lowerText.contains("qris") ->
                TransactionType.PEMBAYARAN
            else -> TransactionType.TRANSFER
        }
    }

    private fun detectFirstProvider(text: String): String? {
        val lower = text.lowercase()
        var bestIndex = Int.MAX_VALUE
        var bestLength = -1
        var bestProvider: String? = null
        for (rule in providerRules) {
            for (kw in rule.keywords) {
                val pattern = Regex("""(?<![a-z0-9])${Regex.escape(kw)}(?![a-z0-9])""")
                val match = pattern.find(lower) ?: continue
                val idx = match.range.first
                if (idx < bestIndex || (idx == bestIndex && kw.length > bestLength)) {
                    bestIndex = idx
                    bestLength = kw.length
                    bestProvider = rule.displayName
                }
            }
        }
        return bestProvider
    }

    private fun detectDestinationProvider(lines: List<String>, roles: List<SectionRole>): String? {
        val targetKeywords = listOf(
            "bank tujuan", "bank penerima", "ke bank", "tujuan",
            "e-wallet", "ewallet", "produk", "penyedia", "transfer ke", "kirim ke"
        )
        // 1. Explicit bank/provider target lines (excluding sender section)
        for (i in lines.indices) {
            if (roles[i] == SectionRole.SENDER) continue
            val lower = lines[i].lowercase()
            if (targetKeywords.any { lower.contains(it) }) {
                detectFirstProvider(lines[i])?.let { return it }
                if (i + 1 < lines.size && roles[i + 1] != SectionRole.SENDER) {
                    detectFirstProvider(lines[i + 1])?.let { return it }
                }
            }
        }

        // 2. Any provider inside DESTINATION block
        for (i in lines.indices) {
            if (roles[i] == SectionRole.DESTINATION) {
                detectFirstProvider(lines[i])?.let { return it }
            }
        }

        // 3. Any secondary provider outside HEADER and SENDER
        val header = detectFirstProvider(lines.take(3).joinToString(" "))
        for (i in lines.indices) {
            if (i < 2 || roles[i] == SectionRole.SENDER) continue
            val found = detectFirstProvider(lines[i])
            if (found != null && found != header) {
                return found
            }
        }
        return null
    }

    private fun extractNominal(lines: List<String>): Long {
        val nominalLabels = listOf(
            "nominal transfer", "nominal transaksi", "nominal",
            "jumlah transfer", "jumlah transaksi", "jumlah bayar",
            "nilai transfer", "jumlah", "harga"
        )
        val totalLabels = listOf("total bayar", "total transaksi", "total transfer", "total")
        val ignoreLabels = listOf("biaya admin", "biaya transaksi", "biaya layanan", "biaya transfer", "admin", "saldo")

        findAmountByLabels(lines, nominalLabels, ignoreLabels)?.let { return it }
        findAmountByLabels(lines, totalLabels, ignoreLabels)?.let { return it }

        var bestAmount = 0L
        for (line in lines) {
            val lower = line.lowercase()
            if (ignoreLabels.any { lower.contains(it) }) continue
            if (lower.contains("rp") || lower.contains("idr")) {
                extractAllAmounts(line).forEach { amt ->
                    if (amt in 1000L..500_000_000L && amt > bestAmount) {
                        bestAmount = amt
                    }
                }
            }
        }
        if (bestAmount > 0L) return bestAmount

        for (line in lines) {
            val lower = line.lowercase()
            if (ignoreLabels.any { lower.contains(it) }) continue
            val grouped = Regex("""\b\d{1,3}(?:[.,]\d{3})+\b""").findAll(line)
            for (match in grouped) {
                val parsed = parseRupiahNumber(match.value)
                if (parsed in 1000L..500_000_000L && parsed > bestAmount) {
                    bestAmount = parsed
                }
            }
        }
        return bestAmount
    }

    private fun findAmountByLabels(
        lines: List<String>,
        labels: List<String>,
        ignoreLabels: List<String>
    ): Long? {
        for (i in lines.indices) {
            val lower = lines[i].lowercase()
            if (ignoreLabels.any { lower.contains(it) } && !labels.any { it.contains("total") && lower.contains(it) }) {
                continue
            }
            if (labels.any { lower.contains(it) }) {
                val amountsOnLine = extractAllAmounts(lines[i])
                val validOnLine = amountsOnLine.firstOrNull { it >= 500L }
                if (validOnLine != null) return validOnLine

                if (i + 1 < lines.size) {
                    val amountsNext = extractAllAmounts(lines[i + 1])
                    val validNext = amountsNext.firstOrNull { it >= 500L }
                    if (validNext != null) return validNext
                }
            }
        }
        return null
    }

    private fun extractAllAmounts(text: String): List<Long> {
        return amountRegex.findAll(text).mapNotNull { match ->
            val rawNum = match.groupValues.getOrNull(1) ?: return@mapNotNull null
            val parsed = parseRupiahNumber(rawNum)
            if (parsed > 0L) parsed else null
        }.toList()
    }

    internal fun parseRupiahNumber(raw: String): Long {
        val cleaned = raw.trim()
        if (!cleaned.contains('.') && !cleaned.contains(',') && cleaned.length >= 10) {
            return 0L
        }
        val digits = cleaned.filter { it.isDigit() }
        return digits.toLongOrNull() ?: 0L
    }

    private fun extractReferenceNumber(lines: List<String>): String {
        val refLabels = listOf(
            "no. ref", "no ref", "nomor referensi", "no referensi",
            "referensi", "ref id", "id transaksi", "trx id",
            "kode transaksi", "no. transaksi", "no transaksi", "rrn"
        )
        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase()
            val matchedLabel = refLabels.firstOrNull { lower.contains(it) } ?: continue
            val afterLabel = extractValueAfterLabel(line, matchedLabel)
            val candidate = cleanReferenceCandidate(afterLabel)
            if (candidate.length >= 5) return candidate

            if (i + 1 < lines.size) {
                val nextCandidate = cleanReferenceCandidate(lines[i + 1])
                if (nextCandidate.length >= 5) return nextCandidate
            }
        }
        return ""
    }

    private fun cleanReferenceCandidate(text: String): String {
        val tokens = text.trim()
            .replace(":", " ")
            .split(Regex("\\s+"))
            .filter { token ->
                token.length >= 5 && token.any { it.isDigit() } &&
                    token.all { it.isLetterOrDigit() || it == '-' || it == '/' }
            }
        return tokens.maxByOrNull { it.length } ?: ""
    }

    private fun extractAccountNumber(
        lines: List<String>,
        roles: List<SectionRole>,
        referenceNumber: String
    ): String {
        val accountLabels = listOf(
            "no. rekening", "no rekening", "nomor rekening", "rekening tujuan",
            "rek tujuan", "rek. tujuan", "no. tujuan", "no tujuan", "nomor tujuan",
            "id pelanggan", "idpel", "no. meter", "no meter", "no. hp", "nomor hp",
            "nomor virtual account", "no. virtual account", "virtual account", "no. va", "va "
        )

        // 1. Explicit account labels (skipping sender lines)
        for (i in lines.indices) {
            if (roles[i] == SectionRole.SENDER) continue
            val line = lines[i]
            val lower = line.lowercase()
            if (lower.contains("sumber") || lower.contains("pengirim")) continue

            val matched = accountLabels.firstOrNull { lower.contains(it) } ?: continue
            val after = extractValueAfterLabel(line, matched)
            findAccountToken(after, referenceNumber)?.let { return it }

            // Look ahead up to 2 lines (handles stacked label -> name -> bank+account layouts)
            for (offset in 1..2) {
                val nextIdx = i + offset
                if (nextIdx >= lines.size || roles[nextIdx] == SectionRole.SENDER) break
                val nextLower = lines[nextIdx].lowercase()
                if (nextLower.contains("nominal") || nextLower.contains("referensi")) break
                findAccountToken(lines[nextIdx], referenceNumber)?.let { return it }
            }
        }

        // 2. BCA m-Transfer "KE 5210987654" or "DARI/KE" pattern
        val bcaKeRegex = Regex("""(?i)\bke\s+([0-9*xX•-]{6,22})\b""")
        for (i in lines.indices) {
            if (roles[i] == SectionRole.SENDER) continue
            val match = bcaKeRegex.find(lines[i])
            if (match != null) {
                findAccountToken(match.groupValues[1], referenceNumber)?.let { return it }
            }
        }

        // 3. Inside DESTINATION section lines (e.g. "BANK BCA • 5210987654" or "0812-3456-7890")
        for (i in lines.indices) {
            if (roles[i] != SectionRole.DESTINATION) continue
            findAccountToken(lines[i], referenceNumber)?.let { return it }
        }

        // 4. Fallback outside SENDER section, skipping Rp/Ref/Date lines
        for (i in lines.indices) {
            if (roles[i] == SectionRole.SENDER) continue
            val line = lines[i]
            val lower = line.lowercase()
            if (lower.contains("ref") || lower.contains("rp") || lower.contains("idr") ||
                lower.contains("tanggal") || lower.contains("biaya") || lower.contains("total")
            ) {
                continue
            }
            findAccountToken(line, referenceNumber)?.let { return it }
        }
        return ""
    }

    private fun findAccountToken(text: String, referenceNumber: String): String? {
        if (text.isBlank()) return null
        val cleanedText = dateOrTimeRegex.replace(text, " ")
        // Match continuous digits/masked or space/dash-grouped digits (e.g. "0812 3456 7890" or "5210 9876 54")
        val groupedRegex = Regex("""(?:\+62|08\d{1,2}|[0-9*xX•]{2,6})(?:[\s-][0-9*xX•]{2,6}){1,4}|[0-9*xX•-]{6,22}""")
        return groupedRegex.findAll(cleanedText)
            .map { raw ->
                val token = raw.value.trim(' ', '-', '.', '•')
                // Collapse internal spaces between digits when it's a spaced account/phone number
                if (token.contains(' ') && token.none { it == '*' || it == 'x' || it == 'X' }) {
                    token.replace(" ", "")
                } else {
                    token
                }
            }
            .firstOrNull { candidate ->
                val digitCount = candidate.count { it.isDigit() }
                val cleanRef = referenceNumber.trim()
                digitCount >= 5 &&
                    candidate.length in 6..22 &&
                    (cleanRef.isEmpty() || !candidate.equals(cleanRef, ignoreCase = true)) &&
                    !candidate.contains(',') &&
                    !candidate.contains('.')
            }
    }

    private fun extractRecipientName(
        lines: List<String>,
        roles: List<SectionRole>,
        providerName: String,
        accountNumber: String
    ): String {
        val recipientLabels = listOf(
            "nama penerima", "penerima", "nama pelanggan", "pemilik rekening",
            "atas nama", "a/n", "dikirim ke", "transfer ke", "kirim ke",
            "tujuan transfer", "rekening tujuan", "tujuan", "nama"
        )

        // 1. Explicit recipient labels (skipping sender lines)
        for (i in lines.indices) {
            if (roles[i] == SectionRole.SENDER) continue
            val line = lines[i]
            val lower = line.lowercase()
            if (lower.contains("pengirim") || lower.contains("sumber") ||
                lower.contains("dari") || lower.contains("bank penerima") ||
                lower.contains("bank tujuan")
            ) {
                continue
            }

            val matched = recipientLabels.firstOrNull { lower.contains(it) } ?: continue
            val after = extractValueAfterLabel(line, matched)
            val cleanedSameLine = cleanRecipientCandidate(after, providerName, accountNumber)
            if (isValidPersonName(cleanedSameLine)) return cleanedSameLine

            // Look ahead up to 2 lines (e.g. "Tujuan" -> "SITI AMINAH", or "Tujuan" -> "5210987654" -> "SITI AMINAH")
            for (offset in 1..2) {
                val nextIdx = i + offset
                if (nextIdx >= lines.size || roles[nextIdx] == SectionRole.SENDER) break
                val nextLower = lines[nextIdx].lowercase()
                if (nextLower.contains("nominal") || nextLower.contains("referensi") ||
                    nextLower.contains("biaya") || nextLower.contains("total")
                ) {
                    break
                }
                val cleanedNext = cleanRecipientCandidate(lines[nextIdx], providerName, accountNumber)
                if (isValidPersonName(cleanedNext)) return cleanedNext
            }
        }

        // 2. Lines inside DESTINATION section that look like a name
        for (i in lines.indices) {
            if (roles[i] != SectionRole.DESTINATION) continue
            val cleaned = cleanRecipientCandidate(lines[i], providerName, accountNumber)
            if (isValidPersonName(cleaned)) return cleaned
        }

        // 3. Adjacent lines (+/- 2) around the discovered accountNumber line (e.g., BCA "KE 5210987654" -> "SITI AMINAH")
        if (accountNumber.isNotBlank()) {
            val accLineIdx = lines.indexOfFirst {
                val collapsed = it.replace(" ", "")
                it.contains(accountNumber) || collapsed.contains(accountNumber)
            }
            if (accLineIdx >= 0) {
                val neighborOffsets = listOf(-1, 1, -2, 2)
                for (offset in neighborOffsets) {
                    val idx = accLineIdx + offset
                    if (idx !in lines.indices || roles[idx] == SectionRole.SENDER) continue
                    val cleaned = cleanRecipientCandidate(lines[idx], providerName, accountNumber)
                    if (isValidPersonName(cleaned)) return cleaned
                }
            }
        }

        return ""
    }

    private fun cleanRecipientCandidate(
        raw: String,
        providerName: String,
        accountNumber: String
    ): String {
        var cleaned = raw.trim().trimStart(':', '-', ' ')
        // If two-column joined with " : ", split and evaluate non-label part
        if (cleaned.contains(" : ")) {
            val parts = cleaned.split(" : ").map { it.trim() }.filter { it.isNotEmpty() }
            cleaned = parts.lastOrNull { part ->
                val l = part.lowercase()
                nonNameWords.none { l == it }
            } ?: ""
        }
        if (accountNumber.isNotBlank()) {
            cleaned = cleaned.replace(accountNumber, "")
            // Also strip spaced version of account number
            val digitsOnly = accountNumber.filter { it.isDigit() }
            if (digitsOnly.length >= 6) {
                cleaned = cleaned.replace(Regex("""[0-9*xX•\s-]{6,22}""")) { match ->
                    if (match.value.filter { it.isDigit() }.length >= 4) "" else match.value
                }
            }
        }
        if (providerName.isNotBlank()) {
            cleaned = cleaned.replace(Regex("(?i)\\b${Regex.escape(providerName)}\\b"), "")
        }
        // Remove common bank prefixes like "BANK BCA", "BANK BRI", "PT BANK ..."
        cleaned = cleaned.replace(Regex("""(?i)\b(?:pt\s+)?bank\s+[a-z]+\b"""), "")
        cleaned = dateOrTimeRegex.replace(cleaned, "")
        cleaned = cleaned.replace(Regex("""(?i)\b(?:rp\.?|idr)\b.*"""), "")
        cleaned = cleaned.trim(' ', '-', '|', '/', '•', '.', ',')
        return cleaned.replace(Regex("\\s{2,}"), " ")
    }

    private fun isValidPersonName(candidate: String): Boolean {
        if (candidate.length < 3 || candidate.length > 48) return false
        val letterCount = candidate.count { it.isLetter() }
        val digitCount = candidate.count { it.isDigit() }
        if (letterCount < 3 || digitCount > 2) return false

        val lower = candidate.lowercase()
        if (nonNameWords.any { lower == it || lower.startsWith("$it ") && candidate.split(" ").size <= 2 }) {
            return false
        }
        // Reject if candidate is purely a known provider keyword
        if (providerRules.any { rule -> rule.keywords.any { it == lower } || rule.displayName.lowercase() == lower }) {
            return false
        }
        // Reject label-like lines
        if (senderSectionMarkers.any { lower == it } ||
            destinationSectionMarkers.any { lower == it } ||
            nonDestinationSectionMarkers.any { lower == it }
        ) {
            return false
        }
        return true
    }

    private fun extractValueAfterLabel(line: String, label: String): String {
        val idx = line.lowercase().indexOf(label)
        if (idx < 0) return ""
        return line.substring(idx + label.length)
            .trim()
            .trimStart(':', '-', ' ')
    }
}
