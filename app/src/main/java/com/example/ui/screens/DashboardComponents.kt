package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PayrollFormatters
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.AnimatedIntText
import com.example.ui.components.CategoryIconTile
import com.example.ui.components.CategoryTone
import com.example.ui.components.FirmBadge
import com.example.ui.components.PayrollTrendBarChart
import com.example.ui.components.PayrollTrendPoint
import com.example.ui.components.ProgressRing
import com.example.ui.components.PulsingStatusDot
import com.example.ui.components.SiteBreakdownBars
import com.example.ui.components.SiteShareBar
import com.example.ui.components.StatusDot
import com.example.ui.components.categoryToneColors
import com.example.ui.components.pressScale
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.DarkSecondary
import com.example.ui.theme.ExecutiveSlateInk
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SlateNavy
import com.example.ui.theme.SlateNavyDark
import com.example.ui.theme.WarmGoldHighlight
import com.example.util.AnomalySeverity
import com.example.util.PayrollAnomaly
import com.example.util.PayrollCloseStep
import com.example.util.SiteHubRow
import com.example.util.StepStatus

@Composable
internal fun ExecutiveProgressHero(
    greeting: String,
    firmTitle: String,
    monthLabel: String,
    isOnline: Boolean,
    activeCrew: Int,
    payrollTotal: Double,
    closeProgress: Float,
    criticalCount: Int,
    warningCount: Int,
    onOpenSheets: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val statusReady = criticalCount == 0 && warningCount == 0
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .pressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onOpenSheets
            ),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, DarkPrimary.copy(alpha = 0.28f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(ExecutiveSlateInk, SlateNavyDark, SlateNavy),
                        start = Offset.Zero,
                        end = Offset(1100f, 650f)
                    )
                )
                .drawBehind {
                    // Subtle warm honey-amber ambient glow top-right
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(WarmGoldHighlight.copy(alpha = 0.26f), Color.Transparent),
                            center = Offset(size.width * 0.90f, size.height * 0.14f),
                            radius = size.width * 0.50f
                        ),
                        radius = size.width * 0.50f,
                        center = Offset(size.width * 0.90f, size.height * 0.14f)
                    )
                    // Soft emerald aura bottom-left
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(DarkPrimary.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(size.width * 0.14f, size.height * 0.92f),
                            radius = size.width * 0.48f
                        ),
                        radius = size.width * 0.48f,
                        center = Offset(size.width * 0.14f, size.height * 0.92f)
                    )
                }
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PulsingStatusDot(
                            color = if (isOnline) DarkPrimary else DarkSecondary,
                            active = isOnline,
                            size = 7.dp
                        )
                        Text(
                            text = "${if (isOnline) "Live Sync" else "Offline"} • $monthLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                    Text(
                        text = "$greeting — $firmTitle",
                        style = MaterialTheme.typography.labelMedium,
                        color = DarkSecondary.copy(alpha = 0.96f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AnimatedCurrencyText(
                        targetAmount = payrollTotal,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.13f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Text(
                                text = "$activeCrew active",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                criticalCount > 0 -> Color(0xFFBE123C).copy(alpha = 0.42f)
                                warningCount > 0 -> WarmGoldHighlight.copy(alpha = 0.36f)
                                else -> DarkPrimary.copy(alpha = 0.28f)
                            }
                        ) {
                            Text(
                                text = when {
                                    criticalCount > 0 -> "$criticalCount critical"
                                    warningCount > 0 -> "$warningCount to review"
                                    statusReady -> "Ready to close"
                                    else -> "On track"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                ProgressRing(
                    progress = closeProgress,
                    size = 78.dp,
                    strokeWidth = 7.dp,
                    activeColor = if (closeProgress >= 0.99f) DarkPrimary else DarkSecondary,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    centerText = "${(closeProgress * 100).toInt()}%",
                    centerTextColor = Color.White,
                    subtitle = null
                )
            }
        }
    }
}

@Composable
internal fun HomeKpiStrip(
    activeCrew: Int,
    paidSlipsCount: Int,
    pendingSlipsCount: Int,
    alertsCount: Int,
    pendingSlipsTotal: Double,
    onOpenCrew: () -> Unit,
    onOpenSlips: () -> Unit,
    onOpenAlerts: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HomeKpiCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Groups,
            tone = CategoryTone.INDIGO,
            label = "Crew",
            value = activeCrew,
            sub = "Active",
            testTag = "home_kpi_crew",
            onClick = onOpenCrew
        )
        HomeKpiCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Paid,
            tone = CategoryTone.EMERALD,
            label = "Paid",
            value = paidSlipsCount,
            sub = "This mo.",
            testTag = "home_kpi_paid",
            onClick = onOpenSlips
        )
        HomeKpiCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.AccountBalanceWallet,
            tone = CategoryTone.AMBER,
            label = "Pending",
            value = pendingSlipsCount,
            sub = if (pendingSlipsTotal > 0.0) PayrollFormatters.formatInr(pendingSlipsTotal) else "All clear",
            testTag = "home_kpi_pending",
            onClick = onOpenSlips
        )
        HomeKpiCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.NotificationsActive,
            tone = if (alertsCount > 0) CategoryTone.ROSE else CategoryTone.SKY,
            label = "Alerts",
            value = alertsCount,
            sub = if (alertsCount > 0) "Review" else "Clean",
            testTag = "home_kpi_alerts",
            onClick = onOpenAlerts
        )
    }
}

