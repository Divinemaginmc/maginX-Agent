package me.rerere.rikkahub.ui.pages.setting

import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.datastore.SettingsHubStyle
import me.rerere.rikkahub.maginid.accountKey
import org.junit.Assert.*
import org.junit.Test

class MaginNavigationTest {
    @Test fun movedDestinationsAreExcludedInBothLayouts() {
        for (style in SettingsHubStyle.entries) {
            val visible = settingsHubSections(style).flatMap { it.items - relocatedItems }
                .mapNotNull { settingsHubItems[it]?.route }
            assertTrue(Screen.SettingSpeech in visible)
            assertTrue(Screen.Backup in visible)
            for (route in listOf(Screen.SettingMcp, Screen.SettingProvider, Screen.SettingModels,
                Screen.SettingFiles, Screen.Assistant, Screen.Extensions, Screen.SettingSponsor)) {
                assertTrue(route in relocatedRoutes)
                assertFalse(route in visible)
            }
        }
    }

    @Test fun appearanceKeysAreScopedToExactServerSubjects() {
        assertNotEquals(accountKey("provider:1"), accountKey("provider:2"))
        assertNotEquals(accountKey("provider:1"), accountKey("Provider:1"))
        assertTrue(accountKey("user/path").matches(Regex("[0-9a-f]{64}")))
        assertTrue(runCatching { accountKey(" ") }.isFailure)
    }
}
