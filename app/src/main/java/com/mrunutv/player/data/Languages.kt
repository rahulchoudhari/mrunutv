package com.mrunutv.player.data

import java.util.Locale

/**
 * Works out a title's language from what IPTV providers put in names: a tag in the title
 * ("Dada (2026) (Telugu)", "[Hindi Dubbed]") first, then the category ("TELUGU | 2026 CAM",
 * "ENGLISH | HINDI DUBBED"). Titles with neither have no language and are never hidden by it.
 */
object Languages {
    /** Languages the app recognises, in the order the Settings list offers them. */
    val KNOWN = listOf(
        "Hindi", "Telugu", "Tamil", "Malayalam", "Kannada", "Marathi", "Bengali", "Punjabi",
        "Gujarati", "Odia", "Urdu", "English", "Arabic", "Turkish", "Korean", "Japanese",
        "Chinese", "Spanish", "French", "German", "Italian", "Portuguese", "Russian", "Persian"
    )

    private val byUpper = KNOWN.associateBy { it.uppercase(Locale.ROOT) }
    private val names = KNOWN.joinToString("|")

    // "(Telugu)", "[Hindi Dubbed]", "( Tamil )"
    private val titleTag = Regex("""[(\[]\s*($names)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    // "HINDI DUBBED": the dubbed language is the one you hear.
    private val dubbed = Regex("""\b($names)\s+DUBBED\b""", RegexOption.IGNORE_CASE)
    private val word = Regex("""\b($names)\b""", RegexOption.IGNORE_CASE)

    private fun canonical(match: String): String? = byUpper[match.uppercase(Locale.ROOT)]

    /** The language a category name points to, or null. */
    fun fromCategory(category: String): String? {
        dubbed.find(category)?.let { return canonical(it.groupValues[1]) }
        return word.find(category)?.let { canonical(it.groupValues[1]) }
    }

    /** The language tagged in a title, or null. */
    fun fromTitle(title: String): String? = titleTag.find(title)?.let { canonical(it.groupValues[1]) }

    /**
     * Remembers each category's language, since thousands of titles share a few hundred
     * categories. One per catalog parse; not thread-safe.
     */
    class Detector {
        private val categoryCache = HashMap<String, String?>()

        fun detect(title: String, category: String): String? =
            fromTitle(title) ?: categoryCache.getOrPut(category) { fromCategory(category) }
    }
}
