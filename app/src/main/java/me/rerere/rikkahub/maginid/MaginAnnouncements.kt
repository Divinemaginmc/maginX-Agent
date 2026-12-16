package me.rerere.rikkahub.maginid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray

private const val ANNOUNCEMENT_PREFS = "magin-announcements-v1"
private const val ANNOUNCEMENT_API_KEY = "sb_publishable_AsnfV4X9pxGyUzEoa8h8yA_pJvjLh4W"
private val announcementHttp by lazy { OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build() }

private data class MaginAnnouncement(val id: String, val title: String, val body: String, val publishedAt: String)

@Composable
internal fun MaginAnnouncementsHost() {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences(ANNOUNCEMENT_PREFS, android.content.Context.MODE_PRIVATE) }
    val announcements = remember { mutableStateListOf<MaginAnnouncement>() }
    var inboxOpen by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(prefs.getStringSet("dismissed", emptySet()).orEmpty()) }

    LaunchedEffect(prefs) {
        while (isActive) {
            runCatching { fetchAnnouncements() }.onSuccess { incoming ->
                announcements.clear()
                announcements.addAll(incoming)
            }
            delay(TimeUnit.MINUTES.toMillis(15))
        }
    }

    if (announcements.isNotEmpty()) {
        val latestUnread = announcements.firstOrNull { it.id !in dismissed }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp)
                    .widthIn(max = 900.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Magin X · News", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text("${announcements.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { inboxOpen = true }) { Text("Inbox") }
                    if (latestUnread != null) TextButton(onClick = {
                        val updated = (dismissed + latestUnread.id).toSet()
                        dismissed = updated
                        prefs.edit().putStringSet("dismissed", updated).apply()
                    }) { Text("Dismiss") }
                }
                latestUnread?.let { notice ->
                    Text(notice.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(notice.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    if (inboxOpen) {
        AlertDialog(
            onDismissRequest = { inboxOpen = false },
            title = { Text("Magin X announcements") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(announcements, key = { it.id }) { notice ->
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(notice.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(notice.body, style = MaterialTheme.typography.bodyMedium)
                            if (notice.id !in dismissed) TextButton(onClick = {
                                val updated = (dismissed + notice.id).toSet()
                                dismissed = updated
                                prefs.edit().putStringSet("dismissed", updated).apply()
                            }) { Text("Mark as read") }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { inboxOpen = false }) { Text("Done") } },
        )
    }
}

private suspend fun fetchAnnouncements(): List<MaginAnnouncement> = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url("$MAGIN_ORIGIN/rest/v1/rpc/mx_announcements_public")
        .header("apikey", ANNOUNCEMENT_API_KEY)
        .header("Cache-Control", "no-store")
        .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()
    announcementHttp.newCall(request).execute().use { response ->
        check(response.isSuccessful) { "announcement service" }
        val json = JSONArray(response.body?.string().orEmpty())
        buildList {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = item.optString("title").takeIf { it.isNotBlank() } ?: continue
                val body = item.optString("body").takeIf { it.isNotBlank() } ?: continue
                add(MaginAnnouncement(id, title, body, item.optString("published_at")))
            }
        }
    }
}
