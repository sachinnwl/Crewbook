package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.KycOcrEngine
import com.example.util.KycOcrResult

/**
 * Editable confirmation dialog shown after private on-device OCR extraction.
 * Every extracted field can be reviewed, edited, or unchecked before applying.
 */
@Composable
fun KycOcrReviewDialog(
    result: KycOcrResult,
    currentValues: Map<String, String>,
    onDismiss: () -> Unit,
    onApply: (Map<String, String>) -> Unit
) {
    val editableValues = remember(result) {
        mutableStateMapOf<String, String>().apply {
            result.fields.forEach { (k, v) -> put(k, v) }
        }
    }
    val checkedFields = remember(result) {
        mutableStateMapOf<String, Boolean>().apply {
            result.fields.forEach { (k, v) ->
                val cur = currentValues[k].orEmpty().trim()
                val same = cur.isNotEmpty() && cur.equals(v.trim(), ignoreCase = true)
                put(k, !same && v.isNotBlank())
            }
        }
    }
    var showRawText by remember { mutableStateOf(false) }

    val orderedMeta = remember(result) {
        KycOcrEngine.FIELD_META.filter { result.fields.containsKey(it.key) }
    }
    val checkedCount = checkedFields.values.count { it }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("ocr_review_dialog"),
        icon = {
            Icon(
                Icons.Rounded.DocumentScanner,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Review ${result.docType.label} Scan",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Private on-device scan",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Scanned privately on your phone — photo never leaves your device. Check & edit before applying.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                if (orderedMeta.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No clear KYC fields were detected. Try a brighter, flat, straight-on photo of the card or passbook.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    orderedMeta.forEach { meta ->
                        val valText = editableValues[meta.key].orEmpty()
                        val curText = currentValues[meta.key].orEmpty().trim()
                        val badge = when {
                            curText.isEmpty() -> "NEW"
                            curText.equals(valText.trim(), ignoreCase = true) -> "SAME"
                            else -> "UPDATE"
                        }
                        val badgeBg = when (badge) {
                            "NEW" -> MaterialTheme.colorScheme.primaryContainer
                            "UPDATE" -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val badgeFg = when (badge) {
                            "NEW" -> MaterialTheme.colorScheme.onPrimaryContainer
                            "UPDATE" -> MaterialTheme.colorScheme.onSecondaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Checkbox(
                                        checked = checkedFields[meta.key] == true,
                                        onCheckedChange = { checkedFields[meta.key] = it },
                                        modifier = Modifier.testTag("ocr_check_${meta.key}")
                                    )
                                    Text(
                                        text = meta.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = badgeBg
                                    ) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (curText.isNotEmpty() && badge == "UPDATE") {
                                    Text(
                                        text = "Current: $curText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 12.dp)
                                    )
                                }
                                OutlinedTextField(
                                    value = valText,
                                    onValueChange = { next ->
                                        editableValues[meta.key] = next
                                        if (next.isNotBlank()) checkedFields[meta.key] = true
                                    },
                                    singleLine = !meta.isAddress,
                                    maxLines = if (meta.isAddress) 3 else 1,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp)
                                        .testTag("ocr_input_${meta.key}")
                                )
                            }
                        }
                    }
                }

                if (result.rawText.isNotBlank()) {
                    TextButton(
                        onClick = { showRawText = !showRawText },
                        modifier = Modifier.testTag("ocr_toggle_raw_text")
                    ) {
                        Text(if (showRawText) "Hide Raw OCR Text" else "View Raw OCR Text")
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            if (showRawText) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    AnimatedVisibility(visible = showRawText) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = result.rawText,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("ocr_cancel_button")
            ) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val selected = linkedMapOf<String, String>()
                    checkedFields.forEach { (k, isOn) ->
                        if (isOn) {
                            val v = editableValues[k].orEmpty().trim()
                            if (v.isNotEmpty()) selected[k] = v
                        }
                    }
                    onApply(selected)
                },
                enabled = checkedCount > 0,
                modifier = Modifier.testTag("ocr_apply_button")
            ) {
                Text("Apply $checkedCount Field${if (checkedCount == 1) "" else "s"}")
            }
        }
    )
}
