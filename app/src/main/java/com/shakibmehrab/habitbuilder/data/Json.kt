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
    }))
    .put("offsets", JSONArray(offsets))
    .put("alert", alert.name).put("status", status.name)
    .put("attempt", attempt).put("updatedAt", updatedAt)
    .toString()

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
            Slot(s.getString("id"), s.getString("label"), LocalTime.parse(s.getString("time")))
        },
        offsets = List(offsetArray.length()) { offsetArray.getInt(it) },
        alert = AlertStyle.valueOf(getString("alert")),
        status = Status.valueOf(getString("status")),
        attempt = getInt("attempt"),
        updatedAt = getLong("updatedAt"),
    )
}
