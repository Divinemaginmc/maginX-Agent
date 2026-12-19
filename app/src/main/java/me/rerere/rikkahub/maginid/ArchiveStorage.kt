package me.rerere.rikkahub.maginid

import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.db.AppDatabase
import me.rerere.rikkahub.data.db.entity.ConversationEntity
import me.rerere.rikkahub.data.db.entity.MemoryEntity
import me.rerere.rikkahub.data.db.entity.MessageNodeEntity
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.utils.JsonInstant
import kotlin.uuid.Uuid

internal class ArchiveStorage(private val db: AppDatabase, private val store: SettingsStore) {
    private fun privacy(s: Settings) = TextPrivacy(s.providers.mapNotNull {
        when (it) {
            is ProviderSetting.Google -> it.apiKey
            is ProviderSetting.OpenAI -> it.apiKey
            is ProviderSetting.Claude -> it.apiKey
            else -> null
        }
    })

    private suspend fun chat(c: ConversationEntity, filter: TextPrivacy): SavedChat {
        val nodes = mutableListOf<SavedNode>()
        var offset = 0
        while (true) {
            val batch = db.messageNodeDao().getNodesOfConversationPaged(c.id, 16, offset)
            for (row in batch) {
                filter.node(JsonInstant.decodeFromString<List<UIMessage>>(row.messages), row.selectIndex)?.let(nodes::add)
            }
            if (batch.size < 16) break
            offset += batch.size
        }
        return SavedChat(c.id, c.assistantId, filter.clean(c.title), c.createAt, c.updateAt, c.isPinned, nodes)
    }

    suspend fun capture(owner: String): LocalArchive {
        val settings = store.settingsFlow.first { !it.init }
        val filter = privacy(settings)
        val prefs = settings.portable()
        return db.withTransaction {
            var size = 0L
            val chats = db.conversationDao().getAllIds().sorted().map { id ->
                val value = chat(checkNotNull(db.conversationDao().getConversationById(id)), filter)
                size += Json.encodeToString(SavedChat.serializer(), value).length
                if (size > ArchiveCodec.MAX_RAW) throw ArchiveLimit()
                value
            }
            val memories = db.memoryDao().getAllMemories().sortedBy { it.id }.map {
                SavedMemory(it.assistantId, filter.clean(it.content))
            }
            LocalArchive(1, owner, chats, memories, prefs.copy(prompt = filter.clean(prefs.prompt)))
        }
    }

    // A merge only inserts. Replaying after a crash must not overwrite a local edit or
    // duplicate an already restored conflict. Settings are a separate explicit choice.
    suspend fun merge(data: LocalArchive, applyPreferences: Boolean): List<String> {
        val s = store.settingsFlow.first { !it.init }
        val filter = privacy(s)
        val current = s.getCurrentAssistant().id.toString()
        fun assistant(id: String) = s.assistants.find { it.id.toString() == id }?.id?.toString() ?: current
        val added = db.withTransaction {
            val ids = mutableListOf<String>()
            for (remote in data.chats) {
                val incoming = remote.copy(assistant = assistant(remote.assistant))
                var id = Uuid.parse(incoming.id).toString()
                require(id == incoming.id)
                val existing = db.conversationDao().getConversationById(id)
                var title = incoming.title
                if (existing != null) {
                    if (chat(existing, filter) == incoming) continue
                    val digest = accountKey(Json.encodeToString(SavedChat.serializer(), incoming))
                    id = java.util.UUID.nameUUIDFromBytes((data.owner + digest).toByteArray()).toString()
                    title = "Restored · $title"
                    val copy = db.conversationDao().getConversationById(id)
                    if (copy != null) {
                        if (chat(copy, filter) == incoming.copy(id = id, title = title)) continue
                        id = Uuid.random().toString()
                    }
                }
                db.conversationDao().insert(ConversationEntity(id, incoming.assistant, title, "[]",
                    incoming.created, incoming.updated, "[]", incoming.pinned))
                incoming.nodes.forEachIndexed { index, node ->
                    val messages = node.branches.map { branch ->
                        val time = LocalDateTime.parse(branch.created)
                        UIMessage(role = if (branch.user) MessageRole.USER else MessageRole.ASSISTANT,
                            parts = listOf(UIMessagePart.Text(branch.text)), createdAt = time, finishedAt = time)
                    }
                    db.messageNodeDao().insert(MessageNodeEntity(Uuid.random().toString(), id, index,
                        JsonInstant.encodeToString(messages), node.selected))
                }
                ids.add(id)
            }
            val existing = db.memoryDao().getAllMemories().map { it.assistantId to filter.clean(it.content) }.toMutableSet()
            for (m in data.memories) {
                val scope = if (m.assistant == MemoryRepository.GLOBAL_MEMORY_ID) m.assistant else assistant(m.assistant)
                if (existing.add(scope to m.text)) db.memoryDao().insertMemory(MemoryEntity(assistantId = scope, content = m.text))
            }
            ids
        }
        if (applyPreferences) store.update {
            check(!it.init && it.portable() == s.portable() && it.assistantId == s.assistantId)
            data.preferences.applyTo(it)
        }
        return added
    }
}
