package com.shakibmehrab.habitbuilder

import com.shakibmehrab.habitbuilder.data.*
import com.shakibmehrab.habitbuilder.remind.Planner
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class PlannerTest {
    private val day = LocalDate.of(2027, 1, 1)
    private fun at(h: Int, m: Int, d: LocalDate = day): LocalDateTime = d.atTime(h, m)
    private fun habit(vararg times: String, offsets: List<Int> = listOf(-15, 0, 10), goal: Int = 30) = Habit(
        name = "Salah", color = 0, goalDays = goal, start = day, offsets = offsets,
        slots = times.map { Slot(id = it, label = it, time = LocalTime.parse(it)) },
    )

    @Test fun nextIsTheEarliestReminder() {
        val book = Book(listOf(habit("13:00", "05:15")))
        assertEquals(at(5, 0), Planner.next(book, at(1, 0))!!.at)
        assertEquals(at(5, 15), Planner.next(book, at(5, 0))!!.at)
        assertEquals(at(12, 45), Planner.next(book, at(5, 25))!!.at)
    }

    @Test fun doneSlotStopsItsLaterReminders() {
        val h = habit("05:15")
        val book = Book(listOf(h), setOf(Mark(h.id, day, "05:15")))
        assertEquals(at(5, 0, day.plusDays(1)), Planner.next(book, at(5, 1))!!.at)
    }

    @Test fun archivedAndFinishedHabitsAreSilent() {
        val h = habit("05:15", goal = 7)
        assertNull(Planner.next(Book(listOf(h.copy(status = Status.ARCHIVED))), at(1, 0)))
        assertNull(Planner.next(Book(listOf(h)), at(6, 0, day.plusDays(6))))
        assertNotNull(Planner.next(Book(listOf(h)), at(1, 0, day.plusDays(6))))
    }

    @Test fun reminderBeforeMidnightBelongsToTheNextDay() {
        val r = Planner.next(Book(listOf(habit("00:10"))), at(23, 0))!!
        assertEquals(at(23, 55), r.at)
        assertEquals(day.plusDays(1), r.date)
    }

    @Test fun lateReminderAfterMidnightKeepsItsOwnDay() {
        val book = Book(listOf(habit("23:55")))
        val r = Planner.next(book, at(0, 1, day.plusDays(1)))!!
        assertEquals(at(0, 5, day.plusDays(1)), r.at)
        assertEquals(day, r.date)
    }

    @Test fun missedRemindersCollapseToTheLatest() {
        val due = Planner.due(Book(listOf(habit("05:15"))), at(4, 50), at(5, 26))
        assertEquals(1, due.size)
        assertEquals(10, due.single().offset)
    }

    @Test fun dueWindowDoesNotRepeat() {
        val book = Book(listOf(habit("05:15")))
        assertEquals(1, Planner.due(book, at(4, 59), at(5, 0)).size)
        assertEquals(0, Planner.due(book, at(5, 0), at(5, 1)).size)
    }

    @Test fun futureStartIsScheduled() {
        val h = habit("05:15").copy(start = day.plusDays(20))
        assertEquals(at(5, 0, day.plusDays(20)), Planner.next(Book(listOf(h)), at(1, 0))!!.at)
    }

    @Test fun spreadCoversTheWindowEvenly() {
        assertEquals(
            listOf("08:00", "10:00", "12:00", "14:00", "16:00", "18:00", "20:00", "22:00"),
            spread(8, LocalTime.of(8, 0), LocalTime.of(22, 0)).map { it.toString() },
        )
        assertEquals(1, spread(1, LocalTime.of(8, 0), LocalTime.of(22, 0)).size)
    }

    @Test fun streakIgnoresAnUnfinishedToday() {
        val h = habit("05:15", "13:00")
        fun full(n: Long) = h.slots.map { Mark(h.id, day.plusDays(n), it.id) }
        val book = Book(listOf(h), (full(1) + full(2) + Mark(h.id, day.plusDays(3), "05:15")).toSet())
        assertEquals(2, book.streak(h, day.plusDays(3)))
        assertEquals(0, book.streak(h, day.plusDays(4)))
        assertEquals(2, book.fullDays(h))
        assertEquals(.5f, book.fill(h, day.plusDays(3)))
    }
}
