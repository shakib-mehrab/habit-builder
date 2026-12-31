package com.shakibmehrab.habitbuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shakibmehrab.habitbuilder.data.Book
import com.shakibmehrab.habitbuilder.data.Habit
import com.shakibmehrab.habitbuilder.data.Slot
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val dayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)

@Composable
fun Today(
    book: Book, now: LocalDateTime, warning: Warning?,
    onMark: (Habit, LocalDate, Slot, Boolean) -> Unit,
    onOpen: (Habit) -> Unit, onStarter: (Starter) -> Unit,
    onBuilt: (Habit) -> Unit, onExtend: (Habit) -> Unit, onRetry: (Habit) -> Unit,
    onFade: (Habit, Boolean) -> Unit, onSettings: () -> Unit,
) {
    val today = now.toLocalDate()
    LazyColumn(contentPadding = PaddingValues(20.dp, 20.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item("top") {
            Column(Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(today.format(weekday), Type.huge, Modifier.weight(1f).semantics { heading() }, maxLines = 1)
                    Press("Settings", onSettings, Modifier.offset(x = 8.dp), Look.BARE)
                }
                T(today.format(dayFormat), Type.title, color = tones.soft)
                if (book.active.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    T(nextUp(book, now), color = tones.ink)
                }
            }
        }
        if (warning != null && book.active.isNotEmpty()) item("warning") {
            Column(Modifier.fillMaxWidth().clip(BrickShape).border(1.5.dp, tones.line, BrickShape).padding(16.dp, 14.dp, 16.dp, 2.dp)) {
                T(warning.title, Type.strong)
                T(warning.text, Type.small, color = tones.soft)
                Row(Modifier.offset(x = (-8).dp)) {
                    Press(warning.fix, warning.onFix, look = Look.BARE)
                    warning.onHide?.let { Press("Hide", it, look = Look.BARE) }
                }
            }
        }
        if (book.active.isEmpty()) item("empty") { Empty(onStarter) }
        items(book.active, key = { it.id }) { habit ->
            HabitPanel(book, habit, now, onMark, onOpen, onBuilt, onExtend, onRetry, onFade)
        }
    }
}

private fun nextUp(book: Book, now: LocalDateTime): String {
    val today = now.toLocalDate()
    val open = book.active.filter { it.runsOn(today) }
        .flatMap { h -> h.slotsOn(today).filter { !book.isDone(h, today, it) }.map { h to it } }
    if (open.isEmpty()) return if (book.active.any { it.runsOn(today) }) "Everything is done for today." else "Nothing planned today."
    val (habit, slot) = open.filter { today.atTime(it.second.time) > now }.minByOrNull { it.second.time }
        ?: return if (open.size == 1) "1 still open from earlier today." else "${open.size} still open from earlier today."
    val name = slot.label.ifBlank { habit.name }
    val left = Duration.between(now, today.atTime(slot.time)).toMinutes() + 1
    val away = if (left < 60) "$left min" else "${left / 60} h ${left % 60} min"
    return "Next is $name at ${clock(slot.time)}, in $away."
}

@Composable
private fun Empty(onStarter: (Starter) -> Unit) = Column {
    val t = tones
    Wall(List(30) { if (it < 16) 1f else 0f }, 16, glaze(0).face(t), "A wall with 16 of 30 bricks laid", brickHeight = 24.dp)
    Spacer(Modifier.height(24.dp))
    T("Build your habit,\none brick a day.", Type.title)
    Spacer(Modifier.height(8.dp))
    T("Choose what to do, when, and for how many days. Every day you keep adds a brick.", color = t.soft)
    Spacer(Modifier.height(24.dp))
    Heading("Start with")
    Spacer(Modifier.height(4.dp))
    starters.forEach { s ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(BrickShape).clickable(role = Role.Button) { onStarter(s) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(26.dp, 13.dp).background(glaze(s.color).face(t), BrickShape))
            Spacer(Modifier.width(14.dp))
            Column {
                T(s.name.ifBlank { "Something else" }, Type.strong)
                T(s.about, Type.small, color = t.soft)
            }
        }
    }
}

