package com.shakibmehrab.habitbuilder.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.shakibmehrab.habitbuilder.App
import com.shakibmehrab.habitbuilder.MainActivity
import com.shakibmehrab.habitbuilder.R
import com.shakibmehrab.habitbuilder.Widget
import com.shakibmehrab.habitbuilder.data.AlertStyle
import com.shakibmehrab.habitbuilder.data.Habit
import com.shakibmehrab.habitbuilder.data.Slot
import com.shakibmehrab.habitbuilder.ui.clock
import com.shakibmehrab.habitbuilder.ui.palette
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private const val CHANNEL_NOTE = "reminders"
private const val CHANNEL_ALARM = "alarms"
private const val ACTION_TICK = "tick"
private const val ACTION_DONE = "done"
private const val ACTION_LATER = "later"
private const val ACTION_AGAIN = "again"
private const val ACTION_FLIP = "flip"
private const val LATER_MINUTES = 10

/** Reminders older than this are dropped instead of arriving uselessly late. */
private const val STALE_MINUTES = 20L

/** Doze lets a normal exact alarm through only about every 9 minutes. */
private const val DOZE_GAP_MS = 10 * 60_000L

/**
 * Keeps exactly one system alarm set: the next reminder of any habit. Each time it fires,
 * everything due is shown and the following one is set.
 */
class Reminders(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notes = context.getSystemService(NotificationManager::class.java)
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    init {
        notes.createNotificationChannel(
            NotificationChannel(CHANNEL_NOTE, "Reminders", NotificationManager.IMPORTANCE_HIGH)
        )
        notes.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Rings until you respond, even on silent"
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 400, 500)
            }
        )
    }

    fun schedule() {
        val tick = broadcast(ACTION_TICK, 0, Intent(context, ReminderReceiver::class.java))
        val next = Planner.next(App.store.book.value, LocalDateTime.now())
        if (next == null) {
            alarms.cancel(tick)
            return
        }
        val at = next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val tooCloseForDoze = at - prefs.getLong("fired", 0) < DOZE_GAP_MS
        setExact(at, tick, asClock = tooCloseForDoze || next.habit.alert == AlertStyle.ALARM)
    }

    /** Shows everything that came due since the last tick, then sets the next alarm. */
    fun tick() {
        val now = LocalDateTime.now()
        val last = Instant.ofEpochMilli(prefs.getLong("checked", 0)).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val since = maxOf(last, now.minusMinutes(STALE_MINUTES))
        Planner.due(App.store.book.value, since, now)
            // A slot that was already over when the habit was made or edited is not chased.
            .filter { it.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() >= it.habit.updatedAt }
            .forEach { show(it.habit, it.slot, it.date) }
        val stamp = System.currentTimeMillis()
        prefs.edit(commit = true) { putLong("checked", stamp).putLong("fired", stamp) }
        schedule()
    }

    fun show(habit: Habit, slot: Slot, date: LocalDate) {
        val book = App.store.book.value
        val minutes = java.time.Duration.between(LocalDateTime.now(), date.atTime(slot.time)).toMinutesRounded()
        val single = slot.label.isBlank() || slot.label == habit.name
        val title = if (single) habit.name else "${slot.label}, ${habit.name}"
        val text = when {
            minutes > 0 -> "In $minutes min, at ${clock(slot.time)}"
            minutes == 0L -> "Now, ${clock(slot.time)}"
            else -> "It was due at ${clock(slot.time)}. Done yet?"
        }.let { if (habit.cue.isBlank()) it else "After ${habit.cue}. $it" }
        val alarm = habit.alert == AlertStyle.ALARM
        val id = noteId(habit.id, slot.id)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val note = NotificationCompat.Builder(context, if (alarm) CHANNEL_ALARM else CHANNEL_NOTE)
            .setSmallIcon(R.drawable.ic_stat_brick)
            .setColor(palette[habit.color % palette.size].argb)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText("Day ${habit.dayNumber(date)} of ${habit.goalDays}")
            .setCategory(if (alarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Done", action(ACTION_DONE, habit, slot, date))
            .addAction(0, "Remind in $LATER_MINUTES min", action(ACTION_LATER, habit, slot, date))
            .build()
        if (alarm) note.flags = note.flags or Notification.FLAG_INSISTENT
        if (!book.isDone(habit, date, slot)) notes.notify(id, note)
    }

    fun handle(intent: Intent) {
        if (intent.action == ACTION_TICK) return tick()
        val habit = App.store.book.value.active.find { it.id == intent.getStringExtra("habit") } ?: return
        val slot = habit.slots.find { it.id == intent.getStringExtra("slot") } ?: return
        val date = LocalDate.parse(intent.getStringExtra("date"))
        when (intent.action) {
            ACTION_DONE -> {
                App.store.mark(habit.id, date, slot.id, true)
                clear(habit.id, slot.id)
            }
            ACTION_FLIP -> {
                val done = App.store.book.value.isDone(habit, date, slot)
                App.store.mark(habit.id, date, slot.id, !done)
                if (!done) clear(habit.id, slot.id)
            }
            ACTION_LATER -> {
                clear(habit.id, slot.id)
                setExact(
                    System.currentTimeMillis() + LATER_MINUTES * 60_000L,
                    action(ACTION_AGAIN, habit, slot, date),
                    asClock = true,
                )
            }
            ACTION_AGAIN -> show(habit, slot, date)
        }
    }

    /** Takes down notifications for anything that is done, archived or deleted. */
    fun tidy() {
        val book = App.store.book.value
        val today = LocalDate.now()
        val open = book.active.flatMap { h ->
            h.slotsOn(today).filter { !book.isDone(h, today, it) }.map { noteId(h.id, it.id) }
        }.toSet()
        notes.activeNotifications.filter { it.id !in open }.forEach { notes.cancel(it.id) }
    }

    private fun clear(habitId: String, slotId: String) = notes.cancel(noteId(habitId, slotId))

    private fun setExact(at: Long, what: PendingIntent, asClock: Boolean) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        when {
            !allowed -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, what)
            asClock -> {
                val open = PendingIntent.getActivity(
                    context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                )
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, open), what)
            }
            else -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, what)
        }
    }

    /** For the widget: lays the brick, or takes it back. */
    fun flip(habit: Habit, slot: Slot, date: LocalDate): PendingIntent = action(ACTION_FLIP, habit, slot, date)

    private fun action(name: String, habit: Habit, slot: Slot, date: LocalDate) = broadcast(
        name, noteId(habit.id, slot.id),
        Intent(context, ReminderReceiver::class.java)
            .putExtra("habit", habit.id).putExtra("slot", slot.id).putExtra("date", date.toString()),
    )

    private fun broadcast(action: String, code: Int, intent: Intent) = PendingIntent.getBroadcast(
        context, code, intent.setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun noteId(habitId: String, slotId: String) = (habitId + slotId).hashCode()
}

private fun java.time.Duration.toMinutesRounded(): Long = Math.round(toMillis() / 60_000.0)

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = App.reminders.handle(intent)
}

/** The system forgets alarms on reboot, update and clock changes. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        App.reminders.tick()
        Widget.refresh(context)
    }
}
