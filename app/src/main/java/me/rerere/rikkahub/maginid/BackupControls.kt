package me.rerere.rikkahub.maginid

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.pages.chat.MaginWordmark

@Composable
internal fun LocalWelcome() {
    val app = LocalContext.current.applicationContext
    val nav = LocalNavController.current
    val prefs = remember { LocalBackup.prefs(app) }
    var show by remember { mutableStateOf(!prefs.getBoolean("introduced", false)) }
    fun finish() {
        prefs.edit().putBoolean("introduced", true).apply()
        show = false
    }
    if (show) AlertDialog(onDismissRequest = ::finish,
        title = { MaginWordmark(large = true) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.local_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.local_intro))
                Text(stringResource(R.string.local_warning), color = MaterialTheme.colorScheme.primary)
            }
        }, confirmButton = {
            Button(onClick = { finish(); nav.navigate(Screen.Account) }) { Text(stringResource(R.string.local_signin)) }
        }, dismissButton = {
            TextButton(onClick = ::finish) { Text(stringResource(R.string.local_continue)) }
        })
}

@Composable
internal fun BackupStatus() {
    val status by LocalBackup.status.collectAsState()
    val label = when (status) {
        BackupState.LOCAL -> R.string.local_off
        BackupState.WAITING -> R.string.local_wait
        BackupState.SYNCED -> R.string.local_ok
        BackupState.FAILED -> R.string.local_failed
        BackupState.REVIEW -> R.string.local_conflict
        BackupState.LIMIT -> R.string.local_limit
        BackupState.LOGIN -> R.string.local_login
    }
    Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (status != BackupState.SYNCED) Text(stringResource(R.string.local_warning), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun BackupControls(profile: MaginProfile, client: MaginIdClient, busy: Boolean, submit: (suspend () -> Unit) -> Unit) {
    val app = LocalContext.current.applicationContext
    val status by LocalBackup.status.collectAsState()
    var revision by remember(profile) { mutableStateOf<String?>(null) }
    var date by remember(profile) { mutableStateOf("") }
    var restore by remember(profile) { mutableStateOf(false) }
    var replace by remember(profile) { mutableStateOf<Boolean?>(null) }
    var reviewed by remember(profile) { mutableStateOf("") }
    var optIn by remember(profile) { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    LaunchedEffect(profile, refresh, status) {
        if (status == BackupState.WAITING && refresh == 0) return@LaunchedEffect
        checking = true
        revision = null
        try {
            client.backupSession { subject, rpc ->
                check(subject == profile.subject)
                val result = rpc("", null)
                date = result.optString("saved_at").take(16).replace('T', ' ') + " UTC"
                revision = result.getString("revision")
            }
        } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { revision = null }
        finally { checking = false }
    }
    HorizontalDivider()
    Text(stringResource(R.string.local_backup), style = MaterialTheme.typography.titleMedium)
    BackupStatus()
    Text(stringResource(R.string.local_scope), style = MaterialTheme.typography.bodySmall)
    if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (revision == null) TextButton(onClick = { refresh++ }, enabled = !busy) { Text(stringResource(R.string.local_review)) }
    else if (revision.isNullOrEmpty()) Text(stringResource(R.string.local_none))
    else {
        Text(stringResource(R.string.local_found, date))
        OutlinedButton(onClick = { replace = null; reviewed = revision.orEmpty(); restore = true }, enabled = !busy) { Text(stringResource(R.string.local_restore)) }
    }
    if (LocalBackup.enabled(app)) {
        Row {
            if (status != BackupState.REVIEW) TextButton(enabled = !busy, onClick = {
                submit { client.configureBackup(profile.subject, true) }
            }) { Text(stringResource(R.string.local_retry)) }
            TextButton(enabled = !busy, onClick = { submit { client.configureBackup(profile.subject, false) } }) {
                Text(stringResource(R.string.local_pause))
            }
        }
    } else if (revision.isNullOrEmpty()) {
        Button(onClick = { optIn = true }, enabled = !busy) { Text(stringResource(R.string.local_enable)) }
    }
    Text(stringResource(R.string.mx_workspace_status), style = MaterialTheme.typography.bodySmall)
    if (restore || optIn) AlertDialog(onDismissRequest = { restore = false; optIn = false },
        title = { Text(if (restore) stringResource(R.string.local_found, date) else stringResource(R.string.local_backup)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (restore) {
                    Text(stringResource(R.string.local_details))
                    for (useBackup in listOf(true, false)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = replace == useBackup, onClick = { replace = useBackup })
                            Text(stringResource(if (useBackup) R.string.local_apply else R.string.local_keep))
                        }
                    }
                } else Text(stringResource(R.string.local_confirm, profile.email))
            }
        }, confirmButton = {
            Button(enabled = !busy && (!restore || (reviewed == revision && replace != null)), onClick = {
                val selected = reviewed
                val useBackup = replace == true
                if (restore) submit {
                    LocalBackup.restore(app, profile.subject, selected, useBackup)
                    refresh++
                } else submit { client.configureBackup(profile.subject, true) }
                restore = false
                optIn = false
            }) { Text(stringResource(if (restore) R.string.local_merge else R.string.local_enable)) }
        }, dismissButton = {
            TextButton(onClick = { restore = false; optIn = false }) { Text(stringResource(R.string.cancel)) }
        })
}
