package me.rerere.rikkahub.maginid

import androidx.activity.compose.LocalActivity
import android.view.WindowManager
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.components.nav.BackButton
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import me.rerere.rikkahub.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun problem(code: String): Int = when (code) {
    "other_account" -> R.string.local_other_account
    "conflict" -> R.string.local_conflict
    "credentials" -> R.string.mid_wrong
    "locked" -> R.string.mid_locked
    "use_signin" -> R.string.mid_sign_in_instead
    "limited" -> R.string.mid_limited
    "password" -> R.string.mid_password_rule
    "proof" -> R.string.mid_wrong_code
    "mail" -> R.string.mid_mail_problem
    "not_linked" -> R.string.mid_not_linked
    "google_config" -> R.string.mid_google_config
    "google" -> R.string.mid_google_problem
    "storage" -> R.string.mid_storage_problem
    else -> R.string.mid_unavailable
}

@Composable
internal fun AccountPage() {
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val alreadySecure = ((window?.attributes?.flags ?: 0) and flag) != 0
        window?.addFlags(flag)
        onDispose { if (!alreadySecure) window?.clearFlags(flag) }
    }
    val nav = LocalNavController.current
    val context = LocalContext.current
    val client = remember(context.applicationContext) { MaginIdClient(context.applicationContext) }
    var profile by remember { mutableStateOf<MaginProfile?>(null) }
    var checking by remember { mutableStateOf(true) }
    var offline by remember { mutableStateOf(false) }
    var check by remember { mutableIntStateOf(0) }
    LaunchedEffect(client, check) {
        checking = true
        try {
            profile = client.current()
            offline = false
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            offline = true
        } finally {
            checking = false
        }
    }
    Scaffold(topBar = {
        CenterAlignedTopAppBar(title = { Text(stringResource(R.string.mx_account)) }, navigationIcon = { BackButton() })
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (checking) LinearProgressIndicator(Modifier.fillMaxWidth()) else {
                MaginAccountForm(client, profile, offline,
                    onProfile = { profile = it; offline = false }, onRefresh = { check++ },
                    onClose = { nav.popBackStack() })
            }
        }
    }
}

