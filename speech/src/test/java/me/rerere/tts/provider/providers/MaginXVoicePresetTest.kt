package me.rerere.tts.provider.providers

import me.rerere.tts.provider.MaginXVoicePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaginXVoicePresetTest {
    @Test
    fun defaultPresetUsesAndrewAndShadowMonarchIsDeepTuned() {
        assertEquals("en-US-AndrewNeural", MaginXVoicePreset.MaginX.edgeVoice)
        assertEquals("en-US-ChristopherNeural", MaginXVoicePreset.ShadowMonarch.edgeVoice)
        assertEquals("-12Hz", MaginXVoicePreset.ShadowMonarch.pitch)
    }

    @Test
    fun mostlyJapaneseRepliesSelectPresetSpecificJapaneseVoice() {
        assertEquals("ja-JP-KeitaNeural", edgeVoiceFor("こんにちは、今日は元気ですか。", MaginXVoicePreset.MaginX))
        assertEquals("ja-JP-NanamiNeural", edgeVoiceFor("こんにちは、今日は元気ですか。", MaginXVoicePreset.Bestie))
        assertEquals("en-US-AndrewNeural", edgeVoiceFor("Hello there, how are you today?", MaginXVoicePreset.MaginX))
    }

    @Test
    fun shortAndLatinTextAreNotJapanese() {
        assertFalse(isMostlyJapanese("Hi"))
        assertFalse(isMostlyJapanese("Good morning, MaginX"))
        assertTrue(isMostlyJapanese("日本語で話してください。"))
    }
}
