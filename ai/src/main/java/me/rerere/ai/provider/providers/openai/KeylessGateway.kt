package me.rerere.ai.provider.providers.openai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import okhttp3.Request
import kotlin.uuid.Uuid

/** OpenAI-compatible gateways with an anonymous, keyless chat tier. */
enum class KeylessGateway(val title: String, val endpoint: String) {
    KILO("Kilo Gateway", "https://ai-gateway.kilo.ai/api/v1"),
    GREXLABS("GrexLabs", "https://api.grexlabs.in/v1");

    fun provider() = ProviderSetting.OpenAI(name = title, baseUrl = endpoint, includeHistoryReasoning = false)

    /** Stable aliases remain selectable even when a gateway's rotating catalog omits them. */
    fun starter(): Model = when (this) {
        KILO -> Model(
            id = Uuid.parse("e610933d-1296-4d99-9430-36dcde0c5324"),
            modelId = "kilo-auto/free", displayName = "Kilo Auto Free",
            abilities = listOf(ModelAbility.TOOL), supportedParameters = listOf("tools"),
        )
        GREXLABS -> Model(
            id = Uuid.parse("bf544a8b-e843-442b-a423-618d76b5fb2a"),
            modelId = "auto:free", displayName = "GrexLabs Auto Free",
            abilities = listOf(ModelAbility.TOOL), supportedParameters = listOf("tools"),
        )
    }

    internal fun catalog(data: JsonArray): List<Model> {
        val models = data.mapNotNull { row ->
            val obj = row as? JsonObject ?: return@mapNotNull null
            val id = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val isFree = when (this) {
                KILO -> id == "kilo-auto/free" || id == "openrouter/free" ||
                    id.endsWith(":free") || id.endsWith("-free")
                GREXLABS -> id == "auto:free" || id.endsWith(":free")
            }
            if (!isFree) return@mapNotNull null
            val architecture = obj["architecture"] as? JsonObject
            val outputs = architecture?.get("output_modalities") as? JsonArray
            if (outputs != null && JsonPrimitive("text") !in outputs) return@mapNotNull null
            val model = openRouterModelFromJson(obj) ?: return@mapNotNull null
            if (model.type != ModelType.CHAT) return@mapNotNull null
            if (listOfNotNull(model.pricePromptPerToken, model.priceCompletionPerToken).any { it != 0.0 }) {
                return@mapNotNull null
            }
            if (id == starter().modelId && obj["supported_parameters"] == null) {
                model.copy(abilities = listOf(ModelAbility.TOOL), supportedParameters = listOf("tools"))
            } else model
        }
        return (models + starter()).distinctBy { it.modelId }
    }

    companion object {
        /** Keep anonymous-tier tool restrictions scoped to the exact preset endpoints. */
        fun chatOnly(provider: ProviderSetting, model: Model): Boolean =
            provider is ProviderSetting.OpenAI && from(provider) != null && ModelAbility.TOOL !in model.abilities

        fun from(p: ProviderSetting.OpenAI): KeylessGateway? {
            if (p.apiKey.isNotBlank() || p.customHeaders.isNotEmpty() || p.useResponseApi ||
                p.chatCompletionsPath != "/chat/completions") return null
            return entries.firstOrNull { it.endpoint == p.baseUrl.trimEnd('/') }
        }
    }
}

// Both endpoints accept anonymous requests. Keep explicit custom headers intact for other
// OpenAI-compatible providers.
internal fun Request.Builder.optionalBearer(key: String) = apply {
    if (key.isNotBlank()) addHeader("Authorization", "Bearer $key")
}
