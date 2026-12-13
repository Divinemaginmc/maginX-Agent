package me.rerere.ai.provider.providers.openai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import okhttp3.Request

/** Public chat endpoints, not aliases for the providers' websites or their paid tiers. */
enum class KeylessGateway(val title: String, val endpoint: String) {
    KILO("Kilo Gateway", "https://ai-gateway.kilo.ai/api/v1"),
    HORDE("AI Horde", "https://oai.aihorde.net/v1");

    fun provider() = ProviderSetting.OpenAI(name = title, baseUrl = endpoint, includeHistoryReasoning = false)

    // Kilo documents this server-routed alias separately from its rotating model catalog.
    fun starter(): Model? = when (this) {
        // Kilo's buildAutoModelCatalogEntry advertises `tools` on this virtual route.
        // Individual free models still depend on their own supported_parameters.
        KILO -> Model(
            modelId = "kilo-auto/free", displayName = "Kilo Auto Free",
            abilities = listOf(ModelAbility.TOOL), supportedParameters = listOf("tools"),
        )
        HORDE -> null // Only online chat workers advertised by /models.
    }

    internal fun catalog(data: JsonArray): List<Model> {
        val models = data.mapNotNull { row ->
            val obj = row as? JsonObject ?: return@mapNotNull null
            val id = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (this == KILO && id != "kilo-auto/free" && id != "openrouter/free" &&
                !id.endsWith(":free") && !id.endsWith("-free")) return@mapNotNull null
            val architecture = obj["architecture"] as? JsonObject
            val outputs = architecture?.get("output_modalities") as? JsonArray
            if (outputs != null && JsonPrimitive("text") !in outputs) return@mapNotNull null
            val model = openRouterModelFromJson(obj) ?: return@mapNotNull null
            if (model.type != ModelType.CHAT) return@mapNotNull null
            if (this == KILO && listOfNotNull(model.pricePromptPerToken, model.priceCompletionPerToken).any { it != 0.0 }) {
                return@mapNotNull null
            }
            if (this == KILO && id == "kilo-auto/free" && obj["supported_parameters"] == null) {
                model.copy(abilities = listOf(ModelAbility.TOOL), supportedParameters = listOf("tools"))
            } else model
        }
        return (models + listOfNotNull(starter())).distinctBy { it.modelId }
    }

    companion object {
        /** Also covers pre-update starter rows. Don't silently grant tools to a saved model. */
        fun chatOnly(provider: ProviderSetting, model: Model): Boolean =
            provider is ProviderSetting.OpenAI && from(provider) != null && ModelAbility.TOOL !in model.abilities

        fun from(p: ProviderSetting.OpenAI): KeylessGateway? {
            if (p.apiKey.isNotBlank() || p.customHeaders.isNotEmpty() || p.useResponseApi ||
                p.chatCompletionsPath != "/chat/completions") return null
            return entries.firstOrNull { it.endpoint == p.baseUrl.trimEnd('/') }
        }
    }
}

// Both gateways support omitted Authorization (Horde maps it to its anonymous identity).
// Keep explicit custom headers intact for other OpenAI-compatible providers.
internal fun Request.Builder.optionalBearer(key: String) = apply {
    if (key.isNotBlank()) addHeader("Authorization", "Bearer $key")
}
