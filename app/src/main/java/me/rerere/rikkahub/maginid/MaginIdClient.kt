package me.rerere.rikkahub.maginid

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import me.rerere.rikkahub.BuildConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

internal class MaginProblem(val code: String) : Exception()
internal class MaginProfile(val email: String, val name: String)
internal enum class Proof(val wire: String) { REGISTER("register"), LINK("link"), RESET("reset") }

internal class MaginIdClient(context: Context) {
    private val vault = MaginSessionVault(context.applicationContext)

    private companion object {
        const val ROOT = "https://ykutypzblaanhvxzrmar.supabase.co"
        const val PUBLIC_KEY = "sb_publishable_AsnfV4X9pxGyUzEoa8h8yA_pJvjLh4W"
        val guard = Mutex()
        // No app proxy, model-provider auth, logging interceptor, redirects or automatic POST retries.
        val http by lazy {
            OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).callTimeout(16, TimeUnit.SECONDS).build()
        }
    }

    private fun post(path: String, body: JSONObject, proof: String? = null): JSONObject {
        val builder = Request.Builder().url(ROOT + path)
            .header("apikey", PUBLIC_KEY).header("Cache-Control", "no-store")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (proof != null) {
            require(path == "/rest/v1/rpc/magin_id_verify" || path == "/auth/v1/logout?scope=local")
            builder.header("Authorization", "Bearer " + proof)
        }
        http.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw MaginProblem("limited")
            if (!response.isSuccessful) throw MaginProblem(when (path) {
                "/auth/v1/verify" -> "proof"
                "/auth/v1/otp" -> "mail"
                "/functions/v1/maginx-auth" -> "google"
                else -> "unavailable"
            })
            val text = response.body?.string().orEmpty()
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        }
    }

    private fun checked(result: JSONObject): JSONObject {
        if (!result.optBoolean("ok")) throw MaginProblem(result.optString("error", "unavailable"))
        return result
    }

    private fun profile(data: JSONObject): MaginProfile = MaginProfile(
        data.optString("email"), if (data.isNull("name")) "" else data.optString("name")
    )

    private fun revoke(token: String): Boolean = runCatching {
        checked(post("/rest/v1/rpc/mx_logout", JSONObject().put("p_tok", token)))
    }.isSuccess

    private fun accept(result: JSONObject): MaginProfile {
        val token = checked(result).optString("token")
        if (!MaginIdRules.session(token)) throw MaginProblem("unavailable")
        try {
            vault.save(token)
        } catch (_: Exception) {
            revoke(token)
            throw MaginProblem("storage")
        }
        return profile(result)
    }

    suspend fun current(): MaginProfile? = withContext(Dispatchers.IO) {
        guard.withLock {
            val token = vault.read() ?: return@withLock null
            val result = post("/rest/v1/rpc/mx_me", JSONObject().put("p_tok", token))
            if (result.optString("error") == "signed_out") {
                vault.clear()
                null
            } else profile(checked(result))
        }
    }

    suspend fun signOut(): Boolean = withContext(Dispatchers.IO) {
        guard.withLock {
            val token = runCatching { vault.read() }.getOrNull()
            vault.clear()
            token != null && revoke(token)
        }
    }

    suspend fun login(email: String, password: String): MaginProfile = withContext(Dispatchers.IO) {
        guard.withLock {
            accept(post("/rest/v1/rpc/magin_id_login", JSONObject()
                .put("p_email", MaginIdRules.normalize(email)).put("p_password", password)))
        }
    }

    suspend fun sendCode(email: String, intent: Proof) = withContext(Dispatchers.IO) {
        post("/auth/v1/otp", JSONObject().put("email", MaginIdRules.normalize(email))
            .put("create_user", intent != Proof.RESET))
        Unit
    }

    suspend fun confirm(intent: Proof, email: String, code: String, password: String, name: String): MaginProfile? =
        withContext(Dispatchers.IO) {
            guard.withLock {
                val response = post("/auth/v1/verify", JSONObject().put("type", "email")
                    .put("email", MaginIdRules.normalize(email)).put("token", code))
                val bearer = response.optString("access_token")
                if (bearer.isBlank()) throw MaginProblem("proof")
                try {
                    val result = checked(post("/rest/v1/rpc/magin_id_verify", JSONObject()
                        .put("p_action", intent.wire).put("p_password", password)
                        .put("p_name", if (intent == Proof.REGISTER) name.trim() else ""), bearer))
                    if (intent == Proof.RESET) {
                        if (!result.optBoolean("reset")) throw MaginProblem("unavailable")
                        null
                    } else accept(result)
                } finally {
                    // OTP session is not an app session. Never persist the access or refresh token.
                    runCatching { post("/auth/v1/logout?scope=local", JSONObject(), bearer) }
                }
            }
        }

    suspend fun google(activity: Context): MaginProfile {
        val clientId = BuildConfig.MAGIN_GOOGLE_WEB_CLIENT_ID
        if (clientId.isBlank()) throw MaginProblem("google_config")
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw MaginProblem("google")
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        return withContext(Dispatchers.IO) {
            guard.withLock {
                accept(post("/functions/v1/maginx-auth", JSONObject().put("id_token", idToken)))
            }
        }
    }
}
