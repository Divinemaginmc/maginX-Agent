package me.rerere.rikkahub.maginid

import java.net.URI
import org.json.JSONObject

internal const val MAGIN_ORIGIN = "https://ykutypzblaanhvxzrmar.supabase.co"

/** Accept the project's standard confirmation links as well as numeric OTP templates.
 * Never open a pasted URL, follow its redirect, or log its contents. */
internal object MaginEmailProof {
    private val tokenHash = Regex("[a-fA-F0-9]{56,128}")

    fun request(email: String, intent: Proof): JSONObject = JSONObject()
        .put("email", MaginIdRules.normalize(email))
        .put("create_user", intent != Proof.RESET)

    fun verification(email: String, input: String): JSONObject {
        val value = input.trim()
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
        if (type !in setOf("magiclink", "signup", "email") || !tokenHash.matches(hash)) invalid()
        return JSONObject().put("type", type).put("token_hash", hash)
    }

    fun exchange(
        intent: Proof, email: String, input: String, password: String, name: String,
        post: (String, JSONObject, String?) -> JSONObject,
    ): JSONObject {
        val response = post("/auth/v1/verify", verification(email, input), null)
        val bearer = response.opt("access_token") as? String ?: invalid()
        if (bearer.isBlank()) invalid()
        try {
            // A token hash alone has no email parameter. Never apply a password to
            // a different account, even when the pasted link itself was valid.
            val verifiedEmail = response.optJSONObject("user")?.optString("email") ?: invalid()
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
