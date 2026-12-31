package com.shakibmehrab.habitbuilder

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.shakibmehrab.habitbuilder.backup.Backup
import com.shakibmehrab.habitbuilder.data.Habit
import com.shakibmehrab.habitbuilder.ui.*
import com.shakibmehrab.habitbuilder.update.Updates
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime

private sealed interface Screen {
    data object Today : Screen
    data object Archive : Screen
    data object Settings : Screen
    data class Detail(val id: String) : Screen
    data class Form(val state: FormState) : Screen
}

class MainActivity : ComponentActivity() {
    /** Bumped on resume so permission warnings refresh after a trip to Settings. */
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { Root() } }
    }

    override fun onResume() {
        super.onResume()
        resumes++
        Widget.refresh(this)
        App.updates.back()
        App.updates.checkNowAndThen()
    }

    override fun onStop() {
        super.onStop()
        App.backup.leaving()
    }

    @Composable
    private fun Root() {
        val store = App.store
        val book by store.book.collectAsState()
        val backup by App.backup.state.collectAsState()
        val update by App.updates.state.collectAsState()
        var stack by remember { mutableStateOf(listOf<Screen>(Screen.Today)) }
        val now by produceState(LocalDateTime.now(), resumes) {
            while (true) {
                value = LocalDateTime.now()
                delay(15_000)
            }
        }
        val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumes++ }
        val back = { stack = if (stack.size > 1) stack.dropLast(1) else listOf(Screen.Today) }
        val form = { old: Habit?, starter: Starter -> stack = stack + Screen.Form(FormState(old, starter)) }
        BackHandler(stack.size > 1 || stack.last() != Screen.Today) { back() }

        val screen = stack.last()
        Column(Modifier.fillMaxSize().background(tones.ground).safeDrawingPadding()) {
            Box(Modifier.weight(1f)) {
                when (screen) {
                    Screen.Today -> Today(
                        book, now, warning(backup.clash, update) { stack = stack + Screen.Settings },
                        onMark = { h, d, s, on -> store.mark(h.id, d, s.id, on) },
                        onOpen = { stack = stack + Screen.Detail(it.id) },
                        onStarter = { form(null, it) },
                        onBuilt = { store.archive(it) },
                        onExtend = { store.save(it.copy(goalDays = it.dayNumber(LocalDate.now()) + 9)) },
                        onRetry = { store.retry(it, LocalDate.now()) },
                        onSettings = { stack = stack + Screen.Settings },
                        onFade = { h, yes ->
                            val today = LocalDate.now()
                            store.save(
                                if (yes) h.copy(fade = book.fadeOn(h, today) + 1, fadeOn = today, fadeAsk = null)
                                else h.copy(fadeAsk = today.plusDays(7))
                            )
                        },
                    )
                    Screen.Settings -> {
                        Settings(
                            backup.takeIf { Backup.available },
                            BackupActions(
                                signIn = App.backup::signIn,
                                changePassword = { App.backup.changePassword(it) },
                                signOut = { App.backup.signOut() },
                                erase = { App.backup.erase() },
                                keepPhone = { App.backup.keepPhone() },
                                keepCloud = { App.backup.keepCloud() },
                            ),
                            Widget.pin(this@MainActivity),
                            update.takeIf { Updates.available }, { App.updates.check() }, { App.updates.install() }, back,
                        )
                    }
                    Screen.Archive -> Archive(book, { store.retry(it, LocalDate.now()); stack = listOf(Screen.Today) }, store::delete)
                    is Screen.Detail -> {
                        val habit = book.active.find { it.id == screen.id }
                        if (habit == null) LaunchedEffect(Unit) { back() }
                        else Detail(
                            book, habit, now, back, { form(habit, starters.last()) },
                            { d, s, on, late -> store.mark(habit.id, d, s.id, on, late) },
                            { store.save(habit.copy(fade = 0, fadeOn = null, fadeAsk = LocalDate.now().plusDays(7))) },
                            { store.archive(habit) }, { store.delete(habit) },
                        )
                    }
                    is Screen.Form -> key(screen) {
                        Form(screen.state, now.toLocalDate(), back) {
                            store.save(it)
                            back()
                            if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
            }
            if (screen == Screen.Today || screen == Screen.Archive) Bar(screen, { stack = listOf(it) }) { form(null, starters.last()) }
        }
    }

    @Composable
    private fun Bar(screen: Screen, onGo: (Screen) -> Unit, onNew: () -> Unit) {
        val t = tones
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(t.line))
        Row(Modifier.fillMaxWidth().padding(20.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(Screen.Today to "Today", Screen.Archive to "Archive").forEach { (to, name) ->
                val on = screen == to
                Box(
                    Modifier.heightIn(min = 48.dp).selectable(on, role = Role.Tab) { onGo(to) }.padding(end = 22.dp),
                    contentAlignment = Alignment.Center,
                ) { T(name, Type.strong, color = if (on) t.ink else t.soft) }
            }
            Spacer(Modifier.weight(1f))
            Press("New habit", onNew)
        }
    }

    /** The one thing most likely to stop reminders right now, if any. */
    @SuppressLint("BatteryLife")
    private fun warning(clash: Boolean, update: Updates.State, onSettings: () -> Unit): Warning? {
        resumes
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return Warning(
            "Notifications are off", "No reminder can reach you until they are allowed.", "Turn on",
            { open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) },
        )
        if (Backup.available && clash) return Warning(
            "Your backup is different", "Choose which habits to keep. Until then nothing is backed up.", "Choose", onSettings,
        )
        if (update.release != null && !update.hidden) return Warning(
            "Version ${update.release.name} is ready", update.words(), "Update", { App.updates.install() }, { App.updates.later() },
        )
        val prefs = getPreferences(MODE_PRIVATE)
        val free = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        if (free || prefs.getBoolean("batteryHidden", false)) return null
        return Warning(
            "Battery saving may delay reminders",
            "Find Habit Builder in the list and stop optimising it, so reminders come on time.", "Open settings",
            { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
            { prefs.edit { putBoolean("batteryHidden", true) }; resumes++ },
        )
    }

    private fun open(intent: Intent) = try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
