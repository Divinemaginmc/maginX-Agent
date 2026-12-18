package me.rerere.rikkahub.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaginPersonalityTest {
    @Test
    fun `unknown preference falls back to adaptive Auto`() {
        assertEquals(MaginPersonality.AUTO, MaginPersonality.fromKey("not-a-personality"))
        assertTrue(MaginPersonality.AUTO.systemPrompt().contains("Adapt your approach to each message"))
        assertTrue(MaginPersonality.AUTO.systemPrompt().contains("Never call a tool just because it is available"))
    }

    @Test
    fun `every personality preserves MaginX Agent product identity`() {
        MaginPersonality.entries.forEach { personality ->
            val prompt = personality.systemPrompt()
            assertTrue(prompt.contains("You are MaginX Agent"))
            assertTrue(prompt.contains("Do not substitute an underlying model or provider name"))
        }
    }

    @Test
    fun `fixed personalities add their selected prompt`() {
        assertTrue(MaginPersonality.CODER.systemPrompt().contains("senior software engineer"))
        assertTrue(MaginPersonality.LEARNING.systemPrompt().contains("patient tutor"))
        assertTrue(MaginPersonality.STORYTELLER.systemPrompt().contains("disciplined storyteller"))
    }

    @Test
    fun `psychoroast intensity is bounded and changes prompt guidance`() {
        val low = MaginPersonality.PSYCHOROAST.systemPrompt(0)
        val high = MaginPersonality.PSYCHOROAST.systemPrompt(99)
        assertTrue(low.contains("Intensity 1/5"))
        assertTrue(high.contains("Intensity 5/5"))
        assertTrue(low.contains("Never diagnose"))
        assertTrue(high.contains("never become cruel"))
    }
}
