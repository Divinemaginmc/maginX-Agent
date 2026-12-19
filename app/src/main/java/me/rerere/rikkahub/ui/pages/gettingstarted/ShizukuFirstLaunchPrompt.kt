package me.rerere.rikkahub.ui.pages.gettingstarted

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.permissions.PermissionInventory
import me.rerere.rikkahub.data.permissions.PermissionInventory.GrantAction
import me.rerere.rikkahub.data.permissions.PermissionInventory.Group
import me.rerere.rikkahub.data.permissions.PermissionInventory.Status
import me.rerere.rikkahub.shizuku.RuntimePermissionGrantResult
import me.rerere.rikkahub.shizuku.ShizukuManager
import me.rerere.rikkahub.shizuku.ShizukuStatus
import me.rerere.rikkahub.shizuku.grantRuntimePermissionsWithShizuku
import me.rerere.rikkahub.ui.hooks.readBooleanPreference
import me.rerere.rikkahub.ui.hooks.writeBooleanPreference
import rikka.shizuku.Shizuku

private const val SHIZUKU_FIRST_LAUNCH_SEEN = "shizuku_first_launch_permission_prompt_seen"
private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
private const val SHIZUKU_RELEASES_URL = "https://github.com/RikkaApps/Shizuku/releases/latest"

/**
 * Optional first-launch helper for Magin X's own declared runtime permissions. The user reviews
 * the exact permissions, and only the checked Android runtime grants go through Shizuku; service
 * bindings and special settings access remain manual system flows.
 */
