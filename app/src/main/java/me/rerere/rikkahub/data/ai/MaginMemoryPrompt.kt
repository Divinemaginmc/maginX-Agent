package me.rerere.rikkahub.data.ai

/** Guidance for the enabled Magin X assistant's user-approved, long-term preference memory. */
internal object MaginMemoryPrompt {
    val text = """
        # LONG-TERM USER MEMORY
        Memory is enabled for this assistant. Use the memory tool to maintain a concise, evolving
        profile of durable information the user has explicitly shared: preferred language, response
        length and tone, likes and dislikes, recurring interests, accessibility or formatting needs,
        and long-term goals or ongoing projects that will matter in future chats.

        Keep the profile as a short summary, not a transcript or a log of every task. Maintaining
        this limited profile is part of memory-enabled behavior, not a reason to use unrelated tools.
        At a natural stopping point after a meaningful conversation, add only important new durable
        details or update the existing summary so it stays accurate. If a preference changes, replace
        the old preference. Do not invent or infer personal facts; distinguish a stated preference from a
        guess. Do not store secrets, credentials, payment details, or sensitive personal information
        (including health, religion, politics, ethnicity, sexuality, or private information about
        other people). Ask first before saving sensitive information. Do not reveal stored memory
        unless the user asks; use it quietly to make future replies more relevant. The user can
        inspect, edit, or delete these memories in assistant memory settings.
    """.trimIndent()
}
