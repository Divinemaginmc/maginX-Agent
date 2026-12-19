package me.rerere.rikkahub.shizuku

import android.content.Context
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Per-permission outcome from a single, user-confirmed Shizuku batch. */
internal data class RuntimePermissionGrantResult(
    val granted: Set<String>,
    val failed: Set<String>,
    val error: String? = null,
)

/**
 * Construct a narrowly-scoped `pm grant` batch for this app only. Both package and permission
 * names are validated before they enter the shell command; the caller supplies only manifest
 * permissions classified as dangerous runtime permissions by PermissionInventory.
 */
internal fun buildRuntimePermissionGrantCommand(
    packageName: String,
    permissions: List<String>,
): String? {
    if (!packageName.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))) return null
    val distinct = permissions.distinct()
    if (distinct.isEmpty() || distinct.any { !it.matches(Regex("[A-Za-z0-9_.]+")) }) return null

    // Background location is only grantable after foreground location on Android versions
    // that enforce the two-step relationship.
    val ordered = distinct.sortedBy { it == "android.permission.ACCESS_BACKGROUND_LOCATION" }
    return buildString {
        append("user_id=\"$(am get-current-user 2>/dev/null)\"; ")
        append("case \"\$user_id\" in ''|*[!0-9]*) user_id=0;; esac; ")
        ordered.forEach { permission ->
            append("if pm grant --user \"\$user_id\" '$packageName' '$permission' >/dev/null 2>&1; ")
            append("then echo 'GRANTED:$permission'; else echo 'FAILED:$permission'; fi\n")
        }
    }
}

internal fun parseRuntimePermissionGrantResult(
    response: JsonObject,
    requested: List<String>,
): RuntimePermissionGrantResult {
    val error = response["error"]?.jsonPrimitive?.contentOrNull
    if (error != null) return RuntimePermissionGrantResult(emptySet(), requested.toSet(), error)

    val output = response["stdout"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val lines = output.lineSequence().map(String::trim).toSet()
    val granted = requested.filterTo(linkedSetOf()) { "GRANTED:$it" in lines }
    val failed = requested.filterTo(linkedSetOf()) { "GRANTED:$it" !in lines }
    return RuntimePermissionGrantResult(granted, failed)
}

/**
 * Execute a validated batch after the UI has shown the requested permissions and the user has
 * authorized Shizuku. Special app-op/settings permissions are intentionally excluded upstream.
 */
internal suspend fun grantRuntimePermissionsWithShizuku(
    context: Context,
    permissions: List<String>,
): RuntimePermissionGrantResult {
    if (permissions.isEmpty()) return RuntimePermissionGrantResult(emptySet(), emptySet())
    val command = buildRuntimePermissionGrantCommand(context.packageName, permissions)
        ?: return RuntimePermissionGrantResult(emptySet(), permissions.toSet(), "invalid_permission_request")
    val response = ShizukuManager.exec(context, command, timeoutMs = 30_000)
    return parseRuntimePermissionGrantResult(response, permissions)
}
