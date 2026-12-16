package me.rerere.rikkahub.ui.components.ai

import androidx.compose.foundation.layout.PaddingValues
import me.rerere.hugeicons.stroke.Mic01
import me.rerere.hugeicons.stroke.Voice
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.Screen
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.dokar.sonner.ToastType
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.hazeGlass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ModelType
import me.rerere.ai.ui.UIMessagePart
import me.rerere.asr.ASRStatus
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Brain02
import me.rerere.hugeicons.stroke.ArrowUp02
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Fullscreen
import me.rerere.hugeicons.stroke.Zap
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.datastore.getQuickMessagesOfAssistant
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.QuickMessage
import me.rerere.rikkahub.service.MessageQueueState
import me.rerere.rikkahub.service.QueuedMessage
import me.rerere.rikkahub.ui.components.ai.completion.ChatCompletionContext
import me.rerere.rikkahub.ui.components.ai.completion.ChatCompletionItem
import me.rerere.rikkahub.ui.components.ai.completion.ChatCompletionList
import me.rerere.rikkahub.ui.components.ai.completion.ChatCompletionProvider
import me.rerere.rikkahub.ui.components.ui.AutoAIIconFill
import me.rerere.rikkahub.ui.components.ui.CleanInputPaddingMaxDp
import me.rerere.rikkahub.ui.components.ui.CleanInputPaddingMinDp
import me.rerere.rikkahub.ui.components.ui.KeepScreenOn
import me.rerere.rikkahub.ui.components.ui.cleanPanelFill
import me.rerere.rikkahub.ui.components.ui.cleanPanelOutline
import me.rerere.rikkahub.ui.components.ui.permission.PermissionManager
import me.rerere.rikkahub.ui.components.ui.permission.PermissionRecordAudio
import me.rerere.rikkahub.ui.components.ui.permission.rememberPermissionState
import me.rerere.rikkahub.ui.components.ui.rikkaGlassStyle
import me.rerere.rikkahub.ui.context.LocalASRState
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.hooks.ChatInputState
import me.rerere.rikkahub.utils.SoundEffectPlayer
import org.koin.compose.koinInject
import me.rerere.rikkahub.ui.pages.chat.VoicePhase
import me.rerere.rikkahub.ui.pages.chat.VoiceSessionState
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import kotlin.uuid.Uuid

