package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultSites
import com.example.data.model.Employee
import com.example.data.model.SkillLevel
import com.example.ui.components.CompactFilterDropdown
import com.example.ui.components.FilterDropdownOption

private const val SHARED_SOURCE_TOKEN = "__SHARED__"

@Composable
internal fun CopyRateCardDialog(
    firms: List<BusinessProfile>,
    employees: List<Employee>,
    skillLevels: List<SkillLevel>,
    defaultTargetFirmId: String,
    defaultTargetSite: String,
    onDismiss: () -> Unit,
    onConfirmCopy: (cloned: List<SkillLevel>, targetFirmId: String, targetSite: String) -> Unit
) {
    val safeFirms = firms.ifEmpty { return }
    var srcFirmId by remember { mutableStateOf(defaultTargetFirmId.ifBlank { safeFirms.first().id }) }
    var srcSite by remember { mutableStateOf(SHARED_SOURCE_TOKEN) }
    var dstFirmId by remember { mutableStateOf(defaultTargetFirmId.ifBlank { safeFirms.first().id }) }
    val dstSites = remember(dstFirmId, safeFirms, employees) {
        val f = safeFirms.firstOrNull { it.id == dstFirmId }
        if (f != null) DefaultSites.sitesForFirm(f, employees).distinctBy { it.lowercase() }.sorted()
        else emptyList()
    }
    var dstSite by remember(dstSites) {
        mutableStateOf(
            defaultTargetSite.takeIf { dt -> dt.isNotBlank() && dstSites.any { it.equals(dt, true) } }
                ?: dstSites.firstOrNull().orEmpty()
        )
    }
    var overwriteMatching by remember { mutableStateOf(true) }

    val srcSites = remember(srcFirmId, safeFirms, employees) {
        val f = safeFirms.firstOrNull { it.id == srcFirmId }
        if (f != null) DefaultSites.sitesForFirm(f, employees).distinctBy { it.lowercase() }.sorted()
        else emptyList()
    }
    val firmOpts = remember(safeFirms) {
        safeFirms.map { FilterDropdownOption(it.id, it.shortCode.ifBlank { it.companyName.take(14) }, it.companyName) }
    }
    val srcSiteOpts = remember(srcSites) {
        listOf(FilterDropdownOption(SHARED_SOURCE_TOKEN, "Shared Defaults")) +
            srcSites.map { FilterDropdownOption(it, it) }
    }
    val dstSiteOpts = remember(dstSites) {
        dstSites.map { FilterDropdownOption(it, it) }
    }

    val sourceSkills = remember(skillLevels, srcFirmId, srcSite) {
        skillLevels.filter { sk ->
            if (srcSite == SHARED_SOURCE_TOKEN) {
                !sk.isSiteSpecific && (!sk.isFirmSpecific || sk.firmId == srcFirmId)
            } else {
                sk.isSiteSpecific &&
                    DefaultSites.canonicalSiteName(sk.siteLocation).equals(DefaultSites.canonicalSiteName(srcSite), ignoreCase = true) &&
                    (!sk.isFirmSpecific || sk.firmId == srcFirmId)
            }
        }
    }
    val existingAtDst = remember(skillLevels, dstFirmId, dstSite) {
        skillLevels.filter { sk ->
            sk.firmId == dstFirmId &&
                DefaultSites.canonicalSiteName(sk.siteLocation).equals(DefaultSites.canonicalSiteName(dstSite), ignoreCase = true)
        }
    }
    val normKey: (String) -> String = { it.lowercase().replace(Regex("[^a-z0-9]"), "") }
    val existingKeys = remember(existingAtDst) { existingAtDst.map { normKey(it.name) }.toSet() }
    val sameScope = srcFirmId == dstFirmId && srcSite != SHARED_SOURCE_TOKEN && srcSite.equals(dstSite, ignoreCase = true)
    val overwriteCount = sourceSkills.count { existingKeys.contains(normKey(it.name)) }
    val newCount = sourceSkills.size - overwriteCount
    val canCopy = dstSite.isNotBlank() && !sameScope && sourceSkills.isNotEmpty() && (overwriteMatching || newCount > 0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Copy Rate Card", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Clone all skill tiers and 7-part Compliance breakups from one site to another.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactFilterDropdown(
                        label = "Source Firm",
                        selectedValue = srcFirmId,
                        options = firmOpts,
                        onSelect = { srcFirmId = it; srcSite = SHARED_SOURCE_TOKEN },
                        modifier = Modifier.weight(1f),
                        testTag = "copy_src_firm"
                    )
                    CompactFilterDropdown(
                        label = "Source Site",
                        selectedValue = srcSite,
                        options = srcSiteOpts,
                        onSelect = { srcSite = it },
                        modifier = Modifier.weight(1f),
                        testTag = "copy_src_site"
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactFilterDropdown(
                        label = "Target Firm",
                        selectedValue = dstFirmId,
                        options = firmOpts,
                        onSelect = { dstFirmId = it },
                        modifier = Modifier.weight(1f),
                        testTag = "copy_dst_firm"
                    )
                    CompactFilterDropdown(
                        label = "Target Site",
                        selectedValue = dstSite.ifBlank { "No Sites" },
                        options = dstSiteOpts.ifEmpty { listOf(FilterDropdownOption("", "No Sites")) },
                        onSelect = { dstSite = it },
                        modifier = Modifier.weight(1f),
                        testTag = "copy_dst_site"
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = overwriteMatching,
                        onCheckedChange = { overwriteMatching = it },
                        modifier = Modifier.testTag("copy_overwrite_checkbox")
                    )
                    Text(
                        "Overwrite matching tier names at target",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            dstSite.isBlank() -> "Add a site in Firms & Settings first."
                            sameScope -> "Source and target cannot be the same site."
                            sourceSkills.isEmpty() -> "No tiers found in the selected source."
                            else -> "Ready: ${sourceSkills.size} tier(s) → $dstSite ($newCount new${if (overwriteCount > 0) ", ${if (overwriteMatching) "overwrite" else "skip"} $overwriteCount" else ""})."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canCopy,
                onClick = {
                    val byKey = existingAtDst.associateBy { normKey(it.name) }
                    val canonDst = DefaultSites.canonicalSiteName(dstSite)
                    val cloned = sourceSkills.mapNotNull { src ->
                        val k = normKey(src.name)
                        val hit = byKey[k]
                        if (hit != null && !overwriteMatching) return@mapNotNull null
                        val slug = listOf(dstFirmId, canonDst, k)
                            .map { it.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') }
                            .filter { it.isNotBlank() }
                            .joinToString("_")
                        src.copy(
                            id = hit?.id ?: slug,
                            firmId = dstFirmId,
                            siteLocation = canonDst
                        )
                    }
                    onConfirmCopy(cloned, dstFirmId, canonDst)
                },
                modifier = Modifier.testTag("copy_rate_card_confirm")
            ) {
                Text("Copy Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
