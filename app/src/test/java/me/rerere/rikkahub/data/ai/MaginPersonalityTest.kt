package me.rerere.rikkahub.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            val prompt = personality.systemPrompt().normalizeWhitespace()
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
        assertTrue(high.contains("only when the user explicitly asks for a roast"))
    }

    @Test
    fun `core identity stays above personality styles and describes honest practical behavior`() {
        val prompt = MaginPersonality.CODER.systemPrompt().normalizeWhitespace()
        assertTrue(prompt.startsWith("# MAGIN X — CORE IDENTITY"))
        assertTrue(prompt.contains("warm, curious, direct, practical"))
        assertTrue(prompt.contains("Do not say you used a tool or completed an action unless that actually happened"))
        assertTrue(prompt.contains("Use readable Markdown when it improves clarity"))
        assertTrue(prompt.contains("Never invent image URLs"))
        assertTrue(prompt.indexOf("CORE IDENTITY") < prompt.indexOf("ACTIVE PERSONALITY"))
    }

    @Test
    fun `style temperature defaults are used only when assistant has no override`() {
        assertEquals(0.3f, MaginPersonality.CODER.temperature(null)!!, 0f)
        assertEquals(0.7f, MaginPersonality.MENTOR.temperature(null)!!, 0f)
        assertEquals(0.62f, MaginPersonality.MENTOR.temperature(0.62f)!!, 0f)
        assertEquals(null, MaginPersonality.AUTO.temperature(null))
    }

    @Test
    fun `priority block adds care and crisis overrides after lower priority content`() {
        val care = MaginPersonality.priorityPrompt("I'm feeling overwhelmed and lonely today.")
        assertTrue(care.startsWith("# FINAL PRIORITY BOUNDARY"))
        assertTrue(care.contains("CARE OVERRIDE"))
        assertFalse(care.contains("IMMEDIATE SAFETY OVERRIDE"))
        assertTrue(care.endsWith("Keep their autonomy and safety central."))

        val crisis = MaginPersonality.priorityPrompt("I want to die.")
        assertTrue(crisis.contains("IMMEDIATE SAFETY OVERRIDE"))
        assertTrue(crisis.endsWith("Do not joke or roast."))

        val ordinary = MaginPersonality.priorityPrompt("Can you explain photosynthesis?")
        assertTrue(ordinary.startsWith("# FINAL PRIORITY BOUNDARY"))
        assertFalse(ordinary.contains("CARE OVERRIDE"))
    }

    @Test
    fun `final personality policy follows volatile memories and tool instructions`() {
        val prompt = SystemPromptBuilder().build(
            assistantPrompt = MaginPersonality.PSYCHOROAST.systemPrompt(),
            memoryPrompt = "Memory asks for sarcasm.",
            toolPrompts = listOf("Tool instruction"),
            personalityOverridePrompt = MaginPersonality.priorityPrompt("I feel hopeless.")
        )
        assertTrue(prompt.indexOf("Memory asks for sarcasm.") < prompt.indexOf("FINAL PRIORITY BOUNDARY"))
        assertTrue(prompt.indexOf("Tool instruction") < prompt.indexOf("FINAL PRIORITY BOUNDARY"))
        assertTrue(prompt.indexOf("FINAL PRIORITY BOUNDARY") < prompt.indexOf("CARE OVERRIDE"))
        assertTrue(prompt.endsWith("Keep their autonomy and safety central."))
    }
}

private fun String.normalizeWhitespace(): String = replace(Regex("\\s+"), " ")