@Composable
fun ChatInput(
    state: ChatInputState,
    loading: Boolean,
    settings: Settings,
    hazeState: HazeState,
    inputFocus: FocusRequester,
    currentModel: Model?,
    onSetup: () -> Unit,
    showDisclaimer: Boolean,
    newChat: Boolean,
    enableSearch: Boolean,
    onUpdateChatModel: (Model) -> Unit,
    onUpdateModelReasoningLevel: (Model, ReasoningLevel) -> Unit,
    onUpdateSearchMode: (SearchMode) -> Unit,
    onUpdateSearchService: (Int) -> Unit,
    onMoreClick: () -> Unit,
    onCancelClick: () -> Unit,
    onSendClick: () -> Unit,
    onLongSendClick: () -> Unit,
    // 生成中且输入框非空时的发送动作（插话）。为 null 时退回 onSendClick（排队），
    // 保证未接入插话的调用方行为不变。
    onInterjectClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    completionProviders: List<ChatCompletionProvider> = emptyList(),
    messageQueue: MessageQueueState = MessageQueueState(),
    onRemoveQueuedMessage: (Uuid) -> Unit = {},
    onBeginEditQueuedMessage: (Uuid) -> QueuedMessage? = { null },
    onFinishEditQueuedMessage: (Uuid, List<UIMessagePart>?) -> Unit = { _, _ -> },
    onResumeMessageQueue: () -> Unit = {},
    onStartVoiceMode: (() -> Unit)? = null,
    voiceState: VoiceSessionState = VoiceSessionState(),
    onStopVoiceMode: () -> Unit = {},
) {
    val toaster = LocalToaster.current
    val assistant = settings.getCurrentAssistant()
    // A fresh install can still resolve the disabled upstream "Auto" id. Don't offer it
    // as a usable selection or clear a draft while setup is incomplete.
    val effectiveChatModel = remember(currentModel, settings.providers) {
        currentModel?.takeIf { model ->
            model.type == ModelType.CHAT &&
                model.findProvider(settings.providers, checkOverwrite = false)?.enabled == true
        }
    }
    val modelList = rememberModelListState(effectiveChatModel?.id, settings.providers, ModelType.CHAT)
    fun chooseModel() {
        if (settings.init) return
        if (modelList.filteredProviders.isEmpty()) onSetup() else modelList.open()
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var isFocused by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }

    fun sendMessage() {
        if (settings.init && !loading) return
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val interject = onInterjectClick
        when {
            loading && state.isEmpty() -> onCancelClick()
            // 生成中且有内容：插话（并入当前回合），而不是排进 MessageQueue。
            loading && interject != null -> interject()
            !loading && effectiveChatModel == null -> chooseModel()
            else -> onSendClick()
        }
    }

    fun sendMessageWithoutAnswer() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (loading && state.isEmpty()) onCancelClick() else onLongSendClick()
    }

    val nav = LocalNavController.current
    val asr = LocalASRState.current
    val asrState by asr.state.collectAsState()
    val hapticFeedback = LocalHapticFeedback.current
    val soundEffectPlayer: SoundEffectPlayer = koinInject()
    LaunchedEffect(Unit) {
        soundEffectPlayer.preload(R.raw.asr_start, R.raw.asr_stop)
    }
    val asrPermission = rememberPermissionState(PermissionRecordAudio)
    PermissionManager(permissionState = asrPermission)
    var asrBaseText by remember { mutableStateOf("") }
    LaunchedEffect(asrState.status) {
        when (asrState.status) {
            ASRStatus.Listening -> {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                soundEffectPlayer.play(R.raw.asr_start)
            }

            ASRStatus.Stopping -> {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureEnd)
                soundEffectPlayer.play(R.raw.asr_stop)
            }

            else -> {}
        }
    }
    LaunchedEffect(asrState.errorMessage) {
        asrState.errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
            toaster.show(message = message, type = ToastType.Error)
        }
    }

    val onAsrClick: () -> Unit = {
        when (asrState.status) {
            ASRStatus.Listening -> asr.stop()
            ASRStatus.Idle, ASRStatus.Error -> {
                if (!asrPermission.allRequiredPermissionsGranted) {
                    asrPermission.requestPermissions()
                } else {
                    asrBaseText = state.textContent.text.toString()
                    asr.start { transcript ->
                        val spacer =
                            if (asrBaseText.isBlank() || transcript.isBlank()) "" else " "
                        state.setMessageText(asrBaseText + spacer + transcript)
                    }
                }
            }

            ASRStatus.Connecting, ASRStatus.Stopping -> {}
        }
    }

    // Keep the text field in one stable slot. No measuring or reparenting as focus changes.
    val cleanLayout = settings.displaySetting.cleanLayout
    val useGlass = if (cleanLayout) settings.displaySetting.cleanLayoutGlass else settings.displaySetting.enableBlurEffect
    val containerShape = RoundedCornerShape(30.dp)
    val darkTheme = LocalDarkMode.current
    val cleanOpacity = if (cleanLayout) settings.displaySetting.cleanLayoutBottomOpacity else 1f
    val colors = MaterialTheme.colorScheme
    val cardColor = if (cleanLayout) cleanPanelFill(cleanOpacity) else colors.surfaceContainerHigh
    val outline = when {
        cleanLayout -> cleanPanelOutline(darkTheme)
        isFocused -> colors.primary.copy(alpha = 0.56f)
        else -> colors.outlineVariant
    }

    Surface(
        color = Color.Transparent,
    ) {
        Column(
            modifier = modifier
                .imePadding()
                .navigationBarsPadding()
                .fillMaxWidth()
                .wrapContentWidth()
                .widthIn(max = 788.dp)
                .padding(horizontal = if (cleanLayout) 12.dp else 16.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MessageQueuePanel(
                state = messageQueue,
                onRemove = onRemoveQueuedMessage,
                onBeginEdit = onBeginEditQueuedMessage,
                onFinishEdit = onFinishEditQueuedMessage,
                onResume = onResumeMessageQueue,
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (useGlass) {
                            Modifier.hazeGlass(
                                input = HazeInput.Sources(hazeState),
                                style = rikkaGlassStyle(
                                    containerShape,
                                    blurRadius = 12.dp,
                                    depth = 0.4f,
                                    tintStrength = cleanOpacity,
                                ),
                            )
                        } else {
                            Modifier
                        }
                    ),
                shape = containerShape,
                tonalElevation = 0.dp,
                color = if (useGlass) Color.Transparent else cardColor,
                shadowElevation = if (useGlass || cleanLayout) 0.dp else 3.dp,
                border = if (useGlass) null else BorderStroke(1.dp, outline),
            ) {
                Column(
                    modifier = if (cleanLayout) {
                        // Vertical inset is the user's call (DisplaySetting.cleanLayoutBottomPadding,
                        // 0..24dp). It only grows the card; the field and the buttons keep their place.
                        Modifier.padding(
                            horizontal = 14.dp,
                            vertical = settings.displaySetting.cleanLayoutBottomPadding
                                .coerceIn(CleanInputPaddingMinDp, CleanInputPaddingMaxDp).dp,
                        )
                    } else {
                        Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    },
                    verticalArrangement = Arrangement.spacedBy(if (cleanLayout) 6.dp else 2.dp)
                ) {
                    if (voiceState.phase != VoicePhase.Off) {
                        VoiceModeRow(
                            state = voiceState,
                            onStop = onStopVoiceMode,
                            onRetry = { onStartVoiceMode?.invoke() },
                        )
                        androidx.compose.material3.HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                    if (state.messageContent.isNotEmpty()) {
                        MediaFileInputRow(state = state)
                    }

                    // Focus only changes the outline. Keep the IME and cursor in the same slot
                    // as text wraps, dictation starts, or the action row becomes visible.
                    val drafting = !state.isEmpty() || state.isEditing()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (!loading && !voiceState.isActive && !asrState.isRecording && onStartVoiceMode != null) {
                            Surface(onClick = onStartVoiceMode, shape = CircleShape, color = Color(0xFF1763EA),
                                contentColor = Color.White, modifier = Modifier.size(40.dp)) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(HugeIcons.Voice, stringResource(R.string.maginx_voice), Modifier.size(21.dp))
                                }
                            }
                        }
                        if (asrState.isRecording || (!voiceState.isActive && !loading)) {
                            if (asrState.isAvailable || asrState.isRecording) AsrButton(state = asrState, onClick = onAsrClick)
                            else ActionIconButton(onClick = { nav.navigate(Screen.SettingSpeech) }) {
                                Icon(HugeIcons.Mic01, stringResource(R.string.maginx_voice), Modifier.size(21.dp))
                            }
                        }
                        TextInputRow(
                            modifier = Modifier.weight(1f), state = state, newChat = newChat,
                            completionProviders = completionProviders, inputFocus = inputFocus,
                            onSendMessage = { sendMessage() }, onFocusChanged = { isFocused = it },
                        )
                        if (!asrState.isRecording && (drafting || loading)) {
                            SendButton(loading = loading, empty = state.isEmpty(), onClick = { sendMessage() },
                                onLongClick = { sendMessageWithoutAnswer() })
                        } else if (!drafting && !loading) {
                            Spacer(Modifier.size(42.dp))
                        }
                    }
                    // Keep the model and useful actions visible even before the user starts typing.
                    // Previously this whole rail appeared only while drafting, leaving the selected
                    // model and search controls hidden in the empty-chat state.
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(Modifier.weight(1f)) {
                            ModelReasoningChip(model = effectiveChatModel, assistant = assistant,
                                modelListState = modelList, onClick = ::chooseModel,
                                onUpdateChatModel = onUpdateChatModel,
                                onUpdateModelReasoningLevel = onUpdateModelReasoningLevel)
                        }
                        SearchPickerButton(enableSearch = enableSearch, settings = settings, model = effectiveChatModel,
                            modifier = Modifier.size(38.dp), onUpdateSearchMode = onUpdateSearchMode,
                            onUpdateSearchService = onUpdateSearchService)
                        if (drafting) {
                            ActionIconButton(onClick = { isFullScreen = true }) {
                                Icon(HugeIcons.Fullscreen, stringResource(R.string.text_area_fullscreen_edit), Modifier.size(18.dp))
                            }
                        }
                        ActionIconButton(onClick = onMoreClick) {
                            Icon(HugeIcons.Add01, stringResource(R.string.more_options))
                        }
                    }

                    if (loading) {
                        KeepScreenOn()
                    }
                }
            }
            if (showDisclaimer && state.isEmpty()) {
                Text(
                    stringResource(R.string.maginx_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }

    if (isFullScreen) {
        FullScreenEditor(state = state) {
            isFullScreen = false
        }
    }
}

private val modelDateSuffix = Regex("""[-_](\d{8}|\d{4}-\d{2}-\d{2})$""")

/** Drop a trailing build date (`-20250929`, `-2024-08-06`). Never invents a nickname. */
internal fun compactModelLabel(name: String): String =
    name.replace(modelDateSuffix, "").ifBlank { name }

/** One entry for the model and, where supported, its reasoning depth. */
@Composable
private fun ModelReasoningChip(
    model: Model?,
    assistant: Assistant,
    modelListState: ModelListState,
    onClick: () -> Unit,
    onUpdateChatModel: (Model) -> Unit,
    onUpdateModelReasoningLevel: (Model, ReasoningLevel) -> Unit,
) {
    val showReasoning = model?.abilities?.contains(ModelAbility.REASONING) == true
    val level = model?.reasoningLevel ?: assistant.reasoningLevel
    val fullName = model?.displayName?.takeIf { it.isNotBlank() }
        ?: model?.modelId?.takeIf { it.isNotBlank() }
    val label = fullName?.let(::compactModelLabel)?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.model_list_select_model)

    Surface(
        onClick = onClick,
        modifier = Modifier.height(40.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = CircleShape,
        color = Color.Transparent,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                if (model != null) {
                    AutoAIIconFill(
                        name = model.modelId.ifBlank { model.displayName },
                        modifier = Modifier.size(20.dp),
                        color = Color.Transparent,
                        iconPadding = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = HugeIcons.Brain02,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showReasoning && level.isEnabled) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides MaterialTheme.colorScheme.primary,
                        ) {
                            ReasoningIcon(level = level, modifier = Modifier.size(10.dp))
                        }
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 184.dp),
            )
        }
    }

    ModelListSheet(
        state = modelListState,
        onSelect = onUpdateChatModel,
        header = {
            AgentControlCard(
                reasoningLevel = level,
                showReasoning = showReasoning,
                onUpdateReasoningLevel = {
                    if (model != null) {
                        onUpdateModelReasoningLevel(model, it)
                    }
                },
            )
        },
    )
}

