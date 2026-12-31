package com.shakibmehrab.habitbuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shakibmehrab.habitbuilder.data.*
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

@Composable
fun Detail(
    book: Book, habit: Habit, now: LocalDateTime, onBack: () -> Unit, onEdit: () -> Unit,
    onMark: (LocalDate, Slot, Boolean) -> Unit, onArchive: () -> Unit, onDelete: () -> Unit,
) {
    val t = tones
    val today = now.toLocalDate()
    val lastDay = minOf(habit.dayNumber(today), habit.goalDays) - 1
    var picked by remember(habit.id, today) { mutableIntStateOf(lastDay) }
    var ask by remember { mutableStateOf<String?>(null) }
    val date = habit.start.plusDays(picked.toLong())
    val kept = book.fullDays(habit)
    val run = book.streak(habit, today)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Spacer(Modifier.weight(1f))
            Press("Edit", onEdit, look = Look.BARE)
        }
        T(habit.name, Type.huge)
        Spacer(Modifier.height(8.dp))
        T(buildString {
            append(if (kept == 1) "1 full day of ${habit.goalDays}" else "$kept full days of ${habit.goalDays}")
            if (run > 1) append(", $run in a row")
            append(".")
            if (habit.attempt > 1) append(" Attempt ${habit.attempt}.")
        }, color = t.soft)
        Spacer(Modifier.height(20.dp))
        HabitWall(book, habit, today, big = true, picked = picked) { if (it <= lastDay) picked = it }

        Spacer(Modifier.height(28.dp))
        Heading(if (date == today) "Today, day ${picked + 1}" else "${date.format(dayFormat)}, day ${picked + 1}")
        Spacer(Modifier.height(12.dp))
        SlotBricks(book, habit, date, now) { s, on -> onMark(date, s, on) }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Press("Day before", { picked-- }, Modifier.weight(1f), Look.LINE, enabled = picked > 0)
            Press("Day after", { picked++ }, Modifier.weight(1f), Look.LINE, enabled = picked < lastDay)
        }

        Spacer(Modifier.height(32.dp))
        Heading("Reminders")
        Spacer(Modifier.height(6.dp))
        T(describe(habit), color = t.soft)
        Spacer(Modifier.height(32.dp))
        Press("Archive", { ask = "archive" }, Modifier.fillMaxWidth(), Look.LINE)
        Spacer(Modifier.height(8.dp))
        Press("Delete", { ask = "delete" }, Modifier.fillMaxWidth(), Look.BARE)
        Spacer(Modifier.height(32.dp))
    }
    when (ask) {
        "archive" -> Confirm("Archive ${habit.name}?", "Its reminders stop. You can start it again from the archive.", "Archive", { ask = null }, onArchive)
        "delete" -> DeleteAsk(habit, { ask = null }, onDelete)
    }
}

@Composable
private fun DeleteAsk(habit: Habit, onClose: () -> Unit, onDelete: () -> Unit) =
    Confirm("Delete ${habit.name}?", "The habit and its whole wall are removed for good.", "Delete", onClose, onDelete)

private fun describe(habit: Habit): String {
    if (habit.offsets.isEmpty()) return "None."
    val before = habit.offsets.filter { it < 0 }.map { abs(it) }.sortedDescending()
    val after = habit.offsets.filter { it > 0 }.sorted()
    val parts = buildList {
        if (before.isNotEmpty()) add("${before.joinToString(", ")} min before")
        if (0 in habit.offsets) add("right on time")
        if (after.isNotEmpty()) add("${after.joinToString(", ")} min after if still open")
    }
    val how = if (habit.alert == AlertStyle.ALARM) "Rings as an alarm." else "Comes as a notification."
    return parts.joinToString(", ").replaceFirstChar { it.uppercase() } + ". " + how
}

@Composable
fun Archive(book: Book, onRetry: (Habit) -> Unit, onDelete: (Habit) -> Unit) {
    val t = tones
    var deleting by remember { mutableStateOf<Habit?>(null) }
    var retrying by remember { mutableStateOf<Habit?>(null) }
    LazyColumn(contentPadding = PaddingValues(20.dp, 20.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            T("Archive", Type.huge)
            if (book.archived.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                T("Habits you finish or set aside are kept here. They send no reminders, and you can try any of them again.", color = t.soft)
            }
        }
        items(book.archived, key = { it.id }) { h ->
            Column(Modifier.fillMaxWidth().clip(BrickShape).background(t.panel).padding(16.dp)) {
                T(h.name, Type.head)
                T(
                    "${book.fullDays(h)} of ${h.goalDays} days kept" + if (h.attempt > 1) ", attempt ${h.attempt}" else "",
                    Type.small, color = t.soft,
                )
                Spacer(Modifier.height(12.dp))
                // Frozen: days after archiving are not counted as missed.
                HabitWall(book, h, h.start.minusDays(1))
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Press("Try again", { retrying = h }, Modifier.weight(1f), Look.LINE)
                    Press("Delete", { deleting = h }, Modifier.weight(1f), Look.BARE)
                }
            }
        }
    }
    deleting?.let { h -> DeleteAsk(h, { deleting = null }) { onDelete(h) } }
    retrying?.let { h ->
        Confirm("Try ${h.name} again?", "It starts today from day 1 with an empty wall.", "Start today", { retrying = null }) { onRetry(h) }
    }
}
