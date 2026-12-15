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
internal class MaginProfile(val email: String, val name: String, val subject: String)
internal enum class Proof(val wire: String) { REGISTER("register"), LINK("link"), RESET("reset") }

internal class MaginIdClient(context: Context) {
    private val app = context.applicationContext
    private val vault by lazy { MaginSessionVault(app) }

    private companion object {
        const val PUBLIC_KEY = "sb_publishable_AsnfV4X9pxGyUzEoa8h8yA_pJvjLh4W"
        val guard = Mutex()
        // No app proxy, model-provider auth, logging interceptor, redirects or automatic POST retries.
        val http by lazy {
            OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).callTimeout(16, TimeUnit.SECONDS).build()
        }
    }

    private fun post(path: String, body: JSONObject, proof: String? = null): JSONObject {
        val builder = Request.Builder().url(MAGIN_ORIGIN + path)
            .header("apikey", PUBLIC_KEY).header("Cache-Control", "no-store")
        if (proof != null) {
            require(path == "/rest/v1/rpc/magin_id_verify" || path == "/auth/v1/logout?scope=local" || path == "/auth/v1/user")
            builder.header("Authorization", "Bearer " + proof)
        }
        val request = if (path == "/auth/v1/user") builder.get().build()
            else builder.post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()
        http.newCall(request).execute().use { response ->
            if (response.code == 429) throw MaginProblem("limited")
            if (!response.isSuccessful) throw MaginProblem(when {
                path == "/auth/v1/verify" -> "proof"
                path.startsWith("/auth/v1/otp") -> "mail"
                path == "/functions/v1/maginx-auth" -> "google"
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
        data.optString("email"), if (data.isNull("name")) "" else data.optString("name"),
        (data.opt("sub") as? String)?.takeIf { it.isNotBlank() } ?: throw MaginProblem("unavailable")
    )

    private fun revoke(token: String): Boolean = runCatching {
        checked(post("/rest/v1/rpc/mx_logout", JSONObject().put("p_tok", token)))
    }.isSuccess

    private fun accept(result: JSONObject): MaginProfile {
        val token = checked(result).optString("token")
        if (!MaginIdRules.session(token)) throw MaginProblem("unavailable")
        try {
            // All sign-in methods resolve identity through the same authenticated endpoint.
            val verified = profile(checked(post("/rest/v1/rpc/mx_me", JSONObject().put("p_tok", token))))
            LocalBackup.bind(app, verified.subject)
            try { vault.save(token) } catch (_: Exception) { throw MaginProblem("storage") }
            AccountAppearanceStore.select(app, verified)
            return verified
        } catch (error: Exception) {
            revoke(token)
            throw error
        }
    }

    suspend fun current(): MaginProfile? = withContext(Dispatchers.IO) {
        guard.withLock {
            val token = vault.read() ?: run {
                AccountAppearanceStore.select(app, null)
                return@withLock null
            }
            val result = post("/rest/v1/rpc/mx_me", JSONObject().put("p_tok", token))
            val account = if (result.optString("error") == "signed_out") {
                vault.clear()
                null
            } else profile(checked(result))
            if (account != null) LocalBackup.bind(app, account.subject)
            AccountAppearanceStore.select(app, account)
            account
        }
    }

    suspend fun signOut(): Boolean = withContext(Dispatchers.IO) {
        guard.withLock {
            LocalBackup.pause(app)
            val token = runCatching { vault.read() }.getOrNull()
            vault.clear()
            AccountAppearanceStore.select(app, null)
            token != null && revoke(token)
        }
    }

    // Keep the same session through validation, transfer and local commit. Neither a token
    // nor the payload is persisted in WorkManager input, logs, or a pending upload file.
    suspend fun backupSession(block: suspend (String, (String, String?) -> JSONObject) -> Unit) =
        withContext(Dispatchers.IO) {
            guard.withLock {
                val token = vault.read() ?: throw MaginProblem("signed_out")
                val subject = profile(checked(post("/rest/v1/rpc/mx_me", JSONObject().put("p_tok", token)))).subject
                if (LocalBackup.prefs(app).getString("owner", null) != accountKey(subject)) throw MaginProblem("other_account")
                block(subject) { base, payload ->
                    val reply = checked(post("/rest/v1/rpc/mx_local_v1", JSONObject()
                        .put("p_tok", token).put("p_subject", subject).put("p_base", base)
                        .put("p_payload", payload ?: JSONObject.NULL)))
                    check(reply.getString("sub") == subject)
                    reply
                }
            }
        }

    suspend fun configureBackup(subject: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        guard.withLock {
            check(LocalBackup.prefs(app).getString("owner", null) == accountKey(subject))
            if (!enabled) LocalBackup.pause(app) else {
                check(vault.read() != null)
                LocalBackup.enable(app, LocalBackup.prefs(app).getString("base", "").orEmpty())
            }
        }
    }

    suspend fun login(email: String, password: String): MaginProfile = withContext(Dispatchers.IO) {
        guard.withLock {
            accept(post("/rest/v1/rpc/magin_id_login", JSONObject()
                .put("p_email", MaginIdRules.normalize(email)).put("p_password", password)))
        }
    }

    suspend fun sendCode(email: String, intent: Proof) = withContext(Dispatchers.IO) {
        post(MaginEmailProof.otpPath(intent), MaginEmailProof.request(email, intent))
        Unit
    }

    suspend fun confirm(intent: Proof, email: String, code: String, password: String, name: String): MaginProfile? =
        withContext(Dispatchers.IO) {
            guard.withLock {
                val result = checked(MaginEmailProof.exchange(intent, email, code, password, name, ::post))
                if (intent == Proof.RESET) {
                    if (!result.optBoolean("reset")) throw MaginProblem("unavailable")
                    null
                } else accept(result)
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
