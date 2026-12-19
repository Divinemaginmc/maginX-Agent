package me.rerere.rikkahub.maginid

import java.util.Locale

internal object MaginIdRules {
    fun normalize(value: String) = value.trim().lowercase(Locale.ROOT)
    fun email(value: String): Boolean = value.length <= 256 &&
        Regex("^[^@\\s]{1,64}@[^@\\s]{1,190}\\.[a-z]{2,24}$").matches(normalize(value))
    fun newPassword(value: String): Boolean = value.isNotBlank() &&
        value.codePointCount(0, value.length) >= 12 && value.toByteArray(Charsets.UTF_8).size <= 72
    fun code(value: String) = Regex("[0-9]{6,10}").matches(value)
    fun session(value: String) = Regex("mxs_[0-9a-f]{64}").matches(value)
}
