package com.example.util

import java.util.Locale

enum class EcrFormat(val label: String) {
    AUTO("Auto Detect"),
    PF_ECR("PF ECR (#~#)"),
    ESIC_ECR("ESIC CSV / Text")
}

data class ParsedEcrEntry(
    val key: String,
    val fullName: String,
    val uanNumber: String = "",
    val esiNumber: String = "",
    val grossWages: Double = 0.0,
    val dateOfBirth: String = "",
    val dateOfJoining: String = "",
    val gender: String = "",
    val mobileNumber: String = "",
    val ifscCode: String = "",
    val source: String = "ECR",
    val selected: Boolean = true
)

object EcrParser {
    private val headerKeywords = listOf(
        "uan", "member name", "ip number", "ip name", "name", "gross",
        "epf wages", "total monthly wages", "reason code", "no of days"
    )

    fun parse(rawText: String, format: EcrFormat = EcrFormat.AUTO): List<ParsedEcrEntry> {
        val lines = rawText
            .lineSequence()
            .map { it.trim().trimStart('\uFEFF') }
            .filter { it.isNotBlank() }
            .toList()

        if (lines.isEmpty()) return emptyList()

        val detected = when (format) {
            EcrFormat.AUTO -> if (lines.any { it.contains("#~#") }) EcrFormat.PF_ECR else EcrFormat.ESIC_ECR
            else -> format
        }

        val parsed = when (detected) {
            EcrFormat.PF_ECR -> parsePfEcr(lines)
            else -> parseEsicOrDelimited(lines)
        }

        // Deduplicate within the imported file itself, merging UAN/ESI when names match
        val merged = linkedMapOf<String, ParsedEcrEntry>()
        parsed.forEach { entry ->
            val dedupeKey = when {
                entry.uanNumber.length >= 10 -> "UAN:${entry.uanNumber}"
                entry.esiNumber.length >= 8 -> "ESI:${entry.esiNumber}"
                else -> "NAME:${normalizeName(entry.fullName)}"
            }
            val existing = merged[dedupeKey]
            if (existing == null) {
                merged[dedupeKey] = entry.copy(key = dedupeKey)
            } else {
                merged[dedupeKey] = existing.copy(
                    fullName = if (existing.fullName.length >= entry.fullName.length) existing.fullName else entry.fullName,
                    uanNumber = existing.uanNumber.ifBlank { entry.uanNumber },
                    esiNumber = existing.esiNumber.ifBlank { entry.esiNumber },
                    grossWages = maxOf(existing.grossWages, entry.grossWages),
                    dateOfBirth = existing.dateOfBirth.ifBlank { entry.dateOfBirth },
                    dateOfJoining = existing.dateOfJoining.ifBlank { entry.dateOfJoining },
                    gender = existing.gender.ifBlank { entry.gender },
                    mobileNumber = existing.mobileNumber.ifBlank { entry.mobileNumber },
                    ifscCode = existing.ifscCode.ifBlank { entry.ifscCode }
                )
            }
        }
        return merged.values.toList()
    }

    private fun parsePfEcr(lines: List<String>): List<ParsedEcrEntry> {
        return lines.mapNotNull { line ->
            if (!line.contains("#~#")) return@mapNotNull null
            val parts = line.split("#~#").map { it.trim() }
            if (parts.size < 2) return@mapNotNull null

            val rawUan = parts[0].filter { it.isDigit() }
            val rawName = cleanName(parts[1])
            if (rawName.isBlank() || looksLikeHeader(line)) return@mapNotNull null

            val wages = parts.getOrNull(2)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
            ParsedEcrEntry(
                key = "",
                fullName = rawName,
                uanNumber = rawUan.take(12),
                grossWages = wages.coerceAtLeast(0.0),
                source = "PF ECR"
            )
        }
    }

