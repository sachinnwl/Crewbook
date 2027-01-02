package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Pure-Kotlin hub tab enums & legacy route resolver so deep links never break.
 */
enum class BillingHubTab(val key: String, val label: String) {
    DOCUMENTS("documents", "Invoices & Books"),
    RA_BILLS("ra_bills", "RA Bills"),
    SITE_PROFIT("site_profit", "Site Profit")
}

enum class PayrollHubTab(val key: String, val label: String) {
    SHEETS("sheets", "Sheets"),
    SLIPS("slips", "Slips"),
    ADVANCES("advances", "Advances"),
    BANK_PAYOUT("bank_payout", "Bank Payout")
}

enum class ComplianceHubTab(val key: String, val label: String) {
    CHALLAN("challan", "Challan"),
    CLRA("clra", "CLRA Regs"),
    VAULT("vault", "Vault & Cal"),
    BONUS("bonus", "Bonus & Grat")
}

enum class SiteOpsHubTab(val key: String, val label: String) {
    OVERVIEW("overview", "Overview"),
    PPE("ppe", "PPE Log"),
    SAFETY("safety", "HSE Safety")
}

enum class SkillsRatesHubTab(val key: String, val label: String) {
    SKILLS("skills", "Skill Levels"),
    RATE_SHEET("rate_sheet", "Rate Sheet")
}

enum class ImportHubTab(val key: String, val label: String) {
    ALL_IN_ONE("all_in_one", "All-in-One"),
    ATTENDANCE("attendance", "Attendance"),
    ECR("ecr", "EPFO ECR")
}

data class HubTabItem(
    val id: String,
    val label: String,
    val badgeCount: Int = 0,
    val isAlertBadge: Boolean = false
)

object HubRouteResolver {
    /** Maps any legacy or current route key to its unified hub route key + initial tab key. */
    fun resolveLegacyRoute(rawRoute: String): Pair<String, String?> {
        val base = rawRoute.substringBefore("?").substringBefore("/").trim().lowercase()
        return when (base) {
            "gst_billing", "invoices" -> "billing_hub" to BillingHubTab.DOCUMENTS.key
            "ra_bills" -> "billing_hub" to BillingHubTab.RA_BILLS.key
            "site_profit", "profit" -> "billing_hub" to BillingHubTab.SITE_PROFIT.key
            "sheets", "sheets_actual", "sheets_compliance" -> "payroll_hub" to PayrollHubTab.SHEETS.key
            "slips", "slip_generator" -> "payroll_hub" to PayrollHubTab.SLIPS.key
            "advances" -> "payroll_hub" to PayrollHubTab.ADVANCES.key
            "bank_payout", "bank" -> "payroll_hub" to PayrollHubTab.BANK_PAYOUT.key
            "challan" -> "compliance_hub" to ComplianceHubTab.CHALLAN.key
            "clra_registers", "clra" -> "compliance_hub" to ComplianceHubTab.CLRA.key
            "compliance_vault", "compliance" -> "compliance_hub" to ComplianceHubTab.VAULT.key
            "bonus_gratuity", "bonus" -> "compliance_hub" to ComplianceHubTab.BONUS.key
            "site_command" -> "site_ops_hub" to SiteOpsHubTab.OVERVIEW.key
            "ppe_log", "ppe" -> "site_ops_hub" to SiteOpsHubTab.PPE.key
            "site_incidents", "incidents" -> "site_ops_hub" to SiteOpsHubTab.SAFETY.key
            "skill_levels", "skills" -> "skills_rates_hub" to SkillsRatesHubTab.SKILLS.key
            "rate_sheets", "rates", "rates_actual", "rates_compliance" -> "skills_rates_hub" to SkillsRatesHubTab.RATE_SHEET.key
            "all_in_one_import", "importer" -> "import_hub" to ImportHubTab.ALL_IN_ONE.key
            "attendance_upload", "uploads" -> "import_hub" to ImportHubTab.ATTENDANCE.key
            "ecr_import", "ecr" -> "import_hub" to ImportHubTab.ECR.key
            else -> base to null
        }
    }

    /** Primary bottom bar destinations (always 5 crisp items). */
    val androidTopTabLabels: List<String> = listOf("Home", "Billing", "Crew", "Payroll", "More")
}

/**
 * Crisp Fintech Light segmented pill tab strip matching Swipe & Zoho Books aesthetics.
 * Every tab preserves a >= 48.dp interactive touch target.
 */
@Composable
fun HubTabStrip(
    tabs: List<HubTabItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "hub_tab"
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = tab.id == selectedId
                val bg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "hub_tab_bg"
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "hub_tab_fg"
                )
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = bg,
                    shadowElevation = if (selected) 1.dp else 0.dp,
                    border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onSelect(tab.id) }
                        .testTag("${testTagPrefix}_${tab.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (tab.badgeCount > 0) {
                            val badgeBg = when {
                                tab.isAlertBadge -> MaterialTheme.colorScheme.errorContainer
                                selected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surface
                            }
                            val badgeFg = when {
                                tab.isAlertBadge -> MaterialTheme.colorScheme.error
                                selected -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(badgeBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = tab.badgeCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
