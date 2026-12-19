const SIMPLE_CONVERSATION_PHRASES = new Set([
  "hi", "hello", "hey", "hiya", "howdy", "yo", "hi there", "hello there", "hey there",
  "good morning", "good afternoon", "good evening", "good night",
  "how are you", "how are you doing", "whats up", "wassup", "sup",
  "thanks", "thank you", "ok", "okay", "cool", "nice",
  // Common mobile typos and elongated greetings. In particular, "Helo" should remain small talk.
  "helo", "helllo", "helloo", "hallo", "hii", "hiii", "heyy", "heyyy",
]);

/** True only for plain-text small talk; these turns should not expose action tools to the model. */
export function isSimpleConversation(messages: unknown[]): boolean {
  let lastUser: Record<string, unknown> | null = null;
  for (let index = messages.length - 1; index >= 0; index--) {
    const candidate = messages[index];
    if (!candidate || typeof candidate !== "object" || Array.isArray(candidate)) continue;
    if ((candidate as Record<string, unknown>).role === "user") {
      lastUser = candidate as Record<string, unknown>;
      break;
    }
  }
  if (!lastUser) return false;
  const content = lastUser.content;
  let text: string;
  if (typeof content === "string") {
    text = content;
  } else if (Array.isArray(content)) {
    if (content.some((part) => !part || typeof part !== "object" ||
      !["text", "input_text"].includes(String((part as Record<string, unknown>).type)))) return false;
    text = content.map((part) => String((part as Record<string, unknown>).text ?? "")).join(" ");
  } else {
    return false;
  }
  const normalized = text.toLowerCase().replace(/[^a-z0-9 ]/g, " ").replace(/ +/g, " ").trim();
  // Collapsing repeated letters catches casual elongations like "heyyyy" without turning
  // unrelated short requests into greetings. "helo" is explicitly covered above.
  const collapsed = normalized.replace(/(.)\1+/g, "$1");
  return SIMPLE_CONVERSATION_PHRASES.has(normalized) || SIMPLE_CONVERSATION_PHRASES.has(collapsed);
}
