package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeMode
import com.example.data.model.PayrollFormatters
import com.example.ui.theme.CatAmberDarkBg
import com.example.ui.theme.CatAmberDarkFg
import com.example.ui.theme.CatAmberLightBg
import com.example.ui.theme.CatAmberLightFg
import com.example.ui.theme.CatEmeraldDarkBg
import com.example.ui.theme.CatEmeraldDarkFg
import com.example.ui.theme.CatEmeraldLightBg
import com.example.ui.theme.CatEmeraldLightFg
import com.example.ui.theme.CatIndigoDarkBg
import com.example.ui.theme.CatIndigoDarkFg
import com.example.ui.theme.CatIndigoLightBg
import com.example.ui.theme.CatIndigoLightFg
import com.example.ui.theme.CatRoseDarkBg
import com.example.ui.theme.CatRoseDarkFg
import com.example.ui.theme.CatRoseLightBg
import com.example.ui.theme.CatRoseLightFg
import com.example.ui.theme.CatSkyDarkBg
import com.example.ui.theme.CatSkyDarkFg
import com.example.ui.theme.CatSkyLightBg
import com.example.ui.theme.CatSkyLightFg
import com.example.ui.theme.CatSlateDarkBg
import com.example.ui.theme.CatSlateDarkFg
import com.example.ui.theme.CatSlateLightBg
import com.example.ui.theme.CatSlateLightFg
import com.example.ui.theme.JetBrainsMono
import kotlin.math.roundToInt

/**
 * Semantic category tone for color-coded squircle icon tiles.
 * Keeps CrewBook expressive yet disciplined across light and dark themes.
 */
enum class CategoryTone {
    EMERALD,
    INDIGO,
    AMBER,
    ROSE,
    SKY,
    SLATE
}

@Composable
fun categoryToneColors(tone: CategoryTone): Pair<Color, Color> {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    return when (tone) {
        CategoryTone.EMERALD -> if (isDark) CatEmeraldDarkFg to CatEmeraldDarkBg else CatEmeraldLightFg to CatEmeraldLightBg
        CategoryTone.INDIGO -> if (isDark) CatIndigoDarkFg to CatIndigoDarkBg else CatIndigoLightFg to CatIndigoLightBg
        CategoryTone.AMBER -> if (isDark) CatAmberDarkFg to CatAmberDarkBg else CatAmberLightFg to CatAmberLightBg
        CategoryTone.ROSE -> if (isDark) CatRoseDarkFg to CatRoseDarkBg else CatRoseLightFg to CatRoseLightBg
        CategoryTone.SKY -> if (isDark) CatSkyDarkFg to CatSkyDarkBg else CatSkyLightFg to CatSkyLightBg
        CategoryTone.SLATE -> if (isDark) CatSlateDarkFg to CatSlateDarkBg else CatSlateLightFg to CatSlateLightBg
    }
}

/**
 * Crisp squircle tinted icon badge used across More Hub, Quick Actions, and section headers.
 */
@Composable
fun CategoryIconTile(
    icon: ImageVector,
    tone: CategoryTone,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = 12.dp
) {
    val (fg, bg) = categoryToneColors(tone)
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(cornerRadius),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.16f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Subtle spring press-scale feedback for interactive cards and tiles.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "press_scale"
    )
    this.scale(scale)
}

