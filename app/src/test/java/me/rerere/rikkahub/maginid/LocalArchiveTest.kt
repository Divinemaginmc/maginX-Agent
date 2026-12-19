package me.rerere.rikkahub.maginid

import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.Assert.*
import org.junit.Test

class LocalArchiveTest {
    private val prefs = SavedPreferences("classic", false, true, true, false, true, false,
        false, "Reply briefly", 0.5f, null, true, true, false)
    private val owner = accountKey("test-a")
    private val node = SavedNode(1, listOf(SavedText(true, "hi", "2026-01-01T00:00"),
        SavedText(true, "hello", "2026-01-01T00:00")))
    private val archive = LocalArchive(1, owner, listOf(SavedChat("id", "assistant", "Title", 1, 2,
        true, listOf(node))), listOf(SavedMemory("assistant", "tea")), prefs)

    @Test fun roundTripAndRejectForeignOrCorruptArchives() {
        val body = ArchiveCodec.encode(archive)
        assertEquals(body, ArchiveCodec.encode(archive))
        assertEquals(archive, ArchiveCodec.decode(body, accountKey(body), owner))
        assertTrue(runCatching { ArchiveCodec.decode(body, accountKey(body), accountKey("test-b")) }.isFailure)
        assertTrue(runCatching { ArchiveCodec.decode(body + "A", accountKey(body), owner) }.isFailure)
        val newer = ArchiveCodec.encode(archive.copy(format = 2))
        assertTrue(runCatching { ArchiveCodec.decode(newer, accountKey(newer), owner) }.isFailure)
    }

    @Test fun requireServerConfirmationAndRejectSwitch() {
        val digest = accountKey("payload")
        verifyReceipt(digest, digest, "2026-01-01")
        assertTrue(runCatching { verifyReceipt(digest, digest, "null") }.isFailure)
        assertTrue(runCatching { verifyReceipt(digest, owner, "2026-01-01") }.isFailure)
        assertTrue(runCatching { requireOwner(owner, accountKey("test-b")) }.isFailure)
        requireOwner(owner, owner)
    }

    @Test fun onlyConversationalTextSurvivesProjection() {
        val filter = TextPrivacy(listOf("private-provider-key"))
        val message = UIMessage.user("hi").copy(parts = listOf(
            UIMessagePart.Text("hello private-provider-key password=secret"), UIMessagePart.Image("file:///secret")))
        val saved = filter.node(listOf(UIMessage.system("secret"), message), 1)!!
        assertEquals(0, saved.selected)
        assertEquals("hello [redacted] [redacted]", saved.branches.single().text)
        assertNull(filter.node(listOf(UIMessage.system("secret")), 0))
    }
}
