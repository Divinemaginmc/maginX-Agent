package me.rerere.rikkahub.maginid

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaginEmailProofTest {
    private val email = "test@example.org"
    private val hash = "a".repeat(56)
    private val link = "$MAGIN_ORIGIN/auth/v1/verify?token=$hash&type=magiclink&redirect_to=https%3A%2F%2Fexample.org"

    @Test fun resetNeverCreatesUsers() {
        assertFalse(MaginEmailProof.request(email, Proof.RESET).getBoolean("create_user"))
        assertTrue(MaginEmailProof.request(email, Proof.REGISTER).getBoolean("create_user"))
    }

    @Test fun acceptsOnlyProjectConfirmationLinksOrCodes() {
        for (type in listOf("signup", "magiclink")) {
            val body = MaginEmailProof.verification(email, link.replace("magiclink", type))
            assertEquals(hash, body.getString("token_hash"))
            assertEquals(type, body.getString("type"))
            assertEquals(2, body.length())
        }
        for (value in listOf(link.replace(MAGIN_ORIGIN, "$MAGIN_ORIGIN.invalid"), link + "&token=$hash",
            link.replace("magiclink", "invite"), link.replace(hash, "bad"), "12345x")) {
            assertTrue(runCatching { MaginEmailProof.verification(email, value) }.exceptionOrNull() is MaginProblem)
        }
    }

    @Test fun otpLinksReturnToTheInstalledAppWithTheRequestedIntent() {
        assertEquals("/auth/v1/otp?redirect_to=rikkahub%3A%2F%2Fmaginid%2Fcallback%3Fintent%3Dregister",
            MaginEmailProof.otpPath(Proof.REGISTER))
        val callback = "$MAGIN_CALLBACK_URI?intent=register#access_token=a.b.c&token_type=bearer&type=signup"
        assertTrue(MaginEmailProof.isCallbackUri(callback))
        assertFalse(MaginEmailProof.isCallbackUri(callback.replace("rikkahub", "https")))
        assertFalse(MaginEmailProof.isCallbackUri(callback.replace("intent=register", "intent=reset")))
    }

    @Test fun appCallbackCompletesVerificationWithServerCheckedSessionAndLogsItOut() {
        val callback = "$MAGIN_CALLBACK_URI?intent=register#access_token=a.b.c&token_type=bearer&type=signup"
        val paths = mutableListOf<String>()
        val result = MaginEmailProof.exchange(Proof.REGISTER, email, callback, "strong-password", "Test") { path, body, bearer ->
            paths.add(path)
            when (path) {
                "/auth/v1/user" -> {
                    assertEquals("a.b.c", bearer)
                    JSONObject().put("email", email)
                }
                "/rest/v1/rpc/magin_id_verify" -> {
                    assertEquals("a.b.c", bearer)
                    assertEquals("register", body.getString("p_action"))
                    JSONObject().put("ok", true)
                }
                "/auth/v1/logout?scope=local" -> {
                    assertEquals("a.b.c", bearer)
                    JSONObject()
                }
                else -> error("Unexpected endpoint: $path")
            }
        }
        assertTrue(result.getBoolean("ok"))
        assertEquals(listOf("/auth/v1/user", "/rest/v1/rpc/magin_id_verify", "/auth/v1/logout?scope=local"), paths)
    }

    @Test fun resetUsesOnlyVerifiedSessionAndLogsOutLocally() {
        val paths = mutableListOf<String>()
        val result = MaginEmailProof.exchange(Proof.RESET, email, "01234567", "sample-password", "ignored") { path, body, bearer ->
            paths.add(path)
            when (path) {
                "/auth/v1/verify" -> {
                    assertEquals(null, bearer)
                    assertEquals("01234567", body.getString("token"))
                    assertEquals(email, body.getString("email"))
                    assertFalse(body.has("p_password"))
                    verified(email)
                }
                "/rest/v1/rpc/magin_id_verify" -> {
                    assertEquals("proof", bearer)
                    assertEquals("reset", body.getString("p_action"))
                    assertEquals("sample-password", body.getString("p_password"))
                    assertEquals("", body.getString("p_name"))
                    JSONObject().put("ok", true).put("reset", true)
                }
                else -> JSONObject()
            }
        }
        assertTrue(result.getBoolean("reset"))
        assertEquals(listOf("/auth/v1/verify", "/rest/v1/rpc/magin_id_verify", "/auth/v1/logout?scope=local"), paths)
    }

    @Test fun rejectsWrongMailboxAndCleansUpFailedReset() {
        for (address in listOf(email, "other@example.org")) {
            val paths = mutableListOf<String>()
            val error = runCatching {
                MaginEmailProof.exchange(Proof.RESET, email, link, "sample-password", "") { path, _, _ ->
                    paths.add(path)
                    if (path.endsWith("magin_id_verify")) throw MaginProblem("not_linked")
                    verified(address)
                }
            }.exceptionOrNull() as MaginProblem
            assertEquals(if (address == email) "not_linked" else "proof", error.code)
            assertEquals(address == email, paths.contains("/rest/v1/rpc/magin_id_verify"))
            assertEquals("/auth/v1/logout?scope=local", paths.last())
        }
    }

    private fun verified(address: String) = JSONObject().put("access_token", "proof")
        .put("user", JSONObject().put("email", address))
}
