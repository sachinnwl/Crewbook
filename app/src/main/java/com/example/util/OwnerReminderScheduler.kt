package com.example.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.Calendar

/**
 * CrewBook v5.6 — Android system-level sound notification scheduler.
 *
 * Uses Doze-safe inexact AlarmManager alarms (`setAndAllowWhileIdle`) with zero restricted
 * `SCHEDULE_EXACT_ALARM` permission. Plays the device's default notification sound on an
 * IMPORTANCE_HIGH channel with vibration and tap-to-open navigation.
 */
object OwnerReminderScheduler {

    const val CHANNEL_ID_SOUND = "crewbook_owner_reminders_sound"
    const val CHANNEL_ID_DIGEST = "crewbook_owner_digest"
    const val EXTRA_TITLE = "cb_rem_title"
    const val EXTRA_BODY = "cb_rem_body"
    const val EXTRA_NOTIF_ID = "cb_rem_id"
    const val EXTRA_ROUTE = "cb_rem_route"
    const val EXTRA_SOUND = "cb_rem_sound"
    const val EXTRA_RESCHEDULE_MONTHLY = "cb_rem_monthly_day"
    const val EXTRA_HOUR = "cb_rem_hour"
    const val EXTRA_MINUTE = "cb_rem_minute"

    private const val PREFS_NAME = "cb_reminder_prefs"
    private const val KEY_SOUND = "sound_enabled"
    private const val KEY_CYCLE = "cycle_enabled"
    private const val KEY_DIGEST = "digest_enabled"

    data class MonthlyAlarmSpec(
        val id: Int,
        val dayOfMonth: Int,
        val hour: Int,
        val minute: Int,
        val title: String,
        val body: String,
        val route: String
    )

