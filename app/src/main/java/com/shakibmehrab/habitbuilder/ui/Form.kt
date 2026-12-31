package com.shakibmehrab.habitbuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shakibmehrab.habitbuilder.data.*
import java.time.LocalDate
import java.time.LocalTime

/** A ready-made plan. Its times are only a first guess for the user to change. */
class Starter(
    val name: String, val about: String, val color: Int,
    val slots: List<Pair<String, LocalTime>>, val offsets: List<Int>, val spread: Int = 0,
)

private fun at(h: Int, m: Int = 0): LocalTime = LocalTime.of(h, m)

val starters = listOf(
    Starter("Five daily prayers", "Fajr to Isha, each with its own time", 1, listOf(
        "Fajr" to at(5, 30), "Dhuhr" to at(13, 15), "Asr" to at(16, 0), "Maghrib" to at(17, 30), "Isha" to at(19, 30),
    ), listOf(-10, 0, 15)),
    Starter("Tahajjud", "Once, before Fajr", 2, listOf("" to at(4, 15)), listOf(-15, 0)),
    Starter("Drink water", "8 glasses, spread through the day", 4, emptyList(), listOf(0), spread = 8),
    Starter("Read", "Once, in the evening", 3, listOf("" to at(21, 0)), listOf(-5, 15)),
    Starter("", "Your own habit and times", 0, listOf("" to at(8, 0)), listOf(-10, 0)),
)

class FormState(val old: Habit?, starter: Starter) {
    var name by mutableStateOf(old?.name ?: starter.name)
    var cue by mutableStateOf(old?.cue ?: "")
    var color by mutableIntStateOf(old?.color ?: starter.color)
    var goal by mutableIntStateOf(old?.goalDays ?: 30)
    var spreading by mutableStateOf(old == null && starter.spread > 0)
    val slots: SnapshotStateList<Slot> = mutableStateListOf<Slot>().apply {
        addAll(old?.slots?.filter { it.until == null } ?: starter.slots.map { Slot(label = it.first, time = it.second) })
    }
    var count by mutableIntStateOf(if (starter.spread > 0) starter.spread else 8)
    var from by mutableStateOf(at(8))
    var until by mutableStateOf(at(22))
    val offsets: SnapshotStateList<Int> = mutableStateListOf<Int>().apply { addAll(old?.offsets ?: starter.offsets) }
    var alert by mutableStateOf(old?.alert ?: AlertStyle.NOTIFICATION)

    val problem: String?
        get() = when {
            name.isBlank() -> "Give the habit a name."
            spreading && count > 1 && until <= from -> "The last time must be after the first."
            !spreading && slots.isEmpty() -> "Add at least one time."
            else -> null
        }

    fun build(today: LocalDate): Habit {
        val times = if (spreading) spread(count, from, until).map { Slot(label = "", time = it) }
        else slots.map { it.copy(label = it.label.trim()) }.sortedBy { it.time }
        val base = old ?: Habit(name = "", color = 0, goalDays = 1, start = today, slots = emptyList(), offsets = emptyList())
        return base.copy(
            name = name.trim(), color = color, goalDays = goal, offsets = offsets.sorted(), alert = alert,
            cue = cue.trim().replace(Regex("^after\\s+", RegexOption.IGNORE_CASE), "").trimEnd('.'),
            // New reminders mean a fresh start for fading.
            fade = if (offsets.sorted() == base.offsets) base.fade else 0,
        ).withSlots(times, today)
    }
}

@Composable
fun Form(state: FormState, today: LocalDate, onBack: () -> Unit, onSave: (Habit) -> Unit) {
    val t = tones
    var tried by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(8.dp))
            BackButton(onBack)
            T(if (state.old == null) "New habit" else "Edit habit", Type.huge)
            Spacer(Modifier.height(20.dp))
            Field(state.name, { state.name = it }, "What will you do?", "Habit name", Modifier.fillMaxWidth(), Type.head)
            Spacer(Modifier.height(16.dp))
            Colours(state)

            Section("After what?")
            T("Tie it to something you already do. An old routine is a strong reminder.", Type.small, color = t.soft)
            Field(state.cue, { state.cue = it }, "Isha, breakfast, brushing teeth", "After what, optional", Modifier.fillMaxWidth())

            Section("For how many days")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Stepper(state.goal, minGoal(state, today)..365, "days") { state.goal = it }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(7, 21, 30, 40, 66, 90).filter { it >= minGoal(state, today) }.forEach { d ->
                    Toggle("$d", state.goal == d, Modifier.weight(1f), "$d days") { state.goal = d }
                }
            }
            Spacer(Modifier.height(8.dp))
            T("In studies a habit often took about 66 days to stick. Start with 30 if that feels long.", Type.small, color = t.soft)

            Section("When")
            Pick(listOf(false to "At set times", true to "Through the day"), state.spreading) { state.spreading = it }
            Spacer(Modifier.height(16.dp))
            if (state.spreading) SpreadEditor(state) else SlotEditor(state)

            Section("Remind me")
            Offsets(state)

            Section("How it sounds")
            Pick(listOf(AlertStyle.NOTIFICATION to "Notification", AlertStyle.ALARM to "Alarm"), state.alert) { state.alert = it }
            Spacer(Modifier.height(8.dp))
            T(
                if (state.alert == AlertStyle.ALARM) "Rings until you respond, even when the phone is on silent."
                else "One short sound, like a message.",
                Type.small, color = t.soft,
            )
            Spacer(Modifier.height(32.dp))
        }
        Column(Modifier.fillMaxWidth().background(t.ground).padding(20.dp, 8.dp, 20.dp, 12.dp)) {
            state.problem?.takeIf { tried }?.let { T(it, Type.strong, Modifier.padding(bottom = 8.dp), color = glaze(0).face(t)) }
            val g = glaze(state.color)
            Press(
                if (state.old == null) "Start building" else "Save changes",
                { tried = true; if (state.problem == null) onSave(state.build(today)) },
                Modifier.fillMaxWidth(), face = g.face(t), on = g.text(t),
            )
        }
    }
}