@Composable
fun ShizukuFirstLaunchPrompt(enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var showDialog by remember { mutableStateOf(false) }
    var permissionRows by remember { mutableStateOf(emptyList<PermissionInventory.Row>()) }
    var manualRows by remember { mutableStateOf(emptyList<PermissionInventory.Row>()) }
    var selectedPermissions by remember { mutableStateOf(emptySet<String>()) }
    var shizukuStatus by remember { mutableStateOf(ShizukuManager.status(context)) }
    var requestingShizuku by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }

    fun refreshShizuku() {
        shizukuStatus = ShizukuManager.status(context)
    }

    fun finishPrompt() {
        context.writeBooleanPreference(SHIZUKU_FIRST_LAUNCH_SEEN, true)
        requestingShizuku = false
        showDialog = false
    }

    fun loadMissingRuntimePermissions(): List<PermissionInventory.Row> =
        PermissionInventory.build(context).filter { row ->
            row.group == Group.Runtime && row.status == Status.DENIED && row.grant is GrantAction.Runtime
        }

    LaunchedEffect(enabled) {
        if (!enabled || context.readBooleanPreference(SHIZUKU_FIRST_LAUNCH_SEEN)) return@LaunchedEffect
        // Claim the one-shot before suspension so activity re-entry cannot open duplicate dialogs.
        context.writeBooleanPreference(SHIZUKU_FIRST_LAUNCH_SEEN, true)
        val missingResult = withContext(Dispatchers.IO) {
            runCatching { loadMissingRuntimePermissions() }
        }
        if (missingResult.isFailure) {
            // Do not permanently consume the first-launch prompt if package permission inventory
            // could not be read; the next activity launch can retry instead of silently skipping setup.
            context.writeBooleanPreference(SHIZUKU_FIRST_LAUNCH_SEEN, false)
            return@LaunchedEffect
        }
        val missing = missingResult.getOrThrow()
        val inventoryResult = withContext(Dispatchers.IO) {
            runCatching { PermissionInventory.build(context) }
        }
        if (inventoryResult.isFailure) {
            context.writeBooleanPreference(SHIZUKU_FIRST_LAUNCH_SEEN, false)
            return@LaunchedEffect
        }
        manualRows = inventoryResult.getOrThrow().filter { row ->
            row.group == Group.SpecialAccess || row.group == Group.ServicesAndIntegrations
        }
        if (missing.isNotEmpty() || manualRows.any { it.status == Status.DENIED }) {
            permissionRows = missing
            selectedPermissions = missing.mapTo(linkedSetOf()) { it.id }
            showDialog = true
        }
    }

    val runGrantBatch: () -> Unit = {
        val requested = selectedPermissions.toList()
        if (requested.isEmpty()) {
            resultMessage = context.getString(R.string.mx_shizuku_select_one)
        } else if (!busy) {
            busy = true
            resultMessage = null
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { grantRuntimePermissionsWithShizuku(context, requested) }
                        .getOrElse { RuntimePermissionGrantResult(emptySet(), requested.toSet(), it.message ?: "") }
                }
                val previousRows = permissionRows
                val refreshed = withContext(Dispatchers.IO) {
                    runCatching { loadMissingRuntimePermissions() }.getOrDefault(previousRows)
                }
                permissionRows = refreshed
                selectedPermissions = selectedPermissions.intersect(refreshed.map { it.id }.toSet())
                busy = false
                if (result.failed.isEmpty()) {
                    finishPrompt()
                } else {
                    resultMessage = context.getString(
                        R.string.mx_shizuku_grant_result,
                        result.granted.size,
                        result.failed.size,
                    )
                }
            }
        }
    }
    val currentGrantBatch by rememberUpdatedState(runGrantBatch)

    if (showDialog) {
        DisposableEffect(context) {
            val binderReceived = Shizuku.OnBinderReceivedListener { refreshShizuku() }
            val binderDead = Shizuku.OnBinderDeadListener { refreshShizuku() }
            val permissionResult = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
                refreshShizuku()
                if (requestingShizuku) {
                    requestingShizuku = false
                    if (grantResult == PackageManager.PERMISSION_GRANTED) currentGrantBatch()
                    else resultMessage = context.getString(R.string.mx_shizuku_authorization_denied)
                }
            }
            ShizukuManager.addBinderReceivedListener(binderReceived)
            ShizukuManager.addBinderDeadListener(binderDead)
            ShizukuManager.addRequestPermissionResultListener(permissionResult)
            onDispose {
                ShizukuManager.removeBinderReceivedListener(binderReceived)
                ShizukuManager.removeBinderDeadListener(binderDead)
                ShizukuManager.removeRequestPermissionResultListener(permissionResult)
            }
        }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    refreshShizuku()
                    scope.launch {
                        val refreshed = withContext(Dispatchers.IO) {
                            runCatching { PermissionInventory.build(context) }.getOrNull()
                        } ?: return@launch
                        manualRows = refreshed.filter {
                            it.group == Group.SpecialAccess || it.group == Group.ServicesAndIntegrations
                        }
                        val missingRuntime = refreshed.filter {
                            it.group == Group.Runtime && it.status == Status.DENIED &&
                                it.grant is GrantAction.Runtime
                        }
                        permissionRows = missingRuntime
                        selectedPermissions = selectedPermissions.intersect(missingRuntime.map { it.id }.toSet())
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    fun openShizuku() {
        val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        val intent = launch ?: Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_RELEASES_URL))
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    if (showDialog) {
        val actionLabel = when (shizukuStatus) {
            ShizukuStatus.NOT_INSTALLED -> R.string.mx_shizuku_install
            ShizukuStatus.NOT_RUNNING -> R.string.mx_shizuku_start
            ShizukuStatus.PERMISSION_DENIED -> R.string.mx_shizuku_authorize_grant
            ShizukuStatus.READY -> R.string.mx_shizuku_grant_selected
        }
        val statusLabel = when (shizukuStatus) {
            ShizukuStatus.NOT_INSTALLED -> R.string.mx_shizuku_not_installed
            ShizukuStatus.NOT_RUNNING -> R.string.mx_shizuku_not_running
            ShizukuStatus.PERMISSION_DENIED -> R.string.mx_shizuku_needs_authorization
            ShizukuStatus.READY -> R.string.mx_shizuku_ready
        }
        AlertDialog(
            onDismissRequest = { if (!busy) finishPrompt() },
            title = { Text(stringResource(R.string.mx_shizuku_first_launch_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.mx_shizuku_first_launch_desc))
                    Text(stringResource(statusLabel), color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.mx_shizuku_selected_count, selectedPermissions.size, permissionRows.size),
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = {
                            selectedPermissions = if (selectedPermissions.size == permissionRows.size) emptySet()
                            else permissionRows.mapTo(linkedSetOf()) { it.id }
                        }, enabled = !busy) {
                            Text(stringResource(if (selectedPermissions.size == permissionRows.size)
                                R.string.mx_shizuku_select_none else R.string.mx_shizuku_select_all))
                        }
                    }
                    Column(
                        modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        permissionRows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) {
                                    selectedPermissions = if (row.id in selectedPermissions)
                                        selectedPermissions - row.id else selectedPermissions + row.id
                                }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = row.id in selectedPermissions,
                                    onCheckedChange = null,
                                    enabled = !busy,
                                )
                                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                    Text(row.label, style = MaterialTheme.typography.bodyMedium)
                                    Text(row.description, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                    if (manualRows.any { it.status == Status.DENIED }) {
                        Text(stringResource(R.string.mx_permission_manual_settings_title),
                            style = MaterialTheme.typography.titleSmall)
                        manualRows.filter { it.status == Status.DENIED }.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    (row.grant as? PermissionInventory.GrantAction.SystemSettings)?.let { action ->
                                        runCatching { context.startActivity(action.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    }
                                }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(row.label, style = MaterialTheme.typography.bodyMedium)
                                    Text(row.description, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = {
                                    (row.grant as? PermissionInventory.GrantAction.SystemSettings)?.let { action ->
                                        runCatching { context.startActivity(action.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    }
                                }) {
                                    Text(stringResource(R.string.mx_permission_open_settings))
                                }
                            }
                        }
                    }
                    Text(stringResource(R.string.mx_shizuku_special_access_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    resultMessage?.let { Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (shizukuStatus) {
                            ShizukuStatus.READY -> currentGrantBatch()
                            ShizukuStatus.PERMISSION_DENIED -> {
                                requestingShizuku = true
                                ShizukuManager.requestPermission()
                            }
                            ShizukuStatus.NOT_INSTALLED, ShizukuStatus.NOT_RUNNING -> openShizuku()
                        }
                    },
                    enabled = !busy && !requestingShizuku &&
                        (shizukuStatus !in setOf(ShizukuStatus.READY, ShizukuStatus.PERMISSION_DENIED) ||
                            selectedPermissions.isNotEmpty()),
                ) {
                    Text(stringResource(if (busy || requestingShizuku) R.string.mx_shizuku_working else actionLabel))
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!busy) finishPrompt() }, enabled = !busy) {
                    Text(stringResource(R.string.mx_shizuku_not_now))
                }
            },
        )
    }
}
