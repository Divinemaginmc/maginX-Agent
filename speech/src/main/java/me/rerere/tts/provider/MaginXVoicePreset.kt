package me.rerere.tts.provider

/** Voice presets used by the keyless Magin X Edge/Polly/system speech chain. */
data class MaginXVoicePreset(
    val id: String,
    val label: String,
    val edgeVoice: String,
    val description: String,
    val japaneseVoice: String,
    val pollyVoice: String,
    val rate: String,
    val pitch: String,
) {
    companion object {
        val MaginX = MaginXVoicePreset(
            id = "maginx",
            label = "Magin X · Andrew",
            edgeVoice = "en-US-AndrewNeural",
            description = "Warm, confident, natural",
            japaneseVoice = "ja-JP-KeitaNeural",
            pollyVoice = "Brian",
            rate = "+0%",
            pitch = "+0Hz",
        )
        val ShadowMonarch = MaginXVoicePreset(
            id = "shadow-monarch",
            label = "Shadow Monarch · Christopher",
            edgeVoice = "en-US-ChristopherNeural",
            description = "Deep, cinematic delivery",
            japaneseVoice = "ja-JP-KeitaNeural",
            pollyVoice = "Matthew",
            rate = "-5%",
            pitch = "-12Hz",
        )
        val Bestie = MaginXVoicePreset(
            id = "bestie",
            label = "Bestie · Ava",
            edgeVoice = "en-US-AvaNeural",
            description = "Bright, friendly delivery",
            japaneseVoice = "ja-JP-NanamiNeural",
            pollyVoice = "Joanna",
            rate = "+3%",
            pitch = "+2Hz",
        )
        val BritishGentleman = MaginXVoicePreset(
            id = "british-gentleman",
            label = "British Gentleman · Ryan",
            edgeVoice = "en-GB-RyanNeural",
            description = "Measured British delivery",
            japaneseVoice = "ja-JP-KeitaNeural",
            pollyVoice = "Brian",
            rate = "-2%",
            pitch = "-2Hz",
        )
        val all = listOf(MaginX, ShadowMonarch, Bestie, BritishGentleman)
        fun fromId(id: String): MaginXVoicePreset = all.firstOrNull { it.id == id } ?: MaginX
    }
}
