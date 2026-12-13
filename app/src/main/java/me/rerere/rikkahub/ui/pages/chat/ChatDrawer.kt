package me.rerere.rikkahub.ui.pages.chat
import me.rerere.rikkahub.ui.context.Navigator
import me.rerere.rikkahub.data.datastore.Settings

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import me.rerere.hugeicons.stroke.Package
import me.rerere.hugeicons.stroke.Bookshelf01
import me.rerere.hugeicons.stroke.MessageAdd01
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Folder01
import me.rerere.hugeicons.stroke.FolderAdd
import me.rerere.hugeicons.stroke.Image02
import me.rerere.hugeicons.stroke.PencilEdit01
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.components.ui.AppDropdownMenu
import me.rerere.rikkahub.ui.components.ui.AppMenuEntry
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.Folder
import me.rerere.rikkahub.data.repository.ConversationRepository
import androidx.compose.ui.draw.clip
import me.rerere.rikkahub.ui.context.LocalToaster
import com.dokar.sonner.ToastType
import dev.chrisbanes.haze.HazeState
import me.rerere.rikkahub.utils.navigateToChatPage
import me.rerere.rikkahub.utils.toDp
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

@Composable
fun ChatDrawerContent(
    navController: Navigator,
    vm: ChatVM,
    settings: Settings,
    current: Conversation,
    hazeState: HazeState,
    loadHistory: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val repo = koinInject<ConversationRepository>()

    val activity = context as ComponentActivity
    val drawerVm: ChatDrawerVM = koinViewModel(viewModelStoreOwner = activity)

    // Keep sheet geometry and the shared rename dialog mounted. Start Room paging
    // only on first open, then reuse the pager and scroll state across gestures.
    var requested by remember { mutableStateOf(loadHistory) }
    LaunchedEffect(loadHistory) { if (loadHistory) requested = true }
    val history = remember(drawerVm, requested) {
        if (requested) drawerVm.conversations else kotlinx.coroutines.flow.emptyFlow<androidx.paging.PagingData<ConversationListItem>>()
    }
    val conversations = history.collectAsLazyPagingItems()
    val folders by drawerVm.folders.collectAsStateWithLifecycle()
    val selectedFolderId by drawerVm.selectedFolderId.collectAsStateWithLifecycle()
    val archiveFolderId by drawerVm.archiveFolderId.collectAsStateWithLifecycle()
    val protectedFolderId by drawerVm.protectedFolderId.collectAsStateWithLifecycle()
    val conversationListState = rememberLazyListState(
        initialFirstVisibleItemIndex = drawerVm.scrollIndex,
        initialFirstVisibleItemScrollOffset = drawerVm.scrollOffset,
    )

    LaunchedEffect(conversationListState) {
        snapshotFlow {
            conversationListState.firstVisibleItemIndex to
                conversationListState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collectLatest { (index, offset) ->
                drawerVm.saveScrollPosition(index, offset)
            }
    }

    val conversationJobs by vm.conversationJobs.collectAsStateWithLifecycle(
        initialValue = emptyMap(),
    )

    // 文件夹相关状态
    var showMoveToFolderSheet by remember { mutableStateOf(false) }
    var conversationToMoveFolder by remember { mutableStateOf<Conversation?>(null) }
    val folderSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    // 多选：长按菜单进入；底部栏批量移动到已有文件夹，或新建文件夹后直接移入。
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<Uuid>()) }
    var batchMove by remember { mutableStateOf(false) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }
    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
        batchMove = false
        showDeleteSelectedDialog = false
        drawerVm.setMultiSelectActive(false)
    }
    fun enterSelection(conversation: Conversation) {
        selectionMode = true
        selectedIds = setOf(conversation.id)
        drawerVm.setMultiSelectActive(true)
    }
    fun toggleSelected(conversation: Conversation) {
        selectedIds = if (conversation.id in selectedIds) {
            selectedIds - conversation.id
        } else {
            selectedIds + conversation.id
        }
    }
    // 大屏永久抽屉没有外层「关闭抽屉」返回键，这里直接退出多选。
    // 手机上 ChatPage 的返回键注册更晚，会改走 drawerVm.requestExitMultiSelect()。
    BackHandler(enabled = selectionMode) { exitSelection() }
    val exitMultiSelectTick by drawerVm.exitMultiSelectTick.collectAsStateWithLifecycle()
    LaunchedEffect(exitMultiSelectTick) {
        if (exitMultiSelectTick != 0) exitSelection()
    }
    DisposableEffect(Unit) {
        onDispose { drawerVm.setMultiSelectActive(false) }
    }
    LaunchedEffect(selectedFolderId, settings.assistantId) {
        if (selectionMode) exitSelection()
    }
    var folderToRename by remember { mutableStateOf<Folder?>(null) }
    var folderToDelete by remember { mutableStateOf<Folder?>(null) }
    // 与顶部标题点击共享，见 ChatDrawerVM.conversationToRename
    val conversationToRename by drawerVm.conversationToRename.collectAsStateWithLifecycle()

    val drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
    var showFolders by remember { mutableStateOf(false) }
    val drawerHeader: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                MaginWordmark(Modifier.weight(1f), large = true)
                IconButton(onClick = { navController.navigate(Screen.MessageSearch) }) {
                    Icon(HugeIcons.Search01, stringResource(R.string.chat_page_search_chats))
                }
            }
            DrawerLink(HugeIcons.Folder01, R.string.mx_projects) { navController.navigate(Screen.Workspaces) }
            DrawerLink(HugeIcons.Image02, R.string.mx_images) { navController.navigate(Screen.ImageGen) }
            DrawerLink(HugeIcons.Bookshelf01, R.string.mx_library) { navController.navigate(Screen.Library) }
            DrawerLink(HugeIcons.Sparkles, R.string.mx_magin) { navController.navigate(Screen.Assistant) }
            DrawerLink(HugeIcons.Package, R.string.mx_explore) { navController.navigate(Screen.Extensions) }
            HorizontalDivider(Modifier.padding(horizontal = 10.dp, vertical = 10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { navController.navigate(Screen.History) }) {
                    Text(stringResource(R.string.mx_history))
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showFolders = !showFolders }) {
                    Icon(HugeIcons.FolderAdd, stringResource(R.string.chat_page_move_to_folder), Modifier.size(20.dp))
                }
            }
            if (showFolders || selectedFolderId != null) {
                FolderBar(folders, protectedFolderId, selectedFolderId, { drawerVm.selectFolder(it) },
                    { batchMove = false; showCreateFolderDialog = true },
                    { folderToRename = it }, { folderToDelete = it })
            }
        }
    }

    ModalDrawerSheet(
        modifier = Modifier
            .width(304.dp),
        drawerShape = drawerShape,
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        drawerTonalElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxSize()) {
            ConversationList(
                current = current,
                conversations = conversations,
                conversationJobs = conversationJobs.keys,
                listState = conversationListState,
                header = drawerHeader,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onClick = {
                    navigateToChatPage(navController, it.id)
                },
                onRename = {
                    drawerVm.requestRenameConversation(it)
                },
                onDelete = {
                    scope.launch {
                        vm.deleteConversation(it).join()
                        conversations.refresh()
                        if (it.id == current.id) {
                            navigateToChatPage(navController)
                        }
                    }
                },
                onPin = {
                    vm.updatePinnedStatus(it)
                },
                onMoveToFolder = {
                    conversationToMoveFolder = it
                    batchMove = false
                    showMoveToFolderSheet = true
                },
                selectionMode = selectionMode,
                selectedIds = selectedIds,
                onToggleSelect = { toggleSelected(it) },
                onEnterSelection = { enterSelection(it) },
            )

            if (selectionMode) {
                    SelectionActionBar(
                        capsule = true,
                        count = selectedIds.size,
                        onCancel = { exitSelection() },
                        onDelete = {
                            if (selectedIds.isNotEmpty()) showDeleteSelectedDialog = true
                        },
                        onMove = {
                            if (selectedIds.isNotEmpty()) {
                                batchMove = true
                                conversationToMoveFolder = null
                                showMoveToFolderSheet = true
                            }
                        },
                        onCreateAndMove = {
                            if (selectedIds.isNotEmpty()) {
                                batchMove = true
                                showCreateFolderDialog = true
                            }
                        },
                    )
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { navigateToChatPage(navController) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1763EA), contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)) {
                        Icon(HugeIcons.MessageAdd01, null, Modifier.size(19.dp))
                        Spacer(Modifier.width(9.dp))
                        Text(stringResource(R.string.mx_chat), fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { navController.navigate(Screen.Setting) }) {
                        Icon(HugeIcons.Settings03, stringResource(R.string.settings))
                    }
                    IconButton(onClick = { navController.navigate(Screen.Account) }) {
                        val profile by me.rerere.rikkahub.maginid.AccountAppearanceStore.current.collectAsStateWithLifecycle()
                        me.rerere.rikkahub.ui.components.ui.UIAvatar(
                            name = profile?.name ?: stringResource(R.string.mx_account),
                            value = profile?.avatar ?: me.rerere.rikkahub.data.model.Avatar.Dummy,
                            fallbackImage = R.drawable.maginx_horizon,
                            onClick = { navController.navigate(Screen.Account) }, modifier = Modifier.size(36.dp))
                    }
                }
            }
        }
    }

    // 移动到文件夹 Bottom Sheet（单条或批量）
    if (showMoveToFolderSheet) {
        val doMove: (Uuid?) -> Unit = { folderId ->
            val ids = if (batchMove) selectedIds.toList() else listOfNotNull(conversationToMoveFolder?.id)
            if (ids.isNotEmpty()) {
                if (batchMove) {
                    drawerVm.moveConversationsToFolder(ids, folderId)
                } else {
                    drawerVm.moveConversationToFolder(ids.first(), folderId)
                }
                scope.launch {
                    folderSheetState.hide()
                    showMoveToFolderSheet = false
                    conversationToMoveFolder = null
                    if (batchMove) exitSelection()
                    conversations.refresh()
                }
            }
        }
        ModalBottomSheet(
            onDismissRequest = {
                showMoveToFolderSheet = false
                conversationToMoveFolder = null
                batchMove = false
            },
            sheetState = folderSheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_page_move_to_folder),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (batchMove) {
                    Text(
                        text = stringResource(R.string.chat_page_selected_count, selectedIds.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 移出文件夹（未归类）
                Surface(
                    onClick = { doMove(null) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = if (conversationToMoveFolder?.folderId == null) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(HugeIcons.Folder01, null)
                        Text(
                            text = stringResource(R.string.chat_page_remove_from_folder),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(folders) { folder ->
                        val isCurrent = folder.id == conversationToMoveFolder?.folderId
                        Surface(
                            onClick = { doMove(folder.id) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            tonalElevation = if (isCurrent) 2.dp else 0.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(HugeIcons.Folder01, null)
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.titleMedium,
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

    // 新建文件夹对话框
    if (showCreateFolderDialog) {
        var name by remember { mutableStateOf("") }
        var archive by remember { mutableStateOf(false) }
        var submitting by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                if (submitting) return@AlertDialog
                showCreateFolderDialog = false
                batchMove = false
            },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.chat_page_create_folder))
                    if (batchMove) {
                        Text(
                            text = stringResource(R.string.chat_page_selected_count, selectedIds.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.chat_page_folder_name)) }
                    )
                    // P2-23 (D7) - mark this folder as the assistant's sub-agent archive.
                    // One folder per assistant; an empty one stays deletable.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.chat_page_folder_purpose_sub_agent),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = archive, onCheckedChange = { archive = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (submitting) return@TextButton
                        if (batchMove && selectedIds.isNotEmpty()) {
                            submitting = true
                            val ids = selectedIds.toList()
                            scope.launch {
                                try {
                                    drawerVm.createFolderAndMoveConversations(name, ids, archive).join()
                                    showCreateFolderDialog = false
                                    exitSelection()
                                    conversations.refresh()
                                } finally {
                                    submitting = false
                                }
                            }
                        } else {
                            drawerVm.createFolder(name, archive)
                            showCreateFolderDialog = false
                        }
                    },
                    enabled = name.isNotBlank() && !submitting
                ) { Text(stringResource(R.string.chat_page_save)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (submitting) return@TextButton
                        showCreateFolderDialog = false
                        batchMove = false
                    },
                    enabled = !submitting,
                ) {
                    Text(stringResource(R.string.chat_page_cancel))
                }
            }
        )
    }

    // 重命名文件夹对话框
    folderToRename?.let { folder ->
        var name by remember(folder.id) { mutableStateOf(folder.name) }
        var archive by remember(folder.id) { mutableStateOf(archiveFolderId == folder.id) }
        AlertDialog(
            onDismissRequest = { folderToRename = null },
            title = { Text(stringResource(R.string.chat_page_rename_folder)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.chat_page_folder_purpose_sub_agent),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = archive, onCheckedChange = { archive = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        drawerVm.renameFolder(folder.id, name, archive)
                        folderToRename = null
                    },
                    enabled = name.isNotBlank()
                ) { Text(stringResource(R.string.chat_page_save)) }
            },
            dismissButton = {
                TextButton(onClick = { folderToRename = null }) {
                    Text(stringResource(R.string.chat_page_cancel))
                }
            }
        )
    }

    // 重命名会话对话框（顶部标题点击与本抽屉的 Rename 菜单项共享同一个目标状态）
    conversationToRename?.let { conversation ->
        var title by remember(conversation.id) { mutableStateOf(conversation.title) }
        AlertDialog(
            onDismissRequest = { drawerVm.dismissRenameConversation() },
            title = { Text(stringResource(R.string.chat_page_rename_chat)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    TextButton(
                        onClick = {
                            vm.generateTitle(conversation, true)
                            drawerVm.dismissRenameConversation()
                        }
                    ) {
                        Text(stringResource(R.string.chat_page_regenerate_title))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        drawerVm.renameConversation(conversation.id, title)
                    },
                    enabled = title.isNotBlank()
                ) { Text(stringResource(R.string.chat_page_save)) }
            },
            dismissButton = {
                TextButton(onClick = { drawerVm.dismissRenameConversation() }) {
                    Text(stringResource(R.string.chat_page_cancel))
                }
            }
        )
    }

    // 批量删除确认
    if (showDeleteSelectedDialog) {
        var submitting by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                if (!submitting) showDeleteSelectedDialog = false
            },
            title = { Text(stringResource(R.string.chat_page_delete_selected_title)) },
            text = {
                Text(stringResource(R.string.chat_page_delete_selected_confirm, selectedIds.size))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (submitting || selectedIds.isEmpty()) return@TextButton
                        submitting = true
                        val ids = selectedIds.toList()
                        val deletingCurrent = current.id in ids
                        scope.launch {
                            try {
                                drawerVm.deleteConversations(ids).join()
                                showDeleteSelectedDialog = false
                                exitSelection()
                                conversations.refresh()
                                if (deletingCurrent) navigateToChatPage(navController)
                            } finally {
                                submitting = false
                            }
                        }
                    },
                    enabled = selectedIds.isNotEmpty() && !submitting,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text(stringResource(R.string.chat_page_delete)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!submitting) showDeleteSelectedDialog = false },
                    enabled = !submitting,
                ) { Text(stringResource(R.string.chat_page_cancel)) }
            },
        )
    }

    // 删除文件夹确认
    folderToDelete?.let { folder ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            title = { Text(stringResource(R.string.chat_page_delete_folder)) },
            text = { Text(stringResource(R.string.chat_page_delete_folder_confirm, folder.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            when (drawerVm.deleteFolder(folder.id)) {
                                FolderDeleteOutcome.Deleted -> {
                                    folderToDelete = null
                                    conversations.refresh()
                                }
                                FolderDeleteOutcome.Generating ->
                                    toaster.show(context.getString(R.string.chat_page_delete_folder_generating), type = ToastType.Warning)
                                FolderDeleteOutcome.Protected ->
                                    toaster.show(context.getString(R.string.chat_page_delete_folder_protected), type = ToastType.Warning)
                            }
                        }
                    }
                ) { Text(stringResource(R.string.chat_page_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) {
                    Text(stringResource(R.string.chat_page_cancel))
                }
            }
        )
    }

}