@Composable
private fun HabitPanel(
    book: Book, habit: Habit, now: LocalDateTime,
    onMark: (Habit, LocalDate, Slot, Boolean) -> Unit, onOpen: (Habit) -> Unit,
    onBuilt: (Habit) -> Unit, onExtend: (Habit) -> Unit, onRetry: (Habit) -> Unit, onFade: (Habit, Boolean) -> Unit,
) {
    val t = tones
    val g = glaze(habit.color)
    val today = now.toLocalDate()
    val over = today.isAfter(habit.end)
    Column(Modifier.fillMaxWidth().clip(BrickShape).background(t.panel)) {
        Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${habit.name}") { onOpen(habit) }.padding(16.dp, 16.dp, 16.dp, 14.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                T(habit.name, Type.head, Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                T(
                    if (over) "Finished" else "Day ${habit.dayNumber(today)} of ${habit.goalDays}",
                    Type.small, color = t.soft,
                )
            }
            if (habit.cue.isNotBlank()) T("After ${habit.cue}", Type.small, color = t.soft)
            Spacer(Modifier.height(12.dp))
            HabitWall(book, habit, today)
        }
        if (over) {
            Column(Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp)) {
                val mended = book.mendedDays(habit)
                T(
                    "You kept ${book.fullDays(habit)} of ${habit.goalDays} days" +
                        (if (mended > 0) ", $mended of them made up later" else "") + ". Is the habit built?"
                )
                Spacer(Modifier.height(12.dp))
                Press("Yes, archive it", { onBuilt(habit) }, Modifier.fillMaxWidth(), face = g.face(t), on = g.text(t))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Press("10 more days", { onExtend(habit) }, Modifier.weight(1f), Look.LINE)
                    Press("Start again", { onRetry(habit) }, Modifier.weight(1f), Look.LINE)
                }
            }
        } else {
            SlotBricks(book, habit, today, now, Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp)) { s, on -> onMark(habit, today, s, on) }
            if (book.canFade(habit, today)) Column(Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp)) {
                T("7 full days in a row. Try it with fewer reminders?", Type.strong)
                T("You would still get: ${offsetWords(book.offsetsOn(habit, today).drop(1))}.", Type.small, color = t.soft)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Press("Fewer", { onFade(habit, true) }, Modifier.weight(1f), Look.LINE)
                    Press("Keep all", { onFade(habit, false) }, Modifier.weight(1f), Look.BARE)
                }
            }
        }
    }
}

@Composable
fun HabitWall(book: Book, habit: Habit, today: LocalDate, big: Boolean = false, picked: Int? = null, onPick: ((Int) -> Unit)? = null) {
    val fills = remember(book, habit) { List(habit.goalDays) { book.fill(habit, habit.start.plusDays(it.toLong())) } }
    val mended = remember(book, habit) {
        (0 until habit.goalDays).filterTo(HashSet()) { book.isMended(habit, habit.start.plusDays(it.toLong())) }
    }
    Wall(
        fills, habit.dayNumber(today) - 1, glaze(habit.color).face(tones),
        "${fills.count { it == 1f }} of ${habit.goalDays} days kept",
        brickHeight = if (big) 30.dp else 12.dp, picked = picked, mended = mended, onPick = onPick,
    )
}

/** The day's times as a course of bricks. Tap one to lay it. */
@Composable
fun SlotBricks(book: Book, habit: Habit, date: LocalDate, now: LocalDateTime, modifier: Modifier = Modifier, onMark: (Slot, Boolean) -> Unit) {
    val largeText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    val slots = habit.slotsOn(date)
    val across = if (slots.size == 4 || largeText) 2 else 3
    FlowRow(
        modifier.fillMaxWidth(), maxItemsInEachRow = across,
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        slots.forEach { slot ->
            SlotBrick(habit, slot, book.isDone(habit, date, slot), book.isLate(habit, date, slot), date.atTime(slot.time) <= now, Modifier.weight(1f)) { onMark(slot, it) }
        }
    }
}

@Composable
private fun SlotBrick(habit: Habit, slot: Slot, done: Boolean, late: Boolean, past: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val t = tones
    val g = glaze(habit.color)
    val haptic = LocalHapticFeedback.current
    val back by animateColorAsState(if (done) g.face(t) else Color.Transparent, label = "slot")
    val ink = if (done) g.text(t) else t.ink
    Column(
        modifier.heightIn(min = 60.dp).clip(BrickShape).background(back)
            .border(if (past && !done) 2.dp else 1.5.dp, if (done || past) g.face(t) else t.line, BrickShape)
            .toggleable(done, role = Role.Checkbox) {
                haptic.performHapticFeedback(if (it) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                onChange(it)
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        val label = slot.label.ifBlank { clock(slot.time) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(label, Type.strong, Modifier.weight(1f), color = ink, maxLines = 1)
            if (done) Tick(ink)
        }
        val under = if (done && late) "Made up" else if (slot.label.isBlank()) (if (done) "Done" else if (past) "Open" else "Later") else clock(slot.time)
        T(under, Type.small, color = if (done) ink else t.soft, maxLines = 1)
    }
}

class Warning(val title: String, val text: String, val fix: String, val onFix: () -> Unit, val onHide: (() -> Unit)? = null)
