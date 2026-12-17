package me.rerere.ai.provider.providers.openai

import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.ImageAspectRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PollinationsClassicTest {
    @Test
    fun `recognizes only the keyless classic host`() {
        assertTrue(PollinationsClassic.isProvider(ProviderSetting.OpenAI(baseUrl = PollinationsClassic.BASE_URL)))
        assertTrue(PollinationsClassic.isProvider(ProviderSetting.OpenAI(baseUrl = "${PollinationsClassic.BASE_URL}/")))
        assertFalse(PollinationsClassic.isProvider(ProviderSetting.OpenAI(baseUrl = "https://gen.pollinations.ai/v1")))
    }

    @Test
    fun `exposes a stable selectable image model`() {
        val first = PollinationsClassic.imageModel
        val second = PollinationsClassic.imageModel
        assertEquals(first.id, second.id)
        assertEquals(PollinationsClassic.MODEL_ID, first.modelId)
        assertEquals(ModelType.IMAGE, first.type)
        assertTrue(Modality.IMAGE in first.outputModalities)
    }

    @Test
    fun `builds encoded bounded image urls for each aspect ratio`() {
        val square = PollinationsClassic.imageUrl("a cat & dog", ImageAspectRatio.SQUARE)
        assertEquals("a cat & dog", square.pathSegments.last())
        assertEquals("sana", square.queryParameter("model"))
        assertEquals("768", square.queryParameter("width"))
        assertEquals("768", square.queryParameter("height"))

        val landscape = PollinationsClassic.imageUrl("sunset", ImageAspectRatio.LANDSCAPE)
        assertEquals("768", landscape.queryParameter("width"))
        assertEquals("432", landscape.queryParameter("height"))

        val portrait = PollinationsClassic.imageUrl("portrait", ImageAspectRatio.PORTRAIT)
        assertEquals("432", portrait.queryParameter("width"))
        assertEquals("768", portrait.queryParameter("height"))
    }
}
