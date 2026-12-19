package me.rerere.rikkahub.ui.pages.setting

import android.net.Uri
import me.rerere.hugeicons.HugeIcons
import me.rerere.rikkahub.ui.pages.setting.components.ProviderRequirement
import me.rerere.hugeicons.stroke.Camera01
import me.rerere.hugeicons.stroke.DragDropHorizontal
import me.rerere.hugeicons.stroke.Image02
import me.rerere.hugeicons.stroke.FileImport
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Cancel01
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.dokar.sonner.ToastType
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.providers.openai.KeylessGateway
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.datastore.DEFAULT_MAGINX_AUTO_MODEL_ID
import me.rerere.rikkahub.data.datastore.resolveChatModel
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.AutoAIIcon
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TagType
import me.rerere.rikkahub.ui.components.ui.decodeProviderSetting
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.hooks.useEditState
import me.rerere.rikkahub.data.datastore.DEFAULT_MAGINX_PROXY_PROVIDER_ID
import me.rerere.rikkahub.data.datastore.DEFAULT_PROVIDERS
import me.rerere.rikkahub.ui.pages.setting.components.ProviderConfigure
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.ImageUtils
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.uuid.Uuid

@Composable
fun SettingProviderPage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var searchQuery by remember { mutableStateOf("") }
    val lazyListState = rememberLazyListState()
    var providerToDelete by remember { mutableStateOf<ProviderSetting?>(null) }
    var showKeyless by remember { mutableStateOf(false) }
    var showCustomRouter by remember { mutableStateOf(false) }
    var checkingConnection by remember { mutableStateOf(false) }
    var connectionStatus by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val notice = LocalToaster.current
    val providerManager = org.koin.compose.koinInject<ProviderManager>()
    val scope = rememberCoroutineScope()
    val activeModel = settings.resolveChatModel(null, settings.assistantId)
    val activeProvider = activeModel?.let { model ->
        settings.providers.firstOrNull { provider -> provider.models.any { it.id == model.id } }
    }
    val routerProvider = settings.providers.firstOrNull { provider ->
        !provider.builtIn &&
            (provider as? ProviderSetting.OpenAI)?.let { KeylessGateway.from(it) } == null &&
            provider.models.any { it.type == ModelType.CHAT }
    }
    val sections = remember(settings.providers, searchQuery) {
        buildProviderSections(settings.providers, searchQuery)
    }

    fun selectModel(modelId: Uuid) {
        vm.updateSettings { current ->
            current.copy(assistants = current.assistants.map { assistant ->
                if (assistant.id == current.assistantId) assistant.copy(chatModelId = modelId) else assistant
            })
        }
    }

    fun checkConnection() {
        val model = activeModel
        val provider = activeProvider
        if (model == null || provider == null) {
            connectionStatus = context.getString(R.string.mx_connect_no_model)
            return
        }
        if (checkingConnection) return
        checkingConnection = true
        connectionStatus = context.getString(R.string.mx_connect_checking)
        scope.launch {
            try {
                val response = providerManager.getProviderByType(provider).generateText(
                    providerSetting = provider,
                    messages = listOf(UIMessage.user("Reply with OK.")),
                    params = TextGenerationParams(model = model, maxTokens = 32),
                )
                if (response.message.toText().isBlank()) error("Empty reply")
                connectionStatus = context.getString(R.string.mx_connect_success)
                notice.show(connectionStatus!!, type = ToastType.Success)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                connectionStatus = context.getString(R.string.mx_connect_failed, error.message ?: "")
                notice.show(connectionStatus!!, type = ToastType.Error)
            } finally {
                checkingConnection = false
            }
        }
    }

    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        // Five fixed Connect items precede the grouped provider rows.
        if (searchQuery.isBlank()) {
            val rows = buildProviderSections(settings.providers, searchQuery).flattenRows(includeActions = true)
            val fromRow = rows.getOrNull(from.index - CONNECT_LIST_PREFIX_ITEMS)
            val toRow = rows.getOrNull(to.index - CONNECT_LIST_PREFIX_ITEMS)
            if (fromRow is ProviderRow.Entry && toRow is ProviderRow.Entry &&
                fromRow.sectionKey == toRow.sectionKey
            ) {
                val reordered = rows.filterIsInstance<ProviderRow.Entry>()
                    .map { it.provider }
                    .toMutableList()
                val fromIndex = reordered.indexOfFirst { it.id == fromRow.provider.id }
                val toIndex = reordered.indexOfFirst { it.id == toRow.provider.id }
                if (fromIndex >= 0 && toIndex >= 0) {
                    reordered.add(toIndex, reordered.removeAt(fromIndex))
                    vm.updateSettings(settings.copy(providers = reordered))
                }
            }
        }
    }

    if (showKeyless) {
        KeylessDialog(
            onDismiss = { showKeyless = false },
            onUse = { gateway, model ->
                vm.updateSettings { it.useKeyless(gateway, model) }
                showKeyless = false
                connectionStatus = context.getString(R.string.keyless_saved, model.displayName)
            },
            onAddCustom = { provider ->
                vm.updateSettings { current ->
                    current.copy(providers = listOf(provider.copy(enabled = true)) + current.providers)
                }
                showKeyless = false
                navController.navigate(Screen.SettingProviderDetail(providerId = provider.id.toString()))
            },
        )
    }
    if (showCustomRouter) {
        CustomRouterDialog(
            onDismiss = { showCustomRouter = false },
            onConnect = { provider ->
                vm.updateSettings { current ->
                    current.copy(
                        providers = listOf(provider) + current.providers,
                        assistants = current.assistants.map { assistant ->
                            if (assistant.id == current.assistantId) {
                                assistant.copy(chatModelId = provider.models.first().id)
                            } else assistant
                        },
                    )
                }
                showCustomRouter = false
            },
        )
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(R.string.mx_connect_title))
                },
                navigationIcon = {
                    BackButton()
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .imePadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp) +
                    PaddingValues(bottom = innerPadding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                state = lazyListState,
            ) {
                item(key = "connect-intro") {
                    Text(
                        stringResource(R.string.mx_connect_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                }
                item(key = "connect-check") {
                    Button(
                        onClick = { checkConnection() },
                        enabled = !checkingConnection,
                        modifier = Modifier.fillMaxWidth().height(58.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                        ),
                    ) {
                        Text(if (checkingConnection) "◌  " else "⚡  ")
                        Text(stringResource(R.string.mx_check_connection))
                    }
                    connectionStatus?.let { status ->
                        Text(status, style = MaterialTheme.typography.bodySmall,
                            color = if (status == context.getString(R.string.mx_connect_success))
                                MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
                item(key = "connect-engine") {
                    ConnectEngineCard(
                        autoSelected = activeProvider?.id == DEFAULT_MAGINX_PROXY_PROVIDER_ID,
                        routerSelected = routerProvider != null && activeProvider?.id == routerProvider.id,
                        routerReady = routerProvider != null,
                        onAuto = { selectModel(DEFAULT_MAGINX_AUTO_MODEL_ID) },
                        onRouter = {
                            val model = routerProvider?.models?.firstOrNull { it.type == ModelType.CHAT }
                            if (model != null) selectModel(model.id) else showCustomRouter = true
                        },
                    )
                }
                item(key = "connect-router-card") {
                    RouterSetupCard(
                        connected = routerProvider != null,
                        onClick = { showCustomRouter = true },
                    )
                }
                item(key = "providers-search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        placeholder = { Text(stringResource(R.string.setting_provider_page_search_providers)) },
                        leadingIcon = { Icon(HugeIcons.Search01, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) IconButton(onClick = { searchQuery = "" }) {
                                Icon(HugeIcons.Cancel01, contentDescription = stringResource(R.string.accessibility_clear_text))
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                    )
                }
                sections.forEach { section ->
                    stickyHeader(key = "header:${section.key}") {
                        ProviderSectionHeader(section.titleRes)
                    }
                    items(section.providers, key = { it.id }) { provider ->
                        ReorderableItem(
                            state = reorderableState,
                            key = provider.id
                        ) { isDragging ->
                            ProviderItem(
                                modifier = Modifier
                                    .scale(if (isDragging) 0.95f else 1f)
                                    .fillMaxWidth(),
                                provider = provider,
                                dragHandle = {
                                    val haptic = LocalHapticFeedback.current
                                    IconButton(
                                        onClick = {},
                                        modifier = Modifier
                                            .longPressDraggableHandle(
                                                onDragStarted = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                                },
                                                onDragStopped = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                                }
                                            )
                                    ) {
                                        Icon(
                                            imageVector = HugeIcons.DragDropHorizontal,
                                            contentDescription = null
                                        )
                                    }
                                },
                                onClick = {
                                    navController.navigate(Screen.SettingProviderDetail(providerId = provider.id.toString()))
                                },
                                onLongClick = {
                                    providerToDelete = provider
                                }
                            )
                        }
                    }
                    if (searchQuery.isBlank() && section.key == "keyless") {
                        item(key = "keyless-entry") { KeylessEntry { showKeyless = true } }
                    }
                    if (searchQuery.isBlank() && section.key == "custom") {
                        item(key = "custom-router-entry") {
                            CustomProviderEntry(onClick = { showCustomRouter = true })
                        }
                    }
                }
            }
        }

        providerToDelete?.let { target ->
            AlertDialog(
                onDismissRequest = { providerToDelete = null },
                title = { Text(stringResource(R.string.setting_provider_delete_title)) },
                text = {
                    Text(stringResource(R.string.setting_provider_delete_body, target.name))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            vm.updateSettings(
                                settings.copy(
                                    providers = settings.providers.filter { it.id != target.id },
                                    // If the user removed a built-in default, remember the
                                    // intent so the re-seed pass on settings load doesn't
                                    // resurrect it. Without this gate the row just bobs to
                                    // the bottom of the list on next reload.
                                    deletedBuiltInProviderIds =
                                        if (target.builtIn) settings.deletedBuiltInProviderIds + target.id
                                        else settings.deletedBuiltInProviderIds,
                                )
                            )
                            providerToDelete = null
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.setting_provider_delete_confirm),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { providerToDelete = null }) {
                        Text(stringResource(R.string.setting_provider_delete_cancel))
                    }
                },
            )
        }
    }
}

