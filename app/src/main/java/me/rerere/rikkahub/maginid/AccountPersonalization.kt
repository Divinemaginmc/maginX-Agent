package me.rerere.rikkahub.maginid

import android.content.Context
import android.util.AtomicFile
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.ui.components.ui.UIAvatar

/** Display preferences only. Never used to authorize access to conversations or keys. */
@Serializable
internal data class AccountAppearance(val name: String, val avatar: Avatar = Avatar.Dummy)

internal fun accountKey(subject: String): String {
    require(subject.isNotBlank())
    return MessageDigest.getInstance("SHA-256").digest(subject.toByteArray()).joinToString("") { "%02x".format(it) }
}

internal object AccountAppearanceStore {
    private val active = MutableStateFlow<AccountAppearance?>(null)
    val current = active.asStateFlow()
    private var owner: String? = null

    private fun file(app: Context, key: String) = AtomicFile(File(app.noBackupFilesDir, "appearance-$key.json"))

    @Synchronized fun select(app: Context, profile: MaginProfile?) {
        owner = profile?.let { accountKey(it.subject) }
        active.value = profile?.let {
            runCatching {
                Json.decodeFromString<AccountAppearance>(file(app, requireNotNull(owner)).readFully().decodeToString())
            }.getOrNull() ?: AccountAppearance(it.name.ifBlank { "Magin ID" })
        }
    }

    @Synchronized fun save(app: Context, subject: String, appearance: AccountAppearance) {
        val key = accountKey(subject)
        if (owner != key) throw IOException("Session changed")
        val storage = file(app, key)
        val output = storage.startWrite()
        try {
            output.write(Json.encodeToString(AccountAppearance.serializer(), appearance).toByteArray())
            storage.finishWrite(output)
            active.value = appearance
        } catch (e: Exception) {
            storage.failWrite(output)
            throw e
        }
    }
}

@Composable
internal fun AccountPersonalization(profile: MaginProfile) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val appearance by AccountAppearanceStore.current.collectAsState()
    val saved = appearance ?: return
    var edit by remember(profile) { mutableStateOf(false) }
    var draft by remember(saved) { mutableStateOf(saved) }
    var failed by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        UIAvatar(name = draft.name, value = draft.avatar, modifier = Modifier.size(52.dp),
            fallbackImage = R.drawable.maginx_horizon,
            onUpdate = if (edit) { avatar -> draft = draft.copy(avatar = avatar) } else null)
        Text(saved.name, style = MaterialTheme.typography.titleMedium)
    }
    if (!edit) {
        TextButton(onClick = { edit = true }) { Text(stringResource(R.string.mx_profile_edit)) }
    } else {
        OutlinedTextField(draft.name, { draft = draft.copy(name = it.take(60)) }, singleLine = true,
            label = { Text(stringResource(R.string.mx_profile_name)) })
        if (failed) Text(stringResource(R.string.mx_profile_error), color = MaterialTheme.colorScheme.error)
        Row {
            Button(enabled = draft.name.isNotBlank(), onClick = {
                val value = draft.copy(name = draft.name.trim())
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { AccountAppearanceStore.save(app, profile.subject, value) }
                        edit = false
                    } catch (_: IOException) { failed = true }
                }
            }) { Text(stringResource(R.string.chat_page_save)) }
            TextButton(onClick = { draft = saved; edit = false }) { Text(stringResource(R.string.cancel)) }
        }
    }
}
