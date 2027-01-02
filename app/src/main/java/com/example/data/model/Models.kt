package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class EmploymentStatus(val label: String) {
    ACTIVE("Active"),
    ON_LEAVE("On Leave"),
    INACTIVE("Inactive");

    companion object {
        fun fromRaw(raw: String?): EmploymentStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class PaymentStatus(val label: String) {
    PAID("Paid"),
    PENDING("Pending");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class SalarySheetType(
    val label: String,
    val shortLabel: String,
    val fileTag: String
) {
    ACTUAL("Actual Labour Payment", "Actual", "Actual"),
    COMPLIANCE("Compliance Salary Sheet", "Compliance", "Compliance");

    companion object {
        fun fromRaw(raw: String?): SalarySheetType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTUAL
    }
}

object DefaultFirms {
    const val ALL_FIRMS_ID = "ALL"
    const val UTILITY_ID = "utility_eng"
    const val VEDANT_ID = "vedant_eng"

    val list: List<BusinessProfile> = listOf(
        BusinessProfile(
            id = UTILITY_ID,
            companyName = "Utility Engineering Services",
            shortCode = "UES",
            sitesCsv = "Everest,Birlanu"
        ),
        BusinessProfile(
            id = VEDANT_ID,
            companyName = "Vedant Engineering Services",
            shortCode = "VES",
            sitesCsv = ""
        )
    )

    fun shortLabelFor(firm: BusinessProfile): String {
        val name = firm.companyName.trim()
        return when {
            name.contains("Utility", ignoreCase = true) -> "Utility Eng."
            name.contains("Vedant", ignoreCase = true) -> "Vedant Eng."
            firm.shortCode.isNotBlank() -> firm.shortCode
            else -> name.take(14)
        }
    }

    fun shortLabelForName(firmName: String): String {
        val name = firmName.trim()
        return when {
            name.contains("Utility", ignoreCase = true) -> "Utility Eng."
            name.contains("Vedant", ignoreCase = true) -> "Vedant Eng."
            name.isBlank() -> ""
            else -> name.take(14)
        }
    }
}

object DefaultSites {
    const val ALL_SITES = "ALL"
    const val UNASSIGNED_SITE = "UNASSIGNED"

    val defaultsByFirm: Map<String, List<String>> = mapOf(
        DefaultFirms.UTILITY_ID to listOf("Everest", "Birlanu"),
        DefaultFirms.VEDANT_ID to emptyList()
    )

    fun canonicalSiteName(raw: String): String {
        val collapsed = raw.trim().replace(Regex("\\s+"), " ")
        if (collapsed.isEmpty()) return ""
        return collapsed.split(" ").joinToString(" ") { word ->
            if (word.length <= 2 && word.all { it.isLetter() } && word.uppercase(Locale.US) in setOf("II", "IV", "VI", "HQ", "IT", "PC", "AC")) {
                word.uppercase(Locale.US)
            } else {
                word.lowercase(Locale.US).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        }
    }

    fun parseCsv(csv: String): List<String> =
        csv.split(",")
            .map { canonicalSiteName(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.US) }

    fun toCsv(sites: List<String>): String =
        sites.map { canonicalSiteName(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.US) }
            .joinToString(",")
            .take(500)

    fun sitesForFirm(firm: BusinessProfile?, employees: List<Employee>): List<String> {
        val firmId = firm?.id.orEmpty()
        val combined = mutableListOf<String>()
        combined.addAll(defaultsByFirm[firmId].orEmpty().map { canonicalSiteName(it) })
        if (firm != null) {
            combined.addAll(parseCsv(firm.sitesCsv))
        }
        employees
            .filter { firmId.isBlank() || firmId == DefaultFirms.ALL_FIRMS_ID || it.firmId == firmId }
            .map { canonicalSiteName(it.siteLocation) }
            .filter { it.isNotEmpty() }
            .forEach { combined.add(it) }
        return combined.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.US) }.sortedBy { it.lowercase(Locale.US) }
    }
}

@Keep
@IgnoreExtraProperties
data class BusinessProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyName: String = "",
    val shortCode: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstNumber: String = "",
    val panNumber: String = "",
    val sitesCsv: String = "",
    val defaultSlipFooter: String = "This is a computer-generated salary slip and does not require a physical signature.",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val sitesList: List<String>
        get() = (DefaultSites.defaultsByFirm[id].orEmpty() + DefaultSites.parseCsv(sitesCsv))
            .distinctBy { it.lowercase(Locale.US) }
}

@Keep
@IgnoreExtraProperties
data class CustomWageComponent(
    val id: String = "",
    val label: String = "",
    val includeInPf: Boolean = false,
    val includeInEsi: Boolean = true
) {
    companion object {
        fun slugify(label: String, existingIds: Set<String> = emptySet()): String {
            val base = label.trim().lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "custom" }
                .take(24)
            var candidate = if (base.startsWith("c_")) base else "c_$base"
            var n = 2
            while (existingIds.contains(candidate)) {
                candidate = "${base.take(18)}_$n"
                n++
            }
            return candidate
        }

        // Pure-Kotlin serializer (safe on both Android & plain JVM tests without org.json stubs)
        fun serializeList(list: List<CustomWageComponent>): String {
            val clean = list.filter { it.id.isNotBlank() && it.label.isNotBlank() }
            if (clean.isEmpty()) return ""
            return clean.joinToString(";;") { c ->
                val safeLabel = c.label.trim().replace("||", " ").replace(";;", " ")
                "${c.id.trim()}||$safeLabel||${if (c.includeInPf) "1" else "0"}||${if (c.includeInEsi) "1" else "0"}"
            }
        }

        fun parseList(raw: String): List<CustomWageComponent> {
            val s = raw.trim()
            if (s.isEmpty()) return emptyList()
            // Support JSON array format too if written by Desktop web
            if (s.startsWith("[")) {
                val objRegex = Regex("\\{[^}]+}")
                val idRx = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"")
                val lblRx = Regex("\"label\"\\s*:\\s*\"([^\"]+)\"")
                val pfRx = Regex("\"includeInPf\"\\s*:\\s*(true|false)")
                val esiRx = Regex("\"includeInEsi\"\\s*:\\s*(true|false)")
                return objRegex.findAll(s).mapNotNull { m ->
                    val chunk = m.value
                    val id = idRx.find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
                    val label = lblRx.find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
                    if (id.isEmpty() || label.isEmpty()) null
                    else CustomWageComponent(
                        id = id,
                        label = label,
                        includeInPf = pfRx.find(chunk)?.groupValues?.get(1) == "true",
                        includeInEsi = esiRx.find(chunk)?.groupValues?.get(1) != "false"
                    )
                }.toList()
            }
            return s.split(";;").mapNotNull { row ->
                val parts = row.split("||")
                if (parts.size < 2) null
                else {
                    val id = parts[0].trim()
                    val label = parts[1].trim()
                    if (id.isEmpty() || label.isEmpty()) null
                    else CustomWageComponent(
                        id = id,
                        label = label,
                        includeInPf = parts.getOrNull(2) == "1" || parts.getOrNull(2).equals("true", true),
                        includeInEsi = parts.getOrNull(3) != "0" && !parts.getOrNull(3).equals("false", true)
                    )
                }
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ComplianceWageBreakup(
    val basic: Double = 0.0,
    val da: Double = 0.0,
    val hra: Double = 0.0,
    val teaCanteen: Double = 0.0,
    val conveyance: Double = 0.0,
    val washing: Double = 0.0,
    val leaveWithWages: Double = 0.0,
    val customAmounts: Map<String, Double> = emptyMap()
) {
    val customTotal: Double
        get() = customAmounts.values.sumOf { if (it.isFinite() && it > 0.0) it else 0.0 }

    val total: Double
        get() = listOf(basic, da, hra, teaCanteen, conveyance, washing, leaveWithWages)
            .sumOf { if (it.isFinite() && it > 0.0) it else 0.0 } + customTotal

    val isConfigured: Boolean
        get() = total > 0.0

    fun valueForKey(key: String): Double = when (key) {
        "basic" -> basic
        "da" -> da
        "hra" -> hra
        "teaCanteen" -> teaCanteen
        "conveyance" -> conveyance
        "washing" -> washing
        "leaveWithWages" -> leaveWithWages
        else -> customAmounts[key] ?: 0.0
    }.let { if (it.isFinite() && it > 0.0) it else 0.0 }

    fun sanitized(): ComplianceWageBreakup {
        val cleanCustom = customAmounts
            .filter { (k, v) -> k.isNotBlank() && v.isFinite() && v > 0.0 }
            .mapValues { (_, v) -> v.coerceIn(0.0, 500_000.0) }
        return ComplianceWageBreakup(
            basic = if (basic.isFinite()) basic.coerceIn(0.0, 500_000.0) else 0.0,
            da = if (da.isFinite()) da.coerceIn(0.0, 500_000.0) else 0.0,
            hra = if (hra.isFinite()) hra.coerceIn(0.0, 500_000.0) else 0.0,
            teaCanteen = if (teaCanteen.isFinite()) teaCanteen.coerceIn(0.0, 500_000.0) else 0.0,
            conveyance = if (conveyance.isFinite()) conveyance.coerceIn(0.0, 500_000.0) else 0.0,
            washing = if (washing.isFinite()) washing.coerceIn(0.0, 500_000.0) else 0.0,
            leaveWithWages = if (leaveWithWages.isFinite()) leaveWithWages.coerceIn(0.0, 500_000.0) else 0.0,
            customAmounts = cleanCustom
        )
    }

    fun proRated(days: Double): ComplianceWageBreakup {
        val d = if (days.isFinite()) days.coerceAtLeast(0.0) else 0.0
        fun r(v: Double): Double = (v * d).let { if (it.isFinite()) kotlin.math.round(it) else 0.0 }
        return ComplianceWageBreakup(
            basic = r(basic),
            da = r(da),
            hra = r(hra),
            teaCanteen = r(teaCanteen),
            conveyance = r(conveyance),
            washing = r(washing),
            leaveWithWages = r(leaveWithWages),
            customAmounts = customAmounts.mapValues { (_, v) -> r(v) }.filterValues { it > 0.0 }
        )
    }

    fun toCompactTag(): String {
        fun f(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
        val cTag = if (customAmounts.isNotEmpty()) {
            ";" + customAmounts.entries.filter { it.value > 0.0 }.joinToString(",") { "${it.key}=${f(it.value)}" }
        } else ""
        return "[CB:${f(basic)}|${f(da)}|${f(hra)}|${f(teaCanteen)}|${f(conveyance)}|${f(washing)}|${f(leaveWithWages)}$cTag]"
    }

    companion object {
        private val TAG_REGEX = Regex("\\[CB:([0-9.|a-zA-Z_,;=\\-]+)]")

        fun parseCompactTag(rawRemarks: String): ComplianceWageBreakup? {
            val match = TAG_REGEX.find(rawRemarks) ?: return null
            val body = match.groupValues[1]
            val sections = body.split(";")
            val parts = sections[0].split("|")
            if (parts.size < 7) return null
            val vals = parts.map { it.toDoubleOrNull()?.takeIf { n -> n.isFinite() && n >= 0.0 } ?: 0.0 }
            val customMap = mutableMapOf<String, Double>()
            if (sections.size >= 2 && sections[1].isNotBlank()) {
                sections[1].split(",").forEach { pair ->
                    val kv = pair.split("=")
                    if (kv.size == 2) {
                        val k = kv[0].trim()
                        val v = kv[1].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                        if (k.isNotEmpty() && v > 0.0) customMap[k] = v
                    }
                }
            }
            val bk = ComplianceWageBreakup(
                basic = vals[0],
                da = vals[1],
                hra = vals[2],
                teaCanteen = vals[3],
                conveyance = vals[4],
                washing = vals[5],
                leaveWithWages = vals[6],
                customAmounts = customMap
            )
            return if (bk.isConfigured) bk else null
        }

        fun stripCompactTag(rawRemarks: String): String =
            rawRemarks.replace(TAG_REGEX, "")
                .replace(Regex("\\s*•\\s*•\\s*"), " • ")
                .trim(' ', '•', '|', '-')

        fun resolve(explicit: ComplianceWageBreakup?, fallbackDailyRate: Double): ComplianceWageBreakup {
            if (explicit != null && explicit.isConfigured) return explicit.sanitized()
            val rate = if (fallbackDailyRate.isFinite() && fallbackDailyRate > 0.0) fallbackDailyRate else 0.0
            return ComplianceWageBreakup(basic = rate)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class SkillLevel(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val siteLocation: String = "",
    val name: String = "",
    val shortCode: String = "",
    val actualDailyRate: Double = 0.0,
    val actualOtHourlyRate: Double = 0.0,
    val complianceDailyRate: Double = 0.0,
    val complianceOtHourlyRate: Double = 0.0,
    val complianceBreakup: ComplianceWageBreakup = ComplianceWageBreakup(),
    val sortOrder: Int = 0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun dailyRateFor(sheetType: SalarySheetType): Double =
        when (sheetType) {
            SalarySheetType.ACTUAL -> actualDailyRate
            SalarySheetType.COMPLIANCE -> complianceDailyRate
        }

    fun otHourlyRateFor(sheetType: SalarySheetType): Double =
        when (sheetType) {
            SalarySheetType.ACTUAL -> actualOtHourlyRate
            SalarySheetType.COMPLIANCE -> complianceOtHourlyRate
        }

    fun isWorkerOutOfSync(emp: Employee, empBreakup: ComplianceWageBreakup? = null): Boolean {
        if (actualDailyRate > 0.0 && kotlin.math.abs(emp.actualDailyRate - actualDailyRate) > 0.01) return true
        if (actualOtHourlyRate > 0.0 && kotlin.math.abs(emp.actualOtHourlyRate - actualOtHourlyRate) > 0.01) return true
        if (complianceDailyRate > 0.0 && kotlin.math.abs(emp.complianceDailyRate - complianceDailyRate) > 0.01) return true
        if (complianceOtHourlyRate > 0.0 && kotlin.math.abs(emp.complianceOtHourlyRate - complianceOtHourlyRate) > 0.01) return true
        val skBk = complianceBreakup.sanitized()
        if (skBk.isConfigured) {
            val eBk = empBreakup?.sanitized() ?: ComplianceWageBreakup()
            if (
                kotlin.math.abs(eBk.basic - skBk.basic) > 0.01 ||
                kotlin.math.abs(eBk.da - skBk.da) > 0.01 ||
                kotlin.math.abs(eBk.hra - skBk.hra) > 0.01 ||
                kotlin.math.abs(eBk.teaCanteen - skBk.teaCanteen) > 0.01 ||
                kotlin.math.abs(eBk.conveyance - skBk.conveyance) > 0.01 ||
                kotlin.math.abs(eBk.washing - skBk.washing) > 0.01 ||
                kotlin.math.abs(eBk.leaveWithWages - skBk.leaveWithWages) > 0.01
            ) {
                return true
            }
        }
        return false
    }

    val isFirmSpecific: Boolean
        get() = firmId.isNotBlank() && firmId != DefaultFirms.ALL_FIRMS_ID

    val isSiteSpecific: Boolean
        get() = siteLocation.isNotBlank() && !siteLocation.equals(DefaultSites.ALL_SITES, ignoreCase = true)

    fun matchesFirm(targetFirmId: String): Boolean =
        !isFirmSpecific || targetFirmId.isBlank() || targetFirmId == DefaultFirms.ALL_FIRMS_ID || firmId == targetFirmId

    fun matchesFirmAndSite(targetFirmId: String, targetSite: String): Boolean {
        if (!matchesFirm(targetFirmId)) return false
        if (!isSiteSpecific) return true
        val cleanTarget = targetSite.trim()
        if (cleanTarget.isEmpty() || cleanTarget.equals(DefaultSites.ALL_SITES, ignoreCase = true)) return true
        return DefaultSites.canonicalSiteName(siteLocation).equals(DefaultSites.canonicalSiteName(cleanTarget), ignoreCase = true)
    }

    fun scopeRank(targetFirmId: String, targetSite: String): Int {
        if (!matchesFirmAndSite(targetFirmId, targetSite)) return -1
        val firmExact = isFirmSpecific && targetFirmId.isNotBlank() && targetFirmId != DefaultFirms.ALL_FIRMS_ID && firmId == targetFirmId
        val siteExact = isSiteSpecific && targetSite.isNotBlank() && !targetSite.equals(DefaultSites.ALL_SITES, ignoreCase = true) &&
            DefaultSites.canonicalSiteName(siteLocation).equals(DefaultSites.canonicalSiteName(targetSite), ignoreCase = true)
        return when {
            firmExact && siteExact -> 3
            firmExact -> 2
            siteExact -> 1
            else -> 0
        }
    }

    fun scopeBadge(firms: List<BusinessProfile>): String {
        val firmLabel = if (isFirmSpecific) {
            val f = firms.firstOrNull { it.id == firmId }
            f?.shortCode?.ifBlank { f.companyName.take(10) } ?: firmId
        } else "Shared"
        val siteLabel = if (isSiteSpecific) DefaultSites.canonicalSiteName(siteLocation) else "All Sites"
        return "$firmLabel • $siteLabel"
    }

    val badgeLabel: String
        get() = shortCode.trim().uppercase(Locale.US).ifBlank {
            name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                .take(3).joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "SK" }
        }
}

object DefaultSkillLevels {
    val starters: List<SkillLevel> = listOf(
        SkillLevel(id = "unskilled", name = "Unskilled", shortCode = "USK", sortOrder = 1, notes = "Helpers & general labour"),
        SkillLevel(id = "semi_skilled", name = "Semi-Skilled", shortCode = "SSK", sortOrder = 2, notes = "Assistants & operators"),
        SkillLevel(id = "skilled", name = "Skilled", shortCode = "SK", sortOrder = 3, notes = "Fitter, Welder, Mason, Electrician"),
        SkillLevel(id = "highly_skilled", name = "Highly Skilled", shortCode = "HSK", sortOrder = 4, notes = "Supervisor, Fabricator, Lead Tech")
    )

    fun normalizeKey(name: String): String =
        name.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "")

    fun resolveMatch(
        skills: List<SkillLevel>,
        rawQuery: String,
        targetFirmId: String = "",
        targetSite: String = ""
    ): SkillLevel? {
        val key = normalizeKey(rawQuery)
        if (key.isEmpty()) return null
        return skills
            .filter {
                normalizeKey(it.name) == key ||
                    (it.shortCode.isNotBlank() && normalizeKey(it.shortCode) == key)
            }
            .map { it to it.scopeRank(targetFirmId, targetSite) }
            .filter { it.second >= 0 }
            .maxByOrNull { it.second }
            ?.first
    }

    fun scopedIdForPreset(presetId: String, firmId: String, siteLocation: String): String {
        val cleanFirm = firmId.trim().takeIf { it.isNotEmpty() && it != DefaultFirms.ALL_FIRMS_ID }
            ?.lowercase(Locale.US)?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_').orEmpty()
        val cleanSite = siteLocation.trim().takeIf { it.isNotEmpty() && !it.equals(DefaultSites.ALL_SITES, ignoreCase = true) }
            ?.lowercase(Locale.US)?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_').orEmpty()
        return listOf(cleanFirm, cleanSite, presetId).filter { it.isNotEmpty() }.joinToString("_")
    }
}

@Keep
@IgnoreExtraProperties
data class DeductionConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = DefaultFirms.UTILITY_ID,
    val sheetType: String = SalarySheetType.COMPLIANCE.name,
    val pfEnabled: Boolean = true,
    val pfPercent: Double = 12.0,
    val pfEmployerPercent: Double = 12.0,
    val pfWageCap: Double = 25000.0,
    val pfStrictComplianceOnly: Boolean = true,
    val pfComponentsCsv: String = DEFAULT_PF_COMPONENTS,
    val esicEnabled: Boolean = true,
    val esicPercent: Double = 0.75,
    val esicEmployerPercent: Double = 3.25,
    val esicWageCap: Double = 21000.0,
    val esicDailyExemptWage: Double = 176.0,
    val esiComponentsCsv: String = DEFAULT_ESI_COMPONENTS,
    val applyFiftyPctWageRule: Boolean = false,
    val customComponentsJson: String = "",
    val ptrcEnabled: Boolean = true,
    val ptrcMode: String = "SLAB", // SLAB or FIXED
    val ptrcFixedAmount: Double = 200.0,
    val ptrcSlabLow: Double = 7500.0,
    val ptrcSlabMid: Double = 10000.0,
    val ptrcSlabMidAmt: Double = 175.0,
    val ptrcSlabHighAmt: Double = 200.0,
    val ptrcFebAmount: Double = 300.0,
    val ptrcFemaleExemption: Double = 25000.0,
    val mlwfEnabled: Boolean = true,
    val mlwfEmployeeAmount: Double = 25.0,
    val mlwfEmployerAmount: Double = 75.0,
    val hoursPerDay: Double = 8.0,
    val otMultiplier: Double = 1.0,
    val serviceChargePercent: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val sheetTypeEnum: SalarySheetType
        get() = SalarySheetType.fromRaw(sheetType)

    fun pfComponentSet(): Set<String> = pfComponentsCsv
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()
        .ifEmpty { setOf("basic", "da") }

    fun esiComponentSet(): Set<String> = esiComponentsCsv
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()
        .ifEmpty { DEFAULT_ESI_COMPONENT_LIST.map { it.first }.toSet() }

    fun customComponentsList(): List<CustomWageComponent> =
        CustomWageComponent.parseList(customComponentsJson)

    companion object {
        const val DEFAULT_PF_WAGE_CAP_2026 = 25000.0
        const val DEFAULT_ESIC_WAGE_CAP = 21000.0
        const val DEFAULT_ESIC_DAILY_EXEMPT = 176.0
        const val DEFAULT_PTRC_FEB_AMOUNT = 300.0
        const val DEFAULT_PTRC_FEMALE_EXEMPT = 25000.0
        const val DEFAULT_MLWF_EMPLOYEE = 25.0
        const val DEFAULT_MLWF_EMPLOYER = 75.0

        val STANDARD_WAGE_COMPONENTS: List<Pair<String, String>> = listOf(
            "basic" to "Basic",
            "da" to "DA",
            "hra" to "HRA",
            "teaCanteen" to "Tea / Canteen",
            "conveyance" to "Conveyance",
            "washing" to "Washing Allowance",
            "leaveWithWages" to "Leave with Wages",
            "otPay" to "OT Pay",
            "otherEarnings" to "Other / Piece Pay"
        )
        val DEFAULT_ESI_COMPONENT_LIST: List<Pair<String, String>> = STANDARD_WAGE_COMPONENTS
        const val DEFAULT_PF_COMPONENTS = "basic,da"
        const val DEFAULT_ESI_COMPONENTS = "basic,da,hra,teaCanteen,conveyance,washing,leaveWithWages,otPay,otherEarnings"

        fun docIdFor(firmId: String, sheetType: SalarySheetType): String =
            "${firmId.ifBlank { DefaultFirms.UTILITY_ID }}_${sheetType.name}"

        /**
         * 2026 Indian & Maharashtra statutory defaults.
         * PF defaults strictly to Compliance sheets (Basic + DA) with optional 50% rule & custom components.
         */
        fun defaultFor(firmId: String, sheetType: SalarySheetType, userId: String = ""): DeductionConfig =
            DeductionConfig(
                id = docIdFor(firmId, sheetType),
                userId = userId,
                firmId = firmId,
                sheetType = sheetType.name,
                pfEnabled = sheetType == SalarySheetType.COMPLIANCE,
                pfPercent = 12.0,
                pfEmployerPercent = 12.0,
                pfWageCap = DEFAULT_PF_WAGE_CAP_2026,
                pfStrictComplianceOnly = true,
                pfComponentsCsv = DEFAULT_PF_COMPONENTS,
                esicEnabled = sheetType == SalarySheetType.COMPLIANCE,
                esicPercent = 0.75,
                esicEmployerPercent = 3.25,
                esicWageCap = DEFAULT_ESIC_WAGE_CAP,
                esicDailyExemptWage = DEFAULT_ESIC_DAILY_EXEMPT,
                esiComponentsCsv = DEFAULT_ESI_COMPONENTS,
                applyFiftyPctWageRule = false,
                customComponentsJson = "",
                ptrcEnabled = sheetType == SalarySheetType.COMPLIANCE,
                ptrcMode = "SLAB",
                ptrcFixedAmount = 200.0,
                ptrcSlabLow = 7500.0,
                ptrcSlabMid = 10000.0,
                ptrcSlabMidAmt = 175.0,
                ptrcSlabHighAmt = 200.0,
                ptrcFebAmount = DEFAULT_PTRC_FEB_AMOUNT,
                ptrcFemaleExemption = DEFAULT_PTRC_FEMALE_EXEMPT,
                mlwfEnabled = sheetType == SalarySheetType.COMPLIANCE,
                mlwfEmployeeAmount = DEFAULT_MLWF_EMPLOYEE,
                mlwfEmployerAmount = DEFAULT_MLWF_EMPLOYER,
                hoursPerDay = 8.0,
                otMultiplier = 1.0,
                serviceChargePercent = if (firmId == DefaultFirms.UTILITY_ID) 8.0 else 0.0
            )
    }
}

@Keep
@IgnoreExtraProperties
data class AttendanceEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val firmName: String = "",
    val siteLocation: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val empCode: String = "",
    val monthYear: String = "",
    val totalWorkingDays: Double = 26.0,
    val presentDays: Double = 0.0,
    val otDays: Double = 0.0,
    val otHours: Double = 0.0,
    val pieceUnits: Double = 0.0,
    val pieceRate: Double = 0.0,
    val actualAdvance: Double = 0.0,
    val actualOtherDeduction: Double = 0.0,
    val complianceAdvance: Double = 0.0,
    val complianceOtherDeduction: Double = 0.0,
    val advanceCarryForward: Double = 0.0,
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val DEFAULT_MOLDING_PIECE_RATE = 7.50

        fun docIdFor(monthYear: String, employeeId: String): String =
            "${monthYear.replace(Regex("[^0-9\\-]"), "")}_$employeeId"
    }
}

@Keep
@IgnoreExtraProperties
data class MonthlyBilling(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val siteLocation: String = DefaultSites.ALL_SITES,
    val monthYear: String = "",
    val serviceChargePercent: Double = 0.0,
    val clientBillAmount: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        fun docIdFor(firmId: String, siteLocation: String, monthYear: String): String {
            val f = firmId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { DefaultFirms.UTILITY_ID }
            val s = siteLocation.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { DefaultSites.ALL_SITES }
            val m = monthYear.replace(Regex("[^0-9\\-]"), "")
            return "${f}_${s}_$m".take(128)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Employee(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val firmName: String = "",
    val empCode: String = "",
    val fullName: String = "",
    val designation: String = "",
    val department: String = "",
    val siteLocation: String = "",
    val employmentStatus: String = EmploymentStatus.ACTIVE.name,
    val dateOfJoining: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val mobileNumber: String = "",
    val emergencyContact: String = "",
    val aadhaarNumber: String = "",
    val panNumber: String = "",
    val uanNumber: String = "",
    val esiNumber: String = "",
    val bankName: String = "",
    val bankAccountNumber: String = "",
    val ifscCode: String = "",
    val address: String = "",
    val baseMonthlySalary: Double = 0.0,
    val hraAmount: Double = 0.0,
    val otherAllowance: Double = 0.0,
    // Separate rate cards for Actual Labour Payment vs Compliance Salary Sheet
    val actualDailyRate: Double = 0.0,
    val actualOtHourlyRate: Double = 0.0,
    val complianceDailyRate: Double = 0.0,
    val complianceOtHourlyRate: Double = 0.0,
    // Per-employee statutory applicability and optional percentage/amount overrides (-1 = use firm rule)
    val pfApplicable: Boolean = true,
    val esicApplicable: Boolean = true,
    val ptrcApplicable: Boolean = true,
    val mlwfApplicable: Boolean = true,
    val actualPfPctOverride: Double = -1.0,
    val actualEsicPctOverride: Double = -1.0,
    val actualPtrcOverride: Double = -1.0,
    val actualMlwfOverride: Double = -1.0,
    val compPfPctOverride: Double = -1.0,
    val compEsicPctOverride: Double = -1.0,
    val compPtrcOverride: Double = -1.0,
    val compMlwfOverride: Double = -1.0,
    val photoBase64: String = "",
    val notes: String = "",
    val isPinned: Boolean = false,
    val bloodGroup: String = "",
    val fatherOrSpouseName: String = "",
    val dateOfExit: String = "",
    val exitReason: String = "",
    val epfoExitMarked: Boolean = false,
    val epfoExitDate: String = "",
    val esicExitMarked: Boolean = false,
    val esicExitDate: String = "",
    val lastTransferDate: String = "",
    val skillLevelId: String = "",
    val skillLevelName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: EmploymentStatus
        get() = EmploymentStatus.fromRaw(employmentStatus)

    val hasCompleteKyc: Boolean
        get() = aadhaarNumber.filter { it.isDigit() }.length == 12 &&
            panNumber.trim().length == 10 &&
            mobileNumber.filter { it.isDigit() }.length >= 10 &&
            dateOfJoining.isNotBlank() &&
            dateOfBirth.isNotBlank()

    val missingKycItems: List<String>
        get() = buildList {
            if (mobileNumber.filter { it.isDigit() }.length < 10) add("Mobile")
            if (aadhaarNumber.filter { it.isDigit() }.length != 12) add("Aadhaar")
            if (panNumber.trim().length != 10) add("PAN")
            if (dateOfJoining.isBlank()) add("DOJ")
            if (dateOfBirth.isBlank()) add("DOB")
        }

    val totalPackageMonthly: Double
        get() = baseMonthlySalary + hraAmount + otherAllowance

    fun dailyRateFor(sheetType: SalarySheetType): Double =
        when (sheetType) {
            SalarySheetType.ACTUAL -> actualDailyRate
            SalarySheetType.COMPLIANCE -> complianceDailyRate
        }

    fun otHourlyRateFor(sheetType: SalarySheetType): Double =
        when (sheetType) {
            SalarySheetType.ACTUAL -> actualOtHourlyRate
            SalarySheetType.COMPLIANCE -> complianceOtHourlyRate
        }
}

@Keep
@IgnoreExtraProperties
data class SalarySlip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val firmName: String = "",
    val sheetType: String = SalarySheetType.ACTUAL.name,
    val employeeId: String = "",
    val employeeName: String = "",
    val empCode: String = "",
    val designation: String = "",
    val siteLocation: String = "",
    val employeeMobile: String = "",
    val aadhaarMasked: String = "",
    val panNumber: String = "",
    val bankSummary: String = "",
    val monthYear: String = "",
    val periodLabel: String = "",
    val totalWorkingDays: Double = 30.0,
    val daysPresent: Double = 30.0,
    val otDays: Double = 0.0,
    val overtimeHours: Double = 0.0,
    val dailyRateUsed: Double = 0.0,
    val basicSalary: Double = 0.0,
    val hra: Double = 0.0,
    val conveyanceAllowance: Double = 0.0,
    val overtimePay: Double = 0.0,
    val bonus: Double = 0.0,
    val otherEarnings: Double = 0.0,
    val pfDeduction: Double = 0.0,
    val esiDeduction: Double = 0.0,
    val ptrcDeduction: Double = 0.0,
    val mlwfDeduction: Double = 0.0,
    val employerPf: Double = 0.0,
    val employerEsic: Double = 0.0,
    val employerMlwf: Double = 0.0,
    val advanceDeduction: Double = 0.0,
    val carryForwardAdvance: Double = 0.0,
    val otherDeductions: Double = 0.0,
    val grossEarnings: Double = 0.0,
    val totalDeductions: Double = 0.0,
    val netPay: Double = 0.0,
    val paymentStatus: String = PaymentStatus.PAID.name,
    val paymentMode: String = "Bank Transfer",
    val paymentDate: String = "",
    val languageCode: String = "EN", // EN, MR, HI
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val paymentStatusEnum: PaymentStatus
        get() = PaymentStatus.fromRaw(paymentStatus)

    val sheetTypeEnum: SalarySheetType
        get() = SalarySheetType.fromRaw(sheetType)

    val displayRemarks: String
        get() = ComplianceWageBreakup.stripCompactTag(remarks)

    fun complianceEarnedBreakup(fallbackDailyBreakup: ComplianceWageBreakup? = null): ComplianceWageBreakup {
        ComplianceWageBreakup.parseCompactTag(remarks)?.let { return it }
        if (fallbackDailyBreakup != null && fallbackDailyBreakup.isConfigured && daysPresent > 0.0) {
            return fallbackDailyBreakup.proRated(daysPresent)
        }
        return ComplianceWageBreakup(
            basic = basicSalary,
            hra = hra,
            conveyance = conveyanceAllowance,
            leaveWithWages = otherEarnings
        )
    }
}

enum class AdvanceType(val label: String) {
    ADVANCE("Advance Given"),
    RECOVERY("Recovered");

    companion object {
        fun fromRaw(raw: String): AdvanceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ADVANCE
    }
}

@Keep
@IgnoreExtraProperties
data class AdvanceEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val firmId: String = "",
    val siteLocation: String = "",
    val monthYear: String = "",
    val entryDate: String = "",
    val type: String = AdvanceType.ADVANCE.name,
    val amount: Double = 0.0,
    val paymentMode: String = "Cash",
    val sourceSlipId: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val typeEnum: AdvanceType
        get() = AdvanceType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class SiteExpense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val siteLocation: String = "",
    val monthYear: String = "",
    val expenseDate: String = "",
    val category: String = "Misc",
    val amount: Double = 0.0,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        val CATEGORIES = listOf("Transport", "Safety / PPE", "Tools", "Lodging", "Food / Tea", "Misc")
    }
}

enum class EmployeeDocType(val label: String) {
    AADHAAR("Aadhaar Card"),
    PAN("PAN Card"),
    PASSBOOK("Bank Passbook");

    companion object {
        fun fromRaw(raw: String): EmployeeDocType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AADHAAR
    }
}

@Keep
@IgnoreExtraProperties
data class EmployeeDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val docType: String = EmployeeDocType.AADHAAR.name,
    val imageBase64: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val docTypeEnum: EmployeeDocType
        get() = EmployeeDocType.fromRaw(docType)

    companion object {
        fun docIdFor(employeeId: String, docType: EmployeeDocType): String =
            "${employeeId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}_${docType.name}".take(128)
    }
}

