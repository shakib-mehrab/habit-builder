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
    onMark: (LocalDate, Slot, Boolean, Boolean) -> Unit, onUnfade: () -> Unit, onArchive: () -> Unit, onDelete: () -> Unit,
) {
    val t = tones
    val today = now.toLocalDate()
    val lastDay = minOf(habit.dayNumber(today), habit.goalDays) - 1
    var picked by remember(habit.id, today) { mutableIntStateOf(lastDay) }
    var ask by remember { mutableStateOf<String?>(null) }
    var filling by remember { mutableStateOf<Slot?>(null) }
    val date = habit.start.plusDays(picked.toLong())
    val kept = book.fullDays(habit)
    val run = book.streak(habit, today)
    val mended = book.mendedDays(habit)
    val gaps = book.gaps(habit, today)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Spacer(Modifier.weight(1f))
            Press("Edit", onEdit, look = Look.BARE)
        }
        T(habit.name, Type.huge)
        if (habit.cue.isNotBlank()) T("After ${habit.cue}", Type.head, color = t.soft)
        Spacer(Modifier.height(8.dp))
        T(buildString {
            append(if (kept == 1) "1 full day of ${habit.goalDays}" else "$kept full days of ${habit.goalDays}")
            if (run > 1) append(", $run in a row")
            append(".")
            if (mended > 0) append(if (mended == 1) " 1 was made up later." else " $mended were made up later.")
            if (habit.attempt > 1) append(" Attempt ${habit.attempt}.")
        }, color = t.soft)
        Spacer(Modifier.height(20.dp))
        HabitWall(book, habit, today, big = true, picked = picked) { if (it <= lastDay) picked = it }

        Spacer(Modifier.height(28.dp))
        Heading(if (date == today) "Today, day ${picked + 1}" else "${date.format(dayFormat)}, day ${picked + 1}")
        Spacer(Modifier.height(12.dp))
        SlotBricks(book, habit, date, now) { s, on ->
            if (on && date.isBefore(today)) filling = s else onMark(date, s, on, false)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Press("Day before", { picked-- }, Modifier.weight(1f), Look.LINE, enabled = picked > 0)
            Press("Day after", { picked++ }, Modifier.weight(1f), Look.LINE, enabled = picked < lastDay)
        }
        if (gaps.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            val open = book.openCount(habit, today)
            T(if (open == 1) "1 still to make up" else "$open still to make up", Type.strong)
            T("Do it now, then fill the gap. The brick is whole again but keeps a crack.", Type.small, color = t.soft)
            Spacer(Modifier.height(8.dp))
            Press("Go to the oldest gap", { picked = habit.dayNumber(gaps.first()) - 1 }, Modifier.fillMaxWidth(), Look.LINE)
        }

        Spacer(Modifier.height(32.dp))
        Heading("Reminders")
        Spacer(Modifier.height(6.dp))
        T(describe(habit, book.offsetsOn(habit, today)), color = t.soft)
        if (book.fadeOn(habit, today) > 0) {
            Spacer(Modifier.height(6.dp))
            T("You are on fewer reminders. If two days in a week go wrong, all ${habit.offsets.size} come back.", color = t.soft)
            Spacer(Modifier.height(10.dp))
            Press("Bring all ${habit.offsets.size} back now", onUnfade, Modifier.fillMaxWidth(), Look.LINE)
        }
        Spacer(Modifier.height(32.dp))
        Press("Archive", { ask = "archive" }, Modifier.fillMaxWidth(), Look.LINE)
        Spacer(Modifier.height(8.dp))
        Press("Delete", { ask = "delete" }, Modifier.fillMaxWidth(), Look.BARE)
        Spacer(Modifier.height(32.dp))
    }
    filling?.let { slot ->
        Sheet({ filling = null }) {
            Heading("${slot.label.ifBlank { clock(slot.time) }}, ${date.format(dayFormat)}")
            Spacer(Modifier.height(8.dp))
            T("Did you do it that day and forget to mark it, or are you making it up now?", color = t.soft)
            Spacer(Modifier.height(20.dp))
            Press("I made it up later", { onMark(date, slot, true, true); filling = null }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Press("I did it that day", { onMark(date, slot, true, false); filling = null }, Modifier.fillMaxWidth(), Look.LINE)
            Spacer(Modifier.height(8.dp))
            Press("Cancel", { filling = null }, Modifier.fillMaxWidth(), Look.BARE)
        }
    }
    when (ask) {
        "archive" -> Confirm("Archive ${habit.name}?", "Its reminders stop. You can start it again from the archive.", "Archive", { ask = null }, onArchive)
        "delete" -> DeleteAsk(habit, { ask = null }, onDelete)
    }
}

@Composable
private fun DeleteAsk(habit: Habit, onClose: () -> Unit, onDelete: () -> Unit) =
    Confirm("Delete ${habit.name}?", "The habit and its whole wall are removed for good.", "Delete", onClose, onDelete)

private fun describe(habit: Habit, offsets: List<Int>): String {
    if (offsets.isEmpty()) return "None."
    val how = if (habit.alert == AlertStyle.ALARM) "Rings as an alarm." else "Comes as a notification."
    return offsetWords(offsets).replaceFirstChar { it.uppercase() } + ". " + how
}

fun offsetWords(offsets: List<Int>): String {
    val before = offsets.filter { it < 0 }.map { abs(it) }.sortedDescending()
    val after = offsets.filter { it > 0 }.sorted()
    return buildList {
        if (before.isNotEmpty()) add("${before.joinToString(", ")} min before")
        if (0 in offsets) add("right on time")
        if (after.isNotEmpty()) add("${after.joinToString(", ")} min after if still open")
    }.joinToString(", ")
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
