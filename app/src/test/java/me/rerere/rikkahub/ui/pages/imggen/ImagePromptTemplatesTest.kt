package me.rerere.rikkahub.ui.pages.imggen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagePromptTemplatesTest {
    @Test
    fun `curated templates have unique titles and usable prompts`() {
        assertTrue(imagePromptTemplates.size >= 6)
        assertEquals(imagePromptTemplates.size, imagePromptTemplates.map { it.title }.toSet().size)
        assertTrue(imagePromptTemplates.all { it.prompt.isNotBlank() && it.description.isNotBlank() })
        assertTrue(imagePromptTemplates.all { "4K LOOK" in it.category && "4K" in it.prompt })
    }
}
