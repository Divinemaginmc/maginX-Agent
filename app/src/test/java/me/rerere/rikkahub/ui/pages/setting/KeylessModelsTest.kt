package me.rerere.rikkahub.ui.pages.setting

import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.providers.openai.KeylessGateway
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import org.junit.Assert.*
import org.junit.Test

class KeylessModelsTest {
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
