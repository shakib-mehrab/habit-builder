package com.shakibmehrab.habitbuilder.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

fun Habit.toJson(): String = JSONObject()
    .put("id", id).put("name", name).put("color", color)
    .put("goalDays", goalDays).put("start", start.toString())
    .put("slots", JSONArray(slots.map {
        JSONObject().put("id", it.id).put("label", it.label).put("time", it.time.toString())
            .put("since", it.since?.toString()).put("until", it.until?.toString())
    }))
    .put("offsets", JSONArray(offsets))
    .put("alert", alert.name).put("status", status.name)
    .put("attempt", attempt).put("updatedAt", updatedAt)
    .put("cue", cue).put("fade", fade)
    .put("fadeOn", fadeOn?.toString()).put("fadeAsk", fadeAsk?.toString())
    .toString()

private fun JSONObject.date(key: String): LocalDate? = optString(key).ifEmpty { null }?.let(LocalDate::parse)

/** Everything the app knows, in one text. The order is fixed so equal data gives equal text. */
fun Book.toJson(): String = JSONObject()
    .put("format", 1)
    .put("habits", JSONArray(habits.map { JSONObject(it.toJson()) }))
    .put("marks", JSONArray(
        marks.sortedWith(compareBy({ it.habitId }, { it.date }, { it.slotId })).map {
            JSONArray(listOf(it.habitId, it.date.toString(), it.slotId, if (it in late) 1 else 0))
        }
    ))
    .toString()

fun bookFromJson(text: String): Book = JSONObject(text).run {
    val habits = getJSONArray("habits")
    val rows = getJSONArray("marks")
    val marks = List(rows.length()) { i ->
        rows.getJSONArray(i).run { Mark(getString(0), LocalDate.parse(getString(1)), getString(2)) to (getInt(3) == 1) }
    }
    Book(
        List(habits.length()) { habitFromJson(habits.getJSONObject(it).toString()) },
        marks.mapTo(HashSet()) { it.first },
        marks.filter { it.second }.mapTo(HashSet()) { it.first },
    )
}

fun habitFromJson(text: String): Habit = JSONObject(text).run {
    val slotArray = getJSONArray("slots")
    val offsetArray = getJSONArray("offsets")
    Habit(
        id = getString("id"),
        name = getString("name"),
        color = getInt("color"),
        goalDays = getInt("goalDays"),
        start = LocalDate.parse(getString("start")),
        slots = List(slotArray.length()) {
            val s = slotArray.getJSONObject(it)
            Slot(s.getString("id"), s.getString("label"), LocalTime.parse(s.getString("time")), s.date("since"), s.date("until"))
        },
        offsets = List(offsetArray.length()) { offsetArray.getInt(it) },
        alert = AlertStyle.valueOf(getString("alert")),
        status = Status.valueOf(getString("status")),
        attempt = getInt("attempt"),
        updatedAt = getLong("updatedAt"),
        cue = optString("cue"),
        fade = optInt("fade"),
        fadeOn = date("fadeOn"),
        fadeAsk = date("fadeAsk"),
    )
}
