package me.rerere.rikkahub.data.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class MaginMemoryPromptTest {
    @Test
    fun `memory guidance keeps a concise user preference profile and protects sensitive details`() {
        val prompt = MaginMemoryPrompt.text

        assertTrue(prompt.contains("response"))
        assertTrue(prompt.contains("likes and dislikes"))
        assertTrue(prompt.contains("not a transcript"))
        assertTrue(prompt.contains("Do not invent or infer personal facts"))
        assertTrue(prompt.contains("Ask first before saving sensitive information"))
    }
}
