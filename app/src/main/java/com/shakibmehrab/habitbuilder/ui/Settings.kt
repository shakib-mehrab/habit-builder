package com.shakibmehrab.habitbuilder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shakibmehrab.habitbuilder.BuildConfig
import com.shakibmehrab.habitbuilder.backup.Backup
import com.shakibmehrab.habitbuilder.update.Updates

class BackupActions(
    val signIn: (email: String, password: String, new: Boolean) -> Unit, val changePassword: (String) -> Unit, val signOut: () -> Unit, val erase: () -> Unit,
    val keepPhone: () -> Unit, val keepCloud: () -> Unit,
)

@Composable
fun Settings(
    backup: Backup.State?, actions: BackupActions, onAddWidget: (() -> Unit)?,
    update: Updates.State?, onCheck: () -> Unit, onUpdate: () -> Unit, onBack: () -> Unit,
) {
    val t = tones
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(8.dp))
        BackButton(onBack)
        T("Settings", Type.huge)
        if (backup != null) BackupPart(backup, actions)
        Spacer(Modifier.height(32.dp))
        Heading("Home screen")
        Spacer(Modifier.height(6.dp))
        T("Today's bricks as a widget. Tap one to lay it without opening the app.", color = t.soft)
        Spacer(Modifier.height(12.dp))
        if (onAddWidget != null) Press("Add the widget", onAddWidget, Modifier.fillMaxWidth(), Look.LINE)
        else T("Hold an empty spot on your home screen, choose Widgets, then Habit Builder.")
        Spacer(Modifier.height(32.dp))
        Heading("App")
        Spacer(Modifier.height(6.dp))
        T("Version ${BuildConfig.VERSION_NAME}", color = t.soft)
        if (update != null) {
            if (update.release != null) {
                Spacer(Modifier.height(12.dp))
                T("Version ${update.release.name} is ready", Type.strong)
                T(update.words(), color = t.soft)
            } else update.note?.let { T(it, color = t.soft) }
            Spacer(Modifier.height(12.dp))
            val idle = update.step == Updates.Step.IDLE
            if (update.release != null) Press("Update", onUpdate, Modifier.fillMaxWidth(), enabled = idle)
            else Press(if (idle) "Check for updates" else "Checking", onCheck, Modifier.fillMaxWidth(), Look.LINE, enabled = idle)
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** What to say about a waiting update: how far it is, what went wrong, or what is new. */
fun Updates.State.words(): String = when (step) {
    Updates.Step.DOWNLOADING -> "Downloading, $percent%"
    Updates.Step.INSTALLING -> "Installing. The app closes for a moment."
    else -> note ?: release?.notes?.ifBlank { null } ?: "Your habits stay as they are."
}

@Composable
private fun BackupPart(state: Backup.State, actions: BackupActions) {
    val t = tones
    var erasing by remember { mutableStateOf(false) }
    var renewing by remember { mutableStateOf(false) }
    Spacer(Modifier.height(24.dp))
    Heading("Backup")
    Spacer(Modifier.height(6.dp))
    when {
        state.email == null -> {
            T("Your habits live on this phone. An account keeps a copy, so a lost or new phone does not cost you your walls.", color = t.soft)
            Spacer(Modifier.height(12.dp))
            Login(state.busy, actions.signIn)
        }
        state.clash -> {
            T(state.email, Type.strong)
            T("The backup and this phone have different habits. Which should you keep? The other one is replaced.", color = t.soft)
            Spacer(Modifier.height(12.dp))
            Press("Keep this phone's", actions.keepPhone, Modifier.fillMaxWidth(), Look.LINE, enabled = !state.busy)
            Spacer(Modifier.height(8.dp))
            Press("Keep the backup's", actions.keepCloud, Modifier.fillMaxWidth(), Look.LINE, enabled = !state.busy)
        }
        else -> {
            T(state.email, Type.strong)
            T(if (state.waiting) "New changes will be saved shortly." else "Everything is backed up.", color = t.soft)
        }
    }
    state.note?.let {
        Spacer(Modifier.height(8.dp))
        T(it, Type.strong)
    }
    if (state.email != null) {
        Spacer(Modifier.height(12.dp))
        Press("Change password", { renewing = true }, Modifier.fillMaxWidth(), Look.LINE, enabled = !state.busy)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Press("Sign out", actions.signOut, Modifier.weight(1f), Look.LINE, enabled = !state.busy)
            Press("Delete account", { erasing = true }, Modifier.weight(1f), Look.BARE, enabled = !state.busy)
        }
    }
    if (erasing) Confirm(
        "Delete the account?", "The account and its copy of your habits are removed for good. The habits on this phone stay.",
        "Delete", { erasing = false }, actions.erase,
    )
    if (renewing) Sheet({ renewing = false }) {
        var password by remember { mutableStateOf("") }
        Heading("New password")
        Spacer(Modifier.height(8.dp))
        T("Every other phone is signed out.", color = t.soft)
        Spacer(Modifier.height(12.dp))
        PasswordField(password, { password = it }, new = true)
        Spacer(Modifier.height(20.dp))
        Press("Save", { actions.changePassword(password); renewing = false }, Modifier.fillMaxWidth(), enabled = password.length >= 8)
        Spacer(Modifier.height(8.dp))
        Press("Cancel", { renewing = false }, Modifier.fillMaxWidth(), Look.BARE)
    }
}

@Composable
private fun Login(busy: Boolean, onGo: (String, String, Boolean) -> Unit) {
    val t = tones
    var new by rememberSaveable { mutableStateOf(true) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") } // never written to saved state
    Field(
        email, { email = it }, "Email", "Email",
        Modifier.fillMaxWidth().semantics { contentType = if (new) ContentType.NewUsername else ContentType.Username },
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false, imeAction = ImeAction.Next),
    )
    Spacer(Modifier.height(8.dp))
    PasswordField(password, { password = it }, new)
    if (new) {
        Spacer(Modifier.height(8.dp))
        T(
            "Write the password down. The app cannot email you a new one; only a phone that is still signed in can change it.",
            Type.small, color = t.soft,
        )
    }
    Spacer(Modifier.height(16.dp))
    Press(
        if (busy) "One moment" else if (new) "Create account" else "Sign in", { onGo(email.trim(), password, new) },
        Modifier.fillMaxWidth(), enabled = !busy && email.trim().matches(Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) && password.length >= 8,
    )
    Spacer(Modifier.height(8.dp))
    Press(if (new) "I have an account" else "Create a new account", { new = !new }, Modifier.fillMaxWidth(), Look.BARE, enabled = !busy)
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, new: Boolean) {
    var shown by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Field(
            value, onChange, if (new) "Password, 8 or more characters" else "Password", "Password",
            Modifier.weight(1f).semantics { contentType = if (new) ContentType.NewPassword else ContentType.Password },
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            hidden = !shown,
        )
        Press(if (shown) "Hide" else "Show", { shown = !shown }, look = Look.BARE)
    }
}