@Composable
private fun MaginAccountForm(
    client: MaginIdClient,
    profile: MaginProfile?,
    offline: Boolean,
    onProfile: (MaginProfile?) -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Deliberately NOT rememberSaveable: never put passwords, proofs or account state in a Bundle.
    var mode by remember { mutableStateOf<Proof?>(null) }
    var sent by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeatPassword by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var retryAfter by remember { mutableLongStateOf(0L) }
    var callbackProof by remember { mutableStateOf(false) }
    val pendingCallback by MaginAuthCallback.pending.collectAsState()
    LaunchedEffect(pendingCallback) {
        val uri = pendingCallback ?: return@LaunchedEffect
        val proof = MaginEmailProof.callbackProof(uri)
        val callbackIntent = proof?.optString("callback_intent")?.let { value ->
            Proof.values().firstOrNull { it.wire == value }
        }
        if (proof != null && callbackIntent != null) {
            mode = callbackIntent
            sent = true
            code = uri
            callbackProof = true
            message = R.string.mid_callback_received
        }
        MaginAuthCallback.consume(uri)
    }

    fun clearSecrets() {
        password = ""
        repeatPassword = ""
        code = ""
    }
    fun select(next: Proof?) {
        mode = next
        sent = false
        callbackProof = false
        message = 0
        clearSecrets()
    }
    fun submit(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = 0
        scope.launch {
            try {
                block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: GetCredentialCancellationException) {
                message = 0
            } catch (_: GetCredentialException) {
                message = R.string.mid_google_problem
            } catch (e: MaginProblem) {
                if (e.code == "verify_first") {
                    mode = Proof.LINK
                    message = R.string.mid_link_explanation
                } else {
                    code = ""
                    if (e.code in listOf("use_signin", "not_linked", "credentials", "locked")) select(null)
                    message = problem(e.code)
                }
            } catch (_: Exception) {
                message = R.string.mid_unavailable
            } finally {
                busy = false
            }
        }
    }
    fun send(intent: Proof) {
        if (!MaginIdRules.email(email)) { message = R.string.mid_email_problem; return }
        if (android.os.SystemClock.elapsedRealtime() < retryAfter) { message = R.string.mid_wait; return }
        submit {
            client.sendCode(email, intent)
            retryAfter = android.os.SystemClock.elapsedRealtime() + 60000L
            code = ""
            callbackProof = false
            sent = true
        }
    }
    fun proceed() {
        val intent = mode
        if (!MaginIdRules.email(email)) { message = R.string.mid_email_problem; return }
        if (intent == Proof.REGISTER || (intent == Proof.RESET && sent)) {
            if (!MaginIdRules.newPassword(password)) { message = R.string.mid_password_rule; return }
            if (password != repeatPassword) { message = R.string.mid_mismatch; return }
        }
        if (intent == null) {
            if (password.isEmpty()) { message = R.string.mid_wrong; return }
            submit {
                val result = client.login(email, password)
                select(null)
                onProfile(result)
            }
        } else if (!sent) {
            send(intent)
        } else {
            if (callbackProof && intent == Proof.LINK && password.isBlank()) { message = R.string.mid_wrong; return }
            if (code.isBlank()) { message = R.string.mid_wrong_code; return }
            submit {
                val result = client.confirm(intent, email, code, password, name)
                select(null)
                if (intent == Proof.RESET) message = R.string.mid_reset_done else onProfile(result)
            }
        }
    }

    androidx.activity.compose.BackHandler(enabled = busy) {}
    Box(Modifier.fillMaxWidth().imePadding().padding(14.dp), contentAlignment = Alignment.TopCenter) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.widthIn(max = 430.dp).fillMaxWidth()) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painterResource(R.drawable.maginx_mark), null, Modifier.size(32.dp))
                    Text(stringResource(R.string.mid_title), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onClose, enabled = !busy) { Text(stringResource(R.string.mid_close)) }
                }
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (profile != null || offline) {
                    if (offline) {
                        BackupStatus()
                        Text(stringResource(R.string.mid_offline))
                        Button(onClick = onRefresh, enabled = !busy) { Text(stringResource(R.string.mid_retry)) }
                    } else if (profile != null) {
                        AccountPersonalization(profile)
                        Text(profile.email)
                        BackupControls(profile, client, busy, ::submit)
                    }
                    if (message != 0) Text(stringResource(message))
                    OutlinedButton(onClick = {
                        submit {
                            val confirmed = client.signOut()
                            select(null)
                            email = ""
                            name = ""
                            onProfile(null)
                            if (!confirmed) message = R.string.mid_local_signout
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.mid_logout)) }
                } else {
                    val newPassword = mode == Proof.REGISTER || (mode == Proof.RESET && sent)
                    val subtitle = when (mode) {
                        Proof.REGISTER -> R.string.mid_create
                        Proof.RESET -> R.string.mid_reset
                        Proof.LINK -> R.string.mid_link
                        null -> R.string.mid_caption
                    }
                    Text(stringResource(subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = email, onValueChange = { email = it.take(256) },
                        enabled = !busy && (!sent || callbackProof) && (mode != Proof.LINK || callbackProof), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        label = { Text(stringResource(R.string.mid_email)) }, modifier = Modifier.fillMaxWidth())
                    if (mode == Proof.REGISTER && !sent) {
                        OutlinedTextField(value = name, onValueChange = { name = it.take(80) }, enabled = !busy,
                            singleLine = true, label = { Text(stringResource(R.string.mid_name)) }, modifier = Modifier.fillMaxWidth())
                    }
                    if (sent) {
                        Text(stringResource(R.string.mid_sent), style = MaterialTheme.typography.bodySmall)
                        SecretField(code, { code = it.take(4097) }, R.string.mid_code, !busy)
                    }
                    if (mode == null || newPassword || callbackProof) {
                        SecretField(password, { password = it.take(200) }, if (newPassword) R.string.mid_new_password else R.string.mid_password, !busy)
                        if (newPassword) {
                            SecretField(repeatPassword, { repeatPassword = it.take(200) }, R.string.mid_confirm, !busy)
                            Text(stringResource(R.string.mid_password_rule), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (message != 0) Text(stringResource(message), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Button(onClick = { proceed() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(when {
                            mode == null -> R.string.mid_signin
                            !sent -> R.string.mid_send_code
                            mode == Proof.RESET -> R.string.mid_reset
                            else -> R.string.mid_verify
                        }))
                    }
                    if (mode == null) {
                        if (me.rerere.rikkahub.BuildConfig.MAGIN_GOOGLE_WEB_CLIENT_ID.isNotBlank()) OutlinedButton(onClick = {
                            clearSecrets()
                            submit { onProfile(client.google(context)) }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.mid_google))
                        }
                        TextButton(onClick = { select(Proof.REGISTER) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.mid_create))
                        }
                        TextButton(onClick = { select(Proof.RESET) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.mid_forgot))
                        }
                        Text(stringResource(R.string.mx_workspace_status), style = MaterialTheme.typography.bodySmall)
                    } else {
                        if (sent) TextButton(onClick = { mode?.let { send(it) } }, enabled = !busy) { Text(stringResource(R.string.mid_resend)) }
                        TextButton(onClick = { select(null) }, enabled = !busy) { Text(stringResource(R.string.mid_back)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecretField(value: String, edit: (String) -> Unit, labelId: Int, enabled: Boolean) {
    OutlinedTextField(value = value, onValueChange = edit, enabled = enabled, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        label = { Text(stringResource(labelId)) }, modifier = Modifier.fillMaxWidth())
}