/** An ongoing plan cannot be cut shorter than the days already lived. */
private fun minGoal(state: FormState, today: LocalDate) = state.old?.dayNumber(today)?.coerceIn(1, 365) ?: 1

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(36.dp))
    Heading(title)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Colours(state: FormState) = FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val t = tones
    palette.forEachIndexed { i, g ->
        val on = i == state.color
        Box(
            Modifier.size(52.dp, 48.dp).clip(BrickShape)
                .selectable(on, role = Role.RadioButton) { state.color = i }.semantics { contentDescription = g.name }
                .then(if (on) Modifier.border(2.dp, t.ink, BrickShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(38.dp, 20.dp).background(g.face(t), BrickShape)) }
    }
}

@Composable
private fun SlotEditor(state: FormState) {
    var editing by remember { mutableStateOf<Slot?>(null) }
    state.slots.forEach { slot ->
        key(slot.id) {
            fun put(new: Slot) {
                val i = state.slots.indexOfFirst { it.id == slot.id }
                if (i >= 0) state.slots[i] = new
            }
            Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(slot.label, { put(slot.copy(label = it)) }, "Label, optional", "Label for ${clock(slot.time)}", Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                TimeButton(slot.time) { editing = slot }
                if (state.slots.size > 1) Remove("Remove ${slot.label.ifBlank { clock(slot.time) }}") { state.slots.removeAll { it.id == slot.id } }
            }
        }
    }
    Press("Add a time", {
        val last = state.slots.maxOfOrNull { it.time } ?: at(8)
        state.slots.add(Slot(label = "", time = if (last.hour < 22) last.plusHours(1) else last))
    }, look = Look.LINE)
    editing?.let { slot ->
        TimeSheet(slot.label.ifBlank { "Time" }, slot.time, { editing = null }) { picked ->
            val i = state.slots.indexOfFirst { it.id == slot.id }
            if (i >= 0) state.slots[i] = state.slots[i].copy(time = picked)
        }
    }
}

@Composable
private fun SpreadEditor(state: FormState) {
    var pickFrom by remember { mutableStateOf(false) }
    var pickUntil by remember { mutableStateOf(false) }
    Line("Times a day") { Stepper(state.count, 1..24, "times") { state.count = it } }
    Line("First") { TimeButton(state.from) { pickFrom = true } }
    Line("Last") { TimeButton(state.until) { pickUntil = true } }
    if (state.count == 1 || state.until > state.from) T(
        spread(state.count, state.from, state.until).joinToString(",  ") { clock(it) }, Type.small, color = tones.soft,
    )
    if (pickFrom) TimeSheet("First", state.from, { pickFrom = false }) { state.from = it }
    if (pickUntil) TimeSheet("Last", state.until, { pickUntil = false }) { state.until = it }
}

@Composable
private fun Line(text: String, content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        T(text, modifier = Modifier.weight(1f))
        content()
    }

@Composable
private fun TimeButton(time: LocalTime, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).widthIn(min = 104.dp).clip(BrickShape).background(tones.panel)
        .border(1.5.dp, tones.line, BrickShape)
        .clickable(role = Role.Button, onClickLabel = "Change time", onClick = onClick).padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center,
) { T(clock(time), Type.strong) }

@Composable
private fun Remove(label: String, onClick: () -> Unit) {
    val soft = tones.soft
    Box(
        Modifier.size(48.dp).clip(BrickShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
            val w = 2.dp.toPx()
            drawLine(soft, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(size.width, size.height), w)
            drawLine(soft, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), w)
        }
    }
}

@Composable
private fun Offsets(state: FormState) {
    val soft = tones.soft
    fun flip(m: Int, on: Boolean) { if (on) state.offsets.add(m) else state.offsets.remove(m) }

    @Composable
    fun row(minutes: List<Int>, word: String) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        minutes.forEach { m ->
            Toggle("${kotlin.math.abs(m)}", m in state.offsets, Modifier.weight(1f), "${kotlin.math.abs(m)} minutes $word") { flip(m, it) }
        }
    }
    T("Minutes before", Type.small, Modifier.padding(bottom = 6.dp), color = soft)
    row(listOf(-60, -30, -20, -15, -10, -5), "before")
    Spacer(Modifier.height(12.dp))
    Toggle("Right on time", 0 in state.offsets, Modifier.fillMaxWidth()) { flip(0, it) }
    Spacer(Modifier.height(12.dp))
    T("Minutes after, only if it is still open", Type.small, Modifier.padding(bottom = 6.dp), color = soft)
    row(listOf(5, 10, 15, 20, 30, 60), "after")
    Spacer(Modifier.height(12.dp))
    val n = state.offsets.size
    val times = if (state.spreading) state.count else state.slots.size
    T(
        when {
            n == 0 -> "No reminders. You will have to remember by yourself."
            times == 1 -> "Up to $n a day."
            else -> "Up to $n for each time, ${n * times} a day. They stop once you mark it done."
        }, Type.small, color = soft,
    )
}
