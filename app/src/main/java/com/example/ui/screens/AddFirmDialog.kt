package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.BusinessProfile
import com.example.data.model.DefaultSites
import com.example.data.model.GstFirmBusinessType
import com.example.data.model.GstFirmSettings
import com.example.util.GstTaxEngine
import java.util.Locale
import java.util.UUID

/**
 * Generates a clean, collision-free Firestore document ID for a newly added firm.
 * Avoids matching legacy `utility`/`vedant` canonical aliases so every added firm
 * stays completely independent.
 */
fun generateUniqueFirmId(companyName: String, existingIds: Set<String>): String {
    val slug = companyName.trim().lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(18)
        .ifBlank { "company" }
    val rand = UUID.randomUUID().toString().replace("-", "").take(4)
    var candidate = "firm_${slug}_$rand"
    var suffix = 2
    while (candidate in existingIds || candidate == "utility_engineering" || candidate == "vedant_engineering") {
        candidate = "firm_${slug}_${rand}_$suffix"
        suffix++
    }
    return candidate
}

private fun suggestShortCode(companyName: String): String {
    val words = companyName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return ""
    return if (words.size == 1) words[0].take(4).uppercase(Locale.US)
    else words.take(4).joinToString("") { it.first().uppercase() }
}

@Composable
fun AddFirmDialog(
    existingFirmIds: Set<String>,
    isBusy: Boolean = false,
    onDismiss: () -> Unit,
    onCreateFirm: (BusinessProfile, GstFirmSettings) -> Unit
) {
    var companyName by remember { mutableStateOf("") }
    var shortCode by remember { mutableStateOf("") }
    var shortCodeTouched by remember { mutableStateOf(false) }
    var businessType by remember { mutableStateOf(GstFirmBusinessType.TRADER) }
    var gstin by remember { mutableStateOf("") }
    var pan by remember { mutableStateOf("") }
    var panTouched by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var sitesCsv by remember { mutableStateOf("") }
    var bankAccountName by remember { mutableStateOf("") }
    var bankName by remember { mutableStateOf("") }
    var bankAccountNo by remember { mutableStateOf("") }
    var bankAccountType by remember { mutableStateOf("CURRENT") }
    var bankIfsc by remember { mutableStateOf("") }
    var upiId by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 660.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Add New Firm", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Each firm keeps completely isolated invoices, parties, items, stock, payments, and books.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    GstFirmBusinessType.entries.forEach { t ->
                        FilterChip(
                            selected = businessType == t,
                            onClick = { businessType = t },
                            label = {
                                Text(
                                    if (t == GstFirmBusinessType.TRADER) "Trader / Stock" else "Service Provider",
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("add_firm_type_${t.name.lowercase()}")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = companyName,
                        onValueChange = {
                            companyName = it
                            errorMsg = null
                            if (!shortCodeTouched) shortCode = suggestShortCode(it)
                        },
                        label = { Text("Firm Name *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.weight(0.7f).testTag("add_firm_name_input")
                    )
                    OutlinedTextField(
                        value = shortCode,
                        onValueChange = { shortCode = it.uppercase().take(8); shortCodeTouched = true },
                        label = { Text("Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(0.3f).testTag("add_firm_code_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gstin,
                        onValueChange = { raw ->
                            val clean = raw.uppercase().take(15)
                            gstin = clean
                            if (!panTouched) {
                                pan = GstTaxEngine.derivePanFromGstin(clean)
                            }
                        },
                        label = { Text("GSTIN (Optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(1f).testTag("add_firm_gstin_input")
                    )
                    OutlinedTextField(
                        value = pan,
                        onValueChange = { pan = it.uppercase().take(10); panTouched = true },
                        label = { Text("PAN") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(0.75f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.take(20) },
                        label = { Text("Phone") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.take(120) },
                        label = { Text("Email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(250) },
                    label = { Text("Registered / Office Address") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = sitesCsv,
                    onValueChange = { sitesCsv = it.take(300) },
                    label = { Text("Initial Site(s) (comma-separated, opt)") },
                    placeholder = { Text("Main Warehouse, Nashik") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Bank Details for Invoice PDF (Optional)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = bankAccountName,
                    onValueChange = { bankAccountName = it },
                    label = { Text("A/C Name (defaults to Firm Name)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("Bank Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bankAccountNo,
                        onValueChange = { bankAccountNo = it },
                        label = { Text("A/C No.") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = bankIfsc,
                        onValueChange = { bankIfsc = it.uppercase().take(15) },
                        label = { Text("IFSC") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("CURRENT", "SAVINGS").forEach { kind ->
                        FilterChip(
                            selected = bankAccountType == kind,
                            onClick = { bankAccountType = kind },
                            label = { Text(kind) }
                        )
                    }
                    OutlinedTextField(
                        value = upiId,
                        onValueChange = { upiId = it },
                        label = { Text("UPI ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            val cleanName = companyName.trim()
                            if (cleanName.isEmpty()) {
                                errorMsg = "Please enter the firm name."
                                return@Button
                            }
                            val newId = generateUniqueFirmId(cleanName, existingFirmIds)
                            val cleanGstin = gstin.trim().uppercase(Locale.US)
                            val cleanPan = pan.trim().uppercase(Locale.US).ifBlank { GstTaxEngine.derivePanFromGstin(cleanGstin) }
                            val profile = BusinessProfile(
                                id = newId,
                                companyName = cleanName,
                                shortCode = shortCode.trim().uppercase(Locale.US).ifBlank { suggestShortCode(cleanName) },
                                phone = phone.trim(),
                                email = email.trim(),
                                address = address.trim(),
                                gstNumber = cleanGstin,
                                panNumber = cleanPan,
                                sitesCsv = DefaultSites.toCsv(DefaultSites.parseCsv(sitesCsv))
                            )
                            val settings = GstFirmSettings(
                                firmId = newId,
                                businessType = businessType,
                                stateCode = GstTaxEngine.inferStateCodeFromGstin(cleanGstin, "27"),
                                pdfTemplate = "executive",
                                invoiceTheme = "warm_stone",
                                bankAccountName = bankAccountName.trim().ifBlank { cleanName },
                                bankName = bankName.trim(),
                                bankAccountNumber = bankAccountNo.trim(),
                                bankAccountType = bankAccountType,
                                bankIfsc = bankIfsc.trim().uppercase(Locale.US),
                                upiId = upiId.trim(),
                                signatureLabel = "AUTHORIZED SIGNATORY"
                            )
                            onCreateFirm(profile, settings)
                        },
                        modifier = Modifier.weight(1.2f).testTag("add_firm_create_btn")
                    ) { Text("Create Firm") }
                }
            }
        }
    }
}
