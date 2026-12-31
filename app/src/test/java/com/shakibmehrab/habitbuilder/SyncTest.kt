package com.shakibmehrab.habitbuilder

import com.shakibmehrab.habitbuilder.backup.*
import com.shakibmehrab.habitbuilder.data.*
import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.time.LocalDate
import java.time.LocalTime

/** Two pretend phones against a tiny stand-in for the server, over real HTTP. */
class SyncTest {
    private var doc: String? = null
    private var version = 0
    private var sessionsValid = true
    private var down = false
    private var refuse = 0

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/api/") { x ->
            val body = x.requestBody.readBytes().decodeToString()
            val path = x.requestURI.path.substringAfterLast("/")
            val session = path == "session" || (path == "account" && x.requestMethod == "POST")
            val (code, answer) = when {
                down -> 500 to "{}"
                session && refuse != 0 -> refuse to "{}"
                session -> 200 to """{"token":"t"}"""
                !sessionsValid || x.requestHeaders.getFirst("Authorization") != "Bearer t" -> 401 to "{}"
                x.requestMethod == "GET" -> doc?.let { 200 to JSONObject().put("doc", it).put("version", version).toString() } ?: (404 to "{}")
                x.requestMethod == "PUT" -> JSONObject(body).let {
                    if (it.getInt("base") != version) 409 to "{}"
                    else { doc = it.getString("doc"); version++; 200 to """{"version":$version}""" }
                }
                else -> { doc = null; version = 0; 200 to "{}" }
            }
            val bytes = answer.toByteArray()
            x.sendResponseHeaders(code, bytes.size.toLong())
            x.responseBody.use { it.write(bytes) }
        }
        start()
    }

    @After fun stop() = server.stop(0)

    private inner class Phone(var habits: String = "") : Memory, Local {
        override var token: String? = null
        override var email: String? = null
        override var seen = 0
        override var dirty = false
        override var clash = false
        override fun isEmpty() = habits.isEmpty()
        override fun export() = habits
        override fun replace(doc: String) { habits = doc }
        val sync = Sync(Cloud("http://127.0.0.1:${server.address.port}"), this, this)
        fun edit(to: String) { habits = to; dirty = true }
    }

    @Test fun firstSignInUploadsAndANewPhoneRestores() {
        val old = Phone("mine").apply { sync.signIn("a@b", "password", false) }
        assertEquals("mine", doc)
        assertFalse(old.dirty)
        val new = Phone().apply { sync.signIn("a@b", "password", false) }
        assertEquals("mine", new.habits)
        new.edit("more"); new.sync.push()
        assertEquals("more", doc)
    }

    @Test fun differentHabitsAskInsteadOfOverwriting() {
        Phone("one").sync.signIn("a@b", "password", false)
        val two = Phone("two").apply { sync.signIn("a@b", "password", false) }
        assertTrue(two.clash)
        two.sync.push()
        assertEquals("one", doc)
        assertEquals("two", two.habits)
        two.sync.keepPhone()
        assertEquals("two", doc)
        assertFalse(two.clash)
    }

    @Test fun aPhoneThatFellBehindCannotOverwrite() {
        val a = Phone("one").apply { sync.signIn("a@b", "password", false) }
        val b = Phone().apply { sync.signIn("a@b", "password", false) }
        b.edit("newer"); b.sync.push()
        a.edit("stale")
        assertThrows(Cloud.ChangedElsewhere::class.java) { a.sync.push() }
        assertTrue(a.clash && a.dirty)
        assertEquals("newer", doc)
        a.sync.keepCloud()
        assertEquals("newer", a.habits)
        assertFalse(a.clash || a.dirty)
    }

    @Test fun aRefusedLoginChangesNothing() {
        val a = Phone("one")
        for (code in listOf(401, 409, 429)) {
            refuse = code
            assertThrows(Cloud.Refused::class.java) { a.sync.signIn("a@b", "password", code == 409) }
        }
        assertNull(a.token)
        assertNull(a.email)
        assertNull(doc)
    }

    @Test fun offlineChangesWait() {
        val a = Phone("one").apply { sync.signIn("a@b", "password", false) }
        down = true
        a.edit("later")
        assertThrows(IOException::class.java) { a.sync.push() }
        assertTrue(a.dirty)
        down = false
        a.sync.push()
        assertEquals("later", doc)
    }

    @Test fun anEndedSessionSignsOutButKeepsHabits() {
        val a = Phone("one").apply { sync.signIn("a@b", "password", false) }
        sessionsValid = false
        a.edit("two")
        assertThrows(Cloud.SignedOut::class.java) { a.sync.push() }
        assertNull(a.token)
        assertEquals("two", a.habits)
    }

    @Test fun eraseRemovesOnlyTheCloudCopy() {
        val a = Phone("one").apply { sync.signIn("a@b", "password", false) }
        a.sync.erase()
        assertNull(doc)
        assertNull(a.token)
        assertEquals("one", a.habits)
    }

    @Test fun aBookSurvivesTheTrip() {
        val day = LocalDate.of(2027, 1, 1)
        val h = Habit(
            id = "h", name = "পানি \"8\"", color = 4, goalDays = 66, start = day, offsets = listOf(-10, 0), cue = "Isha",
            fade = 1, fadeOn = day.plusDays(7), updatedAt = 5,
            slots = listOf(Slot("a", "Fajr", LocalTime.of(5, 0), until = day.plusDays(3)), Slot("b", "", LocalTime.of(9, 0), since = day.plusDays(3))),
        )
        val book = Book(listOf(h), setOf(Mark("h", day, "a"), Mark("h", day, "b")), setOf(Mark("h", day, "b")))
        assertEquals(book, bookFromJson(book.toJson()))
        assertEquals(book.toJson(), bookFromJson(book.toJson()).toJson())
        // A habit saved by version 0.1 has none of the newer fields.
        val old = """{"id":"x","name":"GYM","color":3,"goalDays":30,"start":"2026-12-31","slots":[{"id":"s","label":"","time":"20:00"}],"offsets":[0],"alert":"NOTIFICATION","status":"ACTIVE","attempt":1,"updatedAt":1}"""
        assertEquals("", habitFromJson(old).cue)
        assertNull(habitFromJson(old).slots[0].since)
    }
}
