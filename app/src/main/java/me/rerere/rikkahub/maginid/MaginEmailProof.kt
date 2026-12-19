package me.rerere.rikkahub.maginid

import java.net.URI
import java.net.URLEncoder
import org.json.JSONObject

internal const val MAGIN_ORIGIN = "https://ykutypzblaanhvxzrmar.supabase.co"
internal const val MAGIN_CALLBACK_URI = "rikkahub://maginid/callback"

/** Accept the project's standard confirmation links, app-return callbacks, and numeric OTPs.
 * Never open a pasted URL, follow its redirect, or log its contents. */
internal object MaginEmailProof {
    private val tokenHash = Regex("[a-fA-F0-9]{56,128}")
    private val accessToken = Regex("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")

    fun request(email: String, intent: Proof): JSONObject = JSONObject()
        .put("email", MaginIdRules.normalize(email))
        .put("create_user", intent != Proof.RESET)

    fun otpPath(intent: Proof): String {
        val redirect = "$MAGIN_CALLBACK_URI?intent=${intent.wire}"
        return "/auth/v1/otp?redirect_to=" + URLEncoder.encode(redirect, "UTF-8")
    }

    /** A parsed callback proof; null means this is not an app callback URL. */
    fun callbackProof(input: String): JSONObject? = runCatching {
        if (input.length > 4096) return null
        val uri = URI(input)
        if (uri.scheme != "rikkahub" || uri.host != "maginid" || uri.path != "/callback") return null
        val query = uri.rawQuery?.split('&').orEmpty()
        fun queryValue(key: String): String? = query.singleOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')
        val intent = queryValue("intent") ?: return null
        if (intent !in setOf("register", "link", "reset")) return null
        val fragment = uri.rawFragment ?: return null
        val values = fragment.split('&')
        fun fragmentValue(key: String): String? = values.singleOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')
        val bearer = fragmentValue("access_token") ?: return null
        val type = fragmentValue("type") ?: return null
        val typeMatchesIntent = if (intent == "register") type == "signup"
            else type in setOf("magiclink", "email", "recovery")
        if (fragmentValue("token_type") != "bearer" || !accessToken.matches(bearer) || !typeMatchesIntent) return null
        JSONObject()
            .put("callback_access_token", bearer)
            .put("callback_intent", intent)
            .put("callback_type", type)
    }.getOrNull()

    fun isCallbackUri(input: String): Boolean = callbackProof(input) != null

    fun verification(email: String, input: String): JSONObject {
        val value = input.trim()
        callbackProof(value)?.let { return it }
        if (MaginIdRules.code(value)) {
            return JSONObject().put("type", "email").put("email", MaginIdRules.normalize(email))
                .put("token", value)
        }
        if (value.length > 4096 || !value.startsWith("$MAGIN_ORIGIN/auth/v1/verify?")) invalid()
        val uri = runCatching { URI(value) }.getOrNull() ?: invalid()
        if (uri.rawFragment != null) invalid()
        val params = uri.rawQuery.split('&')
        fun parameter(key: String) = params.singleOrNull { it.startsWith("$key=") }
            ?.substringAfter('=') ?: invalid()
        val type = parameter("type")
        val hash = parameter("token")
        if (type !in setOf("magiclink", "signup", "email", "recovery") || !tokenHash.matches(hash)) invalid()
        return JSONObject().put("type", type).put("token_hash", hash)
    }

    fun exchange(
        intent: Proof, email: String, input: String, password: String, name: String,
        post: (String, JSONObject, String?) -> JSONObject,
    ): JSONObject {
        val proof = verification(email, input)
        val callbackBearer = proof.optString("callback_access_token").takeIf { it.isNotBlank() }
        if (callbackBearer != null) {
            if (proof.optString("callback_intent") != intent.wire) invalid()
            val callbackType = proof.optString("callback_type")
            val typeMatchesIntent = if (intent == Proof.REGISTER) callbackType == "signup"
                else callbackType in setOf("magiclink", "email", "recovery")
            if (!typeMatchesIntent) invalid()
        }
        val bearer: String
        val user: JSONObject
        if (callbackBearer != null) {
            bearer = callbackBearer
            try {
                user = post("/auth/v1/user", JSONObject(), bearer)
            } catch (error: Exception) {
                runCatching { post("/auth/v1/logout?scope=local", JSONObject(), bearer) }
                throw error
            }
        } else {
            val response = post("/auth/v1/verify", proof, null)
            bearer = response.opt("access_token") as? String ?: invalid()
            if (bearer.isBlank()) invalid()
            user = response.optJSONObject("user") ?: invalid()
        }
        try {
            // A one-use proof alone has no trusted mailbox. Compare the server-confirmed
            // email with the user's form before creating/linking/resetting credentials.
            val verifiedEmail = user.optString("email").takeIf { it.isNotBlank() } ?: invalid()
            if (MaginIdRules.normalize(verifiedEmail) != MaginIdRules.normalize(email)) invalid()
            return post("/rest/v1/rpc/magin_id_verify", JSONObject()
                .put("p_action", intent.wire).put("p_password", password)
                .put("p_name", if (intent == Proof.REGISTER) name.trim() else ""), bearer)
        } finally {
            // Only end the one-use proof session. Never sign out other apps here.
            runCatching { post("/auth/v1/logout?scope=local", JSONObject(), bearer) }
        }
    }

    private fun invalid(): Nothing = throw MaginProblem("proof")
}
