package me.rerere.tts.provider.providers

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import me.rerere.common.android.appTempFolder
import me.rerere.tts.model.AudioChunk
import me.rerere.tts.model.TTSRequest
import me.rerere.tts.provider.TTSProvider
import me.rerere.tts.provider.TTSProviderSetting
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "SystemTTSProvider"

/** Prefer Android's configured engine, then try other installed engines before reporting failure. */
internal fun ttsEngineCandidateOrder(preferred: String?, installed: List<String>): List<String?> = buildList {
    add(null) // Ask Android to use its default engine first.
    preferred?.takeIf { it.isNotBlank() }?.let(::add)
    installed.distinct().filter(String::isNotBlank).forEach { packageName ->
        if (packageName !in this) add(packageName)
    }
}

class SystemTTSProvider : TTSProvider<TTSProviderSetting.SystemTTS> {
    override fun generateSpeech(
        context: Context,
        providerSetting: TTSProviderSetting.SystemTTS,
        request: TTSRequest,
    ): Flow<AudioChunk> = flow {
        val engineCandidates = installedEngineCandidates(context)
        val audioData = withTimeout(30_000) {
            suspendCancellableCoroutine<ByteArray> { continuation ->
                var activeTts: TextToSpeech? = null
                var nextCandidate = 0
                val audioFile = File(context.appTempFolder, "tts_${System.currentTimeMillis()}.wav")
                val utteranceId = UUID.randomUUID().toString()

                lateinit var initializeNextEngine: () -> Unit
                initializeNextEngine = engineInit@{
                    if (!continuation.isActive || nextCandidate >= engineCandidates.size) {
                        return@engineInit
                    }
                    val enginePackage = engineCandidates[nextCandidate++]

                    var engine: TextToSpeech? = null
                    val listener = TextToSpeech.OnInitListener { status ->
                        val initializedEngine = engine
                        if (status != TextToSpeech.SUCCESS || initializedEngine == null) {
                            Log.w(TAG, "TTS engine init failed (status=$status, package=$enginePackage)")
                            initializedEngine?.shutdown()
                            if (activeTts === initializedEngine) activeTts = null
                            if (nextCandidate < engineCandidates.size) {
                                initializeNextEngine()
                            } else if (continuation.isActive) {
                                continuation.resumeWithException(systemTtsUnavailable())
                            }
                            return@OnInitListener
                        }
                        if (!continuation.isActive) {
                            initializedEngine.shutdown()
                            return@OnInitListener
                        }

                        val locale = Locale.getDefault()
                        val langResult = initializedEngine.setLanguage(locale)
                        if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                            langResult == TextToSpeech.LANG_NOT_SUPPORTED
                        ) {
                            Log.w(TAG, "Language $locale not supported by ${enginePackage ?: "default TTS engine"}")
                        }

                        initializedEngine.setSpeechRate(providerSetting.speechRate)
                        initializedEngine.setPitch(providerSetting.pitch)
                        initializedEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                Log.i(TAG, "TTS synthesis started")
                            }

                            override fun onDone(utteranceId: String?) {
                                try {
                                    if (!audioFile.exists()) {
                                        if (continuation.isActive) {
                                            continuation.resumeWithException(Exception("System TTS produced no audio file"))
                                        }
                                    } else {
                                        val data = audioFile.readBytes()
                                        audioFile.delete()
                                        if (continuation.isActive) continuation.resume(data)
                                    }
                                } catch (error: Exception) {
                                    if (continuation.isActive) continuation.resumeWithException(error)
                                } finally {
                                    initializedEngine.shutdown()
                                    if (activeTts === initializedEngine) activeTts = null
                                }
                            }

                            @Deprecated("Kept for Android versions that call the legacy callback")
                            override fun onError(utteranceId: String?) {
                                onSynthesisError(initializedEngine, audioFile, continuation)
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                Log.e(TAG, "TTS synthesis failed (code=$errorCode)")
                                onSynthesisError(initializedEngine, audioFile, continuation)
                            }
                        })

                        val result = initializedEngine.synthesizeToFile(request.text, null, audioFile, utteranceId)
                        if (result != TextToSpeech.SUCCESS) {
                            audioFile.delete()
                            if (continuation.isActive) {
                                continuation.resumeWithException(Exception("System TTS could not start synthesis (code=$result)"))
                            }
                            initializedEngine.shutdown()
                            if (activeTts === initializedEngine) activeTts = null
                        }
                    }

                    try {
                        val created = if (enginePackage == null) {
                            TextToSpeech(context, listener)
                        } else {
                            TextToSpeech(context, listener, enginePackage)
                        }
                        engine = created
                        activeTts = created
                    } catch (error: Exception) {
                        Log.w(TAG, "Unable to create TTS engine package=$enginePackage", error)
                        if (nextCandidate < engineCandidates.size) {
                            initializeNextEngine()
                        } else if (continuation.isActive) {
                            continuation.resumeWithException(systemTtsUnavailable(error))
                        }
                    }
                }

                initializeNextEngine()
                continuation.invokeOnCancellation {
                    activeTts?.shutdown()
                    audioFile.delete()
                }
            }
        }

        emit(
            AudioChunk(
                data = audioData,
                format = me.rerere.tts.model.AudioFormat.WAV,
                isLast = true,
                metadata = mapOf(
                    "provider" to "system",
                    "speechRate" to providerSetting.speechRate.toString(),
                    "pitch" to providerSetting.pitch.toString(),
                ),
            )
        )
    }

    private fun installedEngineCandidates(context: Context): List<String?> {
        val preferred = runCatching {
            android.provider.Settings.Secure.getString(context.contentResolver, "tts_default_synth")
        }.getOrNull()
        val installed = runCatching {
            context.packageManager.queryIntentServices(
                Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE),
                0,
            ).mapNotNull { it.serviceInfo?.packageName }
        }.onFailure { Log.w(TAG, "Could not enumerate installed TTS engines", it) }
            .getOrDefault(emptyList())
        return ttsEngineCandidateOrder(preferred, installed)
    }

    private fun systemTtsUnavailable(cause: Throwable? = null) = Exception(
        "Android's system TTS engine could not start. Install or select an engine in Android Settings → " +
            "Text-to-speech output, or choose Magin X Voice in MaginX Agent's Speech settings.",
        cause,
    )

    private fun onSynthesisError(
        engine: TextToSpeech,
        audioFile: File,
        continuation: kotlinx.coroutines.CancellableContinuation<ByteArray>,
    ) {
        audioFile.delete()
        if (continuation.isActive) continuation.resumeWithException(Exception("System TTS synthesis failed"))
        engine.shutdown()
    }
}
