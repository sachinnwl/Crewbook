package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BusinessProfile
import com.example.data.model.PayrollFormatters
import com.example.ui.theme.JetBrainsMono
import com.example.util.BusinessTask
import com.example.util.OwnerReminderConfig
import com.example.util.OwnerReminderScheduler

/**
 * CrewBook v5.6 — Daily Business To-Do List & System-Level Sound Reminders Dialog.
 * Syncs live across Android and Desktop via `cb_gst_tasks`.
 */
@Composable
fun OwnerTasksDialog(
    tasks: List<BusinessTask>,
    config: OwnerReminderConfig,
    firms: List<BusinessProfile>,
    cycleLabel: String,
    smartAlerts: List<String>,
    onSaveTask: (BusinessTask) -> Unit,
    onToggleTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onSaveConfig: (OwnerReminderConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val today = remember { PayrollFormatters.todayIso() }
    var hasNotifPerm by remember { mutableStateOf(OwnerReminderScheduler.hasNotificationPermission(context)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPerm = granted
        if (granted) {
            OwnerReminderScheduler.scheduleAll(context, config, tasks)
            OwnerReminderScheduler.showNotificationNow(
                context,
                5699,
                "CrewBook Sound Alerts Ready",
                "You'll receive reminders on the 1st & 3rd for salary sheets (PF/ESIC) & CA GSTR-1, plus your 24th–23rd cycle dates.",
                "home",
                withSound = config.soundEnabled
            )
        }
    }

    var filterTab by remember { mutableStateOf("TODAY") } // TODAY | UPCOMING | DONE
    var showAddForm by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf(today) }
    var dueTime by remember { mutableStateOf("09:00") }
    var firmId by remember { mutableStateOf("") }
    var repeatMode by remember { mutableStateOf("NONE") }
    var highPriority by remember { mutableStateOf(false) }
    var taskSound by remember { mutableStateOf(true) }

    val filteredTasks = remember(tasks, filterTab, today) {
        when (filterTab) {
            "DONE" -> tasks.filter { it.completed }
            "UPCOMING" -> tasks.filter { !it.completed && it.dueDate > today }
            else -> tasks.filter { !it.completed && (it.dueDate.isBlank() || it.dueDate <= today) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .heightIn(max = 720.dp)
                .testTag("owner_tasks_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tasks & Sound Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Service cycle: $cycleLabel · Payout: 7th", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("owner_tasks_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Android 13+ notification permission banner
                    if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "Allow notifications so 1st, 3rd & 7th alerts ring with system sound.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    modifier = Modifier.testTag("grant_notif_perm_btn")
                                ) { Text("Allow") }
                            }
                        }
                    }

                    // Sound & Monthly Cycle Controls
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("System-Level Sound Alerts", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Rings on 1st, 3rd (PF/ESIC & CA), 5th, 7th, 11th, 15th, 20th & 23rd", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = config.soundEnabled,
                                    onCheckedChange = {
                                        val next = config.copy(soundEnabled = it)
                                        onSaveConfig(next)
                                        OwnerReminderScheduler.scheduleAll(context, next, tasks)
                                    },
                                    modifier = Modifier.testTag("toggle_sound_alerts")
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("24th–23rd Cycle & Consultant Reminders", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text("Auto-reminds on 1st & 3rd before 7th payout", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = config.cycleRemindersEnabled,
                                    onCheckedChange = {
                                        val next = config.copy(cycleRemindersEnabled = it)
                                        onSaveConfig(next)
                                        OwnerReminderScheduler.scheduleAll(context, next, tasks)
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        OwnerReminderScheduler.showNotificationNow(
                                            context,
                                            5698,
                                            "Test: 3rd Reminder — PF/ESIC & CA GSTR-1",
                                            "System sound works! Send salary sheet working to PF/ESIC consultant & invoices to CA.",
                                            "payroll_hub",
                                            withSound = config.soundEnabled
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("test_sound_alert_btn")
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Test Sound Notification")
                            }
                        }
                    }

                    // Smart Auto-Alerts
                    if (smartAlerts.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Smart Business Alerts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                smartAlerts.take(4).forEach { msg ->
                                    Text("• $msg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                        }
                    }

                    // Business To-Do Filter Tabs + Add toggle
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("TODAY" to "Today", "UPCOMING" to "Upcoming", "DONE" to "Done").forEach { (k, lbl) ->
                                FilterChip(
                                    selected = filterTab == k,
                                    onClick = { filterTab = k },
                                    label = { Text(lbl, maxLines = 1) }
                                )
                            }
                        }
                        IconButton(onClick = { showAddForm = !showAddForm }, modifier = Modifier.testTag("toggle_add_task_btn")) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add business task", tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    if (showAddForm) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    label = { Text("Task / reminder *") },
                                    placeholder = { Text("e.g. Call Everest accounts for PO copy") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("task_title_input")
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.weight(1.2f))
                                    OutlinedTextField(value = dueTime, onValueChange = { dueTime = it }, label = { Text("Time (HH:mm)") }, singleLine = true, modifier = Modifier.weight(0.8f))
                                }
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = firmId.isBlank(), onClick = { firmId = "" }, label = { Text("All / Personal") })
                                    firms.forEach { f ->
                                        FilterChip(selected = firmId == f.id, onClick = { firmId = f.id }, label = { Text(f.shortCode.ifBlank { f.companyName.take(8) }) })
                                    }
                                }
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("NONE" to "Once", "DAILY" to "Daily", "WEEKLY" to "Weekly", "MONTHLY_DAY" to "Monthly").forEach { (rm, lbl) ->
                                        FilterChip(selected = repeatMode == rm, onClick = { repeatMode = rm }, label = { Text(lbl) })
                                    }
                                    FilterChip(selected = highPriority, onClick = { highPriority = !highPriority }, label = { Text("High Priority") })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Sound alert", style = MaterialTheme.typography.bodySmall)
                                        Switch(checked = taskSound, onCheckedChange = { taskSound = it })
                                    }
                                    Button(
                                        onClick = {
                                            if (title.isNotBlank()) {
                                                onSaveTask(
                                                    BusinessTask(
                                                        title = title.trim(),
                                                        firmId = firmId,
                                                        dueDate = dueDate.ifBlank { today },
                                                        dueTime = dueTime.ifBlank { "09:00" },
                                                        repeatMode = repeatMode,
                                                        priority = if (highPriority) "HIGH" else "NORMAL",
                                                        soundEnabled = taskSound
                                                    )
                                                )
                                                title = ""
                                                showAddForm = false
                                            }
                                        },
                                        enabled = title.isNotBlank(),
                                        modifier = Modifier.testTag("save_task_btn")
                                    ) { Text("Save Task") }
                                }
                            }
                        }
                    }

                    if (filteredTasks.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (filterTab == "DONE") "No completed tasks yet." else "No tasks here — tap + to add a daily business reminder.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        filteredTasks.forEach { t ->
                            val firmLabel = firms.firstOrNull { it.id == t.firmId }?.shortCode?.ifBlank { "Firm" } ?: "All"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, if (t.priority == "HIGH" && !t.completed) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth().clickable { onToggleTask(t.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (t.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (t.completed) "Completed" else "Mark done",
                                        tint = if (t.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = t.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = if (t.completed) TextDecoration.LineThrough else null,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "${t.dueDate} ${t.dueTime}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text("· $firmLabel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            if (t.repeatMode != "NONE") {
                                                Icon(Icons.Rounded.Repeat, contentDescription = "Repeating", modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    IconButton(onClick = { onDeleteTask(t.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete task", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
