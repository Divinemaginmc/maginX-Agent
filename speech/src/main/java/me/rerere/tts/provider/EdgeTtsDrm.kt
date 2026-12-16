package me.rerere.tts.provider

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.security.MessageDigest
import java.util.UUID

/**
 * Builds the unauthenticated consumer Read-Aloud WebSocket request used by EdgeTTSProvider.
 * The trusted-client token is a public protocol token, not a user credential or API key.
 */
internal object EdgeTtsDrm {
    private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val GEC_VERSION = "1-132.0.2957.115"
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36 Edg/132.0.0.0"

    fun request(connectionId: String = UUID.randomUUID().toString().replace("-", ""), nowMillis: Long = System.currentTimeMillis()): Request {
        val fileTime = ((nowMillis + WINDOWS_EPOCH_OFFSET_MS) * TICKS_PER_MILLISECOND)
        val roundedFileTime = fileTime - fileTime % GEC_TICKS
        val gec = sha256("$roundedFileTime$TRUSTED_CLIENT_TOKEN")
        val url = "https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("TrustedClientToken", TRUSTED_CLIENT_TOKEN)
            .addQueryParameter("ConnectionId", connectionId)
            .build()
            .toString()
            .replaceFirst("https://", "wss://")
        return Request.Builder()
            .url(url)
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("User-Agent", USER_AGENT)
            .header("Sec-MS-GEC", gec)
            .header("Sec-MS-GEC-Version", GEC_VERSION)
            .build()
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02X".format(it) }

    private const val WINDOWS_EPOCH_OFFSET_MS = 11_644_473_600_000L
    private const val TICKS_PER_MILLISECOND = 10_000L
    private const val GEC_TICKS = 3_000_000_000L
}
