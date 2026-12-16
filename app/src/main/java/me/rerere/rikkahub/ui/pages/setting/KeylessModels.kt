package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.providers.openai.KeylessGateway
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import org.koin.compose.koinInject

/** Match by endpoint, never by the editable label. Don't repoint a paid or custom provider. */
internal fun Settings.useKeyless(gateway: KeylessGateway, model: Model): Settings {
    val existing = providers.filterIsInstance<ProviderSetting.OpenAI>().firstOrNull {
        KeylessGateway.from(it) == gateway && !it.balanceOption.enabled && !it.includeHistoryReasoning
    }
    val base = existing ?: gateway.provider()
    val saved = base.models.firstOrNull {
        it.modelId == model.modelId && it.type == ModelType.CHAT && it.providerOverwrite == null &&
            it.customHeaders.isEmpty() && it.customBodies.isEmpty()
    }
    // Re-selecting a preset updates the tool switch in place. Keep the UUID referenced
    // by conversations, plus the user's display name, pricing and other abilities.
    val models = if (saved == null) base.models + model else base.models.map { previous ->
        if (previous.id != saved.id) previous else previous.copy(
            abilities = previous.abilities.filterNot { it == ModelAbility.TOOL } +
                model.abilities.filter { it == ModelAbility.TOOL },
        )
    }
    val enabled = base.copy(enabled = true, models = models)
    val current = getCurrentAssistant().id
    return copy(
        providers = if (existing == null) listOf(enabled) + providers else providers.map {
            if (it.id == existing.id) enabled else it
        },
        assistants = assistants.map { if (it.id == current) it.copy(chatModelId = (saved ?: model).id) else it },
    )
}

