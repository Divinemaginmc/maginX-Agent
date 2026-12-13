package me.rerere.rikkahub.ui.pages.gettingstarted

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.ai.tools.LocalToolOption
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.permissions.PermissionInventory
import me.rerere.rikkahub.data.permissions.isAggressive
import me.rerere.rikkahub.data.permissions.keepAliveVendorOf
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus

enum class GettingStartedStep { Model, Tools, Permissions, Workspace }

/** Only enabled chat models appear in the chat picker's list. */
fun Settings.hasConfiguredModel(): Boolean =
    providers.any { provider -> provider.enabled && provider.models.any { it.type == ModelType.CHAT } }

/**
 * Pure Kotlin so it can be unit-tested on the JVM — the caller supplies [deniedPermissions]
 * from [PermissionInventory] (which needs a Context). False means "still to do".
 */
fun evaluateGettingStartedSteps(settings: Settings, deniedPermissions: Int): Map<GettingStartedStep, Boolean> =
    mapOf(
        GettingStartedStep.Model to settings.hasConfiguredModel(),
        GettingStartedStep.Tools to settings.assistants.any { a ->
            a.localTools.any { it != LocalToolOption.TimeInfo }
        },
        GettingStartedStep.Permissions to (deniedPermissions == 0),
        GettingStartedStep.Workspace to settings.assistants.any { it.workspaceId != null },
    )

/** Opened on demand from chat, never pushed over an incoming share or an existing draft. */
@Composable
fun GettingStartedPage() {
    val settings = LocalSettings.current
    val nav = LocalNavController.current
    val ctx = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    // Only the two service bindings (accessibility + notification listener) gate the app's
    // headline capabilities and are the ones users can never find on their own. The other
    // runtime permissions stay "ask when needed", so we don't count them here.
    val pendingServicePermissions by produceState(1, settings, ctx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                PermissionInventory.build(ctx).count { row ->
                    row.group == PermissionInventory.Group.ServicesAndIntegrations &&
                        row.status == PermissionInventory.Status.DENIED
                }
            }.getOrDefault(1)
        }
    }

    val steps = evaluateGettingStartedSteps(settings, pendingServicePermissions)
    val doneCount = steps.count { it.value }
    val assistantId = settings.getCurrentAssistant().id.toString()
    // Only aggressive OEM ROMs reap the accessibility service in the background; for everyone
    // else the tip is noise, so gate it on the vendor.
    val keepAliveVendor = keepAliveVendorOf(Build.MANUFACTURER, Build.BRAND)

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.getting_started_title)) },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "intro") {
                IntroCard(done = doneCount, total = steps.size)
            }

            item(key = "magin-id") {
                me.rerere.rikkahub.maginid.MaginAccountEntry()
            }

            val engines = settings.providers.filter {
                it is ProviderSetting.LiteRtLocal || it is ProviderSetting.LlamaCppLocal
            }
            if (engines.isNotEmpty()) {
                item(key = "on-device") {
                    ModelPath(R.drawable.maginx_local, R.string.maginx_local, R.string.maginx_local_detail) {
                        engines.forEach { engine ->
                            FilledTonalButton(onClick = {
                                nav.navigate(Screen.SettingProviderDetail(engine.id.toString()))
                            }) {
                                Text(if (engine is ProviderSetting.LiteRtLocal) "LiteRT" else "llama.cpp")
                            }
                        }
                    }
                }
            }
            item(key = "connected") {
                ModelPath(R.drawable.maginx_cloud, R.string.maginx_cloud, R.string.maginx_cloud_detail) {
                    FilledTonalButton(onClick = { nav.navigate(Screen.SettingProvider) }) {
                        Text(stringResource(R.string.maginx_providers))
                    }
                }
            }
            item(key = "step-model") {
                StepCard(
                    index = 1,
                    titleRes = R.string.getting_started_step_model_title,
                    descRes = R.string.getting_started_step_model_desc,
                    done = steps[GettingStartedStep.Model] == true,
                    onAction = { nav.navigate(Screen.SettingModels) },
                )
            }

            item(key = "step-tools") {
                StepCard(
                    index = 2,
                    titleRes = R.string.getting_started_step_tools_title,
                    descRes = R.string.getting_started_step_tools_desc,
                    done = steps[GettingStartedStep.Tools] == true,
                    onAction = { nav.navigate(Screen.AssistantLocalTool(assistantId)) },
                )
            }

            item(key = "step-permissions") {
                StepCard(
                    index = 3,
                    titleRes = R.string.getting_started_step_permissions_title,
                    descRes = R.string.getting_started_step_permissions_desc,
                    done = steps[GettingStartedStep.Permissions] == true,
                    onAction = { nav.navigate(Screen.SettingPermissions) },
                )
            }

            if (keepAliveVendor.isAggressive) {
                item(key = "keepalive") {
                    KeepAliveTip(onAction = { nav.navigate(Screen.SettingAccessibility) })
                }
            }

            item(key = "step-workspace") {
                StepCard(
                    index = 4,
                    titleRes = R.string.getting_started_step_workspace_title,
                    descRes = R.string.getting_started_step_workspace_desc,
                    done = steps[GettingStartedStep.Workspace] == true,
                    onAction = { nav.navigate(Screen.AssistantBasic(assistantId)) },
                )
            }

            item(key = "actions") {
                Button(
                    onClick = { nav.popBackStack() },
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                ) {
                    Text(stringResource(R.string.getting_started_finish))
                }
            }
        }
    }
}

@Composable
private fun ModelPath(art: Int, title: Int, detail: Int, actions: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(26.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Image(painterResource(art), null, Modifier.size(76.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}

@Composable
private fun IntroCard(done: Int, total: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(R.string.getting_started_intro_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(R.string.getting_started_intro_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.getting_started_progress, done, total),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun StepCard(
    index: Int,
    titleRes: Int,
    descRes: Int,
    done: Boolean,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp))
            .clickable(onClick = onAction)
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(
                    color = if (done) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (done) "✓" else index.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = if (done) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(descRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.width(8.dp))

        if (done) {
            Text(
                stringResource(R.string.getting_started_done),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            TextButton(onClick = onAction) {
                Text(
                    stringResource(R.string.getting_started_go),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

/**
 * Shown on the first-run guide for OEMs that reap background apps (Vivo/Xiaomi/Huawei/OPPO):
 * the accessibility service they just enabled can be dropped by the system a few minutes
 * later, which reads as a bug. Points them at the keep-alive steps before it happens.
 */
@Composable
private fun KeepAliveTip(onAction: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(R.string.getting_started_keepalive_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(R.string.getting_started_keepalive_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp)) {
            Text(stringResource(R.string.getting_started_keepalive_open))
        }
    }
}
