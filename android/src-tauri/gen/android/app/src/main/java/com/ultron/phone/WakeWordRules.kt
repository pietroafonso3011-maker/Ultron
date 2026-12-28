package com.ultron.phone

data class WakePhrase(val activated: Boolean, val command: String)

/** Recognizer output parser. Supports a wake word alone or wake word + command in one utterance. */
object WakeWordRules {
    fun parse(said: String): WakePhrase {
        val match = Regex("""\\b(ultron|ultra)\\b""", RegexOption.IGNORE_CASE).find(said) ?: return WakePhrase(false, "")
        val rest = said.substring(match.range.last + 1).trim().trimStart(',', '.', '!', '?', ':', ';')
        return WakePhrase(true, rest.take(1000))
    }
}