@Composable
private fun SendButton(
    loading: Boolean,
    empty: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showStop = loading && empty
    val colors = MaterialTheme.colorScheme
    val fill = if (showStop) colors.error else colors.primary
    val contentColor = if (showStop) colors.onError else colors.onPrimary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(42.dp)
            .testTag("chat_send_button")
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(fill.copy(alpha = if (empty) 0.58f else 0.85f), fill)))
            .combinedClickable(
                enabled = showStop || !empty,
                onClick = onClick,
                onLongClick = onLongClick,
            )
    ) {
        Icon(
            imageVector = if (showStop) HugeIcons.Cancel01 else HugeIcons.ArrowUp02,
            contentDescription = stringResource(if (showStop) R.string.stop else R.string.send),
            tint = contentColor,
            modifier = Modifier.size(23.dp)
        )
    }
}

@Composable
private fun ActionIconButton(
    onClick: () -> Unit,
    outlined: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(38.dp),
        border = if (outlined) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        shape = CircleShape,
        tonalElevation = 0.dp,
        color = Color.Transparent,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
private fun TextInputRow(
    newChat: Boolean,
    state: ChatInputState,
    completionProviders: List<ChatCompletionProvider>,
    onSendMessage: () -> Unit,
    modifier: Modifier = Modifier,
    onFocusChanged: (Boolean) -> Unit = {},
    inputFocus: FocusRequester,
) {
    val settings = LocalSettings.current
    val assistant = settings.getCurrentAssistant()
    val quickMessages = remember(settings.quickMessages, assistant.quickMessageIds) {
        settings.getQuickMessagesOfAssistant(assistant)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (state.isEditing()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(R.string.editing))
                    Spacer(Modifier.weight(1f))
                    Icon(
                        imageVector = HugeIcons.Cancel01,
                        contentDescription = stringResource(R.string.cancel_edit),
                        modifier = Modifier.clickable { state.clearInput() }
                    )
                }
            }
        }

        var isFocused by remember { mutableStateOf(false) }
        var completionList by remember { mutableStateOf<ChatCompletionList?>(null) }
        // The draft only fades at the top/bottom edges once it actually wraps onto several lines —
        // a single line keeps full contrast.
        val multilineDraft = state.textContent.text.contains('\n')
        val receiveContentListener = rememberPasteLongTextAsFileListener(state)

        LaunchedEffect(completionProviders, isFocused) {
            if (!isFocused || completionProviders.isEmpty()) {
                completionList = null
                return@LaunchedEffect
            }

            snapshotFlow {
                ChatCompletionContext(
                    text = state.textContent.text.toString(),
                    selection = state.textContent.selection,
                )
            }.collectLatest { context ->
                val lists = completionProviders.mapNotNull { provider ->
                    try {
                        provider.complete(context)
                            ?.takeIf { it.items.isNotEmpty() }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
                val primary = lists.firstOrNull()
                completionList = primary?.let { list ->
                    val mergedItems = lists
                        .filter { it.replacementRange == list.replacementRange }
                        .flatMap { it.items }
                        .distinctBy { it.label to it.insertText }
                        .sortedWith(
                            compareByDescending<ChatCompletionItem> { it.sortScore }
                                .thenBy { it.label.length }
                                .thenBy { it.label.lowercase() }
                        )
                        .take(8)
                    list.copy(items = mergedItems)
                }
            }
        }

        completionList?.takeIf { it.items.isNotEmpty() }?.let { list ->
            CompletionPopup(
                completionList = list,
                onItemClick = { item ->
                    state.applyCompletion(list.replacementRange, item)
                    completionList = null
                },
            )
        }

        TextField(
            state = state.textContent,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chat_input")
                .focusRequester(inputFocus)
                .then(
                    if (multilineDraft) Modifier
                        // An offscreen layer keeps the DstIn below from punching through whatever
                        // was already drawn behind the field.
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            // Fade the first/last visible line into the bar so a long draft reads as
                            // scrollable rather than clipped.
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.14f to Color.Black,
                                    0.86f to Color.Black,
                                    1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        } else Modifier
                )
                .contentReceiver(receiveContentListener)
                .onFocusChanged {
                    isFocused = it.isFocused
                    onFocusChanged(it.isFocused)
                },
            shape = MaterialTheme.shapes.largeIncreased,
            placeholder = {
                Text(stringResource(if (newChat) R.string.mx_ask else R.string.mx_reply), maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 10.dp),
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                // Only show the Send action when there is something to send; otherwise let the
                // IME use its default (newline) so the user can start a new line.
                imeAction = if (settings.displaySetting.sendOnEnter && !state.isEmpty()) ImeAction.Send else ImeAction.Default
            ),
            // null when sendOnEnter is off — a non-null handler (even an empty one) tells the IME
            // the Enter key is an IME action, which blocks newline insertion in multi-line mode.
            onKeyboardAction = if (settings.displaySetting.sendOnEnter) {
                {
                    if (!state.isEmpty()) {
                        onSendMessage()
                    }
                }
            } else null,
            colors = TextFieldDefaults.colors().copy(
                unfocusedIndicatorColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
            ),
            leadingIcon = if (quickMessages.isNotEmpty()) {
                {
                    QuickMessageButton(quickMessages = quickMessages, state = state)
                }
            } else null,
        )
    }
}

