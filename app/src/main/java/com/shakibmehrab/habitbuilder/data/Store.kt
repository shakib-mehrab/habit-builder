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
        publish(Book(now.habits.filter { it.id != habit.id }, now.marks.filterTo(HashSet()) { it.habitId != habit.id }))
    }

    @Synchronized
    fun mark(habitId: String, date: LocalDate, slotId: String, done: Boolean) {
        val mark = Mark(habitId, date, slotId)
        if (done) {
            db.insertWithOnConflict("mark", null, ContentValues().apply {
                put("habit", habitId)
                put("day", date.toString())
                put("slot", slotId)
            }, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            db.delete("mark", "habit = ? AND day = ? AND slot = ?", arrayOf(habitId, date.toString(), slotId))
        }
        val now = _book.value
        publish(now.copy(marks = if (done) now.marks + mark else now.marks - mark))
    }

    fun archive(habit: Habit) = save(habit.copy(status = Status.ARCHIVED))

    /** Starts over from [today] with an empty wall. */
    @Synchronized
    fun retry(habit: Habit, today: LocalDate) {
        db.delete("mark", "habit = ?", arrayOf(habit.id))
        _book.value = _book.value.let { b -> b.copy(marks = b.marks.filterTo(HashSet()) { it.habitId != habit.id }) }
        save(habit.copy(status = Status.ACTIVE, start = today, attempt = habit.attempt + 1))
    }

    private fun publish(book: Book) {
        _book.value = book
        onChange()
    }

    private fun load(): Book {
        val habits = db.rawQuery("SELECT doc FROM habit ORDER BY rowid", null).use { c ->
            buildList { while (c.moveToNext()) add(habitFromJson(c.getString(0))) }
        }
        val marks = db.rawQuery("SELECT habit, day, slot FROM mark", null).use { c ->
            buildSet { while (c.moveToNext()) add(Mark(c.getString(0), LocalDate.parse(c.getString(1)), c.getString(2))) }
        }
        return Book(habits, marks)
    }

    private class Db(context: Context) : SQLiteOpenHelper(context, "habits.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE habit (id TEXT PRIMARY KEY, doc TEXT NOT NULL)")
            db.execSQL("CREATE TABLE mark (habit TEXT NOT NULL, day TEXT NOT NULL, slot TEXT NOT NULL, PRIMARY KEY (habit, day, slot))")
        }

        override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit
    }
}
