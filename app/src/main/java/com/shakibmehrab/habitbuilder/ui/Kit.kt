package com.shakibmehrab.habitbuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.LocalTime

/** Bricks are nearly square-cornered; so is everything else. */
val BrickShape = RoundedCornerShape(3.dp)

@Composable
fun T(
    text: String, style: TextStyle = Type.body, modifier: Modifier = Modifier,
    color: Color = tones.ink, align: TextAlign = TextAlign.Start, maxLines: Int = Int.MAX_VALUE,
) = BasicText(
    text, modifier, style.copy(color = color, textAlign = align),
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = T(text, Type.head, modifier.semantics { heading() })

enum class Look { SOLID, LINE, BARE }

@Composable
fun Press(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    look: Look = Look.SOLID, face: Color = tones.ink, on: Color = tones.ground, enabled: Boolean = true,
) {
    val base = modifier
        .heightIn(min = 48.dp)
        .alpha(if (enabled) 1f else .4f)
        .clip(BrickShape)
        .then(
            when (look) {
                Look.SOLID -> Modifier.background(face)
                Look.LINE -> Modifier.border(1.5.dp, tones.line, BrickShape)
                Look.BARE -> Modifier
            }
        )
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = if (look == Look.BARE) 8.dp else 18.dp, vertical = 12.dp)
    Box(base, contentAlignment = Alignment.Center) {
        T(text, Type.strong, color = if (look == Look.SOLID) on else tones.ink, align = TextAlign.Center)
    }
}

/** Multi-choice chip. */
@Composable
fun Toggle(text: String, on: Boolean, modifier: Modifier = Modifier, label: String = text, onChange: (Boolean) -> Unit) {
    val t = tones
    Box(
        modifier.heightIn(min = 48.dp).clip(BrickShape)
            .background(if (on) t.ink else Color.Transparent)
            .border(1.5.dp, if (on) t.ink else t.line, BrickShape)
            .toggleable(on, role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = label }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, Type.strong, color = if (on) t.ground else t.ink) }
}

/** One of a few options, joined together. */
@Composable
fun <V> Pick(options: List<Pair<V, String>>, value: V, modifier: Modifier = Modifier, onPick: (V) -> Unit) {
    val t = tones
    Row(modifier.fillMaxWidth().clip(BrickShape).border(1.5.dp, t.line, BrickShape)) {
        options.forEach { (v, text) ->
            val on = v == value
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).background(if (on) t.ink else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onPick(v) }.padding(horizontal = 8.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { T(text, Type.strong, color = if (on) t.ground else t.ink, align = TextAlign.Center) }
        }
    }
}

@Composable
fun Stepper(value: Int, range: IntRange, what: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SignButton(plus = false, "Fewer $what", value > range.first) { onChange(value - 1) }
        T("$value", Type.title, Modifier.widthIn(min = 64.dp), align = TextAlign.Center)
        SignButton(plus = true, "More $what", value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun SignButton(plus: Boolean, label: String, enabled: Boolean, onClick: () -> Unit) {
    val t = tones
    Box(
        Modifier.size(48.dp).alpha(if (enabled) 1f else .35f).clip(BrickShape).border(1.5.dp, t.line, BrickShape)
            .clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val w = 2.dp.toPx()
            drawLine(t.ink, Offset(0f, center.y), Offset(size.width, center.y), w)
            if (plus) drawLine(t.ink, Offset(center.x, 0f), Offset(center.x, size.height), w)
        }
    }
}

@Composable
fun Tick(color: Color, size: Dp = 14.dp) = Canvas(Modifier.size(size)) {
    val s = this.size
    val path = Path().apply {
        moveTo(s.width * .06f, s.height * .55f)
        lineTo(s.width * .37f, s.height * .85f)
        lineTo(s.width * .95f, s.height * .15f)
    }
    drawPath(path, color, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter))
}

