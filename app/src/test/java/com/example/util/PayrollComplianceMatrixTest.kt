package com.example.util

import com.example.data.model.AttendanceEntry
import com.example.data.model.ComplianceWageBreakup
import com.example.data.model.CustomWageComponent
import com.example.data.model.DeductionConfig
import com.example.data.model.Employee
import com.example.data.model.SalarySheetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PayrollComplianceMatrixTest {

    private fun worker() = Employee(
        id = "w1",
        firmId = "firm_a",
        fullName = "Ramesh Kumar",
        actualDailyRate = 600.0,
        complianceDailyRate = 600.0,
        pfApplicable = true,
        esicApplicable = true,
        ptrcApplicable = true,
        mlwfApplicable = true
    )

    @Test
    fun pfStrictComplianceOnly_zeroesPfOnActualButComputesOnCompliance() {
        val cfg = DeductionConfig(
            id = "firm_a_COMPLIANCE",
            firmId = "firm_a",
            sheetType = "COMPLIANCE",
            pfEnabled = true,
            esicEnabled = true,
            pfStrictComplianceOnly = true,
            pfComponentsCsv = "basic,da"
        )
        val bk = ComplianceWageBreakup(basic = 200.0, da = 100.0, hra = 150.0, conveyance = 150.0)
        val att = AttendanceEntry(presentDays = 26.0)

        val actualRow = PayrollCalculator.calculateRow(
            employee = worker(),
            attendance = att,
            config = cfg,
            sheetType = SalarySheetType.ACTUAL,
            monthYear = "2026-12",
            complianceBreakup = bk
        )
        assertEquals(0.0, actualRow.pfDeduction, 0.001)
        assertEquals(0.0, actualRow.employerPf, 0.001)

        val compRow = PayrollCalculator.calculateRow(
            employee = worker(),
            attendance = att,
            config = cfg,
            sheetType = SalarySheetType.COMPLIANCE,
            monthYear = "2026-12",
            complianceBreakup = bk
        )
        // PF wage base = (200 + 100) * 26 = 7800 -> 12% = 936
        assertEquals(936.0, compRow.pfDeduction, 0.01)
        assertEquals(936.0, compRow.employerPf, 0.01)
    }

    @Test
    fun configurableMatrix_includesSelectedStandardComponentsAndExcludesUnselected() {
        val cfg = DeductionConfig(
            id = "firm_a_COMPLIANCE",
            firmId = "firm_a",
            sheetType = "COMPLIANCE",
            pfComponentsCsv = "basic,da,hra",
            esiComponentsCsv = "basic,da,hra,conveyance", // otPay intentionally excluded
            applyFiftyPctWageRule = false
        )
        val bk = ComplianceWageBreakup(basic = 100.0, da = 50.0, hra = 50.0, conveyance = 40.0, washing = 60.0)
        val earned = bk.proRated(10.0) // total = 3000
        val (pfBase, esiBase, fiftyApplied) = PayrollCalculator.computeStatutoryWageBases(
            config = cfg,
            earnedBreakup = earned,
            earnedWagesFallback = 3000.0,
            otPay = 1000.0,
            otherEarnings = 0.0,
            grossPay = 4000.0
        )
        assertEquals(2000.0, pfBase, 0.01) // basic+da+hra = 200*10
        assertEquals(2400.0, esiBase, 0.01) // basic+da+hra+conveyance = 240*10 (OT excluded)
        assertFalse(fiftyApplied)
    }

    @Test
    fun fiftyPercentWageRule_raisesLowPfAndEsiBasesToHalfOfGross() {
        val cfg = DeductionConfig(
            id = "firm_a_COMPLIANCE",
            firmId = "firm_a",
            sheetType = "COMPLIANCE",
            pfComponentsCsv = "basic",
            esiComponentsCsv = "basic",
            applyFiftyPctWageRule = true
        )
        val earned = ComplianceWageBreakup(basic = 100.0, hra = 200.0, conveyance = 200.0).proRated(10.0) // gross=5000, basic=1000
        val (pfBase, esiBase, fiftyApplied) = PayrollCalculator.computeStatutoryWageBases(
            config = cfg,
            earnedBreakup = earned,
            earnedWagesFallback = 5000.0,
            otPay = 0.0,
            otherEarnings = 0.0,
            grossPay = 5000.0
        )
        assertEquals(2500.0, pfBase, 0.01)
        assertEquals(2500.0, esiBase, 0.01)
        assertTrue(fiftyApplied)
    }

    @Test
    fun customComponents_serializeParseBothFormatsAndFlowIntoBreakupAndStatutory() {
        val comps = listOf(
            CustomWageComponent(id = "c_special", label = "Special Allowance", includeInPf = true, includeInEsi = true),
            CustomWageComponent(id = "c_site", label = "Site Allowance", includeInPf = false, includeInEsi = true)
        )
        val serialized = CustomWageComponent.serializeList(comps)
        val parsed = CustomWageComponent.parseList(serialized)
        assertEquals(2, parsed.size)
        assertEquals("c_special", parsed[0].id)
        assertTrue(parsed[0].includeInPf)
        assertFalse(parsed[1].includeInPf)

        val desktopJson = """[{"id":"c_bonus","label":"Attendance Bonus","includeInPf":true,"includeInEsi":false}]"""
        val parsedJson = CustomWageComponent.parseList(desktopJson)
        assertEquals(1, parsedJson.size)
        assertEquals("c_bonus", parsedJson[0].id)
        assertEquals("Attendance Bonus", parsedJson[0].label)
        assertTrue(parsedJson[0].includeInPf)
        assertFalse(parsedJson[0].includeInEsi)

        val daily = ComplianceWageBreakup(
            basic = 200.0,
            customAmounts = mapOf("c_special" to 50.0, "c_site" to 30.0)
        )
        assertEquals(280.0, daily.total, 0.001)
        val earned = daily.proRated(10.0)
        assertEquals(500.0, earned.valueForKey("c_special"), 0.001)
        assertEquals(300.0, earned.valueForKey("c_site"), 0.001)

        val cfg = DeductionConfig(
            id = "firm_a_COMPLIANCE",
            firmId = "firm_a",
            sheetType = "COMPLIANCE",
            pfComponentsCsv = "basic,da",
            esiComponentsCsv = "basic,da",
            customComponentsJson = serialized
        )
        val (pfBase, esiBase, _) = PayrollCalculator.computeStatutoryWageBases(
            config = cfg,
            earnedBreakup = earned,
            earnedWagesFallback = 2800.0,
            otPay = 0.0,
            otherEarnings = 0.0,
            grossPay = 2800.0
        )
        // PF = basic (2000) + c_special (500) = 2500
        assertEquals(2500.0, pfBase, 0.01)
        // ESI = basic (2000) + c_special (500) + c_site (300) = 2800
        assertEquals(2800.0, esiBase, 0.01)
    }
}