enum class PpeStatus(val label: String) {
    ISSUED("Issued"),
    RETURNED("Returned"),
    LOST("Lost"),
    DAMAGED("Damaged");

    companion object {
        fun fromRaw(raw: String): PpeStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ISSUED
    }
}

@Keep
@IgnoreExtraProperties
data class PpeIssue(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val siteLocation: String = "",
    val category: String = "Helmet",
    val itemLabel: String = "",
    val quantity: Int = 1,
    val unitCost: Double = 0.0,
    val issueDate: String = "",
    val returnDate: String = "",
    val status: String = PpeStatus.ISSUED.name,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: PpeStatus
        get() = PpeStatus.fromRaw(status)

    val totalCost: Double
        get() = quantity.coerceAtLeast(1) * unitCost.coerceAtLeast(0.0)

    companion object {
        val CATEGORIES = listOf(
            "Helmet",
            "Safety Shoes",
            "Jacket",
            "Gloves",
            "Uniform",
            "ID Badge",
            "Tool",
            "Other"
        )
    }
}

enum class RequisitionUrgency(val label: String) {
    NORMAL("Normal"),
    URGENT("Urgent");

    companion object {
        fun fromRaw(raw: String): RequisitionUrgency =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class RequisitionStatus(val label: String) {
    OPEN("Open"),
    FILLED("Filled"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String): RequisitionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class JobRequisition(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val siteLocation: String = "",
    val roleTrade: String = "",
    val headcountNeeded: Int = 1,
    val headcountFilled: Int = 0,
    val dailyRateBudget: Double = 0.0,
    val urgency: String = RequisitionUrgency.NORMAL.name,
    val targetDate: String = "",
    val status: String = RequisitionStatus.OPEN.name,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val urgencyEnum: RequisitionUrgency
        get() = RequisitionUrgency.fromRaw(urgency)

    val statusEnum: RequisitionStatus
        get() = RequisitionStatus.fromRaw(status)

    val remainingCount: Int
        get() = (headcountNeeded - headcountFilled).coerceAtLeast(0)
}

enum class CandidateStage(val label: String) {
    NEW("New"),
    SCREENED("Screened"),
    SELECTED("Selected"),
    HIRED("Hired"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String): CandidateStage =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEW
    }
}

@Keep
@IgnoreExtraProperties
data class Candidate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firmId: String = "",
    val requisitionId: String = "",
    val fullName: String = "",
    val mobileNumber: String = "",
    val skillTrade: String = "",
    val preferredSite: String = "",
    val expectedDailyRate: Double = 0.0,
    val kycReady: Boolean = false,
    val stage: String = CandidateStage.NEW.name,
    val hiredEmployeeId: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val stageEnum: CandidateStage
        get() = CandidateStage.fromRaw(stage)
}

object PayrollFormatters {
    private val inrFormat: NumberFormat by lazy {
        NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply {
            maximumFractionDigits = 0
        }
    }

