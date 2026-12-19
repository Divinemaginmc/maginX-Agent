package me.rerere.rikkahub.ui.pages.quickchat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.agentdef.AgentDefinition
import me.rerere.rikkahub.data.agentdef.AgentDefinitionRepository
import me.rerere.rikkahub.subagent.SubAgentEngine
import me.rerere.rikkahub.subagent.SubAgentRegistry
import me.rerere.rikkahub.subagent.SubAgentRequest
import me.rerere.rikkahub.subagent.SubAgentRun
import me.rerere.rikkahub.subagent.SubAgentStatus
import org.koin.compose.koinInject

/** A compact, explicit two-expert launcher for the floating chat. */
@Composable
internal fun MiniAssistantSheet(
    parentChatId: String,
    parentAssistantId: String,
    onDismiss: () -> Unit,
) {
    val repository = koinInject<AgentDefinitionRepository>()
    val engine = koinInject<SubAgentEngine>()
    val registry = koinInject<SubAgentRegistry>()
    val definitions by repository.definitions.collectAsState()
    val runs by registry.runs.collectAsState()
    LaunchedEffect(repository) {
        try {
            repository.refresh()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The repository's cached list remains usable if a refresh fails.
        }
    }
    val enabledAgents = remember(definitions) { definitions.filter { it.enabled } }
    val scope = rememberCoroutineScope()

    var task by remember { mutableStateOf("") }
    var firstName by remember(enabledAgents) { mutableStateOf(enabledAgents.getOrNull(0)?.name.orEmpty()) }
    var secondName by remember(enabledAgents) { mutableStateOf(enabledAgents.getOrNull(1)?.name.orEmpty()) }
    var dispatching by remember { mutableStateOf(false) }
    var dispatchError by remember { mutableStateOf<String?>(null) }
    var runIds by remember { mutableStateOf<List<String>>(emptyList()) }

    val firstAgent = enabledAgents.firstOrNull { it.name == firstName } ?: enabledAgents.getOrNull(0)
    val secondChoices = enabledAgents.filterNot { it.id == firstAgent?.id }
    val secondAgent = secondChoices.firstOrNull { it.name == secondName } ?: secondChoices.firstOrNull()
    val selectedRuns = runIds.mapNotNull(runs::get)
    val canLaunch = !dispatching && task.isNotBlank() && firstAgent != null && secondAgent != null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.mini_assistant_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.mini_assistant_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                )
            }

            OutlinedTextField(
                value = task,
                onValueChange = { task = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.mini_assistant_task_label)) },
                placeholder = { Text(stringResource(R.string.mini_assistant_task_hint)) },
                minLines = 3,
                maxLines = 6,
            )

            if (enabledAgents.size < 2) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.mini_assistant_need_two_agents),
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.mini_assistant_choose_agents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                AgentSelector(
                    label = stringResource(R.string.mini_assistant_agent_one),
                    selected = firstAgent,
                    options = enabledAgents,
                    onSelect = { firstName = it.name },
                )
                AgentSelector(
                    label = stringResource(R.string.mini_assistant_agent_two),
                    selected = secondAgent,
                    options = secondChoices,
                    onSelect = { secondName = it.name },
                )
            }

            dispatchError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = {
                    val first = firstAgent ?: return@Button
                    val second = secondAgent ?: return@Button
                    val prompt = task.trim()
                    dispatching = true
                    dispatchError = null
                    runIds = emptyList()
                    scope.launch {
                        try {
                            val results = coroutineScope {
                                listOf(first, second).map { definition ->
                                    async {
                                        engine.dispatch(
                                            parentAssistantId = parentAssistantId,
                                            parentChatId = parentChatId,
                                            request = SubAgentRequest(
                                                task = prompt,
                                                agentName = definition.name,
                                                label = definition.name,
                                                runInBackground = true,
                                            ),
                                        )
                                    }
                                }.map { it.await() }
                            }
                            val accepted = results.mapNotNull { result ->
                                (result as? SubAgentEngine.DispatchResult.Ok)?.run?.id
                            }
                            runIds = accepted
                            if (accepted.size < 2) {
                                dispatchError = results
                                    .filterIsInstance<SubAgentEngine.DispatchResult.Reject>()
                                    .joinToString("\n") { it.detail }
                                    .ifBlank { "One or both agent runs could not be started." }
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            dispatchError = error.message ?: error::class.simpleName.orEmpty()
                        } finally {
                            dispatching = false
                        }
                    }
                },
                enabled = canLaunch,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (dispatching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(stringResource(R.string.mini_assistant_run_both))
            }

            selectedRuns.forEach { run ->
                AgentRunCard(run)
            }
        }
    }
}

@Composable
private fun AgentSelector(
    label: String,
    selected: AgentDefinition?,
    options: List<AgentDefinition>,
    onSelect: (AgentDefinition) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        androidx.compose.foundation.layout.Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = options.isNotEmpty(),
            ) {
                Text(
                    text = selected?.name ?: stringResource(R.string.mini_assistant_select_agent),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { definition ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(definition.name, fontWeight = FontWeight.SemiBold)
                                if (definition.description.isNotBlank()) {
                                    Text(
                                        text = definition.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelect(definition)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentRunCard(run: SubAgentRun) {
    val status = when (run.status) {
        SubAgentStatus.PENDING -> R.string.setting_sub_agents_page_runs_status_pending
        SubAgentStatus.RUNNING -> R.string.setting_sub_agents_page_runs_status_running
        SubAgentStatus.SUCCEEDED -> R.string.setting_sub_agents_page_runs_status_succeeded
        SubAgentStatus.FAILED -> R.string.setting_sub_agents_page_runs_status_failed
        SubAgentStatus.TIMED_OUT -> R.string.setting_sub_agents_page_runs_status_timed_out
        SubAgentStatus.CANCELLED -> R.string.setting_sub_agents_page_runs_status_cancelled
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = run.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(status),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                )
            }
            run.result?.takeIf(String::isNotBlank)?.let { result ->
                Text(
                    text = result,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            run.error?.takeIf(String::isNotBlank)?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
