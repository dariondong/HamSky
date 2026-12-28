package dev.dariondong.hamsky.util

/** Whole-token satellite name match so AO-7 does not match AO-73. */
fun String.mentionedInAi(text: String): Boolean {
    if (isBlank()) return false
    return Regex(
        "(?<![A-Za-z0-9])${Regex.escape(this)}(?![A-Za-z0-9])",
        RegexOption.IGNORE_CASE,
    ).containsMatchIn(text)
}
