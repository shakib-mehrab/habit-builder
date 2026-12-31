package com.shakibmehrab.habitbuilder.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/** One moment of the day the habit happens, e.g. "Fajr" at 05:15. */
data class Slot(
    val id: String = newId(),
    val label: String,
    val time: LocalTime,
)

enum class AlertStyle { NOTIFICATION, ALARM }

enum class Status { ACTIVE, ARCHIVED }

data class Habit(
    val id: String = newId(),
    val name: String,
    val color: Int,
    val goalDays: Int,
    val start: LocalDate,
    val slots: List<Slot>,
    /** Minutes relative to the slot time. Negative is before, positive is after. */
    val offsets: List<Int>,
    val alert: AlertStyle = AlertStyle.NOTIFICATION,
    val status: Status = Status.ACTIVE,
    val attempt: Int = 1,
    /** When this version of the habit began: slots already past at that moment are not chased. */
    val updatedAt: Long = 0,
) {
    val end: LocalDate get() = start.plusDays(goalDays - 1L)

    fun dayNumber(date: LocalDate): Int = ChronoUnit.DAYS.between(start, date).toInt() + 1

    fun runsOn(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)
}

/** Which slots were done, on which day. */
data class Mark(val habitId: String, val date: LocalDate, val slotId: String)

data class Book(val habits: List<Habit> = emptyList(), val marks: Set<Mark> = emptySet()) {
    val active get() = habits.filter { it.status == Status.ACTIVE }
    val archived get() = habits.filter { it.status == Status.ARCHIVED }

    fun isDone(habit: Habit, date: LocalDate, slot: Slot) = Mark(habit.id, date, slot.id) in marks

    fun doneCount(habit: Habit, date: LocalDate) = habit.slots.count { isDone(habit, date, it) }

    /** 0..1, how much of that day's brick is laid. */
    fun fill(habit: Habit, date: LocalDate): Float =
        if (habit.slots.isEmpty()) 0f else doneCount(habit, date).toFloat() / habit.slots.size

    fun fullDays(habit: Habit): Int =
        (0 until habit.goalDays).count { fill(habit, habit.start.plusDays(it.toLong())) == 1f }

    /** Full days in a row up to today. An unfinished today does not break the run. */
    fun streak(habit: Habit, today: LocalDate): Int {
        var day = if (today.isAfter(habit.end)) habit.end else today
        if (day == today && fill(habit, day) < 1f) day = day.minusDays(1)
        var run = 0
        while (!day.isBefore(habit.start) && fill(habit, day) == 1f) {
            run++
            day = day.minusDays(1)
        }
        return run
    }
}

fun newId(): String = UUID.randomUUID().toString()

/** Splits a stretch of the day into [count] evenly spaced times, both ends included. */
fun spread(count: Int, from: LocalTime, until: LocalTime): List<LocalTime> {
    if (count <= 1) return listOf(from)
    val first = from.toSecondOfDay() / 60
    val span = (until.toSecondOfDay() / 60 - first).coerceAtLeast(0)
    return (0 until count)
        .map { first + span * it / (count - 1) }
        .distinct()
        .map { LocalTime.of(it / 60, it % 60) }
}