// Note: keyboard clipboard-chip insertions go through commitText, which bypasses
// Compose's content receiver; only long-press Paste and Ctrl+V trigger this listener.
@Composable
private fun rememberPasteLongTextAsFileListener(state: ChatInputState): ReceiveContentListener {
    val settings = LocalSettings.current
    val filesManager: FilesManager = koinInject()
    return remember(
        settings.displaySetting.pasteLongTextAsFile, settings.displaySetting.pasteLongTextThreshold
    ) {
        ReceiveContentListener { transferableContent ->
            when {
                transferableContent.hasMediaType(MediaType.Image) -> {
                    transferableContent.consume { item ->
                        val uri = item.uri
                        if (uri != null) {
                            state.addImages(
                                filesManager.createChatFilesByContents(
                                    listOf(uri)
                                )
                            )
                        }
                        uri != null
                    }
                }

                settings.displaySetting.pasteLongTextAsFile && transferableContent.hasMediaType(MediaType.Text) -> {
                    transferableContent.consume { item ->
                        val text = item.text?.toString()
                        if (text != null && text.length > settings.displaySetting.pasteLongTextThreshold) {
                            val document = filesManager.createChatTextFile(text)
                            state.addFiles(listOf(document))
                            true
                        } else {
                            false
                        }
                    }
                }

                else -> transferableContent
            }
        }
    }
}