@Composable
private fun DrawerLink(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, null, Modifier.size(22.dp))
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SelectionActionBar(
    count: Int,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    onCreateAndMove: () -> Unit,
    capsule: Boolean = false,
) {
    val canAct = count > 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                // 胶囊路径下没有外层卡片，多选栏自己带一层底板，免得按钮直接压在壁纸上。
                if (capsule) {
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(drawerCapsuleColor())
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                } else {
                    Modifier
                }
            ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.chat_page_exit_multi_select))
            }
            Text(
                text = stringResource(R.string.chat_page_selected_count, count),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onDelete,
                enabled = canAct,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Icon(HugeIcons.Delete01, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.chat_page_delete),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 三个动作等宽排一行，字号降到 labelMedium，窄抽屉里也能放下完整文案。
            TextButton(
                onClick = onMove,
                enabled = canAct,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            ) {
                Icon(HugeIcons.Folder01, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    text = stringResource(R.string.chat_page_move_to_folder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            TextButton(
                onClick = onCreateAndMove,
                enabled = canAct,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            ) {
                Icon(HugeIcons.FolderAdd, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    text = stringResource(R.string.chat_page_create_folder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun FolderBar(
    folders: List<Folder>,
    protectedFolderId: Uuid?,
    selectedFolderId: Uuid?,
    onSelect: (Uuid?) -> Unit,
    onCreate: () -> Unit,
    onRename: (Folder) -> Unit,
    onDelete: (Folder) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            FolderChip(
                label = stringResource(R.string.chat_page_folder_default),
                selected = selectedFolderId == null,
                onClick = { onSelect(null) },
                onLongClick = {},
            )
        }
        items(folders) { folder ->
            var menuExpanded by remember { mutableStateOf(false) }
            Box {
                FolderChip(
                    label = folder.name,
                    icon = HugeIcons.Folder01,
                    selected = selectedFolderId == folder.id,
                    onClick = { onSelect(folder.id) },
                    onLongClick = { menuExpanded = true },
                )
                // P2-23 (D7) - the sub-agent archive folder cannot be deleted while it
                // holds conversations; the option is absent rather than failing on tap.
                val folderItems = buildList {
                    add(
                        AppMenuEntry(
                            text = stringResource(R.string.chat_page_rename),
                            icon = HugeIcons.PencilEdit01,
                            onClick = { onRename(folder) },
                        )
                    )
                    if (folder.id != protectedFolderId) {
                        add(
                            AppMenuEntry(
                                text = stringResource(R.string.chat_page_delete),
                                icon = HugeIcons.Delete01,
                                onClick = { onDelete(folder) },
                            )
                        )
                    }
                }
                AppDropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    items = folderItems,
                )
            }
        }
        item {
            FolderChip(
                label = stringResource(R.string.chat_page_folder_add),
                icon = HugeIcons.FolderAdd,
                selected = false,
                onClick = onCreate,
                onLongClick = {},
            )
        }
    }
}

@Composable
private fun FolderChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    icon: ImageVector? = null,
) {
    Surface(
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            Color.Transparent
        },
        modifier = Modifier
            .clip(CircleShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(icon, null, modifier = Modifier.size(14.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun drawerCapsuleColor(): Color = MaterialTheme.colorScheme.surfaceContainerHighest
