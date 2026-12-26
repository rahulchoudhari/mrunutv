package com.mrunutv.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarTitlesTest {
    private var n = 0

    private fun movie(
        title: String,
        language: String? = null,
        category: String = "Movies",
        genre: String? = null,
        rating: Double? = null,
        year: Int? = null,
        type: ContentType = ContentType.MOVIE
    ) = MediaItemUi(
        id = "${type.name}_${++n}", rawId = "$n", title = title, categoryId = category, category = category,
        logoUrl = "http://x/p.jpg", streamUrl = "http://x/$n", type = type,
        rating = rating, year = year, genre = genre, language = language
    )

    private fun titles(list: List<MediaItemUi>) = list.map { it.title }

    @Test fun readsFranchiseNames() {
        fun f(t: String) = SimilarTitles.franchise(t).let { it.root to it.part }
        assertEquals("pushpa" to 2, f("Pushpa 2: The Rule (2024) (Telugu)"))
        assertEquals("pushpa" to 1, f("Pushpa: The Rise (2021)"))
        assertEquals("pushpa" to 2, f("Pushpa 2 The Rule"))
        assertEquals("pushpa" to 1, f("Pushpa- The Rise (2021) (2021)"))
        assertEquals("pushpa" to 1, f("Pushpa: The Rise – Part 1 (2021)"))
        assertEquals("pushpa" to 2, f("Pushpa 2 - The Rule (2024)"))
        assertEquals("spider man" to 1, f("Spider-Man (2002)"))
        assertEquals("kgf" to 2, f("K.G.F: Chapter 2 (2022)"))
        assertEquals("kgf" to 1, f("KGF Chapter 1"))
        assertEquals("rocky" to 3, f("Rocky III"))
        assertEquals("dune" to 1, f("EN - Dune (2021)"))
        assertEquals("1917" to 1, f("1917"))
        assertEquals("300" to 1, f("300 (2006)"))
    }

    @Test fun nextPartComesFirst() {
        val target = movie("Pushpa: The Rise (2021)", "Telugu", year = 2021)
        val pool = listOf(
            movie("Great Film", "Telugu", rating = 8.5, year = 2021),
            movie("Pushpa 3: The Rampage", "Telugu", year = 2028),
            movie("Pushpa 2: The Rule (2024)", "Telugu", rating = 6.0, year = 2024),
            target
        )
        assertEquals(
            listOf("Pushpa 2: The Rule (2024)", "Pushpa 3: The Rampage", "Great Film"),
            titles(SimilarTitles.find(target, pool))
        )
    }

    @Test fun earlierPartsFollowLaterOnes() {
        val target = movie("Rocky II", year = 1979)
        val pool = listOf(movie("Rocky", year = 1976), movie("Rocky III", year = 1982))
        assertEquals(listOf("Rocky III", "Rocky"), titles(SimilarTitles.find(target, pool)))
    }

    @Test fun sameFilmSpelledDifferentlyIsNotSuggested() {
        val target = movie("Pushpa: The Rise (2021)", "Telugu", year = 2021)
        val pool = listOf(
            movie("Pushpa- The Rise – Part 1 (2021)", "Telugu", year = 2021),
            movie("Pushpa 2 - The Rule (2024)", "Telugu", year = 2024),
            movie("Pushpa 2 Reloaded (2024)", "Telugu", year = 2024)
        )
        assertEquals("Pushpa 2 - The Rule (2024)", SimilarTitles.find(target, pool).first().title)
        assertTrue(SimilarTitles.find(target, pool).none { "Rise" in it.title })
    }

    @Test fun sameLanguageBeatsRating() {
        val target = movie("Dada (2026) (Telugu)", "Telugu", year = 2026)
        val pool = listOf(movie("Hindi Hit", "Hindi", rating = 9.5, year = 2026), movie("Telugu Film", "Telugu", rating = 5.0, year = 2010))
        assertEquals("Telugu Film", SimilarTitles.find(target, pool).first().title)
    }

    @Test fun perfectScoresAreNotTrusted() {
        val pool = listOf(movie("Unknown", "English", rating = 10.0), movie("Loved", "English", rating = 8.2))
        assertEquals("Loved", SimilarTitles.find(movie("A", "English"), pool).first().title)
    }

    @Test fun sharedGenreRanksHigher() {
        val target = movie("A", "English", genre = "Horror, Thriller")
        val pool = listOf(movie("Comedy", "English", genre = "Comedy", rating = 8.0), movie("Scary", "English", genre = "Horror / Thriller", rating = 6.0))
        assertEquals("Scary", SimilarTitles.find(target, pool).first().title)
    }

    @Test fun skipsItselfRepeatsAndWatched() {
        val target = movie("Dada (2026) (Telugu)", "Telugu")
        val pool = listOf(
            movie("Dada (2026) [Hindi Dubbed]", "Hindi"),
            movie("Other (Telugu)", "Telugu"), movie("Other (2020) (Telugu) (HD)", "Telugu"),
            movie("Seen It (Telugu)", "Telugu")
        )
        val found = SimilarTitles.find(target, pool, watched = setOf(SimilarTitles.watchedKey(ContentType.MOVIE, "Seen It (2019)")))
        assertEquals(1, found.size)
        assertTrue(found[0].title.startsWith("Other"))
    }

    @Test fun neverMixesInAdultOrOtherTypes() {
        val target = movie("Family Film", "English")
        val pool = listOf(
            movie("Bad", "English", category = "XXX ENGLISH"), movie("Bad 2", "English", category = "FOR ADULTS 18+"),
            movie("A Show", "English", type = ContentType.SERIES), movie("Fine", "English")
        )
        assertEquals(listOf("Fine"), titles(SimilarTitles.find(target, pool)))
    }

    @Test fun nothingInCommonGivesNothing() {
        assertTrue(SimilarTitles.find(movie("A", category = "X"), listOf(movie("B", category = "Y"))).isEmpty())
    }

    @Test fun bigCatalogIsQuick() {
        val target = movie("Pushpa: The Rise", "Telugu", genre = "Action, Drama", year = 2021)
        val pool = (1..60_000).map { movie("Papa Title $it word (2020)", if (it % 3 == 0) "Telugu" else "Hindi", genre = "Action", rating = 7.0, year = 2020) }
        val t = System.nanoTime()
        assertEquals(11, SimilarTitles.find(target, pool).size)
        val ms = (System.nanoTime() - t) / 1_000_000
        println("60k titles: $ms ms")
        assertFalse(ms > 5_000)
    }
}
