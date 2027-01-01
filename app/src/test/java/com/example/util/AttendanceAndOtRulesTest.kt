package com.example.util

import com.example.data.model.AttendanceEntry
import com.example.data.model.DeductionConfig
import com.example.data.model.Employee
import com.example.data.model.SalarySheetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceAndOtRulesTest {

    private fun emp(
        id: String,
        name: String,
        code: String = "",
        actualDaily: Double = 800.0,
        actualOtHourly: Double = 0.0
    ) = Employee(
        id = id,
        firmId = "utility_eng",
        fullName = name,
        empCode = code,
        actualDailyRate = actualDaily,
        actualOtHourlyRate = actualOtHourly,
        pfApplicable = false,
        esicApplicable = false,
        ptrcApplicable = false,
        mlwfApplicable = false
    )

    private fun row(name: String, code: String = "") = ParsedAttendanceRow(
        rowKey = "r_$name",
        empCode = code,
        fullName = name,
        siteLocation = "Everest",
        uanNumber = "",
        esiNumber = "",
        mandays = 20.0,
        workingDays = 26.0,
        otDays = null,
        otHours = null
    )

    @Test
    fun fuzzyMatcher_detectsExactTitleOrderPartialAndTypos() {
        val pool = listOf(
            emp("1", "Ramesh Kumar Yadav", "UES-001"),
            emp("2", "Suresh Sharma", "UES-002"),
            emp("3", "Anil Patel", "UES-003"),
            emp("4", "Sunil Patel", "UES-004")
        )

        // Exact ID
        val byId = AttendanceImportEngine.matchEmployeeForRow(row("Wrong Name", "UES-001"), pool)
        assertNotNull(byId)
        assertEquals("1", byId!!.employee.id)
        assertEquals(EmployeeMatchKind.EXACT_ID, byId.kind)

        // Title stripping + punctuation
        val byTitle = AttendanceImportEngine.matchEmployeeForRow(row("Mr. Suresh  Sharma"), pool)
        assertNotNull(byTitle)
        assertEquals("2", byTitle!!.employee.id)
        assertEquals(EmployeeMatchKind.EXACT_NAME, byTitle.kind)

        // Reversed name order
        val byOrder = AttendanceImportEngine.matchEmployeeForRow(row("Sharma Suresh"), pool)
        assertNotNull(byOrder)
        assertEquals("2", byOrder!!.employee.id)
        assertEquals(EmployeeMatchKind.REVERSED_NAME, byOrder.kind)
        assertTrue(byOrder.kind.isFuzzy)

        // Missing middle name
        val bySubset = AttendanceImportEngine.matchEmployeeForRow(row("Ramesh Yadav"), pool)
        assertNotNull(bySubset)
        assertEquals("1", bySubset!!.employee.id)
        assertEquals(EmployeeMatchKind.TOKEN_SUBSET, bySubset.kind)
        assertTrue(bySubset.kind.isFuzzy)

        // 1-2 char typo + adjacent transposition
        val byTypo = AttendanceImportEngine.matchEmployeeForRow(row("Suresh Sharam"), pool)
        assertNotNull(byTypo)
        assertEquals("2", byTypo!!.employee.id)
        assertEquals(EmployeeMatchKind.FUZZY_TYPO, byTypo.kind)
        assertTrue(byTypo.note.contains("typo", ignoreCase = true))

        val byTypo2 = AttendanceImportEngine.matchEmployeeForRow(row("Ramesh Kumr Yadav"), pool)
        assertNotNull(byTypo2)
        assertEquals("1", byTypo2!!.employee.id)
        assertEquals(EmployeeMatchKind.FUZZY_TYPO, byTypo2.kind)

        // Ambiguous exact tie ("Xnil Patel" vs equidistant "Anil Patel" / "Enil Patel") must be rejected safely
        val exactTie = AttendanceImportEngine.matchEmployeeForRow(row("Xnil Patel"), listOf(emp("3", "Anil Patel"), emp("4", "Enil Patel")))
        assertNull(exactTie)
    }

    @Test
    fun singleBasisOt_hourlyRateAssigned_neverDoubleCountsAndAutoConvertsDays() {
        val cfg = DeductionConfig(
            id = "utility_eng_ACTUAL",
            firmId = "utility_eng",
            sheetType = "ACTUAL",
            hoursPerDay = 8.0,
            otMultiplier = 1.0,
            pfEnabled = false,
            esicEnabled = false,
            ptrcEnabled = false,
            mlwfEnabled = false
        )
        val worker = emp("h1", "Hourly OT Worker", actualDaily = 800.0, actualOtHourly = 120.0)

        // Case 1: Hourly rate + OT Hours only -> 10h * 120 = 1200
        val r1 = PayrollCalculator.calculateRow(worker, AttendanceEntry(presentDays = 10.0, otHours = 10.0, otDays = 0.0), cfg, SalarySheetType.ACTUAL, "2026-12")
        assertEquals(1200.0, r1.otPay, 0.01)

        // Case 2: Hourly rate + OT Days only -> auto-converted 2d * 8h = 16h * 120 = 1920
        val r2 = PayrollCalculator.calculateRow(worker, AttendanceEntry(presentDays = 10.0, otHours = 0.0, otDays = 2.0), cfg, SalarySheetType.ACTUAL, "2026-12")
        assertEquals(16.0, r2.otHours, 0.01)
        assertEquals(1920.0, r2.otPay, 0.01)

        // Case 3: Hourly rate + BOTH OT Hours & OT Days -> STRICTLY OT Hours ONLY (NO double count!)
        val r3 = PayrollCalculator.calculateRow(worker, AttendanceEntry(presentDays = 10.0, otHours = 10.0, otDays = 2.0), cfg, SalarySheetType.ACTUAL, "2026-12")
        assertEquals(1200.0, r3.otPay, 0.01)
    }

    @Test
    fun singleBasisOt_noHourlyRate_neverDoubleCountsAndAutoConvertsHoursToDays() {
        val cfg = DeductionConfig(
            id = "utility_eng_ACTUAL",
            firmId = "utility_eng",
            sheetType = "ACTUAL",
            hoursPerDay = 8.0,
            otMultiplier = 1.0,
            pfEnabled = false,
            esicEnabled = false,
            ptrcEnabled = false,
            mlwfEnabled = false
        )
        val worker = emp("d1", "Daily OT Worker", actualDaily = 800.0, actualOtHourly = 0.0)

        // Case 4: Daily rate + OT Days only -> 2d * 800 = 1600
        val r4 = PayrollCalculator.calculateRow(worker, AttendanceEntry(presentDays = 10.0, otDays = 2.0, otHours = 0.0), cfg, SalarySheetType.ACTUAL, "2026-12")
        assertEquals(1600.0, r4.otPay, 0.01)

        // Case 5: Daily rate + OT Hours only -> auto-converted 12h / 8 = 1.5d * 800 = 1200 (zero error!)
        val r5 = PayrollCalculator.calculateRow(worker, AttendanceEntry(presentDays = 10.0, otDays = 0.0, otHours = 12.0), cfg, SalarySheetType.ACTUAL, "2026-12")
        assertEquals(1.5, r5.otDays, 0.001)
        assertEquals(1200.0, r5.otPay, 0.01)

        // Case 6: Daily rate + BOTH OT Days & OT Hours -> STRICTLY OT Days ONLY (NO double count!)
        val r6 = PayrollCalculator.calculateRow(worker, AttendanceEntry(presentDays = 10.0, otDays = 2.0, otHours = 20.0), cfg, SalarySheetType.ACTUAL, "2026-12")
        assertEquals(1600.0, r6.otPay, 0.01)
    }
}
