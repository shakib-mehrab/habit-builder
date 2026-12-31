package com.shakibmehrab.habitbuilder.update

import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** The newest published version, as `update.json` next to the app file on GitHub describes it. */
data class Release(val code: Int, val name: String, val notes: String, val apk: String, val size: Long, val sha256: String) {
    fun matches(file: File): Boolean = file.length() == size && sha256Of(file).equals(sha256, ignoreCase = true)
}

fun releaseFromJson(text: String): Release = JSONObject(text).run {
    Release(getInt("code"), getString("name"), optString("notes"), getString("apk"), getLong("size"), getString("sha256"))
}

fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
