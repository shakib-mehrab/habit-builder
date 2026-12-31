package com.shakibmehrab.habitbuilder.backup

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import com.shakibmehrab.habitbuilder.App
import com.shakibmehrab.habitbuilder.BuildConfig
import com.shakibmehrab.habitbuilder.data.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.util.concurrent.Executors

/** Optional copy of the habits in the user's account. The app never needs it to work. */
class Backup(private val context: Context, store: Store) {
    data class State(val email: String?, val clash: Boolean, val waiting: Boolean, val busy: Boolean = false, val note: String? = null)

    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val worker = Executors.newSingleThreadExecutor()

    private val memory = object : Memory {
        override var token by Text("token")
        override var email by Text("email")
        override var seen: Int
            get() = prefs.getInt("seen", 0)
            set(v) = prefs.edit { putInt("seen", v) }
        override var dirty: Boolean
            get() = prefs.getBoolean("dirty", false)
            set(v) = prefs.edit { putBoolean("dirty", v) }
        override var clash: Boolean
            get() = prefs.getBoolean("clash", false)
            set(v) = prefs.edit { putBoolean("clash", v) }
    }

    private val sync = Sync(Cloud(BuildConfig.BACKUP_URL), memory, object : Local {
        override fun isEmpty() = store.book.value.habits.isEmpty()
        override fun export() = store.export()
        override fun replace(doc: String) = try {
            store.replace(doc)
        } catch (e: RuntimeException) {
            throw IOException("The backup could not be read", e)
        }
    })

    private val _state = MutableStateFlow(read())
    val state = _state.asStateFlow()

    /** Called after every change to the habits. Sends them within about a minute, once there is a network. */
    fun changed() {
        if (memory.token == null) return
        memory.dirty = true
        _state.value = read(_state.value.busy)
        context.getSystemService(JobScheduler::class.java).schedule(
            JobInfo.Builder(1, ComponentName(context, BackupJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                // No deadline: with one, Android may hold the job back on mobile data.
                .setMinimumLatency(15_000)
                .setPersisted(true)
                .build()
        )
    }

    fun signIn(email: String, password: String, new: Boolean) = run { sync.signIn(email, password, new) }
    fun changePassword(password: String) = run(success = "Password changed. Other phones are signed out.") { sync.changePassword(password) }
    fun keepPhone() = run { sync.keepPhone() }
    fun keepCloud() = run { sync.keepCloud() }
    fun signOut() = run { sync.signOut() }
    fun erase() = run { sync.erase() }
    fun sendNow(done: (Boolean) -> Unit = {}) = run(done) { sync.push() }
    /** The app is still awake when the user leaves it, so this does not depend on the job. */
    fun leaving() {
        if (memory.token != null && memory.dirty && !memory.clash) sendNow()
    }

    private fun run(done: (Boolean) -> Unit = {}, success: String? = null, work: () -> Unit) {
        _state.value = read(busy = true)
        worker.execute {
            var retry = false
            val note = try {
                work()
                success
            } catch (e: Cloud.Refused) {
                e.message
            } catch (_: Cloud.SignedOut) {
                "You were signed out. Sign in again to keep backing up."
            } catch (_: Cloud.ChangedElsewhere) {
                null
            } catch (_: IOException) {
                retry = true
                "Could not reach the backup. Your habits are safe on this phone."
            }
            _state.value = read(note = note)
            done(retry)
        }
    }

    private fun read(busy: Boolean = false, note: String? = null) = State(memory.email, memory.clash, memory.dirty, busy, note)

    private inner class Text(private val key: String) {
        operator fun getValue(owner: Any?, p: kotlin.reflect.KProperty<*>): String? = prefs.getString(key, null)
        operator fun setValue(owner: Any?, p: kotlin.reflect.KProperty<*>, v: String?) = prefs.edit { putString(key, v) }
    }

    companion object {
        /** False in a build that was made without a server address. */
        val available = BuildConfig.BACKUP_URL.isNotEmpty()
    }
}

class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        App.backup.sendNow { retry -> jobFinished(params, retry) }
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