/**
 * Animated circular progress ring built directly on Jetpack Compose Canvas.
 * Uses smooth eased sweep transitions and tabular monospace center labels.
 */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    strokeWidth: Dp = 5.dp,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    centerText: String? = null,
    centerTextColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitle: String? = null,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = clamped * 360f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "progress_ring_sweep"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(size)) {
                val strokePx = strokeWidth.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
                val topLeft = Offset(inset, inset)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                if (animatedSweep > 0.5f) {
                    drawArc(
                        color = activeColor,
                        startAngle = -90f,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
            if (centerText != null) {
                Text(
                    text = centerText,
                    style = if (size >= 64.dp) {
                        MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMono,
                            fontFeatureSettings = "tnum"
                        )
                    } else {
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMono,
                            fontFeatureSettings = "tnum"
                        )
                    },
                    fontWeight = FontWeight.Bold,
                    color = centerTextColor,
                    maxLines = 1
                )
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Smooth rolling INR currency counter using tabular monospace numerals.
 */
@Composable
fun AnimatedCurrencyText(
    targetAmount: Double,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontWeight: FontWeight = FontWeight.Bold,
    maxLines: Int = 1
) {
    val safeTarget = targetAmount.coerceIn(0.0, 999_999_999.0).toFloat()
    val animatedValue by animateFloatAsState(
        targetValue = safeTarget,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "animated_currency"
    )
    Text(
        text = PayrollFormatters.formatInr(animatedValue.toDouble()),
        style = style.copy(
            fontFamily = JetBrainsMono,
            fontFeatureSettings = "tnum"
        ),
        fontWeight = fontWeight,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Smooth count-up integer display for KPI tiles and badges.
 */
@Composable
fun AnimatedIntText(
    targetValue: Int,
    modifier: Modifier = Modifier,
    suffix: String = "",
    style: TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontWeight: FontWeight = FontWeight.Bold
) {
    val animated by animateIntAsState(
        targetValue = targetValue.coerceAtLeast(0),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "animated_int"
    )
    Text(
        text = "$animated$suffix",
        style = style.copy(
            fontFamily = JetBrainsMono,
            fontFeatureSettings = "tnum"
        ),
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Calm steady dot with a slow 4-second breathing halo indicating live cloud sync connectivity.
 */
@Composable
fun PulsingStatusDot(
    color: Color,
    active: Boolean = true,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp
) {
    if (!active) {
        StatusDot(color = color, modifier = modifier, size = size)
        return
    }
    val transition = rememberInfiniteTransition(label = "sync_breath")
    val haloScale by transition.animateFloat(
        initialValue = 1.05f,
        targetValue = 1.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sync_breath_scale"
    )
    val haloAlpha by transition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sync_breath_alpha"
    )
    Box(
        modifier = modifier.size(size * 2f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .scale(haloScale)
                .alpha(haloAlpha)
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color)
        )
    }
}

data class PayrollTrendPoint(
    val monthKey: String,
    val shortLabel: String,
    val totalAmount: Double
)

/**
 * Zero-dependency Compose Canvas bar chart for 6-month payroll momentum.
 */
@Composable
fun PayrollTrendBarChart(
    points: List<PayrollTrendPoint>,
    selectedMonthKey: String,
    onSelectMonth: (PayrollTrendPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxVal = remember(points) { (points.maxOfOrNull { it.totalAmount } ?: 0.0).coerceAtLeast(1.0) }
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val growProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "trend_bar_grow"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEach { pt ->
                val isSelected = pt.monthKey == selectedMonthKey
                val ratio = ((pt.totalAmount / maxVal).toFloat()).coerceIn(0f, 1f)
                val barHeightFraction = if (pt.totalAmount > 0.0) (0.14f + 0.86f * ratio) * growProgress else 0.06f
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectMonth(pt) }
                        .padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .fillMaxHeight()
                        ) {
                            drawRoundRect(
                                color = trackColor,
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                            val h = (size.height * barHeightFraction).coerceAtLeast(4.dp.toPx())
                            drawRoundRect(
                                color = if (isSelected) activeColor else if (pt.totalAmount > 0) inactiveColor else trackColor,
                                topLeft = Offset(0f, size.height - h),
                                size = Size(size.width, h),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = pt.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

data class SiteShareBar(
    val label: String,
    val firmShort: String,
    val firmId: String,
    val value: Double,
    val valueText: String,
    val metaText: String
)

/**
 * Animated horizontal distribution bars for contract site headcount/spend share.
 */
@Composable
fun SiteBreakdownBars(
    items: List<SiteShareBar>,
    onSelect: (SiteShareBar) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxVal = remember(items) { (items.maxOfOrNull { it.value } ?: 0.0).coerceAtLeast(1.0) }
    val fillColors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        categoryToneColors(CategoryTone.INDIGO).first
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.take(5).forEachIndexed { idx, item ->
            val targetFraction = (item.value / maxVal).toFloat().coerceIn(0.06f, 1f)
            val animatedWidth by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = tween(durationMillis = 600, delayMillis = idx * 45, easing = FastOutSlowInEasing),
                label = "site_bar_fill_$idx"
            )
            val barColor = fillColors[idx % fillColors.size]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(item) }
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusDot(color = barColor, size = 7.dp)
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.metaText.isNotBlank()) {
                            Text(
                                text = item.metaText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = item.valueText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMono,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }
            }
        }
    }
}

/**
 * Compact 2-way segmented toggle for switching between Ledger Table and Card layouts.
 * Enforces 48.dp touch targets for both segments.
 */
@Composable
fun SegmentedViewToggle(
    isTableMode: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "view_toggle"
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ViewToggleSegment(
                icon = Icons.Rounded.TableRows,
                label = "Table",
                selected = isTableMode,
                onClick = { onToggle(true) },
                testTag = "${testTagPrefix}_table"
            )
            ViewToggleSegment(
                icon = Icons.Rounded.ViewAgenda,
                label = "Cards",
                selected = !isTableMode,
                onClick = { onToggle(false) },
                testTag = "${testTagPrefix}_cards"
            )
        }
    }
}

@Composable
private fun ViewToggleSegment(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
    val fgColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fgColor,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1
        )
    }
}

/**
 * 3-way segmented theme picker (System | Light | Dark) for Settings -> Appearance.
 */
@Composable
fun ThemeModePicker(
    currentMode: AppThemeMode,
    onSelectMode: (AppThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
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
                Column {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Crisp Emerald Fintech theme applied instantly",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val items = listOf(
                        Triple(AppThemeMode.SYSTEM, "System", Icons.Rounded.BrightnessAuto),
                        Triple(AppThemeMode.LIGHT, "Light", Icons.Rounded.LightMode),
                        Triple(AppThemeMode.DARK, "Dark", Icons.Rounded.DarkMode)
                    )
                    items.forEach { (mode, label, icon) ->
                        val selected = currentMode == mode
                        val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                        val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(bg)
                                .clickable(role = Role.RadioButton) { onSelectMode(mode) }
                                .testTag("theme_mode_${mode.name.lowercase()}"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Polished empty state with tinted ring badge and optional direct primary CTA.
 */
@Composable
fun CompactEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    tone: CategoryTone = CategoryTone.EMERALD,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    val (fg, bg) = categoryToneColors(tone)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(bg.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = bg,
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.22f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier)
                ) {
                    Text(text = actionLabel, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