    private val inrDecimalFormat: NumberFormat by lazy {
        NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 0
        }
    }

    fun formatInr(amount: Double, showDecimals: Boolean = false): String =
        if (showDecimals) inrDecimalFormat.format(amount) else inrFormat.format(amount.roundToLong())

    fun formatNumber(value: Double, maxDecimals: Int = 2): String =
        if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(Locale.US, "%.${maxDecimals.coerceIn(0, 4)}f", value).trimEnd('0').trimEnd('.')

    fun formatAadhaarGrouped(raw: String): String {
        val digits = raw.filter { it.isDigit() }.take(12)
        return digits.chunked(4).joinToString(" ")
    }

    fun maskAadhaar(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 4) return if (raw.isBlank()) "Not Provided" else "XXXX-XXXX-$raw"
        return "XXXX-XXXX-${digits.takeLast(4)}"
    }

    fun buildBankSummary(bankName: String, accountNumber: String): String {
        val cleanAcc = accountNumber.trim()
        val maskedAcc = if (cleanAcc.length >= 4) "••••${cleanAcc.takeLast(4)}" else cleanAcc
        return listOf(bankName.trim(), maskedAcc).filter { it.isNotBlank() }.joinToString(" • ")
    }

    fun generateNextEmpCode(existing: List<Employee>, prefix: String = "CB"): String {
        val cleanPrefix = prefix.trim().uppercase(Locale.US).ifEmpty { "CB" }
        val maxNum = existing
            .filter { it.empCode.startsWith(cleanPrefix, ignoreCase = true) }
            .mapNotNull { emp -> Regex("(\\d+)$").find(emp.empCode.trim())?.groupValues?.get(1)?.toIntOrNull() }
            .maxOrNull() ?: 0
        return "%s-%03d".format(Locale.US, cleanPrefix, maxNum + 1)
    }

    /**
     * Auto-detects a firm's dominant employee code pattern (prefix, separator, zero-padding)
     * across ALL workers (active + inactive) and returns the next unused incremental code.
     * Examples: UES-045 -> UES-046, EMP42 -> EMP43, 105 -> 106, fallback -> <shortCode>-001.
     */
    fun generateNextEmpCodeForFirm(
        allEmployees: List<Employee>,
        firmId: String,
        firmShortCode: String = "",
        firmName: String = ""
    ): String {
        val cleanFirmId = firmId.trim()
        val firmEmps = allEmployees.filter { emp ->
            if (cleanFirmId.isNotBlank() && cleanFirmId != DefaultFirms.ALL_FIRMS_ID) {
                emp.firmId == cleanFirmId ||
                    (emp.firmId.isBlank() && firmName.isNotBlank() && emp.firmName.equals(firmName, ignoreCase = true))
            } else true
        }
        val usedCodes = firmEmps.map { it.empCode.trim().uppercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
        val codeRegex = Regex("^(.*?)(\\d+)$")

        data class PatternKey(val prefix: String, val padWidth: Int)
        data class ParsedCode(val key: PatternKey, val number: Int)

        val parsed = firmEmps.mapNotNull { emp ->
            val raw = emp.empCode.trim()
            val match = codeRegex.matchEntire(raw) ?: return@mapNotNull null
            val prefix = match.groupValues[1]
            val digits = match.groupValues[2]
            val number = digits.toIntOrNull() ?: return@mapNotNull null
            val padWidth = if (digits.length > 1 && digits.startsWith("0")) digits.length else digits.length.coerceAtLeast(1)
            ParsedCode(PatternKey(prefix, padWidth), number)
        }

        val fallbackPrefix = firmShortCode.trim().uppercase(Locale.US)
            .ifBlank {
                when (cleanFirmId) {
                    DefaultFirms.UTILITY_ID -> "UES"
                    DefaultFirms.VEDANT_ID -> "VES"
                    else -> "CB"
                }
            }

        if (parsed.isEmpty()) {
            var num = 1
            while (usedCodes.contains("%s-%03d".format(Locale.US, fallbackPrefix, num))) num++
            return "%s-%03d".format(Locale.US, fallbackPrefix, num)
        }

        // Group by prefix (case-insensitive) to pick dominant numbering series
        val dominantGroup = parsed.groupBy { it.key.prefix.uppercase(Locale.US) }
            .maxWithOrNull(compareBy({ it.value.size }, { it.value.maxOf { p -> p.number } }))
            ?.value
            ?: parsed

        val samplePrefix = dominantGroup.first().key.prefix
        val padWidth = dominantGroup
            .filter { it.number < 10000 }
            .maxOfOrNull { it.key.padWidth }
            ?: 3
        val hasLeadingZeroSeries = dominantGroup.any { it.key.padWidth >= 2 && it.number < Math.pow(10.0, it.key.padWidth.toDouble() - 1).toInt() }
        val effectivePad = if (hasLeadingZeroSeries) padWidth.coerceIn(2, 6) else dominantGroup.maxOf { it.key.padWidth }.takeIf { it >= 3 } ?: 0

        var nextNum = (dominantGroup.maxOfOrNull { it.number } ?: 0) + 1
        var candidate = if (effectivePad > 0) {
            samplePrefix + nextNum.toString().padStart(effectivePad, '0')
        } else {
            samplePrefix + nextNum.toString()
        }
        while (usedCodes.contains(candidate.uppercase(Locale.US))) {
            nextNum++
            candidate = if (effectivePad > 0) {
                samplePrefix + nextNum.toString().padStart(effectivePad, '0')
            } else {
                samplePrefix + nextNum.toString()
            }
        }
        return candidate
    }

    fun currentMonthYear(): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Calendar.getInstance().time)
    }

    fun todayIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Calendar.getInstance().time)
    }

    fun monthLabelFromKey(monthYear: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(monthYear) ?: return monthYear
            SimpleDateFormat("MMMM yyyy", Locale.US).format(date)
        } catch (_: Exception) {
            monthYear
        }
    }

    fun previousMonthKey(monthYear: String): String = shiftMonthKey(monthYear, -1)

    fun shiftMonthKey(monthYear: String, deltaMonths: Int): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(monthYear) ?: return monthYear
            val cal = Calendar.getInstance()
            cal.time = date
            cal.add(Calendar.MONTH, deltaMonths)
            parser.format(cal.time)
        } catch (_: Exception) {
            monthYear
        }
    }

    /**
     * Converts common date strings (yyyy-MM-dd, dd-MM-yyyy, dd/MM/yyyy, dd.MM.yyyy,
     * dd-MMM-yyyy, or Excel serial numbers) into canonical ISO yyyy-MM-dd.
     * Never uses lenient SimpleDateFormat so "13-08-1988" cannot become year 0019 AD.
     */
    fun normalizeDateToIso(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""

        // Excel serial date (e.g. 32368 -> 1988-08-13)
        if (Regex("^\\d{4,5}(?:\\.0+)?$").matches(clean)) {
            val serial = clean.toDoubleOrNull()?.toLong()
            if (serial != null && serial in 1000L..80000L) {
                val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                    clear()
                    set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
                    add(Calendar.DAY_OF_YEAR, serial.toInt())
                }
                val y = cal.get(Calendar.YEAR)
                if (y in 1900..2100) {
                    return String.format(
                        Locale.US,
                        "%04d-%02d-%02d",
                        y,
                        cal.get(Calendar.MONTH) + 1,
                        cal.get(Calendar.DAY_OF_MONTH)
                    )
                }
            }
        }

        // yyyy-MM-dd / yyyy/MM/dd / yyyy.MM.dd (also handle ISO timestamps with T...)
        val ymd = Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})(?:[T\\s].*)?$").find(clean)
        if (ymd != null) {
            val y = ymd.groupValues[1].toIntOrNull() ?: return clean
            val m = ymd.groupValues[2].toIntOrNull() ?: return clean
            val d = ymd.groupValues[3].toIntOrNull() ?: return clean
            if (y in 1900..2100 && m in 1..12 && d in 1..31) {
                return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
            }
        }

        // dd-MM-yyyy / dd/MM/yyyy / dd.MM.yyyy (Indian standard, also supports 2-digit year)
        val dmy = Regex("^(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{2,4})$").find(clean)
        if (dmy != null) {
            val p1 = dmy.groupValues[1].toIntOrNull() ?: return clean
            val p2 = dmy.groupValues[2].toIntOrNull() ?: return clean
            val rawY = dmy.groupValues[3]
            val y = rawY.toIntOrNull()?.let { yr ->
                if (rawY.length == 2) (if (yr > 30) 1900 + yr else 2000 + yr) else yr
            } ?: return clean
            if (y in 1900..2100) {
                val (d, m) = if (p1 <= 12 && p2 > 12) p2 to p1 else p1 to p2
                if (m in 1..12 && d in 1..31) {
                    return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
                }
            }
        }

        // Text month formats (e.g. "13-Aug-1988", "13 Aug 1988", "Aug 13, 1988")
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val outFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utc }
        val textPatterns = listOf("dd-MMM-yyyy", "dd MMM yyyy", "dd-MMMM-yyyy", "dd MMMM yyyy", "MMM dd, yyyy", "MMMM dd, yyyy")
        for (pattern in textPatterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = utc
                }
                val parsed = parser.parse(clean)
                if (parsed != null) return outFmt.format(parsed)
            } catch (_: Exception) {
                // try next pattern
            }
        }

        return clean
    }

    fun formatReadableDate(isoDate: String): String {
        if (isoDate.isBlank()) return "Not Set"
        val normalized = normalizeDateToIso(isoDate)
        return try {
            val utc = java.util.TimeZone.getTimeZone("UTC")
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
                timeZone = utc
            }
            val date = parser.parse(normalized) ?: return isoDate
            SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
                timeZone = utc
            }.format(date)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun initialsOf(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "CB"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.US)
        }
    }

    fun recentMonthOptions(count: Int = 18): List<Pair<String, String>> {
        val cal = Calendar.getInstance()
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val lblFmt = SimpleDateFormat("MMMM yyyy", Locale.US)
        return (0 until count).map {
            val pair = keyFmt.format(cal.time) to lblFmt.format(cal.time)
            cal.add(Calendar.MONTH, -1)
            pair
        }
    }

    fun amountInWordsIndian(amount: Double): String {
        val rounded = amount.roundToLong()
        if (rounded == 0L) return "Rupees Zero Only"
        val prefix = if (rounded < 0L) "Minus " else ""
        val value = kotlin.math.abs(rounded)
        return "${prefix}Rupees ${convertToIndianWords(value)} Only"
    }

    private val units = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )
    private val tens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    private fun convertTwoDigits(n: Int): String = when {
        n < 20 -> units[n]
        n % 10 == 0 -> tens[n / 10]
        else -> "${tens[n / 10]} ${units[n % 10]}"
    }

    private fun convertThreeDigits(n: Int): String {
        val hundred = n / 100
        val rem = n % 100
        return buildString {
            if (hundred > 0) append("${units[hundred]} Hundred")
            if (rem > 0) {
                if (isNotEmpty()) append(" ")
                append(convertTwoDigits(rem))
            }
        }
    }

    private fun convertToIndianWords(n: Long): String {
        val crore = (n / 10000000L).toInt()
        val lakh = ((n / 100000L) % 100L).toInt()
        val thousand = ((n / 1000L) % 100L).toInt()
        val rest = (n % 1000L).toInt()
        return buildList {
            if (crore > 0) add("${convertToIndianWords(crore.toLong())} Crore")
            if (lakh > 0) add("${convertTwoDigits(lakh)} Lakh")
            if (thousand > 0) add("${convertTwoDigits(thousand)} Thousand")
            if (rest > 0) add(convertThreeDigits(rest))
        }.joinToString(" ")
    }
}
