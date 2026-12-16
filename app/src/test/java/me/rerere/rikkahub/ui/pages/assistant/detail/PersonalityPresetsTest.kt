package me.rerere.rikkahub.ui.pages.assistant.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalityPresetsTest {
    @Test
    fun `built in personality starters are distinct and actionable`() {
        assertTrue(personalityPresets.size >= 6)
        assertEquals(personalityPresets.size, personalityPresets.map { it.name }.toSet().size)
        assertTrue(personalityPresets.all { it.tagline.isNotBlank() && it.prompt.length >= 100 })
    }
}
