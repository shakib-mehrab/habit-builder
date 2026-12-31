package com.shakibmehrab.habitbuilder

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.shakibmehrab.habitbuilder.data.Book
import com.shakibmehrab.habitbuilder.data.Habit
import com.shakibmehrab.habitbuilder.data.Slot
import com.shakibmehrab.habitbuilder.ui.clock
import com.shakibmehrab.habitbuilder.ui.palette
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Today's slots as bricks on the home screen. Tapping one lays it or takes it back. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        ids.forEach { draw(context, manager, it) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        draw(context, manager, id)

    companion object {
        private const val HEAD = 48 // title and padding
        private const val ROW = 58

        /** Asks the launcher to place the widget, or null if this launcher cannot. */
        fun pin(context: Context): (() -> Unit)? {
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return null
            return { manager.requestPinAppWidget(ComponentName(context, Widget::class.java), null, null) }
        }

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, Widget::class.java)).forEach { draw(context, manager, it) }
        }

        private fun draw(context: Context, manager: AppWidgetManager, id: Int) {
            val book = App.store.book.value
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val options = manager.getAppWidgetOptions(id)
            // In portrait the widget is min width by max height.
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
            val across = if (width < 200) 2 else 3
            val rows = ((height - HEAD) / ROW).coerceIn(1, 6)

            val all = book.active.filter { it.runsOn(today) }
                .flatMap { h -> h.slotsOn(today).map { h to it } }
                .sortedBy { it.second.time }
            val shown = window(book, all, today, across * rows)

            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setTextViewText(R.id.head, headline(book, all, today))
            views.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(
                    context, 2, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            views.removeAllViews(R.id.rows)
            shown.chunked(across).forEach { part ->
                val row = RemoteViews(context.packageName, R.layout.widget_row)
                part.forEach { (h, s) -> row.addView(R.id.row, brick(context, book, h, s, today)) }
                repeat(across - part.size) { row.addView(R.id.row, RemoteViews(context.packageName, R.layout.widget_gap)) }
                views.addView(R.id.rows, row)
            }
            manager.updateAppWidget(id, views)
        }

        /** When not everything fits, start at the first open slot but never leave empty places at the end. */
        private fun window(book: Book, all: List<Pair<Habit, Slot>>, today: LocalDate, room: Int): List<Pair<Habit, Slot>> {
            if (all.size <= room) return all
            val firstOpen = all.indexOfFirst { (h, s) -> !book.isDone(h, today, s) }.coerceAtLeast(0)
            return all.drop(firstOpen.coerceAtMost(all.size - room)).take(room)
        }

        private fun headline(book: Book, all: List<Pair<Habit, Slot>>, today: LocalDate): String {
            val done = all.count { (h, s) -> book.isDone(h, today, s) }
            val day = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            return when {
                all.isEmpty() -> "Nothing planned. Tap to start a habit."
                done == all.size -> "$day, all done"
                else -> "$day, $done of ${all.size} done"
            }
        }

        private fun brick(context: Context, book: Book, habit: Habit, slot: Slot, today: LocalDate): RemoteViews {
            val done = book.isDone(habit, today, slot)
            val face = (if (done) FULL else OPEN)[habit.color.mod(palette.size)]
            val name = slot.label.ifBlank { habit.name }
            return RemoteViews(context.packageName, if (done) R.layout.widget_brick_done else R.layout.widget_brick_open).apply {
                setImageViewResource(R.id.face, face)
                setTextViewText(R.id.name, name)
                setTextViewText(R.id.time, if (done) "Done" else clock(slot.time))
                setContentDescription(R.id.brick, "$name, ${clock(slot.time)}, ${if (done) "done" else "open"}")
                setOnClickPendingIntent(R.id.brick, App.reminders.flip(habit, slot, today))
            }
        }

        private val FULL = intArrayOf(
            R.drawable.brick_0, R.drawable.brick_1, R.drawable.brick_2, R.drawable.brick_3, R.drawable.brick_4, R.drawable.brick_5,
        )
        private val OPEN = intArrayOf(
            R.drawable.brick_0_open, R.drawable.brick_1_open, R.drawable.brick_2_open,
            R.drawable.brick_3_open, R.drawable.brick_4_open, R.drawable.brick_5_open,
        )
    }
}
