package me.rerere.rikkahub.shizuku

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuPermissionGrantTest {
    @Test
    fun commandOnlyTargetsValidatedPackagePermissionsAndOrdersBackgroundLast() {
        val command = requireNotNull(buildRuntimePermissionGrantCommand(
            "me.rerere.rikkahub",
            listOf(
                "android.permission.ACCESS_BACKGROUND_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.CAMERA",
            ),
        ))

        assertTrue(command.contains("pm grant --user \"\$user_id\" 'me.rerere.rikkahub' 'android.permission.CAMERA'"))
        assertTrue(command.indexOf("android.permission.ACCESS_FINE_LOCATION") <
            command.indexOf("android.permission.ACCESS_BACKGROUND_LOCATION"))
        assertTrue(command.contains("echo 'GRANTED:android.permission.CAMERA'"))
    }

    @Test
    fun commandRejectsShellInjectionAndEmptyBatches() {
        assertNull(buildRuntimePermissionGrantCommand("me.example; id", listOf("android.permission.CAMERA")))
        assertNull(buildRuntimePermissionGrantCommand("me.example", listOf("android.permission.CAMERA; id")))
        assertNull(buildRuntimePermissionGrantCommand("me.example", emptyList()))
    }

    @Test
    fun resultParserSeparatesSuccessesAndFailuresWithoutExposingRawCommandOutput() {
        val response = Json.parseToJsonElement(
            """{"success":true,"stdout":"GRANTED:android.permission.CAMERA\nFAILED:android.permission.RECORD_AUDIO\n"}"""
        ).let { it as kotlinx.serialization.json.JsonObject }
        val result = parseRuntimePermissionGrantResult(
            response,
            listOf("android.permission.CAMERA", "android.permission.RECORD_AUDIO"),
        )

        assertEquals(setOf("android.permission.CAMERA"), result.granted)
        assertEquals(setOf("android.permission.RECORD_AUDIO"), result.failed)
        assertFalse(result.error != null)
    }

    @Test
    fun structuredShizukuErrorsFailTheWholeRequestedBatch() {
        val response = Json.parseToJsonElement("""{"error":"shizuku_not_running"}""")
            as kotlinx.serialization.json.JsonObject
        val permissions = listOf("android.permission.CAMERA")
        val result = parseRuntimePermissionGrantResult(response, permissions)

        assertTrue(result.granted.isEmpty())
        assertEquals(permissions.toSet(), result.failed)
        assertEquals("shizuku_not_running", result.error)
    }
}
