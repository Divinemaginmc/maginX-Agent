package me.rerere.tts.provider.providers

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemTtsEngineOrderTest {
    @Test
    fun defaultEngineIsTriedFirstAndInstalledEnginesAreDeduplicated() {
        assertEquals(
            listOf(null, "preferred.engine", "other.engine"),
            ttsEngineCandidateOrder("preferred.engine", listOf("preferred.engine", "other.engine", "other.engine")),
        )
    }

    @Test
    fun blankPreferredEngineIsIgnored() {
        assertEquals(
            listOf(null, "installed.engine"),
            ttsEngineCandidateOrder("  ", listOf("", "installed.engine")),
        )
    }
}
