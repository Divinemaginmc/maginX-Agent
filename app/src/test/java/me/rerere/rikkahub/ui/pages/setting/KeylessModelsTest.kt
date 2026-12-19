package me.rerere.rikkahub.ui.pages.setting

import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.providers.openai.KeylessGateway
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import org.junit.Assert.*
import org.junit.Test

class KeylessModelsTest {
    @Test fun oldStarterWorksAsChatOnlyAndReselectionUpdatesToolsInPlace() {
        val gateway = KeylessGateway.KILO
        val starter = requireNotNull(gateway.starter())
        val old = starter.copy(abilities = emptyList(), supportedParameters = emptyList(), displayName = "My Kilo")
        val provider = gateway.provider().copy(models = listOf(old))
        val assistant = Assistant(chatModelId = old.id)
        assertTrue(assistant.localTools.isNotEmpty()) // Default clock triggered the false error.
        val settings = Settings(providers = listOf(provider), assistants = listOf(assistant), assistantId = assistant.id)
        assertTrue(KeylessGateway.chatOnly(provider, old))
        assertFalse(KeylessGateway.chatOnly(provider.copy(apiKey = "personal"), old))
        val updated = settings.useKeyless(gateway, requireNotNull(gateway.starter()))
        val saved = updated.providers.single().models.single()
        assertEquals(old.id, saved.id)
        assertEquals(old.displayName, saved.displayName)
        assertEquals(old.id, updated.assistants.single().chatModelId)
        assertTrue(ModelAbility.TOOL in saved.abilities)
        assertFalse(KeylessGateway.chatOnly(provider, saved))
        val off = updated.useKeyless(gateway, old).providers.single().models.single()
        assertEquals(old.id, off.id)
        assertTrue(KeylessGateway.chatOnly(provider, off))
    }

    @Test fun picksAssistantDefaultWithoutRepointingOrDuplicatingProviders() {
        val gateway = KeylessGateway.KILO
        val wrong = ProviderSetting.OpenAI(name = gateway.title, baseUrl = "https://gen.pollinations.ai/v1")
        val personal = gateway.provider().copy(apiKey = "personal")
        val assistant = Assistant()
        val other = Assistant()
        val settings = Settings(providers = listOf(wrong, personal), assistantId = assistant.id, assistants = listOf(assistant, other))
        val model = requireNotNull(gateway.starter())
        val first = settings.useKeyless(gateway, model)
        val again = first.useKeyless(gateway, requireNotNull(gateway.starter()))
        assertEquals(3, again.providers.size)
        assertEquals(settings.providers, again.providers.drop(1))
        assertEquals(first.providers.first().id, again.providers.first().id)
        assertEquals(model.id, again.providers.first().models.single().id)
        assertEquals(model.id, again.assistants.first().chatModelId)
        assertEquals(other, again.assistants.last())
    }
}