    private fun parseEsicOrDelimited(lines: List<String>): List<ParsedEcrEntry> {
        val delimiter = detectDelimiter(lines)
        var ipIdx = -1
        var uanIdx = -1
        var nameIdx = -1
        var wagesIdx = -1
        var dobIdx = -1
        var dojIdx = -1
        var genderIdx = -1
        var mobileIdx = -1
        var ifscIdx = -1
        val results = mutableListOf<ParsedEcrEntry>()

        lines.forEach { line ->
            val cols = splitRespectingQuotes(line, delimiter).map { it.trim().trim('"') }
            if (cols.size < 2) return@forEach

            val lowered = cols.map { it.lowercase(Locale.US) }
            val isHeader = lowered.any { cell ->
                cell == "ip number" || cell == "ip name" || cell == "uan" ||
                    cell == "member name" || cell == "employee name" || cell == "name" ||
                    cell.contains("insurance number") || cell.contains("esi no") || cell.contains("esic")
            }
            if (isHeader) {
                ipIdx = lowered.indexOfFirst {
                    it.contains("ip number") || it.contains("ip no") || it.contains("esi") || it.contains("insurance")
                }
                uanIdx = lowered.indexOfFirst { it.contains("uan") }
                nameIdx = lowered.indexOfFirst {
                    it.contains("ip name") || it.contains("member name") || it.contains("employee name") || it == "name"
                }
                wagesIdx = lowered.indexOfFirst {
                    it.contains("total monthly wages") || it.contains("gross wages") || it.contains("wages")
                }
                dobIdx = lowered.indexOfFirst { it.contains("dob") || it.contains("birth") }
                dojIdx = lowered.indexOfFirst { it.contains("doj") || it.contains("joining") }
                genderIdx = lowered.indexOfFirst { it == "gender" || it == "sex" }
                mobileIdx = lowered.indexOfFirst { it.contains("mobile") || it.contains("phone") || it.contains("contact") }
                ifscIdx = lowered.indexOfFirst { it.contains("ifsc") }
                return@forEach
            }

            // Skip footer / summary / blank lines
            if (lowered.firstOrNull()?.startsWith("total") == true || looksLikeHeader(line)) return@forEach

            var uan = ""
            var esi = ""
            var name = ""
            var wages = 0.0
            var dob = ""
            var doj = ""
            var gender = ""
            var mobile = ""
            var ifsc = ""

            if (nameIdx in cols.indices) {
                name = cleanName(cols[nameIdx])
                if (ipIdx in cols.indices) esi = cols[ipIdx].filter { it.isDigit() }.take(20)
                if (uanIdx in cols.indices) uan = cols[uanIdx].filter { it.isDigit() }.take(12)
                if (wagesIdx in cols.indices) wages = cols[wagesIdx].replace(",", "").toDoubleOrNull() ?: 0.0
                if (dobIdx in cols.indices) dob = com.example.data.model.PayrollFormatters.normalizeDateToIso(cols[dobIdx]).take(20)
                if (dojIdx in cols.indices) doj = com.example.data.model.PayrollFormatters.normalizeDateToIso(cols[dojIdx]).take(20)
                if (genderIdx in cols.indices) {
                    gender = when (cols[genderIdx].trim().uppercase(Locale.US)) {
                        "M", "MALE" -> "Male"
                        "F", "FEMALE" -> "Female"
                        "O", "OTHER", "TRANSGENDER" -> "Other"
                        else -> ""
                    }
                }
                if (mobileIdx in cols.indices) mobile = cols[mobileIdx].filter { it.isDigit() || it == '+' }.take(15)
                if (ifscIdx in cols.indices) ifsc = cols[ifscIdx].uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(11)
            } else {
                // Headerless fallback: detect UAN (12 digits), ESIC IP (10 or 17 digits), and first alphabetic column as Name
                for (col in cols) {
                    val digits = col.filter { it.isDigit() }
                    val isMostlyDigits = digits.isNotEmpty() && digits.length >= col.count { !it.isWhitespace() } - 1
                    when {
                        isMostlyDigits && digits.length == 12 && uan.isBlank() -> uan = digits
                        isMostlyDigits && (digits.length == 10 || digits.length == 17) && esi.isBlank() -> esi = digits
                        name.isBlank() && col.count { it.isLetter() } >= 2 -> name = cleanName(col)
                        wages == 0.0 && isMostlyDigits && digits.length in 3..6 -> {
                            wages = col.replace(",", "").toDoubleOrNull() ?: 0.0
                        }
                    }
                }
            }

            if (name.length >= 2 && (uan.isNotBlank() || esi.isNotBlank() || cols.size >= 2)) {
                results.add(
                    ParsedEcrEntry(
                        key = "",
                        fullName = name,
                        uanNumber = uan,
                        esiNumber = esi,
                        grossWages = wages.coerceAtLeast(0.0),
                        dateOfBirth = dob,
                        dateOfJoining = doj,
                        gender = gender,
                        mobileNumber = mobile,
                        ifscCode = ifsc,
                        source = if (uan.isNotBlank() && esi.isBlank()) "PF / CSV" else "ESIC CSV"
                    )
                )
            }
        }
        return results
    }

    private fun detectDelimiter(lines: List<String>): Char {
        val sample = lines.take(10)
        val counts = mapOf(
            ',' to sample.sumOf { line -> line.count { it == ',' } },
            '\t' to sample.sumOf { line -> line.count { it == '\t' } },
            ';' to sample.sumOf { line -> line.count { it == ';' } },
            '|' to sample.sumOf { line -> line.count { it == '|' } }
        )
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }

    private fun splitRespectingQuotes(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }

    private fun looksLikeHeader(line: String): Boolean {
        val low = line.lowercase(Locale.US)
        val matches = headerKeywords.count { low.contains(it) }
        return matches >= 2
    }

    private fun cleanName(raw: String): String {
        val trimmed = raw.replace(Regex("\\s+"), " ").trim().take(100)
        if (trimmed.isEmpty()) return ""
        return trimmed.split(" ").joinToString(" ") { word ->
            word.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
        }
    }

    fun normalizeName(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
}
