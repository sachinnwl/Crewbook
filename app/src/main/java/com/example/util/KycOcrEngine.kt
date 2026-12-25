package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.data.model.EmployeeDocType
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

data class KycOcrFieldMeta(
    val key: String,
    val label: String,
    val isAddress: Boolean = false
)

data class KycOcrResult(
    val docType: EmployeeDocType,
    val rawText: String,
    val fields: Map<String, String>
)

/**
 * Private on-device OCR scanner powered by bundled ML Kit Text Recognition.
 * Photos are processed strictly on-device and never uploaded to any cloud AI service.
 */
object KycOcrEngine {

    val FIELD_META: List<KycOcrFieldMeta> = listOf(
        KycOcrFieldMeta("fullName", "Full Name"),
        KycOcrFieldMeta("fatherOrSpouseName", "Father / Spouse Name"),
        KycOcrFieldMeta("dateOfBirth", "Date of Birth"),
        KycOcrFieldMeta("gender", "Gender"),
        KycOcrFieldMeta("aadhaarNumber", "Aadhaar Number"),
        KycOcrFieldMeta("panNumber", "PAN Number"),
        KycOcrFieldMeta("bankName", "Bank Name"),
        KycOcrFieldMeta("bankAccountNumber", "Account Number"),
        KycOcrFieldMeta("ifscCode", "IFSC Code"),
        KycOcrFieldMeta("address", "Address", isAddress = true)
    )

