package me.rerere.ai.provider.providers.openai

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.UIMessage
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.uuid.Uuid
import org.junit.Assert.*
import org.junit.Test

class KeylessGatewayTest {
    @Test fun starterIdsAreStableForPersistedAssistantDefaults() {
        assertEquals(Uuid.parse("e610933d-1296-4d99-9430-36dcde0c5324"), KeylessGateway.KILO.starter().id)
        assertEquals(Uuid.parse("bf544a8b-e843-442b-a423-618d76b5fb2a"), KeylessGateway.GREXLABS.starter().id)
    }

    @Test fun kiloCatalogFiltersPaidAndNonChatModels() {
        val rows = Json.parseToJsonElement("""[
            {"id":"paid"}, {"id":"mixed:free","pricing":{"completion":"0.01"}},
            {"id":"demo:free","supported_parameters":["tools"]}, {"id":"demo:free"},
            {"id":"image-free","architecture":{"output_modalities":["image"]}},
            {"id":"kilo-auto/free"}, {}, null
        ]""").jsonArray
        val result = KeylessGateway.KILO.catalog(rows)
        assertEquals(listOf("demo:free", "kilo-auto/free"), result.map { it.modelId })
        assertTrue(ModelAbility.TOOL in result.first().abilities)
        assertTrue(ModelAbility.TOOL in result.last().abilities)
        val explicit = Json.parseToJsonElement("""[{"id":"kilo-auto/free","supported_parameters":[]}]""").jsonArray
        assertFalse(ModelAbility.TOOL in KeylessGateway.KILO.catalog(explicit).single().abilities)
    }

    @Test fun grexlabsCatalogOnlyKeepsKeylessFreeModels() {
        val rows = Json.parseToJsonElement("""[
            {"id":"paid-model"}, {"id":"provider/model:free"},
            {"id":"image:free","architecture":{"output_modalities":["image"]}},
            {"id":"auto:free"}
        ]""").jsonArray
        assertEquals(listOf("provider/model:free", "auto:free"),
            KeylessGateway.GREXLABS.catalog(rows).map { it.modelId })
    }

    @Test fun noBlankBearerOrLostCustomHeader() {
        fun request() = Request.Builder().url("https://example.org")
        assertNull(request().optionalBearer(" ").build().header("Authorization"))
        assertEquals("Bearer personal", request().optionalBearer("personal").build().header("Authorization"))
        assertEquals(listOf("Custom"), request().header("Authorization", "Custom").optionalBearer("").build().headers.values("Authorization"))
        val kilo = KeylessGateway.KILO.provider()
        assertNull(KeylessGateway.from(kilo.copy(apiKey = "personal")))
        assertNull(KeylessGateway.from(kilo.copy(baseUrl = "https://gen.pollinations.ai/v1")))
        assertNull(KeylessGateway.from(kilo.copy(baseUrl = "https://kilo.ai/v1")))
    }

    @Test fun anonymousDiscoveryAndChatThroughOpenAIProvider() = runBlocking {
        for (gateway in KeylessGateway.entries) {
            val calls = mutableListOf<Request>()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                calls.add(request)
                val body = if (request.method == "GET") """{"data":[{"id":"worker"}]}"""
                    else """{"id":"1","choices":[{"message":{"role":"assistant","content":"OK"}}]}"""
                Response.Builder().request(request).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                    .body(body.toResponseBody()).build()
            }.build()
            val api = OpenAIProvider(client)
            val setting = gateway.provider()
            val model = api.listModels(setting).single()
            assertEquals(gateway.starter().modelId, model.modelId)
            val result = api.generateText(setting, listOf(UIMessage.user("Hello")), TextGenerationParams(model))
            assertEquals("OK", result.message.toText())
            assertEquals(listOf("/models", "/chat/completions").map { gateway.endpoint + it }, calls.map { it.url.toString() })
            assertTrue(calls.none { it.header("Authorization") != null })
        }
    }
}
