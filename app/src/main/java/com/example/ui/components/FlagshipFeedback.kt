package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Restrained, crisp tactile feedback wrapper aligned with flagship fintech apps.
 */
class CrewBookHaptics(private val feedback: HapticFeedback) {
    fun tap() = runCatching { feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun confirm() = runCatching { feedback.performHapticFeedback(HapticFeedbackType.LongPress) }
}

@Composable
fun rememberCrewBookHaptics(): CrewBookHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { CrewBookHaptics(haptic) }
}

/**
 * Global animated offline, sync-error, and recovery banner shown cleanly above screen content
 * only when needed — zero clutter during normal online operation.
 */
@Composable
fun GlobalSyncStatusBanner(
    isOnline: Boolean,
    errorMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var wasOffline by remember { mutableStateOf(!isOnline) }
    var showRecovered by remember { mutableStateOf(false) }

    LaunchedEffect(isOnline) {
        if (!isOnline) {
            wasOffline = true
            showRecovered = false
        } else if (wasOffline) {
            wasOffline = false
            showRecovered = true
            delay(2600L)
            showRecovered = false
        }
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val showBanner = !isOnline || !errorMessage.isNullOrBlank() || showRecovered

    AnimatedVisibility(
        visible = showBanner,
        enter = expandVertically(tween(220)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(200)) + fadeOut(tween(160)),
        modifier = modifier
    ) {
        val (bg, fg, icon, text) = when {
            !isOnline -> Quad(
                if (isDark) Color(0xFF3F2B0D) else Color(0xFFFEF3C7),
                if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
                Icons.Rounded.CloudOff,
                "Offline — changes are cached and sync automatically."
            )
            !errorMessage.isNullOrBlank() -> Quad(
                if (isDark) Color(0xFF421723) else Color(0xFFFFE4E6),
                if (isDark) Color(0xFFFDA4AF) else Color(0xFF9F1239),
                Icons.Rounded.ErrorOutline,
                errorMessage
            )
            else -> Quad(
                if (isDark) Color(0xFF0E3326) else Color(0xFFD1FAE5),
                if (isDark) Color(0xFF6EE7B7) else Color(0xFF065F46),
                Icons.Rounded.CheckCircle,
                "Back online — all changes synced live."
            )
        }

        Surface(
            color = bg,
            contentColor = fg,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("global_sync_status_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!errorMessage.isNullOrBlank() && onRetry != null) {
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("sync_banner_retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Retry",
                            tint = fg,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retry", color = fg, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/**
 * Polished Material 3 confirmation modal with tinted squircle icon badge,
 * optional impact detail card, and haptic feedback.
 */
@Composable
fun FlagshipConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirm",
    cancelLabel: String = "Cancel",
    detail: String? = null,
    isDanger: Boolean = false,
    icon: ImageVector? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberCrewBookHaptics()
    val tone = if (isDanger) CategoryTone.ROSE else CategoryTone.EMERALD
    val resolvedIcon = icon ?: if (isDanger) Icons.Rounded.WarningAmber else Icons.Rounded.Info

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        icon = {
            CategoryIconTile(
                icon = resolvedIcon,
                tone = tone,
                size = 46.dp,
                iconSize = 24.dp,
                cornerRadius = 14.dp
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!detail.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isDanger) Icons.Rounded.DeleteOutline else Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    haptics.confirm()
                    onConfirm()
                },
                colors = if (isDanger) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("flagship_confirm_button")
            ) {
                Text(confirmLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptics.tap()
                    onDismiss()
                },
                modifier = Modifier.testTag("flagship_cancel_button")
            ) {
                Text(cancelLabel)
            }
        }
    )
}

/**
 * Silky theme-aware shimmer brush for loading skeleton cards.
 */
@Composable
fun rememberShimmerBrush(): Brush {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val base = if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)
    val highlight = if (isDark) Color(0xFF334155) else Color(0xFFF1F5F9)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translate"
    )
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(translate, 0f),
        end = Offset(translate + 280f, 120f)
    )
}

@Composable
fun ShimmerCardSkeleton(
    modifier: Modifier = Modifier,
    heightDp: Int = 78
) {
    val brush = rememberShimmerBrush()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(brush)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.42f)
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
            }
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(brush)
            )
        }
    }
}

@Composable
fun ShimmerListSkeleton(
    count: Int = 4,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(count) {
            ShimmerCardSkeleton()
        }
    }
}