    val MONTHLY_SPECS: List<MonthlyAlarmSpec> = listOf(
        MonthlyAlarmSpec(
            id = 5601,
            dayOfMonth = 1,
            hour = 9,
            minute = 0,
            title = "1st: Salary Sheet & Consultant Handoff",
            body = "Finalize 24th–23rd cycle salary sheets, send to PF/ESIC consultant, and share invoices to CA for GSTR-1.",
            route = "payroll_hub"
        ),
        MonthlyAlarmSpec(
            id = 5603,
            dayOfMonth = 3,
            hour = 9,
            minute = 0,
            title = "3rd: Final Reminder — PF/ESIC & CA GSTR-1",
            body = "Share salary working with PF/ESIC consultant & invoices with CA today so payments clear before the 7th.",
            route = "payroll_hub"
        ),
        MonthlyAlarmSpec(
            id = 5605,
            dayOfMonth = 5,
            hour = 10,
            minute = 0,
            title = "5th: Confirm Client Payments",
            body = "Check client receipts for service bills before the 7th employee salary payout.",
            route = "billing_hub"
        ),
        MonthlyAlarmSpec(
            id = 5607,
            dayOfMonth = 7,
            hour = 9,
            minute = 0,
            title = "7th: Employee Salary Payout Day",
            body = "Disburse monthly salaries and mark slips as Paid in Payroll Hub.",
            route = "payroll_hub"
        ),
        MonthlyAlarmSpec(
            id = 5611,
            dayOfMonth = 11,
            hour = 9,
            minute = 30,
            title = "11th: GSTR-1 Return Due",
            body = "Confirm GSTR-1 outward invoices are filed by your CA today.",
            route = "billing_hub"
        ),
        MonthlyAlarmSpec(
            id = 5615,
            dayOfMonth = 15,
            hour = 9,
            minute = 30,
            title = "15th: EPF & ESIC Monthly Challans Due",
            body = "Verify and pay monthly EPF ECR and ESIC contribution challans.",
            route = "compliance_hub"
        ),
        MonthlyAlarmSpec(
            id = 5620,
            dayOfMonth = 20,
            hour = 9,
            minute = 30,
            title = "20th: GSTR-3B & ITC Filing Due",
            body = "Review Purchase ITC reconciliation and confirm GSTR-3B filing.",
            route = "billing_hub"
        ),
        MonthlyAlarmSpec(
            id = 5623,
            dayOfMonth = 23,
            hour = 18,
            minute = 0,
            title = "23rd: Billing Cycle Closes Today",
            body = "24th–23rd service firm cycle ends today. Close attendance/OT and start client bill drafting.",
            route = "billing_hub"
        )
    )

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val soundChannel = NotificationChannel(
            CHANNEL_ID_SOUND,
            "CrewBook Reminders (Sound)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "System-sound reminders for 24th–23rd billing cycle, 1st/3rd consultant handoff, 7th salary payout, and tasks."
            enableVibration(true)
            setSound(soundUri, audioAttrs)
        }
        val digestChannel = NotificationChannel(
            CHANNEL_ID_DIGEST,
            "Daily Morning Briefing",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Gentle morning summary of today's tasks and due dates across all firms."
        }
        nm.createNotificationChannel(soundChannel)
        nm.createNotificationChannel(digestChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun showNotificationNow(
        context: Context,
        id: Int,
        title: String,
        body: String,
        routeHint: String = "home",
        withSound: Boolean = true
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ROUTE, routeHint)
        }
        val pendingOpen = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val channelId = if (withSound) CHANNEL_ID_SOUND else CHANNEL_ID_DIGEST
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (withSound) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
        if (withSound) {
            builder.setSound(soundUri)
            builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }
    }

    fun scheduleAll(context: Context, config: OwnerReminderConfig, tasks: List<BusinessTask>) {
        ensureChannels(context)
        // Persist toggle prefs for BOOT_COMPLETED rescheduling
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_SOUND, config.soundEnabled)
            .putBoolean(KEY_CYCLE, config.cycleRemindersEnabled)
            .putBoolean(KEY_DIGEST, config.morningDigestEnabled)
            .apply()

        val am = context.getSystemService(AlarmManager::class.java) ?: return
        MONTHLY_SPECS.forEach { spec ->
            if (config.cycleRemindersEnabled) {
                scheduleMonthlySpec(context, am, spec, config.soundEnabled)
            } else {
                cancelAlarm(context, am, spec.id)
            }
        }
        // Schedule active custom tasks with sound
        tasks.filter { !it.completed && it.dueDate.isNotBlank() }.take(25).forEach { task ->
            val reqId = 8000 + (task.id.hashCode() and 0x0FFF)
            val triggerMs = parseTaskTriggerMs(task.dueDate, task.dueTime)
            if (triggerMs > System.currentTimeMillis() + 5_000L) {
                val intent = Intent(context, OwnerReminderReceiver::class.java).apply {
                    putExtra(EXTRA_NOTIF_ID, reqId)
                    putExtra(EXTRA_TITLE, "Task: ${task.title}")
                    putExtra(EXTRA_BODY, task.notes.ifBlank { "Scheduled reminder from your CrewBook business to-do list." })
                    putExtra(EXTRA_ROUTE, "tasks")
                    putExtra(EXTRA_SOUND, config.soundEnabled && task.soundEnabled)
                }
                val pi = PendingIntent.getBroadcast(
                    context, reqId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setDozeSafeAlarm(am, triggerMs, pi)
            }
        }
    }

    fun rescheduleMonthlyFromPrefs(context: Context) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sound = sp.getBoolean(KEY_SOUND, true)
        val cycle = sp.getBoolean(KEY_CYCLE, true)
        if (!cycle) return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        ensureChannels(context)
        MONTHLY_SPECS.forEach { scheduleMonthlySpec(context, am, it, sound) }
    }

    fun scheduleMonthlySpec(context: Context, am: AlarmManager, spec: MonthlyAlarmSpec, withSound: Boolean) {
        val triggerMs = nextMonthlyTriggerMs(spec.dayOfMonth, spec.hour, spec.minute)
        val intent = Intent(context, OwnerReminderReceiver::class.java).apply {
            putExtra(EXTRA_NOTIF_ID, spec.id)
            putExtra(EXTRA_TITLE, spec.title)
            putExtra(EXTRA_BODY, spec.body)
            putExtra(EXTRA_ROUTE, spec.route)
            putExtra(EXTRA_SOUND, withSound)
            putExtra(EXTRA_RESCHEDULE_MONTHLY, spec.dayOfMonth)
            putExtra(EXTRA_HOUR, spec.hour)
            putExtra(EXTRA_MINUTE, spec.minute)
        }
        val pi = PendingIntent.getBroadcast(
            context, spec.id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setDozeSafeAlarm(am, triggerMs, pi)
    }

    private fun cancelAlarm(context: Context, am: AlarmManager, reqId: Int) {
        val intent = Intent(context, OwnerReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context, reqId, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) am.cancel(pi)
    }

    private fun setDozeSafeAlarm(am: AlarmManager, triggerMs: Long, pi: PendingIntent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        }
    }

    fun nextMonthlyTriggerMs(dayOfMonth: Int, hour: Int, minute: Int, nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val maxDayThisMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceAtMost(maxDayThisMonth))
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= nowMs + 60_000L) {
            cal.add(Calendar.MONTH, 1)
            val maxNext = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceAtMost(maxNext))
        }
        return cal.timeInMillis
    }

    private fun parseTaskTriggerMs(dueDateIso: String, dueTimeHhMm: String): Long {
        val dParts = dueDateIso.trim().split("-")
        val tParts = dueTimeHhMm.trim().split(":")
        if (dParts.size != 3) return 0L
        val y = dParts[0].toIntOrNull() ?: return 0L
        val m = (dParts[1].toIntOrNull() ?: return 0L) - 1
        val d = dParts[2].toIntOrNull() ?: return 0L
        val hh = tParts.getOrNull(0)?.toIntOrNull() ?: 9
        val mm = tParts.getOrNull(1)?.toIntOrNull() ?: 0
        return Calendar.getInstance().apply {
            set(y, m, d, hh.coerceIn(0, 23), mm.coerceIn(0, 59), 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}

class OwnerReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            OwnerReminderScheduler.rescheduleMonthlyFromPrefs(context)
            return
        }
        val title = intent.getStringExtra(OwnerReminderScheduler.EXTRA_TITLE) ?: return
        val body = intent.getStringExtra(OwnerReminderScheduler.EXTRA_BODY).orEmpty()
        val id = intent.getIntExtra(OwnerReminderScheduler.EXTRA_NOTIF_ID, 5600)
        val route = intent.getStringExtra(OwnerReminderScheduler.EXTRA_ROUTE) ?: "home"
        val withSound = intent.getBooleanExtra(OwnerReminderScheduler.EXTRA_SOUND, true)
        OwnerReminderScheduler.showNotificationNow(context, id, title, body, route, withSound)

        val monthlyDay = intent.getIntExtra(OwnerReminderScheduler.EXTRA_RESCHEDULE_MONTHLY, 0)
        if (monthlyDay > 0) {
            val hour = intent.getIntExtra(OwnerReminderScheduler.EXTRA_HOUR, 9)
            val minute = intent.getIntExtra(OwnerReminderScheduler.EXTRA_MINUTE, 0)
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            OwnerReminderScheduler.scheduleMonthlySpec(
                context,
                am,
                OwnerReminderScheduler.MonthlyAlarmSpec(id, monthlyDay, hour, minute, title, body, route),
                withSound
            )
        }
    }
}
