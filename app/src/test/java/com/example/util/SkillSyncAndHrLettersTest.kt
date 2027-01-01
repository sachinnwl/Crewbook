package com.example.util

import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.Employee
import com.example.data.model.EmploymentStatus
import com.example.data.model.SalarySheetType
import com.example.data.model.SkillLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SkillSyncAndHrLettersTest {

    private fun baseEmployee(
        id: String = "e1",
        designation: String = "",
        skillLevelId: String = "",
        skillLevelName: String = "",
        actualDailyRate: Double = 0.0,
        complianceDailyRate: Double = 0.0,
        status: EmploymentStatus = EmploymentStatus.ACTIVE
    ) = Employee(
        id = id,
        firmId = "utility_eng",
        firmName = "Utility Engineering Services",
        empCode = "UES-047",
        fullName = "Sahil Shravan Chaudhari",
        designation = designation,
        skillLevelId = skillLevelId,
        skillLevelName = skillLevelName,
        siteLocation = "Everest",
        dateOfJoining = "2026-12-24",
        mobileNumber = "9699613728",
        actualDailyRate = actualDailyRate,
        complianceDailyRate = complianceDailyRate,
        employmentStatus = status.name
    )

    @Test
    fun resolveEffectiveDesignation_fallsBackToSkillLevelName() {
        val withDesig = baseEmployee(designation = "Welder", skillLevelName = "Skilled")
        val withSkillOnly = baseEmployee(designation = "", skillLevelName = "Unskilled")
        val blank = baseEmployee(designation = "", skillLevelName = "")

        assertEquals("Welder", HrLettersPdfGenerator.resolveEffectiveDesignation(withDesig))
        assertEquals("Unskilled", HrLettersPdfGenerator.resolveEffectiveDesignation(withSkillOnly))
        assertEquals("", HrLettersPdfGenerator.resolveEffectiveDesignation(blank))
    }

    @Test
    fun checkReadiness_acceptsSkillLevelNameForDesignationAndChecksPromotionRate() {
        val skillBacked = baseEmployee(
            designation = "",
            skillLevelName = "Unskilled",
            actualDailyRate = 529.13
        )
        assertTrue(HrLettersPdfGenerator.checkReadiness(skillBacked, HrLetterType.OFFER_LETTER).isReady)
        assertTrue(HrLettersPdfGenerator.checkReadiness(skillBacked, HrLetterType.REAPPOINTMENT).isReady)
        assertTrue(HrLettersPdfGenerator.checkReadiness(skillBacked, HrLetterType.PROMOTION).isReady)

        val missingRate = baseEmployee(
            designation = "",
            skillLevelName = "Unskilled",
            actualDailyRate = 0.0,
            complianceDailyRate = 0.0
        )
        val readiness = HrLettersPdfGenerator.checkReadiness(missingRate, HrLetterType.PROMOTION)
        assertFalse(readiness.isReady)
        assertEquals(listOf(HrLetterField.DAILY_RATE), readiness.missingFields)
    }

    @Test
    fun computeRateDelta_formatsPositiveNegativeAndRoundingCorrectly() {
        val hike = HrLettersPdfGenerator.computeRateDelta(500.0, 600.0)
        assertEquals(100.0, hike.diff, 0.001)
        assertTrue(hike.formatted.contains("+"))
        assertTrue(hike.formatted.contains("20.0%"))

        val drop = HrLettersPdfGenerator.computeRateDelta(600.0, 540.0)
        assertEquals(-60.0, drop.diff, 0.001)
        assertTrue(drop.formatted.contains("-"))

        val flat = HrLettersPdfGenerator.computeRateDelta(529.13, 529.13)
        assertEquals("No change", flat.formatted)
    }

    @Test
    fun formatRevisionLogEntry_includesModeDateTransitionAndRef() {
        val line = HrLettersPdfGenerator.formatRevisionLogEntry(
            type = HrLetterType.PROMOTION,
            effectiveDateIso = "2026-12-28",
            oldSkill = "Unskilled",
            newSkill = "Skilled",
            oldRate = 529.13,
            newRate = 650.0,
            rateBasis = SalarySheetType.ACTUAL,
            refNo = "UES/PRM/202612/UES047"
        )
        assertTrue(line.contains("Promoted/Hike"))
        assertTrue(line.contains("Unskilled"))
        assertTrue(line.contains("Skilled"))
        assertTrue(line.contains("Actual"))
        assertTrue(line.contains("UES/PRM/202612/UES047"))
    }

    @Test
    fun detectSkillRateDrifts_ignoresInactiveAndTinyRounding() {
        val unskilled = SkillLevel(
            id = "sk_u",
            name = "Unskilled",
            actualDailyRate = 550.0,
            complianceDailyRate = 529.13
        )
        val drifted = baseEmployee(
            id = "e_drift",
            skillLevelId = "sk_u",
            skillLevelName = "Unskilled",
            actualDailyRate = 500.0,
            complianceDailyRate = 529.13
        )
        val withinRounding = baseEmployee(
            id = "e_ok",
            skillLevelId = "sk_u",
            skillLevelName = "Unskilled",
            actualDailyRate = 550.20,
            complianceDailyRate = 529.40
        )
        val inactive = baseEmployee(
            id = "e_old",
            skillLevelId = "sk_u",
            skillLevelName = "Unskilled",
            actualDailyRate = 400.0,
            status = EmploymentStatus.INACTIVE
        )
        val noSkill = baseEmployee(
            id = "e_noskill",
            designation = "Helper",
            actualDailyRate = 500.0
        )

        val drifts = PayrollIntelligenceEngine.detectSkillRateDrifts(
            employees = listOf(drifted, withinRounding, inactive, noSkill),
            skillLevels = listOf(unskilled)
        )
        assertEquals(1, drifts.size)
        assertEquals("e_drift", drifts.first().employee.id)
        assertEquals(550.0, drifts.first().updatedEmployee.actualDailyRate, 0.001)

        val alerts = PayrollIntelligenceEngine.buildSkillAlerts(
            employees = listOf(drifted, withinRounding, inactive, noSkill),
            skillLevels = listOf(unskilled)
        )
        assertEquals(2, alerts.size)
        assertEquals(AnomalyActionType.SYNC_SKILL_RATES, alerts.first().actionType)
        assertEquals(AnomalySeverity.WARNING, alerts.first().severity)
        assertEquals(AnomalySeverity.INFO, alerts.last().severity)
        assertEquals(1, alerts.last().affectedWorkers.size)
        assertEquals("e_noskill", alerts.last().affectedWorkers.first().employeeId)
    }

    @Test
    fun isWorkerOutOfSync_tracksRatesAndComplianceBreakup() {
        val bk = ComplianceWageBreakup(
            basic = 123.46, da = 289.38, hra = 20.64,
            teaCanteen = 35.0, conveyance = 40.0, washing = 0.0, leaveWithWages = 20.64
        )
        val skilled = SkillLevel(
            id = "sk_s",
            name = "SKILLED",
            firmId = "utility_eng",
            siteLocation = "Everest",
            actualDailyRate = 529.0,
            actualOtHourlyRate = 103.0,
            complianceDailyRate = 529.0,
            complianceOtHourlyRate = 103.0,
            complianceBreakup = bk
        )
        val matched = baseEmployee(
            id = "e_match",
            skillLevelId = "sk_s",
            skillLevelName = "SKILLED",
            actualDailyRate = 529.0,
            complianceDailyRate = 529.0
        ).copy(actualOtHourlyRate = 103.0, complianceOtHourlyRate = 103.0)

        assertFalse(skilled.isWorkerOutOfSync(matched, bk))
        assertTrue(skilled.isWorkerOutOfSync(matched, null))
        assertTrue(skilled.isWorkerOutOfSync(matched, bk.copy(hra = 25.0)))
        assertTrue(skilled.isWorkerOutOfSync(matched.copy(actualDailyRate = 520.0), bk))
        assertTrue(skilled.isWorkerOutOfSync(matched.copy(actualOtHourlyRate = 95.0), bk))
        assertTrue(skilled.isWorkerOutOfSync(matched.copy(complianceDailyRate = 500.0), bk))
        assertTrue(skilled.isWorkerOutOfSync(matched.copy(complianceOtHourlyRate = 100.0), bk))

        val zeroOtSkill = skilled.copy(actualOtHourlyRate = 0.0, complianceOtHourlyRate = 0.0, complianceBreakup = ComplianceWageBreakup())
        assertFalse(zeroOtSkill.isWorkerOutOfSync(matched.copy(actualOtHourlyRate = 103.0, complianceOtHourlyRate = 103.0), null))
    }
}
