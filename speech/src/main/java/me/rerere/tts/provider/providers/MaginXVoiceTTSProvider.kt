package me.rerere.tts.provider.providers

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import me.rerere.tts.model.AudioChunk
import me.rerere.tts.model.AudioFormat
import me.rerere.tts.model.TTSRequest
import me.rerere.tts.provider.EdgeTtsDrm
import me.rerere.tts.provider.MaginXVoicePreset
import me.rerere.tts.provider.TTSProvider
import me.rerere.tts.provider.TTSProviderSetting
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "MaginXVoiceTTS"
private const val POLLY_URL = "https://api.streamelements.com/kappa/v2/speech"

/** Keyless Magin X voice: Edge neural, StreamElements/Polly, then Android system speech. */
class MaginXVoiceTTSProvider : TTSProvider<TTSProviderSetting.MaginXVoice> {
    private val edgeClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
    private val systemTts = SystemTTSProvider()

    override fun generateSpeech(
        context: Context,
        providerSetting: TTSProviderSetting.MaginXVoice,
        request: TTSRequest,
    ): Flow<AudioChunk> = flow {
        val preset = MaginXVoicePreset.fromId(providerSetting.voicePresetId)
        val edgeVoice = edgeVoiceFor(request.text, preset)
        var edgeError: Exception? = null
        val edgeAudio = try {
            withTimeout(18_000) { synthesizeEdge(request.text, edgeVoice, preset.rate, preset.pitch) }
        } catch (timeout: TimeoutCancellationException) {
            edgeError = timeout
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            edgeError = error
            null
        }
        if (edgeAudio != null) {
            emit(AudioChunk(edgeAudio, AudioFormat.MP3, isLast = true, metadata = mapOf("provider" to "edge", "voice" to edgeVoice)))
        } else {
            Log.w(TAG, "Edge neural synthesis failed; using keyless Polly fallback")
            try {
                val audio = synthesizePolly(request.text, preset.pollyVoice)
                emit(AudioChunk(audio, AudioFormat.MP3, isLast = true, metadata = mapOf("provider" to "polly", "voice" to preset.pollyVoice)))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (pollyError: Exception) {
                Log.w(TAG, "Polly fallback failed; using Android system TTS")
                try {
                    systemTts.generateSpeech(
                        context,
                        TTSProviderSetting.SystemTTS(name = "Android offline fallback"),
                        request,
                    ).collect { emit(it.copy(metadata = it.metadata + ("fallback" to "system"))) }
                } catch (systemError: Exception) {
                    edgeError?.let(systemError::addSuppressed)
                    systemError.addSuppressed(pollyError)
                    throw systemError
                }
            }
        }
    }

    private suspend fun synthesizeEdge(text: String, voice: String, rate: String, pitch: String): ByteArray =
        suspendCancellableCoroutine { continuation ->
            val audio = ByteArrayOutputStream()
            val requestId = UUID.randomUUID().toString().replace("-", "")
            val socket = edgeClient.newWebSocket(EdgeTtsDrm.request(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val config = """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}"""
                    webSocket.send("Content-Type:application/json; charset=utf-8\r\nPath:speech.config\r\n\r\n$config")
                    val language = voice.substringBeforeLast('-')
                    val ssml = """
                        <speak version="1.0" xmlns="http://www.w3.org/2001/10/synthesis" xml:lang="$language">
                          <voice name="$voice"><prosody rate="$rate" pitch="$pitch">${escapeXml(text)}</prosody></voice>
                        </speak>
                    """.trimIndent()
                    webSocket.send("X-RequestId:$requestId\r\nX-Timestamp:${Instant.now()}\r\nContent-Type:application/ssml+xml\r\nPath:ssml\r\n\r\n$ssml")
                }

                override fun onMessage(webSocket: WebSocket, textMessage: String) {
                    if (textMessage.contains("Path:turn.end", ignoreCase = true)) {
                        val bytes = synchronized(audio) { audio.toByteArray() }
                        if (continuation.isActive) {
                            if (bytes.isEmpty()) continuation.resumeWithException(IOException("Edge returned no audio"))
                            else continuation.resume(bytes)
                        }
                        webSocket.close(1000, "complete")
                    } else if (textMessage.contains("Path:response", ignoreCase = true) &&
                        (textMessage.contains("403") || textMessage.contains("401"))) {
                        if (continuation.isActive) continuation.resumeWithException(IOException("Edge rejected the synthesis request"))
                        webSocket.cancel()
                    }
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val frame = bytes.toByteArray()
                    if (frame.size < 2) return
                    val headerLength = ((frame[0].toInt() and 0xff) shl 8) or (frame[1].toInt() and 0xff)
                    val payloadStart = 2 + headerLength
                    if (payloadStart > frame.size) return
                    val header = String(frame, 2, headerLength, Charsets.UTF_8)
                    if (header.contains("Path:audio", ignoreCase = true) && payloadStart < frame.size) {
                        synchronized(audio) { audio.write(frame, payloadStart, frame.size - payloadStart) }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (continuation.isActive) continuation.resumeWithException(t)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (continuation.isActive) continuation.resumeWithException(IOException("Edge closed before synthesis completed"))
                }
            })
            continuation.invokeOnCancellation { socket.cancel() }
        }

    private fun synthesizePolly(text: String, voice: String): ByteArray {
        val url = POLLY_URL.toHttpUrl().newBuilder()
            .addQueryParameter("voice", voice)
            .addQueryParameter("text", text)
            .build()
        httpClient.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Polly returned HTTP ${response.code}")
            val body = response.body ?: throw IOException("Polly returned an empty response")
            if (body.contentType()?.type != "audio") throw IOException("Polly returned a non-audio response")
            val bytes = body.bytes()
            if (bytes.isEmpty()) throw IOException("Polly returned no audio")
            return bytes
        }
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

}

internal fun edgeVoiceFor(text: String, preset: MaginXVoicePreset): String =
    if (isMostlyJapanese(text)) preset.japaneseVoice else preset.edgeVoice

internal fun isMostlyJapanese(text: String): Boolean {
    val letters = text.count { it.isLetter() }
    if (letters < 4) return false
    val kana = text.count { ch -> ch in '\u3040'..'\u30ff' }
    val japanese = kana + text.count { ch -> ch in '\u3400'..'\u9fff' }
    return kana > 0 && japanese.toFloat() / letters >= 0.35f
}