@Composable
internal fun KeylessEntry(open: () -> Unit) {
    Surface(onClick = open, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.maginx_cloud), null, Modifier.size(48.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.keyless_title), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.keyless_summary), style = MaterialTheme.typography.bodySmall)
            }
            Text(stringResource(R.string.keyless_choose), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun KeylessDialog(
    onDismiss: () -> Unit,
    onUse: (KeylessGateway, Model) -> Unit,
    onAddCustom: (ProviderSetting.OpenAI) -> Unit,
) {
    var gateway by remember { mutableStateOf(KeylessGateway.KILO) }
    var showCustom by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("9Router") }
    var customUrl by remember { mutableStateOf("") }
    var customKey by remember { mutableStateOf("") }
    var customModel by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.keyless_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeylessGateway.entries.forEach { option ->
                        FilterChip(selected = gateway == option, onClick = { gateway = option },
                            label = { Text(option.title) })
                    }
                }
                Text(stringResource(if (gateway == KeylessGateway.KILO) R.string.keyless_kilo else R.string.keyless_grexlabs))
                Text(stringResource(R.string.keyless_privacy), style = MaterialTheme.typography.bodySmall)
                // Replacing the gateway cancels any pending catalog request or test.
                key(gateway) { GatewayPicker(gateway) { onUse(gateway, it) } }
                HorizontalDivider()
                Text(stringResource(R.string.keyless_custom_9router), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { showCustom = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.keyless_custom_action))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (showCustom) {
        AlertDialog(
            onDismissRequest = { showCustom = false },
            title = { Text(stringResource(R.string.keyless_custom_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = customName, onValueChange = { customName = it },
                        label = { Text(stringResource(R.string.setting_provider_page_name)) }, singleLine = true)
                    OutlinedTextField(value = customUrl, onValueChange = { customUrl = it.trim() },
                        label = { Text(stringResource(R.string.setting_provider_page_api_base_url)) },
                        placeholder = { Text("https://your-9router-host:20128/v1") }, singleLine = true)
                    OutlinedTextField(value = customKey, onValueChange = { customKey = it },
                        label = { Text(stringResource(R.string.setting_provider_page_api_key)) },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = customModel, onValueChange = { customModel = it.trim() },
                        label = { Text(stringResource(R.string.keyless_custom_model_optional)) }, singleLine = true)
                    Text(stringResource(R.string.keyless_custom_localhost_note), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val models = customModel.trim().takeIf { it.isNotBlank() }?.let { id ->
                        listOf(Model(modelId = id, displayName = id))
                    }.orEmpty()
                    onAddCustom(ProviderSetting.OpenAI(
                        name = customName.trim().ifBlank { "Custom provider" },
                        baseUrl = customUrl.trim(), apiKey = customKey.trim(), models = models,
                    ))
                }, enabled = customUrl.trim().startsWith("https://") || customUrl.trim().startsWith("http://")) {
                    Text(stringResource(R.string.setting_provider_page_add))
                }
            },
            dismissButton = { TextButton(onClick = { showCustom = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun GatewayPicker(gateway: KeylessGateway, onUse: (Model) -> Unit) {
    val manager = koinInject<ProviderManager>()
    val setting = remember { gateway.provider() }
    val scope = rememberCoroutineScope()
    var model by remember { mutableStateOf(gateway.starter()) }
    var choices by remember { mutableStateOf<List<Model>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableIntStateOf(0) }

    fun runRequest(task: suspend () -> Int) {
        if (busy) return
        busy = true
        status = 0
        scope.launch {
            try {
                status = withTimeoutOrNull(60_000L) { task() } ?: R.string.keyless_timeout
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message.orEmpty()
                status = when {
                    "429" in message -> R.string.keyless_limit
                    "401" in message || "403" in message -> R.string.keyless_denied
                    else -> R.string.keyless_error
                }
            } finally { busy = false }
        }
    }
    OutlinedButton(onClick = {
        runRequest {
            val catalog = manager.getProviderByType(setting).listModels(setting)
            if (catalog.isEmpty()) R.string.keyless_empty else {
                choices = catalog
                0
            }
        }
    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.keyless_browse))
    }
    choices?.let { list ->
        AlertDialog(onDismissRequest = { choices = null }, title = { Text(gateway.title) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(list, key = { it.modelId }) { candidate ->
                        val selected = model?.modelId == candidate.modelId
                        Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = {
                            model = candidate
                            choices = null
                            status = 0
                        }).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            RadioButton(selected, onClick = null)
                            Column {
                                Text(candidate.displayName)
                                Text(stringResource(if (ModelAbility.TOOL in candidate.abilities)
                                    R.string.keyless_tools else R.string.keyless_chat_only),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                if (candidate.displayName != candidate.modelId) {
                                    Text(candidate.modelId, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { choices = null }) { Text(stringResource(R.string.cancel)) } })
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    val supportsTools = model?.abilities?.contains(ModelAbility.TOOL) == true
    var enableTools by remember(model?.id) { mutableStateOf(supportsTools) }
    model?.let { selected ->
        Text(selected.displayName, style = MaterialTheme.typography.titleMedium)
        if (supportsTools) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.keyless_tools), Modifier.weight(1f))
                Switch(checked = enableTools, onCheckedChange = { enableTools = it })
            }
        }
        Text(stringResource(if (enableTools) R.string.keyless_tool_note else R.string.keyless_chat_only),
            style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.keyless_test_note), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = {
            runRequest {
                val reply = manager.getProviderByType(setting).generateText(
                    setting, listOf(UIMessage.user("Reply with OK.")),
                    TextGenerationParams(model = selected, maxTokens = 128, sessionId = null),
                )
                if (reply.message.toText().isBlank()) R.string.keyless_error else R.string.keyless_ok
            }
        }, enabled = !busy) { Text(stringResource(R.string.setting_provider_page_test_connection)) }
    }
    if (status != 0) Text(stringResource(status), color = if (status == R.string.keyless_ok)
        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
    model?.let { selected ->
        Button(onClick = {
            onUse(if (enableTools) selected else selected.copy(abilities = selected.abilities - ModelAbility.TOOL))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.keyless_use))
        }
    }
}