    suspend fun scanBase64(docType: EmployeeDocType, base64: String): Result<KycOcrResult> =
        withContext(Dispatchers.Default) {
            runCatching {
                val clean = base64.trim()
                require(clean.isNotEmpty()) { "Document image is empty." }
                val bytes = Base64.decode(clean, Base64.NO_WRAP)
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: error("Could not decode document photo.")
                try {
                    scanBitmapInternal(docType, bitmap)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }

    suspend fun scanUri(
        context: Context,
        docType: EmployeeDocType,
        uri: Uri
    ): Result<KycOcrResult> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            val maxSide = 1600
            while ((bounds.outWidth / sample) > maxSide || (bounds.outHeight / sample) > maxSide) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: error("Could not open selected image.")
            try {
                scanBitmapInternal(docType, bitmap)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    private suspend fun scanBitmapInternal(
        docType: EmployeeDocType,
        bitmap: Bitmap
    ): KycOcrResult {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val rawText = try {
            val input = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(input).await().text.orEmpty()
        } finally {
            recognizer.close()
        }
        val fields = parseKycText(docType, rawText)
        return KycOcrResult(
            docType = docType,
            rawText = rawText.trim(),
            fields = fields
        )
    }

    fun parseKycText(docType: EmployeeDocType, rawText: String): Map<String, String> =
        when (docType) {
            EmployeeDocType.AADHAAR -> parseAadhaarText(rawText)
            EmployeeDocType.PAN -> parsePanText(rawText)
            EmployeeDocType.PASSBOOK -> parsePassbookText(rawText)
        }

    private fun cleanLines(rawText: String): List<String> =
        rawText.replace('\r', '\n')
            .split('\n')
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.length >= 2 }

    private fun normalizeDate(raw: String): String {
        val m = Regex("(\\d{1,2})[./\\-](\\d{1,2})[./\\-](\\d{4})").find(raw) ?: return ""
        val d = m.groupValues[1].toIntOrNull() ?: return ""
        val mo = m.groupValues[2].toIntOrNull() ?: return ""
        val y = m.groupValues[3].toIntOrNull() ?: return ""
        if (mo !in 1..12 || d !in 1..31 || y !in 1920..2026) return ""
        return String.format(Locale.US, "%02d-%02d-%04d", d, mo, y)
    }

    private fun titleCase(input: String): String =
        input.trim()
            .replace(Regex("[^A-Za-z .'-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(" ")
            .filter { it.isNotEmpty() }
            .joinToString(" ") { part ->
                part.lowercase(Locale.US).replaceFirstChar { it.uppercaseChar() }
            }

    private fun isHeaderNoise(line: String): Boolean = Regex(
        "government|india|authority|unique|identification|aadhaar|mera|pehchan|income|tax|department|permanent|account|number|card|signature|male|female|dob|birth|year|yob|valid|vid|help|uidai|www|http|pin|address|branch|ifsc|micr|bank|passbook|savings|current|customer|cif|nominee|email|phone|mobile|enrollment|enrolment|download|issue",
        RegexOption.IGNORE_CASE
    ).containsMatchIn(line)

    private fun parseAadhaarText(rawText: String): Map<String, String> {
        val lines = cleanLines(rawText)
        val joined = lines.joinToString("\n")
        val out = linkedMapOf<String, String>()

        // 12-digit Aadhaar (avoid matching 16-digit VID)
        val aadhaarMatch = Regex("(?<!\\d)([2-9]\\d{3})[\\s-]?(\\d{4})[\\s-]?(\\d{4})(?!\\d)").find(joined)
        if (aadhaarMatch != null) {
            val digits = aadhaarMatch.groupValues[1] + aadhaarMatch.groupValues[2] + aadhaarMatch.groupValues[3]
            if (digits.length == 12) out["aadhaarNumber"] = digits
        }

        // DOB or Year of Birth
        val dobRegex = Regex("(?:DOB|D\\.O\\.B|Date\\s*of\\s*Birth|Birth)\\s*[:\\-]?\\s*(\\d{1,2}[./\\-]\\d{1,2}[./\\-]\\d{4})", RegexOption.IGNORE_CASE)
        val dobMatch = dobRegex.find(joined)
            ?: Regex("\\b(\\d{2}[./\\-]\\d{2}[./\\-](?:19|20)\\d{2})\\b").find(joined)
        if (dobMatch != null) {
            val norm = normalizeDate(dobMatch.groupValues[1])
            if (norm.isNotEmpty()) out["dateOfBirth"] = norm
        }

        // Gender
        val genderStr = joined.lowercase(Locale.US)
        when {
            Regex("\\bfemale\\b|महिला|स्त्री").containsMatchIn(genderStr) -> out["gender"] = "Female"
            Regex("\\bmale\\b|पुरुष").containsMatchIn(genderStr) -> out["gender"] = "Male"
            Regex("\\btransgender\\b").containsMatchIn(genderStr) -> out["gender"] = "Other"
        }

        // Father / Spouse name from S/O, D/O, W/O, C/O
        val relMatch = Regex("\\b(?:S/O|D/O|W/O|C/O|S\\.O|W\\.O|D\\.O)\\s*[:.\\-]?\\s*([A-Za-z][A-Za-z .]{2,48})", RegexOption.IGNORE_CASE).find(joined)
        if (relMatch != null) {
            val cleaned = titleCase(relMatch.groupValues[1].split(',')[0])
            if (cleaned.length >= 3) out["fatherOrSpouseName"] = cleaned
        }

        // Full Name: line just above DOB/YOB if available
        val dobIdx = lines.indexOfFirst {
            Regex("DOB|D\\.O\\.B|Birth|YOB|\\d{2}[./\\-]\\d{2}[./\\-]\\d{4}", RegexOption.IGNORE_CASE).containsMatchIn(it)
        }
        val candidates = mutableListOf<String>()
        if (dobIdx > 0) {
            for (i in (dobIdx - 1) downTo maxOf(0, dobIdx - 4)) {
                val l = lines[i]
                if (!isHeaderNoise(l) && Regex("^[A-Za-z][A-Za-z .']{2,48}$").matches(l) && !Regex("^[A-Z0-9]{10,}$").matches(l)) {
                    candidates.add(l)
                }
            }
        }
        if (candidates.isEmpty()) {
            for (l in lines) {
                if (!isHeaderNoise(l) && Regex("^[A-Za-z]+(?:\\s+[A-Za-z.']+){1,4}$").matches(l)) {
                    candidates.add(l)
                    break
                }
            }
        }
        candidates.firstOrNull()?.let { out["fullName"] = titleCase(it) }

        // Address block (usually back side after Address / S/O / C/O / W/O up to 6-digit PIN)
        val addrStart = lines.indexOfFirst {
            Regex("\\b(Address|पता|S/O|C/O|W/O|D/O)\\b", RegexOption.IGNORE_CASE).containsMatchIn(it)
        }
        if (addrStart >= 0) {
            val chunk = mutableListOf<String>()
            for (i in addrStart until minOf(lines.size, addrStart + 7)) {
                val l = lines[i]
                if (Regex("^[2-9]\\d{3}\\s?\\d{4}\\s?\\d{4}$").matches(l) ||
                    Regex("VID\\s*[:]", RegexOption.IGNORE_CASE).containsMatchIn(l)
                ) break
                val stripped = l.replace(Regex("^(?:Address|पता)\\s*[:\\-]?\\s*", RegexOption.IGNORE_CASE), "").trim()
                if (stripped.isNotEmpty()) chunk.add(stripped)
                if (Regex("\\b\\d{6}\\b").containsMatchIn(l)) break
            }
            val addr = chunk.joinToString(", ").replace(Regex("\\s*,\\s*"), ", ").trim(',', ' ')
            if (addr.length >= 10) out["address"] = addr.take(240)
        }

        return out
    }

    private fun parsePanText(rawText: String): Map<String, String> {
        val lines = cleanLines(rawText)
        val joined = lines.joinToString("\n")
        val out = linkedMapOf<String, String>()

        // Standard Indian PAN: 5 letters + 4 digits + 1 letter
        val compact = joined.uppercase(Locale.US).replace(Regex("[^A-Z0-9\\s]"), " ")
        val panMatch = Regex("\\b([A-Z]{5}\\d{4}[A-Z])\\b").find(compact)
        if (panMatch != null) out["panNumber"] = panMatch.groupValues[1]

        // DOB
        val dobMatch = Regex("\\b(\\d{2}[./\\-]\\d{2}[./\\-](?:19|20)\\d{2})\\b").find(joined)
        if (dobMatch != null) {
            val norm = normalizeDate(dobMatch.groupValues[1])
            if (norm.isNotEmpty()) out["dateOfBirth"] = norm
        }

        // Labeled Name / Father's Name
        val nameLabelIdx = lines.indexOfFirst { Regex("\\bName\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) && !Regex("Father", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        val fatherLabelIdx = lines.indexOfFirst { Regex("Father'?s?\\s*Name", RegexOption.IGNORE_CASE).containsMatchIn(it) }

        fun nextCleanName(startIdx: Int): String {
            for (i in (startIdx + 1) until minOf(lines.size, startIdx + 3)) {
                val l = lines[i]
                if (!isHeaderNoise(l) && Regex("^[A-Za-z][A-Za-z .']{2,48}$").matches(l)) {
                    return titleCase(l)
                }
            }
            return ""
        }

        if (nameLabelIdx >= 0) {
            val inline = lines[nameLabelIdx].replace(Regex("^.*Name\\s*[:\\-]?\\s*", RegexOption.IGNORE_CASE), "").trim()
            val candidate = if (inline.length >= 3 && Regex("^[A-Za-z .']+$").matches(inline)) titleCase(inline) else nextCleanName(nameLabelIdx)
            if (candidate.isNotEmpty()) out["fullName"] = candidate
        }
        if (fatherLabelIdx >= 0) {
            val inline = lines[fatherLabelIdx].replace(Regex("^.*Father'?s?\\s*Name\\s*[:\\-]?\\s*", RegexOption.IGNORE_CASE), "").trim()
            val candidate = if (inline.length >= 3 && Regex("^[A-Za-z .']+$").matches(inline)) titleCase(inline) else nextCleanName(fatherLabelIdx)
            if (candidate.isNotEmpty()) out["fatherOrSpouseName"] = candidate
        }

        // Fallback unlabeled PAN cards: clean uppercase lines before DOB
        if (!out.containsKey("fullName")) {
            val alphaLines = lines.filter {
                !isHeaderNoise(it) &&
                    Regex("^[A-Z][A-Z .']{3,42}$").matches(it) &&
                    !Regex("^[A-Z]{5}\\d{4}[A-Z]$").matches(it)
            }
            if (alphaLines.isNotEmpty()) out["fullName"] = titleCase(alphaLines[0])
            if (alphaLines.size >= 2 && !out.containsKey("fatherOrSpouseName")) {
                out["fatherOrSpouseName"] = titleCase(alphaLines[1])
            }
        }

        return out
    }

    private fun parsePassbookText(rawText: String): Map<String, String> {
        val lines = cleanLines(rawText)
        val joined = lines.joinToString("\n")
        val upper = joined.uppercase(Locale.US)
        val out = linkedMapOf<String, String>()

        // IFSC: 4 letters + '0' (or OCR 'O') + 6 alphanumeric
        val ifscMatch = Regex("\\b([A-Z]{4}[0O][A-Z0-9]{6})\\b").find(upper)
        if (ifscMatch != null) {
            val code = ifscMatch.groupValues[1]
            out["ifscCode"] = code.substring(0, 4) + "0" + code.substring(5)
        }

        // Bank Name detection
        val knownBanks = listOf(
            "STATE BANK OF INDIA" to "State Bank of India",
            "SBI" to "State Bank of India",
            "HDFC BANK" to "HDFC Bank",
            "ICICI BANK" to "ICICI Bank",
            "AXIS BANK" to "Axis Bank",
            "BANK OF BARODA" to "Bank of Baroda",
            "BANK OF INDIA" to "Bank of India",
            "BANK OF MAHARASHTRA" to "Bank of Maharashtra",
            "CANARA BANK" to "Canara Bank",
            "PUNJAB NATIONAL BANK" to "Punjab National Bank",
            "UNION BANK" to "Union Bank of India",
            "KOTAK MAHINDRA" to "Kotak Mahindra Bank",
            "CENTRAL BANK" to "Central Bank of India",
            "INDIAN BANK" to "Indian Bank",
            "INDUSIND" to "IndusInd Bank",
            "IDBI BANK" to "IDBI Bank",
            "IDFC FIRST" to "IDFC First Bank",
            "YES BANK" to "Yes Bank",
            "UCO BANK" to "UCO Bank",
            "FEDERAL BANK" to "Federal Bank",
            "SARASWAT" to "Saraswat Bank",
            "MAHARASHTRA GRAMIN" to "Maharashtra Gramin Bank",
            "VIDHARBHA KONKAN" to "Vidharbha Konkan Gramin Bank"
        )
        for ((needle, label) in knownBanks) {
            if (upper.contains(needle)) {
                out["bankName"] = label
                break
            }
        }
        if (!out.containsKey("bankName")) {
            val bankLine = lines.firstOrNull { Regex("\\bBank\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) && it.length in 5..55 }
            if (bankLine != null) out["bankName"] = titleCase(bankLine)
        }

        // Bank Account Number (9 to 18 digits; prefer labeled)
        val labeledAcc = Regex("(?:A/C|Acc(?:ount)?|SB|CA)\\s*(?:No|Number|#)?\\s*[:.\\-]?\\s*([0-9][0-9\\s\\-]{7,20}[0-9])", RegexOption.IGNORE_CASE).find(joined)
        if (labeledAcc != null) {
            val digits = labeledAcc.groupValues[1].filter { it.isDigit() }
            if (digits.length in 9..18) out["bankAccountNumber"] = digits
        } else {
            val fallbackAcc = Regex("(?<!\\d)(\\d{9,18})(?!\\d)").findAll(joined)
                .map { it.groupValues[1] }
                .firstOrNull { it.length in 9..18 && it != out["aadhaarNumber"] }
            if (fallbackAcc != null) out["bankAccountNumber"] = fallbackAcc
        }

        // Account Holder Name
        val holderMatch = Regex("(?:Name|Account\\s*Holder|Customer\\s*Name|Mr\\.?|Mrs\\.?|Shri|Smt)\\s*[:.\\-]?\\s*([A-Za-z][A-Za-z .']{2,48})", RegexOption.IGNORE_CASE).find(joined)
        if (holderMatch != null) {
            val candidate = titleCase(holderMatch.groupValues[1].split(',')[0])
            if (candidate.length >= 3 && !isHeaderNoise(candidate)) {
                out["fullName"] = candidate
            }
        }

        return out
    }
}
