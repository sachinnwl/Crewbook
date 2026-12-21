package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.Employee
import com.example.ui.theme.JetBrainsMono
import com.example.util.EmployeeShareExporter
import com.example.util.EmployeeShareField
import com.example.util.EmployeeShareOptions
import com.example.util.EmployeeSharePreset
import com.example.util.XlsxEngine
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EmployeeShareSheet(
    employees: List<Employee>,
    firms: List<BusinessProfile>,
    title: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val firmsById = remember(firms) { firms.associateBy { it.id } }

    var options by remember { mutableStateOf(EmployeeShareOptions()) }
    var showCustomFields by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf<String?>(null) }

    val resolvedTitle = remember(title, employees) {
        title?.takeIf { it.isNotBlank() }
            ?: if (employees.size == 1) "${employees.first().fullName} Details"
            else "Employee Roster (${employees.size})"
    }
    val previewText = remember(employees, options, resolvedTitle) {
        val sample = if (employees.size > 2) employees.take(2) else employees
        val formatted = EmployeeShareExporter.formatShareText(sample, options, resolvedTitle)
        if (employees.size > 2) "$formatted\n\n... +${employees.size - 2} more employees" else formatted
    }

    ModalBottomSheet(
        onDismissRequest = { if (busyLabel == null) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Share Employee Details",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (employees.size == 1) {
                            "${employees.first().fullName} • ${employees.first().siteLocation.ifBlank { "No Site" }}"
                        } else {
                            "${employees.size} employees selected • ${options.activeFields.size} fields included"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            // Presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Quick Presets",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EmployeeSharePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = options.preset == preset,
                            onClick = {
                                options = options.withPreset(preset)
                                if (preset == EmployeeSharePreset.CUSTOM) showCustomFields = true
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("share_preset_${preset.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = options.preset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Privacy Toggles
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mask Aadhaar, PAN & Bank A/C",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Turn off only when full numbers are requested",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = options.maskSensitiveIds,
                            onCheckedChange = { options = options.copy(maskSensitiveIds = it) },
                            modifier = Modifier.testTag("share_mask_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Include Daily Wage Rates",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Kept off by default for external client sharing",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = options.includeRates,
                            onCheckedChange = { checked ->
                                val updatedFields = if (checked) {
                                    options.fields + EmployeeShareField.ACTUAL_RATE + EmployeeShareField.COMP_RATE
                                } else {
                                    options.fields - EmployeeShareField.ACTUAL_RATE - EmployeeShareField.COMP_RATE
                                }
                                options = options.copy(
                                    includeRates = checked,
                                    fields = updatedFields
                                )
                            },
                            modifier = Modifier.testTag("share_rates_switch")
                        )
                    }
                }
            }

            // Expandable Customize Fields
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCustomFields = !showCustomFields }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Customize Fields (${options.activeFields.size} selected)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = if (showCustomFields) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle custom fields"
                        )
                    }
                    AnimatedVisibility(visible = showCustomFields) {
                        FlowRow(
                            modifier = Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            EmployeeShareField.entries
                                .filter { !it.isRate || options.includeRates }
                                .forEach { field ->
                                    val selected = field in options.fields
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            val next = if (selected) options.fields - field else options.fields + field
                                            if (next.isNotEmpty()) {
                                                options = options.copy(
                                                    preset = EmployeeSharePreset.CUSTOM,
                                                    fields = next
                                                )
                                            }
                                        },
                                        label = { Text(field.label, maxLines = 1) }
                                    )
                                }
                        }
                    }
                }
            }

            // Live Text Preview
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Format Action Buttons
            if (busyLabel != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(busyLabel.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Text(
                text = "Choose Format",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val text = EmployeeShareExporter.formatShareText(employees, options, resolvedTitle)
                        EmployeeShareExporter.shareText(context, text, resolvedTitle)
                    },
                    enabled = busyLabel == null,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_as_text_button")
                ) {
                    Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WhatsApp / Text", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val text = EmployeeShareExporter.formatShareText(employees, options, resolvedTitle)
                        EmployeeShareExporter.copyText(context, resolvedTitle, text)
                    },
                    enabled = busyLabel == null,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_copy_text_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Text", maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareFormatTile(
                    icon = Icons.Rounded.PictureAsPdf,
                    label = if (employees.size == 1) "PDF Profile" else "PDF List",
                    enabled = busyLabel == null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_as_pdf_button"),
                    onClick = {
                        scope.launch {
                            busyLabel = "Building PDF..."
                            val res = EmployeeShareExporter.exportProfileOrRosterPdf(
                                context = context,
                                employees = employees,
                                options = options,
                                firmsById = firmsById,
                                title = resolvedTitle
                            )
                            busyLabel = null
                            res.fold(
                                onSuccess = { file ->
                                    EmployeeShareExporter.shareFile(context, file, "application/pdf", resolvedTitle)
                                },
                                onFailure = {
                                    Toast.makeText(context, it.message ?: "Failed to create PDF", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                )
                ShareFormatTile(
                    icon = Icons.Rounded.GridOn,
                    label = "Excel (.xlsx)",
                    enabled = busyLabel == null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_as_xlsx_button"),
                    onClick = {
                        scope.launch {
                            busyLabel = "Building Excel..."
                            val res = EmployeeShareExporter.exportXlsx(
                                context = context,
                                employees = employees,
                                options = options,
                                title = resolvedTitle,
                                baseName = resolvedTitle
                            )
                            busyLabel = null
                            res.fold(
                                onSuccess = { file ->
                                    EmployeeShareExporter.shareFile(context, file, XlsxEngine.MIME_XLSX, resolvedTitle)
                                },
                                onFailure = {
                                    Toast.makeText(context, it.message ?: "Failed to create Excel", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareFormatTile(
                    icon = Icons.Rounded.TableChart,
                    label = "CSV (.csv)",
                    enabled = busyLabel == null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_as_csv_button"),
                    onClick = {
                        scope.launch {
                            busyLabel = "Building CSV..."
                            val res = EmployeeShareExporter.exportCsv(
                                context = context,
                                employees = employees,
                                options = options,
                                baseName = resolvedTitle
                            )
                            busyLabel = null
                            res.fold(
                                onSuccess = { file ->
                                    EmployeeShareExporter.shareFile(context, file, "text/csv", resolvedTitle)
                                },
                                onFailure = {
                                    Toast.makeText(context, it.message ?: "Failed to create CSV", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                )
                ShareFormatTile(
                    icon = Icons.Rounded.Badge,
                    label = if (employees.size == 1) "ID Card PDF" else "ID Cards PDF",
                    enabled = busyLabel == null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_as_idcard_button"),
                    onClick = {
                        scope.launch {
                            busyLabel = "Building ID Card PDF..."
                            val res = EmployeeShareExporter.exportIdCardsPdf(
                                context = context,
                                employees = employees,
                                firmsById = firmsById
                            )
                            busyLabel = null
                            res.fold(
                                onSuccess = { file ->
                                    EmployeeShareExporter.shareFile(context, file, "application/pdf", "$resolvedTitle ID Cards")
                                },
                                onFailure = {
                                    Toast.makeText(context, it.message ?: "Failed to create ID Card PDF", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ShareFormatTile(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (enabled) 0.72f else 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
