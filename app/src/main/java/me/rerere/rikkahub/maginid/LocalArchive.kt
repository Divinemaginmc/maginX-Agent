package me.rerere.rikkahub.maginid

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getCurrentAssistant

// Positive list only. Never serialize Settings, Assistant, raw Room rows or tool messages.
@Serializable internal data class LocalArchive(
    val format: Int, val owner: String, val chats: List<SavedChat>,
    val memories: List<SavedMemory>, val preferences: SavedPreferences,
)
@Serializable internal data class SavedMemory(val assistant: String, val text: String)
@Serializable internal data class SavedChat(
    val id: String, val assistant: String, val title: String, val created: Long, val updated: Long,
    val pinned: Boolean, val nodes: List<SavedNode>,
)
@Serializable internal data class SavedNode(val selected: Int, val branches: List<SavedText>)
@Serializable internal data class SavedText(val user: Boolean, val text: String, val created: String)
@Serializable internal data class SavedPreferences(
    val theme: String, val dynamicColors: Boolean, val clean: Boolean, val bubbles: Boolean,
    val avatars: Boolean, val showModel: Boolean, val tokens: Boolean, val suggestions: Boolean,
    val prompt: String, val temperature: Float?, val topP: Float?, val stream: Boolean,
    val memory: Boolean, val global: Boolean,
) {
    fun applyTo(s: Settings): Settings {
        val current = s.getCurrentAssistant()
        return s.copy(themeId = theme, dynamicColor = dynamicColors, enableSuggestion = suggestions,
            displaySetting = s.displaySetting.copy(cleanLayout = clean, showAssistantBubble = bubbles,
                showUserAvatar = avatars, showModelName = showModel, showTokenUsage = tokens),
            assistants = s.assistants.map {
                if (it.id != current.id) it else it.copy(systemPrompt = prompt, temperature = temperature,
                    topP = topP, streamOutput = stream, enableMemory = memory, useGlobalMemory = global)
            })
    }
}

internal fun Settings.portable(): SavedPreferences {
    val d = displaySetting
    val a = getCurrentAssistant()
    return SavedPreferences(themeId, dynamicColor, d.cleanLayout, d.showAssistantBubble,
        d.showUserAvatar, d.showModelName, d.showTokenUsage, enableSuggestion,
        a.systemPrompt, a.temperature, a.topP, a.streamOutput, a.enableMemory, a.useGlobalMemory)
}

internal class TextPrivacy(keys: List<String>) {
    private val secrets = keys.flatMap { it.lines() }.map { it.trim() }.filter { it.length >= 6 }.distinct()
    private val credential = Regex("""(?i)(?:bearer\s+|(?:api[_-]?key|password|secret|access_token)\s*[=:]\s*)[^\s,;]+|(?:sk-|mxs_|ghp_|AIza)[a-zA-Z0-9_-]{12,}""")
    fun clean(text: String): String {
        var safe = text
        for (secret in secrets) safe = safe.replace(secret, "[redacted]")
        return credential.replace(safe, "[redacted]")
    }
    fun node(messages: List<UIMessage>, selected: Int): SavedNode? {
        val branches = mutableListOf<SavedText>()
        var index = 0
        messages.forEachIndexed { i, m ->
            if (m.role != MessageRole.USER && m.role != MessageRole.ASSISTANT) return@forEachIndexed
            val text = m.parts.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
            if (i == selected) index = branches.size
            branches.add(SavedText(m.role == MessageRole.USER, clean(text.ifBlank { "[Local content omitted]" }), m.createdAt.toString()))
        }
        return if (branches.isEmpty()) null else SavedNode(index, branches)
    }
}

internal class ArchiveLimit : Exception()
internal object ArchiveCodec {
    const val MAX_WIRE = 6_000_000
    const val MAX_RAW = 12_000_000
    fun encode(data: LocalArchive): String {
        val bytes = Json.encodeToString(LocalArchive.serializer(), data).encodeToByteArray()
        if (bytes.size > MAX_RAW) throw ArchiveLimit()
        val zip = ByteArrayOutputStream()
        GZIPOutputStream(zip).use { it.write(bytes) }
        val body = Base64.getEncoder().encodeToString(zip.toByteArray())
        if (body.length > MAX_WIRE) throw ArchiveLimit()
        return body
    }
    fun decode(body: String, revision: String, owner: String): LocalArchive {
        require(body.length in 1..MAX_WIRE && accountKey(body) == revision)
        val bytes = ByteArrayOutputStream()
        GZIPInputStream(Base64.getDecoder().decode(body).inputStream()).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (bytes.size() + n > MAX_RAW) throw ArchiveLimit()
                bytes.write(buffer, 0, n)
            }
        }
        val data = Json.decodeFromString<LocalArchive>(bytes.toString("UTF-8"))
        require(data.format == 1 && data.owner == owner && data.chats.distinctBy { it.id }.size == data.chats.size)
        data.chats.forEach { chat -> chat.nodes.forEach { require(it.selected in it.branches.indices) } }
        return data
    }
}
