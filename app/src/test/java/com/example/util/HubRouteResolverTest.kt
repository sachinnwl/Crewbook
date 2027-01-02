package com.example.util

import com.example.ui.components.BillingHubTab
import com.example.ui.components.ComplianceHubTab
import com.example.ui.components.HubRouteResolver
import com.example.ui.components.ImportHubTab
import com.example.ui.components.PayrollHubTab
import com.example.ui.components.SiteOpsHubTab
import com.example.ui.components.SkillsRatesHubTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HubRouteResolverTest {

    @Test
    fun androidTopTabs_areFiveCrispPrimaryItems() {
        assertEquals(
            listOf("Home", "Billing", "Crew", "Payroll", "More"),
            HubRouteResolver.androidTopTabLabels
        )
    }

    @Test
    fun billingHub_mapsAllLegacyRoutesCleanly() {
        assertEquals("billing_hub" to BillingHubTab.DOCUMENTS.key, HubRouteResolver.resolveLegacyRoute("gst_billing"))
        assertEquals("billing_hub" to BillingHubTab.RA_BILLS.key, HubRouteResolver.resolveLegacyRoute("ra_bills"))
        assertEquals("billing_hub" to BillingHubTab.SITE_PROFIT.key, HubRouteResolver.resolveLegacyRoute("site_profit"))
        assertEquals("billing_hub" to BillingHubTab.SITE_PROFIT.key, HubRouteResolver.resolveLegacyRoute("profit"))
    }

    @Test
    fun payrollComplianceSiteSkillsImportHubs_mapAllLegacyRoutesCleanly() {
        assertEquals("payroll_hub" to PayrollHubTab.SHEETS.key, HubRouteResolver.resolveLegacyRoute("sheets"))
        assertEquals("payroll_hub" to PayrollHubTab.SLIPS.key, HubRouteResolver.resolveLegacyRoute("slips"))
        assertEquals("payroll_hub" to PayrollHubTab.ADVANCES.key, HubRouteResolver.resolveLegacyRoute("advances?employeeId=123"))
        assertEquals("payroll_hub" to PayrollHubTab.BANK_PAYOUT.key, HubRouteResolver.resolveLegacyRoute("bank_payout?firmId=u"))

        assertEquals("compliance_hub" to ComplianceHubTab.CHALLAN.key, HubRouteResolver.resolveLegacyRoute("challan"))
        assertEquals("compliance_hub" to ComplianceHubTab.CLRA.key, HubRouteResolver.resolveLegacyRoute("clra_registers"))
        assertEquals("compliance_hub" to ComplianceHubTab.VAULT.key, HubRouteResolver.resolveLegacyRoute("compliance_vault"))
        assertEquals("compliance_hub" to ComplianceHubTab.BONUS.key, HubRouteResolver.resolveLegacyRoute("bonus_gratuity"))

        assertEquals("site_ops_hub" to SiteOpsHubTab.OVERVIEW.key, HubRouteResolver.resolveLegacyRoute("site_command?firmId=u&site=All"))
        assertEquals("site_ops_hub" to SiteOpsHubTab.PPE.key, HubRouteResolver.resolveLegacyRoute("ppe_log"))
        assertEquals("site_ops_hub" to SiteOpsHubTab.SAFETY.key, HubRouteResolver.resolveLegacyRoute("site_incidents"))

        assertEquals("skills_rates_hub" to SkillsRatesHubTab.SKILLS.key, HubRouteResolver.resolveLegacyRoute("skill_levels"))
        assertEquals("skills_rates_hub" to SkillsRatesHubTab.RATE_SHEET.key, HubRouteResolver.resolveLegacyRoute("rate_sheets?sheetType=ACTUAL"))

        assertEquals("import_hub" to ImportHubTab.ALL_IN_ONE.key, HubRouteResolver.resolveLegacyRoute("all_in_one_import"))
        assertEquals("import_hub" to ImportHubTab.ATTENDANCE.key, HubRouteResolver.resolveLegacyRoute("attendance_upload?mode=MANDAYS"))
        assertEquals("import_hub" to ImportHubTab.ECR.key, HubRouteResolver.resolveLegacyRoute("ecr_import"))

        val unknown = HubRouteResolver.resolveLegacyRoute("settings")
        assertEquals("settings", unknown.first)
        assertNull(unknown.second)
    }
}
