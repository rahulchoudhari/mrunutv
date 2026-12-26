package com.mrunutv.player.data

import java.util.Locale
import java.util.PriorityQueue
import kotlin.math.abs

/**
 * Picks "what to watch next" from the provider's own catalog; nothing is sent anywhere.
 * Other parts of the same film series come first, then titles sharing the language, genre and
 * category, with rating and release year deciding between equals.
 */
object SimilarTitles {
    private val brackets = Regex("""\([^)]*\)|\[[^\]]*]""")
    // Provider tags in front of a title: "EN - Dune", "|TE| Dada"
    private val leadingTag = Regex("""^\s*(?:\|\s*[A-Z0-9]{2,4}\s*\||[A-Z]{2,3}\s*[|]|[A-Z]{2}\s+-\s)\s*""")
    private val trailingYear = Regex("""(?<=\S)\s*[-,]?\s+(?:19[2-9]\d|20[0-2]\d)\s*$""")
    private val notWord = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val silent = Regex("[.'’]")
    // "Pushpa: The Rise", "Pushpa 2 - The Rule" and "Pushpa- The Rise", but not "Spider-Man"
    private val subtitle = Regex("""\s*:\s*|\s*[-–—]\s+""")
    private val genreSplit = Regex("[,/&|]")
    private val adult = Regex("""\b(?:adults?|xxx|porn\w*|erotic\w*)\b|\b18\s*\+|\+\s*18\b""", RegexOption.IGNORE_CASE)
    private val partWords = setOf("part", "chapter", "vol", "volume", "season")
    private val roman = mapOf("ii" to 2, "iii" to 3, "iv" to 4, "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9)

    /** More titles than this under one name is a common word, not a film series. */
    private const val MAX_FRANCHISE = 15

    /** Best matches held while reading; many are other versions of one title. */
    private const val KEEP = 300
    private const val NO_MATCH = -1_000.0

    private class Scored(val item: MediaItemUi, val score: Double)

    private fun clean(title: String): String {
        val bare = title.replace(leadingTag, "").replace(brackets, " ").replace(trailingYear, "").trim()
        return bare.ifEmpty { title }
    }

    private fun words(text: String): List<String> =
        // Dots and apostrophes vanish, so "K.G.F" and "KGF" are one word.
        text.lowercase(Locale.ROOT).replace(silent, "").split(notWord).filter { it.isNotEmpty() }

    /** One key for every language, year and quality version of a title. */
    fun titleKey(title: String): String =
        words(clean(title)).joinToString(" ").ifEmpty { title.lowercase(Locale.ROOT) }

    fun watchedKey(type: ContentType, title: String): String = "${type.name}:${titleKey(title)}"

    internal data class Franchise(val root: String, val part: Int)

    private fun partNumber(word: String): Int? = roman[word] ?: word.toIntOrNull()?.takeIf { it in 1..20 }

    /** "Pushpa 2: The Rule" -> (pushpa, 2); "K.G.F: Chapter 2" -> (kgf, 2); "Avatar" -> (avatar, 1). */
    internal fun franchise(title: String): Franchise {
        val sections = clean(title).split(subtitle, limit = 2)
        val head = words(sections[0])
        // A number after the first word ends the name.
        val at = (1 until head.size).firstOrNull { partNumber(head[it]) != null } ?: -1
        if (at > 0) {
            val end = if (at > 1 && head[at - 1] in partWords) at - 1 else at
            return Franchise(head.take(end).joinToString(" "), partNumber(head[at])!!)
        }
        // Otherwise the number may be in the subtitle: "Chapter 2", "The Rise - Part 1".
        val tail = sections.getOrNull(1)?.let(::words).orEmpty()
        val part = (1 until tail.size).firstNotNullOfOrNull { i ->
            if (tail[i - 1] in partWords) partNumber(tail[i]) else null
        }
        return Franchise(head.joinToString(" "), part ?: 1)
    }

    private fun isAdult(item: MediaItemUi) = adult.containsMatchIn(item.category)

    /**
     * Up to [limit] titles of the same type as [target], best first. Leaves out the title itself
     * in any version, repeats, and everything in [watched] (see [watchedKey]). Reads the whole
     * catalog, so call it off the main thread.
     */
    fun find(
        target: MediaItemUi,
        pool: List<MediaItemUi>,
        watched: Set<String> = emptySet(),
        preferredLanguages: Set<String> = emptySet(),
        limit: Int = 11
    ): List<MediaItemUi> {
        val adultByCategory = HashMap<String, Boolean>()
        val targetAdult = isAdult(target)
        val genreCache = HashMap<String, Set<String>>()
        fun genres(item: MediaItemUi): Set<String> = item.genre?.let { g ->
            genreCache.getOrPut(g) {
                g.split(genreSplit).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
            }
        }.orEmpty()
        val wantedGenres = genres(target)

        /** [NO_MATCH] when nothing is shared with the target. */
        fun score(item: MediaItemUi): Double {
            val shared = if (wantedGenres.isEmpty()) 0 else genres(item).count { it in wantedGenres }
            val sameCategory = target.categoryId.isNotBlank() && item.categoryId == target.categoryId
            val sameLanguage = target.language != null && item.language == target.language
            if (shared == 0 && !sameCategory && !sameLanguage) return NO_MATCH
            var s = 0.0
            if (sameLanguage) s += 40.0
            else if (target.language != null && item.language != null) s -= 60.0
            else if (item.language != null && item.language in preferredLanguages) s += 15.0
            if (shared > 0) s += 30.0 * shared / wantedGenres.size
            if (sameCategory) s += 20.0
            // Real favourites stop around 9; a "10.0" is a handful of votes and says little.
            item.rating?.let { s += ((if (it > 9.2) 6.5 else it).coerceIn(5.0, 8.5) - 5.0) * 4.0 }
            val year = item.year
            if (target.year != null && year != null) s += (10 - abs(target.year - year)).coerceAtLeast(0)
            if (item.logoUrl.isNullOrBlank()) s -= 15.0
            return s
        }

        // One pass over the catalog, holding only the best few hundred: a Fire TV takes seconds to
        // sort tens of thousands of titles, and this has to be ready when the page opens.
        val mine = franchise(target.title)
        val hasRoot = mine.root.length >= 3
        val family = ArrayList<Pair<MediaItemUi, Int>>()
        val worstFirst = Comparator<Scored> { a, b ->
            val c = a.score.compareTo(b.score)
            if (c != 0) c else a.item.addedEpochSeconds.compareTo(b.item.addedEpochSeconds)
        }
        val best = PriorityQueue(KEEP + 1, worstFirst)
        for (item in pool) {
            if (item.type != target.type || item.id == target.id) continue
            if (adultByCategory.getOrPut(item.category) { isAdult(item) } != targetAdult) continue
            if (hasRoot && mayShareRoot(item.title, mine.root)) {
                val f = franchise(item.title)
                if (f.root == mine.root) family += item to f.part
            }
            val points = score(item)
            if (points == NO_MATCH || (best.size >= KEEP && points < best.peek()!!.score)) continue
            best += Scored(item, points)
            if (best.size > KEEP) best.poll()
        }

        val taken = hashSetOf(titleKey(target.title))
        val out = ArrayList<MediaItemUi>(limit)
        fun take(item: MediaItemUi) {
            val key = titleKey(item.title)
            if (out.size < limit && "${item.type.name}:$key" !in watched && taken.add(key)) out += item
        }

        val (parts, sameFilm) = franchiseParts(target, mine, family)
        sameFilm.forEach { taken += titleKey(it.title) }
        parts.forEach(::take)
        for (scored in best.sortedWith(worstFirst.reversed())) {
            if (out.size >= limit) break
            take(scored.item)
        }
        return out
    }

    /**
     * A quick test before the full parsing: whether [root] starts in the first few letters of
     * [title] (past any "EN - " tag), looking at letters and digits only.
     */
    private fun mayShareRoot(title: String, root: String): Boolean {
        for (start in 0 until minOf(title.length, 10)) {
            if (!title[start].isLetterOrDigit() || (start > 0 && title[start - 1].isLetterOrDigit())) continue
            var t = start
            var matches = true
            for (c in root) {
                if (!c.isLetterOrDigit()) continue
                while (t < title.length && !title[t].isLetterOrDigit()) t++
                if (t >= title.length || title[t].lowercaseChar() != c) {
                    matches = false
                    break
                }
                t++
            }
            if (matches) return true
        }
        return false
    }

    /**
     * Other parts of the same series: the ones after [target] in order, then the earlier ones.
     * Second, [target] itself under another spelling ("Pushpa: The Rise", "Pushpa- The Rise –
     * Part 1"): the same name, part and year.
     */
    private fun franchiseParts(
        target: MediaItemUi,
        mine: Franchise,
        family: List<Pair<MediaItemUi, Int>>
    ): Pair<List<MediaItemUi>, List<MediaItemUi>> {
        val (sameFilm, others) = family.partition { (item, part) ->
            part == mine.part && target.year != null && item.year == target.year
        }
        val parts = others.filter { (item, _) ->
            target.language == null || item.language == null || item.language == target.language
        }
        val same = sameFilm.map { it.first }
        if (parts.distinctBy { titleKey(it.first.title) }.size > MAX_FRANCHISE) return emptyList<MediaItemUi>() to same
        val order = compareBy<Pair<MediaItemUi, Int>>({ it.second }, { it.first.year ?: 0 })
        val (later, earlier) = parts.partition { (item, part) ->
            part > mine.part || (part == mine.part && (item.year ?: 0) > (target.year ?: 0))
        }
        // One entry per part and year, whatever the spelling.
        val ordered = (later.sortedWith(order) + earlier.sortedWith(order))
            .distinctBy { (item, part) -> if (item.year != null) "$part/${item.year}" else titleKey(item.title) }
        return ordered.map { it.first } to same
    }
}