@Composable
fun BackButton(onClick: () -> Unit) {
    val ink = tones.ink
    Box(
        Modifier.size(48.dp).clip(BrickShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Back" },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.size(20.dp, 14.dp)) {
            val w = 2.2.dp.toPx()
            drawLine(ink, Offset(w, center.y), Offset(size.width, center.y), w)
            drawLine(ink, Offset(w * .6f, center.y), Offset(size.height / 2, 0f), w, StrokeCap.Square)
            drawLine(ink, Offset(w * .6f, center.y), Offset(size.height / 2, size.height), w, StrokeCap.Square)
        }
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, label: String, modifier: Modifier = Modifier, style: TextStyle = Type.body,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), hidden: Boolean = false,
) {
    val t = tones
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = label },
        textStyle = style.copy(color = t.ink), singleLine = true, cursorBrush = SolidColor(t.ink),
        keyboardOptions = keyboard, visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { inner ->
            Column {
                Box(Modifier.heightIn(min = 46.dp).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) T(hint, style, color = t.soft, maxLines = 1)
                    inner()
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(t.line))
            }
        },
    )
}

@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onClose) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(tones.panel).padding(24.dp),
        content = content,
    )
}

@Composable
fun Confirm(title: String, text: String, yes: String, onClose: () -> Unit, onYes: () -> Unit) = Sheet(onClose) {
    Heading(title)
    Spacer(Modifier.height(8.dp))
    T(text, color = tones.soft)
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Press("Cancel", onClose, Modifier.weight(1f), Look.LINE)
        Press(yes, { onClose(); onYes() }, Modifier.weight(1f))
    }
}

/** Time chooser made of two drums and an am/pm switch. */
@Composable
fun TimeSheet(title: String, start: LocalTime, onClose: () -> Unit, onPick: (LocalTime) -> Unit) = Sheet(onClose) {
    var hour by remember { mutableIntStateOf((start.hour + 11) % 12) }
    var minute by remember { mutableIntStateOf(start.minute) }
    var pm by remember { mutableStateOf(start.hour >= 12) }
    Heading(title)
    Spacer(Modifier.height(16.dp))
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(ROW).background(tones.ground, BrickShape))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Drum(12, hour, "Hour", Modifier.weight(1f), { "${it + 1}" }) { hour = it }
            T(":", Type.title)
            Drum(60, minute, "Minute", Modifier.weight(1f), { "%02d".format(it) }) { minute = it }
        }
    }
    Spacer(Modifier.height(16.dp))
    Pick(listOf(false to "am", true to "pm"), pm) { pm = it }
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Press("Cancel", onClose, Modifier.weight(1f), Look.LINE)
        Press("Set time", {
            onPick(LocalTime.of((hour + 1) % 12 + if (pm) 12 else 0, minute))
            onClose()
        }, Modifier.weight(1f))
    }
}

private val ROW = 52.dp

@Composable
private fun Drum(count: Int, start: Int, label: String, modifier: Modifier, text: (Int) -> String, onChange: (Int) -> Unit) {
    val turns = 200
    val state = rememberLazyListState(count * turns / 2 + start)
    val haptic = LocalHapticFeedback.current
    val half = with(androidx.compose.ui.platform.LocalDensity.current) { ROW.toPx() / 2 }
    val centre by remember {
        derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > half) 1 else 0 }
    }
    var moved by remember { mutableStateOf(false) }
    LaunchedEffect(centre) {
        if (moved) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        moved = true
        onChange(centre % count)
    }
    LazyColumn(
        modifier.height(ROW * 3).semantics { contentDescription = "$label, ${text(centre % count)}" },
        state, contentPadding = PaddingValues(vertical = ROW),
        flingBehavior = rememberSnapFlingBehavior(state), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(count * turns) { i ->
            Box(Modifier.fillMaxWidth().height(ROW), contentAlignment = Alignment.Center) {
                T(text(i % count), Type.title, color = if (i == centre) tones.ink else tones.soft.copy(alpha = .6f))
            }
        }
    }
}
