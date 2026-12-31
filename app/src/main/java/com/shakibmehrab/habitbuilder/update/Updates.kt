package com.shakibmehrab.habitbuilder.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import com.shakibmehrab.habitbuilder.App
import com.shakibmehrab.habitbuilder.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

private const val CHECK_EVERY = 6 * 60 * 60_000L

/**
 * Finds and installs new versions published on GitHub. Android itself refuses an update that was not
 * signed with the same key, so a swapped file cannot replace the app.
 */
class Updates(private val context: Context) {
    enum class Step { IDLE, CHECKING, DOWNLOADING, INSTALLING }

    data class State(
        val release: Release? = null, val step: Step = Step.IDLE, val percent: Int = 0,
        val note: String? = null, val hidden: Boolean = false,
    )

    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val worker = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    /** Quiet check when the app opens, a few times a day at most. */
    fun checkNowAndThen() {
        val since = System.currentTimeMillis() - prefs.getLong("checked", 0)
        if (since !in 0..CHECK_EVERY || _state.value.release == null && prefs.getInt("seen", 0) > BuildConfig.VERSION_CODE) check(quiet = true)
    }

    fun check(quiet: Boolean = false) {
        if (!available || _state.value.step != Step.IDLE) return
        _state.value = _state.value.copy(step = Step.CHECKING, note = null)
        worker.execute {
            _state.value = try {
                val found = releaseFromJson(open(BuildConfig.UPDATE_URL).use { it.inputStream.bufferedReader().readText() })
                prefs.edit { putLong("checked", System.currentTimeMillis()).putInt("seen", found.code) }
                if (found.code > BuildConfig.VERSION_CODE) State(found, hidden = prefs.getInt("later", 0) == found.code)
                else State(note = if (quiet) null else "You have the newest version.")
            } catch (_: IOException) {
                State(_state.value.release, note = if (quiet) null else "Could not check. Try again when you are online.")
            } catch (_: JSONException) {
                State(_state.value.release, note = if (quiet) null else "Could not check. Try again later.")
            }
        }
    }

    /** Hides the card on Today for this version. Settings still offers it. */
    fun later() {
        val release = _state.value.release ?: return
        prefs.edit { putInt("later", release.code) }
        _state.value = _state.value.copy(hidden = true)
    }

    fun install() {
        val release = _state.value.release ?: return
        if (_state.value.step != Step.IDLE) return
        _state.value = State(release, Step.DOWNLOADING)
        worker.execute {
            val file = File(context.cacheDir, "update.apk")
            try {
                download(release, file)
                if (!release.matches(file)) throw IOException("The file is damaged")
                _state.value = State(release, Step.INSTALLING)
                hand(file)
            } catch (_: IOException) {
                failed("The download did not finish. Try again.")
            } finally {
                file.delete()
            }
        }
    }

    /**
     * The user is back in the app. Android does not report a cancelled question, so if the app has not
     * been replaced a few seconds later, offer the update again.
     */
    fun back() {
        if (_state.value.step != Step.INSTALLING) return
        Handler(Looper.getMainLooper()).postDelayed({ if (_state.value.step == Step.INSTALLING) failed(null) }, 4_000)
    }

    fun failed(note: String?) {
        _state.value = State(_state.value.release, note = note)
    }

    private fun download(release: Release, to: File) = open(release.apk).use { http ->
        http.inputStream.use { input ->
            to.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    done += n
                    if (done > release.size) throw IOException("Longer than announced")
                    val percent = (done * 100 / release.size).toInt()
                    if (percent != _state.value.percent) _state.value = _state.value.copy(percent = percent)
                }
            }
        }
    }

    private fun hand(file: File) {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) } // left over from a cancelled try
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("app", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val answer = PendingIntent.getBroadcast(
                context, 3, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
            session.commit(answer.intentSender)
        }
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        useCaches = false
        if (responseCode != 200) {
            disconnect()
            throw IOException("Answered $responseCode")
        }
    }

    private inline fun <R> HttpURLConnection.use(block: (HttpURLConnection) -> R): R = try {
        block(this)
    } finally {
        disconnect()
    }

    companion object {
        val available = BuildConfig.UPDATE_URL.isNotEmpty()
    }
}

/** Hears back from Android's installer. On success the app is restarted instead. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> App.updates.failed(null)
            PackageInstaller.STATUS_FAILURE_STORAGE -> App.updates.failed("There is not enough free space for the update.")
            else -> App.updates.failed("Android did not install the update. Try again.")
        }
    }
}
