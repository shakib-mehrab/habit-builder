package com.shakibmehrab.habitbuilder.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * All habits and marks, on the phone. Habits are stored as JSON documents so they can be
 * copied to MongoDB unchanged once sync exists. The data is small, so it is held in memory.
 */
class Store(context: Context, private val onChange: () -> Unit) {
    private val db = Db(context).writableDatabase
    private val _book = MutableStateFlow(load())
    val book: StateFlow<Book> = _book.asStateFlow()

    @Synchronized
    fun save(habit: Habit) {
        val stamped = habit.copy(updatedAt = System.currentTimeMillis())
        db.insertWithOnConflict("habit", null, ContentValues().apply {
            put("id", stamped.id)
            put("doc", stamped.toJson())
        }, SQLiteDatabase.CONFLICT_REPLACE)
        val now = _book.value
        val known = now.habits.any { it.id == stamped.id }
        publish(now.copy(habits = if (known) now.habits.map { if (it.id == stamped.id) stamped else it } else now.habits + stamped))
    }

    @Synchronized
    fun delete(habit: Habit) {
        db.delete("mark", "habit = ?", arrayOf(habit.id))
        db.delete("habit", "id = ?", arrayOf(habit.id))
        val now = _book.value
        publish(now.without(habit.id).copy(habits = now.habits.filter { it.id != habit.id }))
    }

    @Synchronized
    fun mark(habitId: String, date: LocalDate, slotId: String, done: Boolean, late: Boolean = false) {
        val mark = Mark(habitId, date, slotId)
        if (done) {
            db.insertWithOnConflict("mark", null, ContentValues().apply {
                put("habit", habitId)
                put("day", date.toString())
                put("slot", slotId)
                put("late", if (late) 1 else 0)
            }, SQLiteDatabase.CONFLICT_REPLACE)
        } else {
            db.delete("mark", "habit = ? AND day = ? AND slot = ?", arrayOf(habitId, date.toString(), slotId))
        }
        val now = _book.value
        publish(
            now.copy(
                marks = if (done) now.marks + mark else now.marks - mark,
                late = if (done && late) now.late + mark else now.late - mark,
            )
        )
    }

    fun export(): String = book.value.toJson()

    /** Swaps everything on the phone for a backup. A broken backup changes nothing. */
    @Synchronized
    fun replace(doc: String) {
        val new = bookFromJson(doc)
        db.beginTransaction()
        try {
            db.delete("mark", null, null)
            db.delete("habit", null, null)
            new.habits.forEach { h ->
                db.insertOrThrow("habit", null, ContentValues().apply {
                    put("id", h.id)
                    put("doc", h.toJson())
                })
            }
            new.marks.forEach { m ->
                db.insertOrThrow("mark", null, ContentValues().apply {
                    put("habit", m.habitId)
                    put("day", m.date.toString())
                    put("slot", m.slotId)
                    put("late", if (m in new.late) 1 else 0)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        publish(new)
    }

    fun archive(habit: Habit) = save(habit.copy(status = Status.ARCHIVED))

    /** Starts over from [today] with an empty wall. */
    @Synchronized
    fun retry(habit: Habit, today: LocalDate) {
        db.delete("mark", "habit = ?", arrayOf(habit.id))
        _book.value = _book.value.without(habit.id)
        save(
            habit.copy(
                status = Status.ACTIVE, start = today,
                slots = habit.slots.filter { it.until == null }.map { it.copy(since = null) }, attempt = habit.attempt + 1,
                fade = 0, fadeOn = null, fadeAsk = null,
            )
        )
    }

    private fun Book.without(habitId: String) = copy(
        marks = marks.filterTo(HashSet()) { it.habitId != habitId },
        late = late.filterTo(HashSet()) { it.habitId != habitId },
    )

    private fun publish(book: Book) {
        _book.value = book
        onChange()
    }

    private fun load(): Book {
        val habits = db.rawQuery("SELECT doc FROM habit ORDER BY rowid", null).use { c ->
            buildList { while (c.moveToNext()) add(habitFromJson(c.getString(0))) }
        }
        val marks = HashSet<Mark>()
        val late = HashSet<Mark>()
        db.rawQuery("SELECT habit, day, slot, late FROM mark", null).use { c ->
            while (c.moveToNext()) {
                val mark = Mark(c.getString(0), LocalDate.parse(c.getString(1)), c.getString(2))
                marks += mark
                if (c.getInt(3) == 1) late += mark
            }
        }
        return Book(habits, marks, late)
    }

    private class Db(context: Context) : SQLiteOpenHelper(context, "habits.db", null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE habit (id TEXT PRIMARY KEY, doc TEXT NOT NULL)")
            db.execSQL("CREATE TABLE mark (habit TEXT NOT NULL, day TEXT NOT NULL, slot TEXT NOT NULL, late INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (habit, day, slot))")
        }

        override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
            if (old < 2) db.execSQL("ALTER TABLE mark ADD COLUMN late INTEGER NOT NULL DEFAULT 0")
        }
    }
}
