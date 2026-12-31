package com.shakibmehrab.habitbuilder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shakibmehrab.habitbuilder.backup.Backup

class BackupActions(
    val signIn: () -> Unit, val signOut: () -> Unit, val erase: () -> Unit,
    val keepPhone: () -> Unit, val keepCloud: () -> Unit,
)

@Composable
fun Settings(backup: Backup.State?, actions: BackupActions, onAddWidget: (() -> Unit)?, onBack: () -> Unit) {
    val t = tones
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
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
    }
}

@Composable
private fun BackupPart(state: Backup.State, actions: BackupActions) {
    val t = tones
    var erasing by remember { mutableStateOf(false) }
    Spacer(Modifier.height(24.dp))
    Heading("Backup")
    Spacer(Modifier.height(6.dp))
    when {
        state.email == null -> {
            T("Your habits live on this phone. Sign in to keep a copy, so a lost or new phone does not cost you your walls.", color = t.soft)
            Spacer(Modifier.height(12.dp))
            Press("Sign in with Google", actions.signIn, Modifier.fillMaxWidth(), enabled = !state.busy)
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
        T(it, Type.strong, color = glaze(0).face(t))
    }
    if (state.email != null) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Press("Sign out", actions.signOut, Modifier.weight(1f), Look.LINE, enabled = !state.busy)
            Press("Delete backup", { erasing = true }, Modifier.weight(1f), Look.BARE, enabled = !state.busy)
        }
    }
    if (erasing) Confirm(
        "Delete the backup?", "The copy in your account is removed for good and you are signed out. The habits on this phone stay.",
        "Delete", { erasing = false }, actions.erase,
    )
}
