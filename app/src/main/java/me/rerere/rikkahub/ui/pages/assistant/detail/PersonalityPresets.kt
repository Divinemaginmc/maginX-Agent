package me.rerere.rikkahub.ui.pages.assistant.detail

import me.rerere.rikkahub.data.ai.MaginPersonality

/** Ready-to-use assistant voice starters; users can edit the resulting system prompt. */
internal data class PersonalityPreset(
    val name: String,
    val tagline: String,
    val prompt: String,
)

internal val personalityPresets = MaginPersonality.entries.map { personality ->
    PersonalityPreset(
        name = personality.title,
        tagline = personality.subtitle,
        prompt = personality.systemPrompt(),
    )
}
