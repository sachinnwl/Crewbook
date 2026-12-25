package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.data.model.DefaultSites

/**
 * Typo-proof Site Selector dropdown scoped to the active firm's canonical Title Case sites.
 * Includes an explicit "+ Add New Site..." action that auto-formats new names to Title Case.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteDropdownField(
    label: String = "Contract Site",
    selectedSite: String,
    availableSites: List<String>,
    onSiteSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    includeAllOption: Boolean = false,
    allOptionLabel: String = "All Sites",
    allowAddNew: Boolean = true,
    onAddNewSite: ((String) -> Unit)? = null,
    placeholder: String = "Select site",
    enabled: Boolean = true,
    supportingText: String? = null,
    testTag: String = "site_dropdown_field"
) {
    var expanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newSiteInput by remember { mutableStateOf("") }

    val normalizedSites = remember(availableSites, selectedSite) {
        val list = mutableListOf<String>()
        availableSites.forEach { raw ->
            val c = DefaultSites.canonicalSiteName(raw)
            if (c.isNotEmpty()) list.add(c)
        }
        val cleanSelected = if (selectedSite == DefaultSites.ALL_SITES) "" else DefaultSites.canonicalSiteName(selectedSite)
        if (cleanSelected.isNotEmpty()) list.add(cleanSelected)
        list.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
    }

    val displayValue = when {
        includeAllOption && (selectedSite.isBlank() || selectedSite == DefaultSites.ALL_SITES) -> allOptionLabel
        selectedSite.isBlank() -> ""
        else -> DefaultSites.canonicalSiteName(selectedSite)
    }

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = displayValue,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            supportingText = supportingText?.let { msg -> { Text(msg) } },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .testTag(testTag)
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            if (includeAllOption) {
                DropdownMenuItem(
                    text = { Text(allOptionLabel, fontWeight = FontWeight.Medium) },
                    onClick = {
                        onSiteSelected(DefaultSites.ALL_SITES)
                        expanded = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            if (normalizedSites.isEmpty() && !includeAllOption) {
                DropdownMenuItem(
                    text = {
                        Text(
                            "No sites yet — add one below",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    enabled = false,
                    onClick = {}
                )
            }
            normalizedSites.forEach { site ->
                val isSelected = displayValue.equals(site, ignoreCase = true)
                DropdownMenuItem(
                    text = {
                        Text(
                            text = site,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onSiteSelected(site)
                        expanded = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            if (allowAddNew) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AddLocationAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "+ Add New Site…",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        newSiteInput = ""
                        showAddDialog = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_add_new")
                )
            }
        }
    }

    if (showAddDialog) {
        val preview = DefaultSites.canonicalSiteName(newSiteInput)
        val duplicateMatch = normalizedSites.firstOrNull { it.equals(preview, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.AddLocationAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Add New Site", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Site names are automatically formatted in Title Case so duplicates like EVEREST / everest never occur.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newSiteInput,
                        onValueChange = { newSiteInput = it },
                        label = { Text("Site Name") },
                        placeholder = { Text("e.g. Everest") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        supportingText = {
                            if (preview.isNotEmpty()) {
                                Text(
                                    if (duplicateMatch != null) "Already exists — will select \"$duplicateMatch\""
                                    else "Will be saved as: $preview"
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_new_site_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalSite = duplicateMatch ?: preview
                        if (finalSite.isNotEmpty()) {
                            if (duplicateMatch == null) {
                                onAddNewSite?.invoke(finalSite)
                            }
                            onSiteSelected(finalSite)
                        }
                        showAddDialog = false
                    },
                    enabled = preview.isNotEmpty(),
                    modifier = Modifier.testTag("add_new_site_confirm")
                ) {
                    Text(if (duplicateMatch != null) "Use Existing" else "Add & Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
