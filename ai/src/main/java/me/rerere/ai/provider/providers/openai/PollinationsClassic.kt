package me.rerere.ai.provider.providers.openai

import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.ImageAspectRatio
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlin.uuid.Uuid

/** Pollinations Classic is the free, anonymous image endpoint (not gen.pollinations.ai). */
object PollinationsClassic {
    const val BASE_URL = "https://image.pollinations.ai"
    const val MODEL_ID = "pollinations-classic-sana"
    const val PROVIDER_NAME = "Pollinations Classic"
    private val modelUuid = Uuid.parse("78f59eb2-18c2-4ec4-b287-466cc0813b9d")

    val imageModel: Model
        get() = Model(
            id = modelUuid,
            modelId = MODEL_ID,
            displayName = "Pollinations Classic · Sana (Keyless)",
            type = ModelType.IMAGE,
            inputModalities = listOf(Modality.TEXT),
            outputModalities = listOf(Modality.IMAGE),
        )

    fun isProvider(provider: ProviderSetting.OpenAI): Boolean =
        provider.baseUrl.trimEnd('/') == BASE_URL

    fun imageUrl(prompt: String, aspectRatio: ImageAspectRatio): HttpUrl {
        val (width, height) = when (aspectRatio) {
            ImageAspectRatio.SQUARE -> 768 to 768
            ImageAspectRatio.LANDSCAPE -> 768 to 432
            ImageAspectRatio.PORTRAIT -> 432 to 768
        }
        return BASE_URL.toHttpUrl().newBuilder()
            .addPathSegment("prompt")
            .addPathSegment(prompt)
            .addQueryParameter("model", "sana")
            .addQueryParameter("width", width.toString())
            .addQueryParameter("height", height.toString())
            .build()
    }
}