@Composable
private fun HomeKpiCard(
    icon: ImageVector,
    tone: CategoryTone,
    label: String,
    value: Int,
    sub: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .pressScale(interactionSource, 0.96f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            CategoryIconTile(
                icon = icon,
                tone = tone,
                size = 28.dp,
                iconSize = 15.dp,
                cornerRadius = 8.dp
            )
            AnimatedIntText(
                targetValue = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun HomeQuickActionDock(
    onAddEmployee: () -> Unit,
    onGenerateSlip: () -> Unit,
    onOpenAdvances: () -> Unit,
    onOpenMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuickDockTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.PersonAdd,
            label = "Add Crew",
            tone = CategoryTone.INDIGO,
            testTag = "home_add_crew_button",
            onClick = onAddEmployee
        )
        QuickDockTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.ReceiptLong,
            label = "New Slip",
            tone = CategoryTone.EMERALD,
            testTag = "home_new_slip_button",
            onClick = onGenerateSlip
        )
        QuickDockTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Payments,
            label = "Advance",
            tone = CategoryTone.AMBER,
            testTag = "dashboard_advances_button",
            onClick = onOpenAdvances
        )
        QuickDockTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Description,
            label = "Tools Hub",
            tone = CategoryTone.SKY,
            testTag = "home_tools_hub_button",
            onClick = onOpenMore
        )
    }
}

