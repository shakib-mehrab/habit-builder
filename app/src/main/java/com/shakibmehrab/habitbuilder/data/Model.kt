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
    /** Set when the slot was added to, or dropped from, a plan already under way, so past days stay as they were. */
    val since: LocalDate? = null,
    val until: LocalDate? = null,
) {
    fun runsOn(date: LocalDate) = (since == null || !date.isBefore(since)) && (until == null || date.isBefore(until))
}

enum class AlertStyle { NOTIFICATION, ALARM }

enum class Status { ACTIVE, ARCHIVED }

data class Habit(
    val id: String = newId(),
    val name: String,
    val color: Int,
    val goalDays: Int,
    val start: LocalDate,
    /** Every slot the plan ever had. Use [slotsOn] for the ones that count on a day. */
    val slots: List<Slot>,
    /** Minutes relative to the slot time. Negative is before, positive is after. */
    val offsets: List<Int>,
    val alert: AlertStyle = AlertStyle.NOTIFICATION,
    val status: Status = Status.ACTIVE,
    val attempt: Int = 1,
    /** When this version of the habit began: slots already past at that moment are not chased. */
    val updatedAt: Long = 0,
    /** What already happens just before it, e.g. "Isha". An existing routine is a better cue than a phone. */
    val cue: String = "",
    /** How many of the earliest reminders are dropped because the user is steady without them. */
    val fade: Int = 0,
    val fadeOn: LocalDate? = null,
    /** The user said "not now", so do not suggest fading before this day. */
    val fadeAsk: LocalDate? = null,
) {
    val end: LocalDate get() = start.plusDays(goalDays - 1L)

    fun dayNumber(date: LocalDate): Int = ChronoUnit.DAYS.between(start, date).toInt() + 1

    fun runsOn(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    fun slotsOn(date: LocalDate): List<Slot> = slots.filter { it.runsOn(date) }.sortedBy { it.time }

    /** Swaps in edited slots from [today] on, leaving earlier days untouched. */
    fun withSlots(new: List<Slot>, today: LocalDate): Habit {
        if (!start.isBefore(today)) return copy(slots = new)
        val kept = new.map { it.id }.toSet()
        val known = slots.map { it.id }.toSet()
        val retired = slots.filter { it.id !in kept && (it.since == null || it.since.isBefore(today)) }
            .map { if (it.until == null) it.copy(until = today) else it }
        return copy(slots = retired + new.map { if (it.id in known) it else it.copy(since = today) })
    }
}

/** Which slots were done, on which day. */
data class Mark(val habitId: String, val date: LocalDate, val slotId: String)

data class Book(
    val habits: List<Habit> = emptyList(),
    val marks: Set<Mark> = emptySet(),
    /** The part of [marks] that was made up on a later day. */
    val late: Set<Mark> = emptySet(),
) {
    val active get() = habits.filter { it.status == Status.ACTIVE }
    val archived get() = habits.filter { it.status == Status.ARCHIVED }

    fun isDone(habit: Habit, date: LocalDate, slot: Slot) = Mark(habit.id, date, slot.id) in marks

    fun isLate(habit: Habit, date: LocalDate, slot: Slot) = Mark(habit.id, date, slot.id) in late

    /** A full day where at least one part was made up later. */
    fun isMended(habit: Habit, date: LocalDate) =
        fill(habit, date) == 1f && habit.slotsOn(date).any { isLate(habit, date, it) }

    fun mendedDays(habit: Habit): Int =
        (0 until habit.goalDays).count { isMended(habit, habit.start.plusDays(it.toLong())) }

    /** Past days that still have something open, oldest first. */
    fun gaps(habit: Habit, today: LocalDate): List<LocalDate> =
        (0 until habit.goalDays).map { habit.start.plusDays(it.toLong()) }
            .filter { it.isBefore(today) && fill(habit, it) < 1f }

    fun openCount(habit: Habit, today: LocalDate): Int =
        gaps(habit, today).sumOf { habit.slotsOn(it).size - doneCount(habit, it) }

    private fun onTime(habit: Habit, date: LocalDate) =
        fill(habit, date) == 1f && habit.slotsOn(date).none { isLate(habit, date, it) }

    /** Two shaky days within a week since fading began. One is forgiven: it does not undo a habit. */
    private fun slipped(habit: Habit, day: LocalDate): Boolean {
        var last: LocalDate? = null
        var d = habit.fadeOn ?: return false
        while (d.isBefore(day)) {
            if (!onTime(habit, d)) {
                if (last != null && ChronoUnit.DAYS.between(last, d) < 7) return true
                last = d
            }
            d = d.plusDays(1)
        }
        return false
    }

    /** Reminders dropped on [day]. All of them come back by themselves after a slip. */
    fun fadeOn(habit: Habit, day: LocalDate): Int =
        if (slipped(habit, day)) 0 else habit.fade.coerceIn(0, (habit.offsets.size - 1).coerceAtLeast(0))

    /** The earliest reminders go first, so the last one left is the check for a forgotten slot. */
    fun offsetsOn(habit: Habit, day: LocalDate): List<Int> = habit.offsets.sorted().drop(fadeOn(habit, day))

    fun canFade(habit: Habit, today: LocalDate): Boolean {
        if (today.isAfter(habit.end) || offsetsOn(habit, today).size < 2) return false
        if (habit.fadeAsk?.isAfter(today) == true) return false
        val recent = habit.fadeOn?.isAfter(today.minusDays(7)) == true
        if (recent && !slipped(habit, today)) return false
        return (1L..7L).all { today.minusDays(it).let { d -> habit.runsOn(d) && onTime(habit, d) } }
    }

    fun doneCount(habit: Habit, date: LocalDate) = habit.slotsOn(date).count { isDone(habit, date, it) }

    /** 0..1, how much of that day's brick is laid. */
    fun fill(habit: Habit, date: LocalDate): Float =
        habit.slotsOn(date).let { s -> if (s.isEmpty()) 0f else doneCount(habit, date).toFloat() / s.size }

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
