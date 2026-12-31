package com.shakibmehrab.habitbuilder.backup

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The backup service. Every call blocks, so never call it on the main thread. */
class Cloud(private val base: String) {
    class Backup(val doc: String, val version: Int)

    class SignedOut : IOException("signed out")
    class ChangedElsewhere : IOException("changed elsewhere")

    /** Trades a Google ID token for this service's own session token. */
    fun signIn(idToken: String): String =
        call("POST", "session", null, JSONObject().put("idToken", idToken)).getString("token")

    fun signOut(token: String) {
        call("DELETE", "session", token)
    }

    fun load(token: String): Backup? = try {
        call("GET", "backup", token).run { Backup(getString("doc"), getInt("version")) }
    } catch (_: NoBackup) {
        null
    }

    /** Returns the new version. [seen] is the version this phone last knew, 0 for none. */
    fun save(token: String, doc: String, seen: Int): Int =
        call("PUT", "backup", token, JSONObject().put("doc", doc).put("base", seen)).getInt("version")

    fun erase(token: String) {
        call("DELETE", "backup", token)
    }

    private class NoBackup : IOException()

    private fun call(method: String, path: String, token: String?, body: JSONObject? = null): JSONObject {
        val http = URL("$base/api/$path").openConnection() as HttpURLConnection
        try {
            http.requestMethod = method
            http.connectTimeout = 15_000
            http.readTimeout = 20_000
            token?.let { http.setRequestProperty("Authorization", "Bearer $it") }
            body?.let {
                http.doOutput = true
                http.setRequestProperty("Content-Type", "application/json")
                http.outputStream.use { out -> out.write(it.toString().toByteArray()) }
            }
            return when (val code = http.responseCode) {
                200 -> JSONObject(http.inputStream.bufferedReader().use { it.readText() })
                401 -> throw SignedOut()
                404 -> throw NoBackup()
                409 -> throw ChangedElsewhere()
                else -> throw IOException("The backup service answered $code")
            }
        } finally {
            http.disconnect()
        }
    }
}