@Composable
private fun QuickDockTile(
    icon: ImageVector,
    label: String,
    tone: CategoryTone,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .pressScale(interactionSource, 0.95f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            CategoryIconTile(
                icon = icon,
                tone = tone,
                size = 38.dp,
                iconSize = 19.dp,
                cornerRadius = 11.dp
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun HomeAnalyticsBand(
    trendPoints: List<PayrollTrendPoint>,
    currentMonthKey: String,
    siteHubRows: List<SiteHubRow>,
    isWide: Boolean,
    onOpenSiteCommand: (firmId: String, site: String) -> Unit
) {
    if (trendPoints.isEmpty() && siteHubRows.isEmpty()) return
    var selectedMonthKey by remember(currentMonthKey) { mutableStateOf(currentMonthKey) }
    val selectedPoint = trendPoints.firstOrNull { it.monthKey == selectedMonthKey }
        ?: trendPoints.lastOrNull()

    val siteBars = remember(siteHubRows) {
        val usePay = siteHubRows.any { it.estimatedNetPay > 0.0 }
        siteHubRows
            .sortedByDescending { if (usePay) it.estimatedNetPay else it.activeCrew.toDouble() }
            .map { row ->
                SiteShareBar(
                    label = row.siteLocation,
                    firmShort = row.firmShortCode,
                    firmId = row.firmId,
                    value = if (usePay) row.estimatedNetPay else row.activeCrew.toDouble(),
                    valueText = if (usePay && row.estimatedNetPay > 0.0) {
                        PayrollFormatters.formatInr(row.estimatedNetPay)
                    } else {
                        "${row.activeCrew} crew"
                    },
                    metaText = "${row.firmShortCode} • ${row.activeCrew}"
                )
            }
    }

    val trendCard: @Composable (Modifier) -> Unit = { mod ->
        Surface(
            modifier = mod.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CategoryIconTile(
                            icon = Icons.Rounded.TrendingUp,
                            tone = CategoryTone.EMERALD,
                            size = 28.dp,
                            iconSize = 15.dp,
                            cornerRadius = 8.dp
                        )
                        Column {
                            Text(
                                text = "Payroll Trend",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "6-month actual net payout",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (selectedPoint != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = PayrollFormatters.formatInr(selectedPoint.totalAmount),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMono,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = PayrollFormatters.monthLabelFromKey(selectedPoint.monthKey),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (trendPoints.any { it.totalAmount > 0.0 }) {
                    PayrollTrendBarChart(
                        points = trendPoints,
                        selectedMonthKey = selectedMonthKey,
                        onSelectMonth = { selectedMonthKey = it.monthKey }
                    )
                } else {
                    Text(
                        text = "Generate salary slips to light up your 6-month payroll trend chart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }
    }

    val siteCard: @Composable (Modifier) -> Unit = { mod ->
        Surface(
            modifier = mod.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIconTile(
                        icon = Icons.Rounded.Insights,
                        tone = CategoryTone.AMBER,
                        size = 28.dp,
                        iconSize = 15.dp,
                        cornerRadius = 8.dp
                    )
                    Column {
                        Text(
                            text = "Site Breakdown",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap any site for Command Center",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SiteBreakdownBars(
                    items = siteBars,
                    onSelect = { bar -> onOpenSiteCommand(bar.firmId, bar.label) }
                )
            }
        }
    }

    if (isWide && trendPoints.isNotEmpty() && siteBars.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            trendCard(Modifier.weight(1f))
            siteCard(Modifier.weight(1f))
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (trendPoints.isNotEmpty()) trendCard(Modifier)
            if (siteBars.isNotEmpty()) siteCard(Modifier)
        }
    }
}

@Composable
internal fun PayrollCloseFlowStrip(
    steps: List<PayrollCloseStep>,
    onStepClick: (PayrollCloseStep) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "MONTHLY PAYROLL FLOW",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(steps, key = { it.key.name }) { step ->
                val ringColor = when (step.status) {
                    StepStatus.DONE -> MaterialTheme.colorScheme.tertiary
                    StepStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                    StepStatus.BLOCKED -> MaterialTheme.colorScheme.error
                    StepStatus.OPTIONAL -> MaterialTheme.colorScheme.outline
                }
                val interactionSource = remember { MutableInteractionSource() }
                Surface(
                    modifier = Modifier
                        .width(98.dp)
                        .pressScale(interactionSource, 0.95f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onStepClick(step) }
                        )
                        .testTag("home_step_${step.key.name.lowercase()}"),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (step.status == StepStatus.DONE) ringColor.copy(alpha = 0.28f)
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProgressRing(
                            progress = step.progress,
                            size = 44.dp,
                            strokeWidth = 4.5.dp,
                            activeColor = ringColor,
                            centerText = "${(step.progress * 100).toInt()}%"
                        )
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = step.metricLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActionInboxSection(
    anomalies: List<PayrollAnomaly>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onActionClick: (PayrollAnomaly) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "ACTION INBOX",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (anomalies.isNotEmpty()) {
                    val (fg, bg) = categoryToneColors(
                        if (anomalies.any { it.severity == AnomalySeverity.CRITICAL }) CategoryTone.ROSE
                        else CategoryTone.AMBER
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = bg) {
                        Text(
                            text = "${anomalies.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (anomalies.size > 3) {
                TextButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.testTag("home_inbox_toggle")
                ) {
                    Text(if (expanded) "Show less" else "View all (${anomalies.size})")
                }
            }
        }

        if (anomalies.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.58f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Column {
                        Text(
                            text = "Month payroll ready to close",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "No missing rates, drift, mandays, bank errors, or alerts found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        } else {
            val visible = if (expanded) anomalies else anomalies.take(3)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    visible.forEachIndexed { idx, alert ->
                        val dotColor = when (alert.severity) {
                            AnomalySeverity.CRITICAL -> MaterialTheme.colorScheme.error
                            AnomalySeverity.WARNING -> MaterialTheme.colorScheme.secondary
                            AnomalySeverity.INFO -> MaterialTheme.colorScheme.primary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onActionClick(alert) }
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                .testTag("home_alert_${alert.actionType.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatusDot(color = dotColor, size = 9.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = alert.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (alert.affectedWorkers.isNotEmpty()) {
                                        "Tap to view ${alert.affectedWorkers.size} worker${if (alert.affectedWorkers.size == 1) "" else "s"} • ${alert.subtitle}"
                                    } else {
                                        alert.subtitle
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { onActionClick(alert) }) {
                                Text(alert.actionLabel, maxLines = 1, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (idx < visible.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ContractSitesHub(
    sites: List<SiteHubRow>,
    onOpenSiteCommand: (firmId: String, site: String) -> Unit
) {
    if (sites.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "CONTRACT SITES HUB",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column {
                sites.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSiteCommand(row.firmId, row.siteLocation) }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("home_site_hub_${row.firmShortCode}_${row.siteLocation}".lowercase().replace(" ", "_")),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProgressRing(
                            progress = row.readinessProgress,
                            size = 42.dp,
                            strokeWidth = 4.dp,
                            activeColor = when {
                                row.criticalCount > 0 -> MaterialTheme.colorScheme.error
                                row.readinessProgress >= 1f -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.primary
                            },
                            centerText = "${(row.readinessProgress * 100).toInt()}%"
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FirmBadge(firmName = row.firmShortCode)
                                Text(
                                    text = row.siteLocation,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${row.activeCrew} crew • ${row.mandaysFilled}/${row.activeCrew} days" +
                                    if (row.criticalCount > 0) " • ${row.criticalCount} alert" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (row.criticalCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (row.estimatedNetPay > 0.0) PayrollFormatters.formatInr(row.estimatedNetPay) else "—",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Command",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = "Open ${row.siteLocation}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (idx < sites.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CollapsibleSectionCard(
    title: String,
    badge: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .animateContentSize(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag(testTag),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    content()
                }
            }
        }
    }
}
