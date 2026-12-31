package com.shakibmehrab.habitbuilder.remind

import com.shakibmehrab.habitbuilder.data.Book
import com.shakibmehrab.habitbuilder.data.Habit
import com.shakibmehrab.habitbuilder.data.Slot
import java.time.LocalDate
import java.time.LocalDateTime

/** One reminder that should fire at [at] for [slot] on habit day [date]. */
data class Reminder(val habit: Habit, val slot: Slot, val date: LocalDate, val offset: Int, val at: LocalDateTime)

/** Pure timing rules, no Android in here so they can be unit tested. */
object Planner {

    /** The next moment anything should fire strictly after [now], or null. */
    fun next(book: Book, now: LocalDateTime): Reminder? =
        pending(book, now.toLocalDate().minusDays(1), horizon(book, now.toLocalDate()))
            .firstOrNull { it.at.isAfter(now) }

    /**
     * Reminders whose time fell in ([since], [now]]. If several for the same slot piled up
     * (phone was off, doze), only the latest is returned.
     */
    fun due(book: Book, since: LocalDateTime, now: LocalDateTime): List<Reminder> =
        pending(book, since.toLocalDate().minusDays(1), now.toLocalDate().plusDays(1))
            .filter { it.at.isAfter(since) && !it.at.isAfter(now) }
            .groupBy { Triple(it.habit.id, it.slot.id, it.date) }
            .map { (_, same) -> same.last() }
            .toList()

    /** Sorted reminders for slots not yet done, on days in [from]..[to] that belong to a plan. */
    private fun pending(book: Book, from: LocalDate, to: LocalDate): Sequence<Reminder> = sequence {
        var day = from
        while (!day.isAfter(to)) {
            for (habit in book.active) {
                if (!habit.runsOn(day)) continue
                for (slot in habit.slotsOn(day)) {
                    if (book.isDone(habit, day, slot)) continue
                    for (offset in book.offsetsOn(habit, day)) {
                        yield(Reminder(habit, slot, day, offset, day.atTime(slot.time).plusMinutes(offset.toLong())))
                    }
                }
            }
            day = day.plusDays(1)
        }
    }.sortedBy { it.at }

    /** Far enough to see tomorrow's reminders, or the first day of a plan that starts later. */
    private fun horizon(book: Book, today: LocalDate): LocalDate {
        val firstFuture = book.active.map { it.start }.filter { it.isAfter(today) }.minOrNull()
        return maxOf(today.plusDays(2), firstFuture ?: today)
    }
}