@Composable
private fun CompletionPopup(
    completionList: ChatCompletionList,
    onItemClick: (ChatCompletionItem) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp),
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            items(
                items = completionList.items,
                key = { item -> "${item.label}:${item.insertText}" },
            ) { item ->
                Surface(
                    onClick = { onItemClick(item) },
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item.icon?.let { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            item.detail?.let { detail ->
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun ChatInputState.applyCompletion(
    replacementRange: TextRange,
    item: ChatCompletionItem,
) {
    val textLength = textContent.text.length
    val start = replacementRange.min.coerceIn(0, textLength)
    val end = replacementRange.max.coerceIn(start, textLength)
    textContent.edit {
        replace(start, end, item.insertText)
        selection = TextRange(start + item.insertText.length)
    }
}

@Composable
private fun QuickMessageButton(
    quickMessages: List<QuickMessage>,
    state: ChatInputState,
) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(
        onClick = {
            expanded = !expanded
        }) {
        Icon(HugeIcons.Zap, null)
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .widthIn(min = 200.dp, max = 360.dp)
        ) {
            quickMessages.forEach { quickMessage ->
                Surface(
                    onClick = {
                        state.appendText(quickMessage.content)
                        expanded = false
                    },
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp)
                    ) {
                        Text(
                            text = quickMessage.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = quickMessage.content,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenEditor(
    state: ChatInputState, onDone: () -> Unit
) {
    BasicAlertDialog(
        onDismissRequest = {
            onDone()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            verticalArrangement = Arrangement.Bottom
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 800.dp)
                    .fillMaxHeight(0.9f),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(8.dp)
                        .fillMaxSize(),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row {
                        TextButton(
                            onClick = {
                                onDone()
                            }) {
                            Text(stringResource(R.string.chat_page_save))
                        }
                    }
                    val receiveContentListener = rememberPasteLongTextAsFileListener(state)

                    TextField(
                        state = state.textContent,
                        modifier = Modifier
                            .padding(bottom = 2.dp)
                            .fillMaxSize()
                            .contentReceiver(receiveContentListener),
                        shape = RoundedCornerShape(32.dp),
                        placeholder = {
                            Text(stringResource(R.string.chat_input_placeholder))
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                        colors = TextFieldDefaults.colors().copy(
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                        ),
                    )
                }
            }
        }
    }
}
