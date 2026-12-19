package me.rerere.rikkahub.ui.pages.setting

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.*
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.db.entity.GenMediaEntity
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.repository.GenMediaRepository
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.pages.chat.MaginWordmark
import org.koin.compose.koinInject
import java.io.File

// Settings and its search share the same exclusions. Legacy routes stay readable on restore.
internal val relocatedItems = setOf(
    SettingsHubItemId.ASSISTANT, SettingsHubItemId.PROVIDERS, SettingsHubItemId.MODELS,
    SettingsHubItemId.EXTENSIONS, SettingsHubItemId.MCP, SettingsHubItemId.WORKFLOWS,
    SettingsHubItemId.TELEGRAM, SettingsHubItemId.SSH, SettingsHubItemId.WEB,
    SettingsHubItemId.FILES, SettingsHubItemId.SPONSOR, SettingsHubItemId.SCHEDULED,
    SettingsHubItemId.SUB_AGENTS, SettingsHubItemId.SEARCH,
)
internal val relocatedRoutes = relocatedItems.mapNotNull { settingsHubItems[it]?.route }.toSet()

@Composable
internal fun HubRow(label: Int, icon: ImageVector, destination: Screen) {
    val nav = LocalNavController.current
    Surface(onClick = { nav.navigate(destination) }, shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, Modifier.size(22.dp))
            Text(stringResource(label), Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Icon(HugeIcons.ArrowRight01, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Hub(title: Int, rows: @Composable ColumnScope.() -> Unit) {
    Scaffold(topBar = {
        CenterAlignedTopAppBar(title = {
            if (title == R.string.mx_magin) MaginWordmark() else Text(stringResource(title))
        }, navigationIcon = { BackButton() })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp)) {
            item { Column(content = rows) }
        }
    }
}

@Composable
private fun GroupTitle(label: Int) {
    Text(stringResource(label), Modifier.padding(start = 10.dp, top = 18.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun MaginPage() {
    val id = LocalSettings.current.getCurrentAssistant().id.toString()
    Hub(R.string.mx_magin) {
        HubRow(R.string.mx_providers, HugeIcons.Brain02, Screen.SettingProvider)
        HubRow(R.string.maginx_models, HugeIcons.AiMagic, Screen.SettingModels)
        HubRow(R.string.maginx_setup, HugeIcons.Sparkles, Screen.GettingStarted)
        GroupTitle(R.string.mx_customize)
        HubRow(R.string.mx_preferences, HugeIcons.Settings03, Screen.AssistantBasic(id))
        HubRow(R.string.assistant_page_system_prompt, HugeIcons.PencilEdit01, Screen.AssistantPrompt(id))
        HubRow(R.string.assistant_page_memory, HugeIcons.Bookshelf01, Screen.AssistantMemory(id))
        HubRow(R.string.mx_request, HugeIcons.Connect, Screen.AssistantRequest(id))
        HubRow(R.string.mx_context, HugeIcons.Package, Screen.AssistantInjections(id))
        HubRow(R.string.mx_replies, HugeIcons.Message01, Screen.QuickMessages)
        HubRow(R.string.mx_prompts, HugeIcons.Sparkles, Screen.Prompts)
    }
}

@Composable
internal fun ExplorePage() {
    val id = LocalSettings.current.getCurrentAssistant().id.toString()
    Hub(R.string.mx_explore) {
        GroupTitle(R.string.mx_plugins)
        HubRow(R.string.mx_mcp, HugeIcons.McpServer, Screen.SettingMcp)
        HubRow(R.string.mx_connected, HugeIcons.Connect, Screen.AssistantMcp(id))
        HubRow(R.string.mx_skills, HugeIcons.Package, Screen.Skills)
        HubRow(R.string.assistant_page_tab_local_tools, HugeIcons.Wrench01, Screen.AssistantLocalTool(id))
        HubRow(R.string.mx_search, HugeIcons.GlobalSearch, Screen.SettingSearch)
        GroupTitle(R.string.mx_connectors)
        HubRow(R.string.mx_telegram, HugeIcons.Telegram, Screen.SettingTelegram)
        HubRow(R.string.mx_ssh, HugeIcons.Link01, Screen.SettingSsh)
        HubRow(R.string.mx_web, HugeIcons.ServerStack01, Screen.SettingWeb)
        GroupTitle(R.string.mx_automations)
        HubRow(R.string.mx_workflows, HugeIcons.Connect, Screen.SettingWorkflows)
        HubRow(R.string.mx_schedule, HugeIcons.Clock02, Screen.SettingScheduledJobs)
        HubRow(R.string.mx_tasks, HugeIcons.Robot01, Screen.SettingSubAgents)
        HubRow(R.string.chat_page_menu_ai_translator, HugeIcons.LanguageCircle, Screen.Translator)
    }
}

@Composable
internal fun LibraryPage() {
    val repo = koinInject<GenMediaRepository>()
    val files = koinInject<FilesManager>()
    val context = LocalContext.current
    val media = remember(repo) {
        Pager(PagingConfig(pageSize = 24, prefetchDistance = 6, maxSize = 96, enablePlaceholders = false)) {
            repo.getAllMedia()
        }.flow
    }.collectAsLazyPagingItems()
    val dirs by produceState<Pair<File, File>?>(null, files) {
        value = withContext(Dispatchers.IO) { files.getImagesDir() to files.getVideosDir() }
    }
    Scaffold(topBar = {
        CenterAlignedTopAppBar(title = { Text(stringResource(R.string.mx_library)) }, navigationIcon = { BackButton() })
    }) { padding ->
        LazyVerticalGrid(GridCells.Adaptive(138.dp), Modifier.fillMaxSize().padding(padding),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(16.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    HubRow(R.string.favorite_page_title, HugeIcons.InLove, Screen.Favorite)
                    HubRow(R.string.mx_files, HugeIcons.Folder01, Screen.SettingFiles)
                    HubRow(R.string.mx_videos, HugeIcons.Video01, Screen.VideoGen)
                    GroupTitle(R.string.mx_generated)
                }
            }
            if (media.itemCount == 0) item(span = { GridItemSpan(maxLineSpan) }) {
                when (media.loadState.refresh) {
                    is androidx.paging.LoadState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    is androidx.paging.LoadState.Error -> TextButton(onClick = { media.retry() }) { Text(stringResource(R.string.mid_retry)) }
                    else -> Text(stringResource(R.string.mx_no_media), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(media.itemCount) { index ->
                val entry = media[index] ?: return@items
                val roots = dirs ?: return@items
                val video = entry.type == GenMediaEntity.TYPE_VIDEO_GENERATION
                val file = File(if (video) roots.second else roots.first, File(entry.path).name)
                Surface(onClick = {
                    runCatching {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, if (video) "video/*" else "image/*")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }.onFailure { Toast.makeText(context, R.string.mx_open_failed, Toast.LENGTH_SHORT).show() }
                }, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.25f), contentAlignment = Alignment.Center) {
                            if (video) Icon(HugeIcons.Video01, stringResource(R.string.mx_videos))
                            else AsyncImage(model = file, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Text(entry.prompt, Modifier.padding(12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
