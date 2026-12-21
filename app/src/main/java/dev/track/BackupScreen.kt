package dev.track

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.common.AccountPicker

private object OpenLocalBackup : OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

private object SaveLocalBackup : CreateDocument("application/json") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

@Composable
internal fun BackupScreen(model: BackupModel, welcome: Boolean, onboarding: Boolean = false,
    onSkip: () -> Unit = {}, themePicker: @Composable () -> Unit = {}) {
    var signingOut by remember { mutableStateOf(false) }
    val open = rememberLauncherForActivityResult(OpenLocalBackup) { uri ->
        if (uri == null) model.notice("No file selected. Your diary is unchanged.") else model.importFile(uri)
    }
    val save = rememberLauncherForActivityResult(SaveLocalBackup) { uri ->
        if (uri == null) model.notice("Backup cancelled.") else model.export(uri)
    }
    val account = rememberLauncherForActivityResult(StartActivityForResult()) { result ->
        val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (result.resultCode == Activity.RESULT_OK && !name.isNullOrBlank())
            model.authorize(DriveAction.CONNECT, name)
        else model.notice("Google sign-in cancelled. No changes made.")
    }
    val consent = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        model.consentResult(result.data.takeIf { result.resultCode == Activity.RESULT_OK })
    }
    LaunchedEffect(model) {
        model.consent.collect {
            try { consent.launch(IntentSenderRequest.Builder(it).build()) }
            catch (_: Exception) { model.consentResult(null) }
        }
    }
    fun connect() {
        try {
            val options = AccountPicker.AccountChooserOptions.Builder()
                .setAllowableAccountsTypes(listOf("com.google"))
                .setAlwaysShowAccountPicker(true).build()
            account.launch(AccountPicker.newChooseAccountIntent(options))
        } catch (_: Exception) {
            model.notice("Google sign-in needs Google Play services. You can import a backup file instead.")
        }
    }
    fun chooseFile() {
        try { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        catch (_: Exception) { model.notice("No document picker is available.") }
    }
    val enabled = !model.busy
    if (welcome) {
        Title("Welcome")
        themePicker()
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WelcomeChoice("Create account",
                "Start new. Your data is backed up to your own Google Drive, so you can restore it on a new phone.",
                enabled, ::connect)
            WelcomeChoice("Import a backup file",
                "Already have a backup file from this app? Restore it here.", enabled, ::chooseFile)
            TextButton(onSkip, Modifier.fillMaxWidth(), enabled = enabled) { Text("Skip") }
        }
        Text("Skip to keep your diary on this phone. You can connect Google later in Profile. Drive backups are manual.", style = MaterialTheme.typography.bodySmall)
    } else {
        Title("Backup and restore")
        if (model.signedIn) {
            Text("Drive stores one backup. Back up now replaces the previous copy. There is no automatic sync.")
            if (!onboarding) DriveBackupButton(model.busy, model.message) { model.authorize(DriveAction.UPLOAD) }
            DriveBackupButton(model.busy, model.message, restoring = true, ready = model.pending != null) {
                model.authorize(DriveAction.DOWNLOAD)
            }
            TextButton({ signingOut = true }, enabled = model.canSignOut) { Text("Sign out") }
        } else {
            Button(::connect, enabled = enabled) { Text("Create account with Google") }
            Text("JSON files contain your unencrypted diary. Choose a private location on your phone.")
            OutlinedButton({
                try { save.launch("track-a-bit.json") }
                catch (_: Exception) { model.notice("No document picker is available.") }
            }, enabled = enabled) { Text("Back up to a file") }
            OutlinedButton(::chooseFile, enabled = enabled) { Text("Import a backup file") }
        }
    }
    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (model.message.isNotBlank()) Text(model.message)
    model.pending?.let { data ->
        AlertDialog(onDismissRequest = model::discard, title = { Text("Replace current data?") },
            text = { Text("This backup from ${data.exportedAt} will replace your profile, settings, diary, saved foods and recipes on this phone. This cannot be undone.") },
            confirmButton = { Button(model::restore) { Text("Replace and restore") } },
            dismissButton = { TextButton(model::discard) { Text("Cancel") } })
    }
    if (signingOut) AlertDialog(onDismissRequest = { signingOut = false }, title = { Text("Sign out?") },
        text = { Text("Signing out never deletes local data. Your Google Drive backup stays in Drive. Any active transfer will be interrupted.") },
        confirmButton = { Button({ signingOut = false; model.signOut() }) { Text("Sign out") } },
        dismissButton = { TextButton({ signingOut = false }) { Text("Cancel") } })
}

@Composable
internal fun DriveBackupButton(busy: Boolean, message: String, restoring: Boolean = false,
    ready: Boolean = false, start: () -> Unit) {
    var waiting by rememberSaveable { mutableStateOf(false) }
    val click = { waiting = true; start() }
    if (restoring) {
        OutlinedButton(click, enabled = !busy) {
            Text(if (waiting && busy) "Checking Drive…" else "Restore from Google Drive")
        }
    } else Button(click, enabled = !busy) {
        Text(if (waiting && busy) "Backing up…" else "Back up now")
    }
    LaunchedEffect(ready) { if (ready) waiting = false }
    if (waiting && !busy && !ready) {
        AlertDialog(
            onDismissRequest = { waiting = false },
            title = { Text(if (restoring) "Could not load backup" else "Google Drive backup") },
            text = { Text(message.ifBlank { "Backup could not be confirmed. Please try again." }) },
            confirmButton = { TextButton({ waiting = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun WelcomeChoice(title: String, caption: String, enabled: Boolean, click: () -> Unit) {
    OutlinedCard(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(caption, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
