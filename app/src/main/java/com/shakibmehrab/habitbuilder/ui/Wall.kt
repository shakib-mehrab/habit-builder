package com.shakibmehrab.habitbuilder.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The plan as a wall in running bond, day 1 at the bottom left. A kept day is a full brick,
 * a partly kept day is filled as far as it got, a missed day stays a dashed hole. A day that was
 * made up later is whole again but keeps its crack.
 *
 * @param today index of today's brick; outside the range when the plan has not begun or is over.
 */
@Composable
fun Wall(
    fills: List<Float>, today: Int, face: Color, label: String, modifier: Modifier = Modifier,
    brickHeight: Dp = 14.dp, picked: Int? = null, mended: Set<Int> = emptySet(), onPick: ((Int) -> Unit)? = null,
) {
    val t = tones
    val across = if (fills.size <= 14) 5 else if (fills.size <= 45) 7 else 10
    val rows = (fills.size + across - 1) / across
    val gap = 3.dp
    val todayFill by animateFloatAsState(
        fills.getOrElse(today) { 0f }, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "brick",
    )
    val pick by rememberUpdatedState(onPick)
    val tap = if (onPick == null) Modifier else Modifier.pointerInput(fills.size) {
        detectTapGestures { p ->
            val pitchX = (size.width + gap.toPx()) / (across + .5f)
            val pitchY = (brickHeight + gap).toPx()
            val row = rows - 1 - (p.y / pitchY).toInt().coerceIn(0, rows - 1)
            val col = ((p.x - if (row % 2 == 1) pitchX / 2 else 0f) / pitchX).toInt().coerceIn(0, across - 1)
            val i = row * across + col
            if (i < fills.size) pick?.invoke(i)
        }
    }
    Canvas(
        modifier.fillMaxWidth().height(brickHeight * rows + gap * (rows - 1)).then(tap)
            .semantics { contentDescription = label }
    ) {
        val g = gap.toPx()
        val w = (size.width + g) / (across + .5f) - g
        val h = brickHeight.toPx()
        val round = CornerRadius(2.dp.toPx())
        val thin = 1.5.dp.toPx()
        fills.forEachIndexed { i, stored ->
            val row = i / across
            val x = (i % across) * (w + g) + if (row % 2 == 1) (w + g) / 2 else 0f
            val y = (rows - 1 - row) * (h + g)
            val at = Offset(x, y)
            val brick = Size(w, h)
            val fill = if (i == today) todayFill.coerceIn(0f, 1f) else stored
            when {
                fill >= .999f -> {
                    drawRoundRect(face, at, brick, round)
                    if (i in mended) {
                        val crack = Path().apply {
                            moveTo(x + w * .60f, y)
                            lineTo(x + w * .46f, y + h * .38f)
                            lineTo(x + w * .56f, y + h * .58f)
                            lineTo(x + w * .40f, y + h)
                        }
                        drawPath(crack, t.ground, style = Stroke(2.dp.toPx()))
                    }
                }
                fill > 0f -> {
                    drawRoundRect(face.copy(alpha = .28f), at, brick, round)
                    clipRect(x, y, x + w * fill, y + h) { drawRoundRect(face, at, brick, round) }
                }
                i < today -> drawRoundRect(
                    t.line, at + Offset(thin / 2, thin / 2), Size(w - thin, h - thin), round,
                    style = Stroke(thin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(thin * 2.4f, thin * 2f))),
                )
                else -> drawRoundRect(t.line.copy(alpha = .38f), at, brick, round)
            }
            if (i == picked || (picked == null && i == today && fill < 1f)) {
                val s = 2.dp.toPx()
                drawRoundRect(
                    if (picked == null) face else t.ink, at + Offset(s / 2, s / 2), Size(w - s, h - s), round, style = Stroke(s),
                )
            }
        }
    }
}