@Composable
private fun ConnectEngineCard(
    autoSelected: Boolean,
    routerSelected: Boolean,
    routerReady: Boolean,
    onAuto: () -> Unit,
    onRouter: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.mx_connect_engine_label),
            style = MaterialTheme.typography.labelMedium,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                ConnectEngineOption(
                    title = stringResource(R.string.mx_connect_auto),
                    description = stringResource(R.string.mx_connect_auto_desc),
                    selected = autoSelected,
                    onClick = onAuto,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ConnectEngineOption(
                    title = stringResource(R.string.mx_connect_router),
                    description = stringResource(if (routerReady) R.string.mx_connect_router_ready else R.string.mx_connect_router_empty),
                    selected = routerSelected,
                    onClick = onRouter,
                )
            }
        }
    }
}

@Composable
private fun ConnectEngineOption(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(12.dp).background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                CircleShape,
            ),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Text("✓", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun RouterSetupCard(connected: Boolean, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.mx_connect_own_router),
            style = MaterialTheme.typography.labelMedium,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(54.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("🔑", style = MaterialTheme.typography.headlineSmall) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("9Router", style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(if (connected) R.string.mx_connect_9router_ready else R.string.mx_connect_9router_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("›", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CustomProviderEntry(onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 15.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("＋", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mx_add_custom_provider), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.mx_add_custom_provider_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CustomRouterDialog(onDismiss: () -> Unit, onConnect: (ProviderSetting.OpenAI) -> Unit) {
    var name by remember { mutableStateOf("9Router") }
    var url by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mx_connect_router_dialog_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.setting_provider_page_name)) }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it.trim() }, label = { Text(stringResource(R.string.setting_provider_page_api_base_url)) }, placeholder = { Text("https://your-9router-host:20128/v1") }, singleLine = true)
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text(stringResource(R.string.setting_provider_page_api_key)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(value = model, onValueChange = { model = it.trim() }, label = { Text(stringResource(R.string.setting_provider_page_model_id)) }, singleLine = true)
                Text(stringResource(R.string.keyless_custom_localhost_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(
                enabled = (url.startsWith("https://") || url.startsWith("http://")) && model.isNotBlank(),
                onClick = {
                    val modelId = model.trim()
                    onConnect(ProviderSetting.OpenAI(
                        name = name.trim().ifBlank { "9Router" },
                        baseUrl = url.trim().trimEnd('/'),
                        apiKey = apiKey.trim(),
                        enabled = true,
                        models = listOf(Model(modelId = modelId, displayName = modelId)),
                    ))
                },
            ) { Text(stringResource(R.string.mx_connect_router_action)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ImportProviderButton(
    onAdd: (ProviderSetting) -> Unit
) {
    val toaster = LocalToaster.current
    val context = LocalContext.current
    var showImportDialog by remember { mutableStateOf(false) }

    val scanQrCodeLauncher = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        handleQRResult(result, onAdd, toaster, context)
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            handleImageQRCode(it, onAdd, toaster, context)
        }
    }

    IconButton(
        onClick = {
            showImportDialog = true
        }
    ) {
        Icon(HugeIcons.FileImport, null)
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.setting_provider_page_import_dialog_title),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Text(
                        text = stringResource(R.string.setting_provider_page_import_dialog_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // 主要操作：扫描二维码
                        Button(
                            onClick = {
                                showImportDialog = false
                                scanQrCodeLauncher.launch(null)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Camera01,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.setting_provider_page_scan_qr_code),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        // 次要操作：从相册选择
                        OutlinedButton(
                            onClick = {
                                showImportDialog = false
                                pickImageLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Image02,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.setting_provider_page_select_from_gallery),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showImportDialog = false },
                    shape = MaterialTheme.shapes.large
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}

private fun handleQRResult(
    result: QRResult,
    onAdd: (ProviderSetting) -> Unit,
    toaster: com.dokar.sonner.ToasterState,
    context: android.content.Context
) {
    runCatching {
        when (result) {
            is QRResult.QRError -> {
                toaster.show(
                    context.getString(
                        R.string.setting_provider_page_scan_error,
                        result
                    ), type = ToastType.Error
                )
            }

            QRResult.QRMissingPermission -> {
                toaster.show(
                    context.getString(R.string.setting_provider_page_no_permission),
                    type = ToastType.Error
                )
            }

            is QRResult.QRSuccess -> {
                val setting = decodeProviderSetting(result.content.rawValue ?: "")
                onAdd(setting)
                toaster.show(
                    context.getString(R.string.setting_provider_page_import_success),
                    type = ToastType.Success
                )
            }

            QRResult.QRUserCanceled -> {}
        }
    }.onFailure { error ->
        toaster.show(
            context.getString(R.string.setting_provider_page_qr_decode_failed, error.message ?: ""),
            type = ToastType.Error
        )
    }
}

private fun handleImageQRCode(
    uri: Uri,
    onAdd: (ProviderSetting) -> Unit,
    toaster: com.dokar.sonner.ToasterState,
    context: android.content.Context
) {
    runCatching {
        // 使用ImageUtils解析二维码
        val qrContent = ImageUtils.decodeQRCodeFromUri(context, uri)

        if (qrContent.isNullOrEmpty()) {
            toaster.show(
                context.getString(R.string.setting_provider_page_no_qr_found),
                type = ToastType.Error
            )
            return
        }

        val setting = decodeProviderSetting(qrContent)
        onAdd(setting)
        toaster.show(
            context.getString(R.string.setting_provider_page_import_success),
            type = ToastType.Success
        )
    }.onFailure { error ->
        toaster.show(
            context.getString(R.string.setting_provider_page_image_qr_decode_failed, error.message ?: ""),
            type = ToastType.Error
        )
    }
}


private fun openAiProviderPreset(): ProviderSetting.OpenAI {
    val default = DEFAULT_PROVIDERS.first { it.id == DEFAULT_MAGINX_PROXY_PROVIDER_ID } as ProviderSetting.OpenAI
    return default.copy(
        id = Uuid.random(),
        builtIn = false,
        models = default.models.map { it.copy(id = Uuid.random()) },
    )
}

@Composable
private fun AddButton(onAdd: (ProviderSetting) -> Unit) {
    val dialogState = useEditState<ProviderSetting> {
        onAdd(it.copyProvider(name = it.name.trim()))
    }

    IconButton(
        onClick = {
            dialogState.open(ProviderSetting.OpenAI())
        }
    ) {
        Icon(HugeIcons.Add01, stringResource(R.string.accessibility_add_provider))
    }

    if (dialogState.isEditing) {
        AlertDialog(
            onDismissRequest = {
                dialogState.dismiss()
            },
            title = {
                Text(stringResource(R.string.setting_provider_page_add_provider))
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.provider_quick_presets), style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        onClick = { dialogState.currentState = openAiProviderPreset() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Magin X AI") }
                    Text(stringResource(R.string.provider_magin_proxy_note), style = MaterialTheme.typography.bodySmall)
                    dialogState.currentState?.let {
                        ProviderConfigure(it) { newState -> dialogState.currentState = newState }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialogState.confirm()
                    }
                ) {
                    Text(stringResource(R.string.setting_provider_page_add))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        dialogState.dismiss()
                    }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProviderItem(
    provider: ProviderSetting,
    modifier: Modifier = Modifier,
    dragHandle: @Composable () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    Card(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (provider.enabled) {
                CustomColors.listItemColors.containerColor
            } else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AutoAIIcon(
                name = provider.name,
                modifier = Modifier.size(40.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ProvideTextStyle(MaterialTheme.typography.labelSmall) {
                    CompositionLocalProvider(LocalContentColor provides LocalContentColor.current.copy(alpha = 0.7f)) {
                        provider.shortDescription()
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Tag(type = if (provider.enabled) TagType.SUCCESS else TagType.WARNING) {
                        Text(stringResource(if (provider.enabled) R.string.setting_provider_page_enabled else R.string.setting_provider_page_disabled))
                    }
                    Tag(type = TagType.INFO) {
                        Text(
                            stringResource(
                                R.string.setting_provider_page_model_count,
                                provider.models.size
                            )
                        )
                    }
                    ProviderRequirement.from(provider).forEach { req ->
                        Tag(type = req.severity) {
                            Text(req.label)
                        }
                    }
                }
            }
            dragHandle()
        }
    }
}

/** Group in Connect: Magin X catalog first, then keyless gateways, then custom routers. */
private data class ProviderSection(
    val key: String,
    @StringRes val titleRes: Int,
    val providers: List<ProviderSetting>,
)

/** Lazy-list row model used to keep drag indices aligned with headers and action cards. */
private sealed interface ProviderRow {
    data class Header(@StringRes val titleRes: Int, val key: String) : ProviderRow
    data class Entry(val provider: ProviderSetting, val sectionKey: String) : ProviderRow
    data class Action(val key: String, val sectionKey: String) : ProviderRow
}

private fun List<ProviderSection>.flattenRows(includeActions: Boolean): List<ProviderRow> = flatMap { section ->
    buildList {
        add(ProviderRow.Header(section.titleRes, "header:${section.key}"))
        section.providers.forEach { add(ProviderRow.Entry(it, section.key)) }
        if (includeActions && section.key in setOf("keyless", "custom")) {
            add(ProviderRow.Action("action:${section.key}", section.key))
        }
    }
}

private fun buildProviderSections(
    providers: List<ProviderSetting>,
    query: String,
): List<ProviderSection> {
    val visible = if (query.isBlank()) providers else providers.filter {
        it.name.contains(query, ignoreCase = true)
    }
    val maginX = visible.filter { it.builtIn }
    val keyless = visible.filter { provider ->
        !provider.builtIn && (provider as? ProviderSetting.OpenAI)?.let { KeylessGateway.from(it) } != null
    }
    val custom = visible.filter { provider ->
        !provider.builtIn && (provider as? ProviderSetting.OpenAI)?.let { KeylessGateway.from(it) } == null
    }
    return buildList {
        if (maginX.isNotEmpty() || query.isBlank()) {
            add(ProviderSection("maginx", R.string.mx_providers_section, maginX))
        }
        if (keyless.isNotEmpty() || query.isBlank()) {
            add(ProviderSection("keyless", R.string.mx_keyless_section, keyless))
        }
        if (custom.isNotEmpty() || query.isBlank()) {
            add(ProviderSection("custom", R.string.mx_custom_section, custom))
        }
    }
}

private const val CONNECT_LIST_PREFIX_ITEMS = 5

@Composable
private fun ProviderSectionHeader(@StringRes titleRes: Int) {
    Text(
        text = stringResource(titleRes),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(CustomColors.topBarColors.containerColor)
            .padding(top = 8.dp, bottom = 2.dp),
    )
}
