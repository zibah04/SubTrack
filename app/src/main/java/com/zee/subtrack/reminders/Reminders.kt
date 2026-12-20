package com.zee.subtrack.reminders

import android.app.*
import android.content.*
import android.os.Build
import androidx.core.app.NotificationCompat
import com.zee.subtrack.data.SubTrackDatabase
import com.zee.subtrack.formatDate
import kotlinx.coroutines.runBlocking
import java.time.*

object ReminderScheduler {
    const val CHANNEL_ID = "subtrack_due_reminders"
    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Subscription reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders three days before and on subscription due dates"
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    fun schedule(context: Context, membershipId: Long, label: String, dueDate: Long) {
        if (dueDate <= 0L) return
        createChannel(context)
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val threeDays = dueDate - 3L * 24L * 60L * 60L * 1000L
        setAlarm(context, manager, membershipId, 1, label, threeDays)
        setAlarm(context, manager, membershipId, 2, label, dueDate)
    }
    private fun setAlarm(context: Context, manager: AlarmManager, id: Long, type: Int, label: String, date: Long) {
        val zone = ZoneId.systemDefault()
        val localDate = Instant.ofEpochMilli(date).atZone(zone).toLocalDate()
        val trigger = localDate.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("membershipId", id); putExtra("type", type); putExtra("label", label)
        }
        val pi = PendingIntent.getBroadcast(context, (id * 10 + type).toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (trigger > now) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi) else manager.cancel(pi)
    }
    fun rescheduleAll(context: Context) = runBlocking {
        val dao = SubTrackDatabase.get(context).dao()
        dao.allMemberships().forEach { membership ->
            val view = dao.membershipView(membership.id) ?: return@forEach
            schedule(context, membership.id, "${view.personName} · ${view.subscriptionName}", membership.nextDueDate)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler.createChannel(context)
        val type = intent.getIntExtra("type", 2)
        val label = intent.getStringExtra("label") ?: "Your subscription"
        val title = if (type == 1) "Payment coming up" else "Payment due today"
        val body = if (type == 1) "$label is due in 3 days." else "$label reaches its renewal date today."
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
        context.getSystemService(NotificationManager::class.java).notify((intent.getLongExtra("membershipId", 0L) * 10 + type).toInt(), notification)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) ReminderScheduler.rescheduleAll(context)
    }
}
