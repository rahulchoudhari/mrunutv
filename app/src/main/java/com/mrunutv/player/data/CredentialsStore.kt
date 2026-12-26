package com.mrunutv.player.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class CredentialsStore(context: Context) {
    private val prefs = context.getSharedPreferences("mrunutv_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun load(): XtreamCredentials = XtreamCredentials(
        host = prefs.getString(KEY_HOST, "").orEmpty(),
        username = prefs.getString(KEY_USER, "").orEmpty(),
        password = prefs.getString(KEY_PASS, "").orEmpty(),
        m3uUrl = prefs.getString(KEY_M3U, "").orEmpty(),
        preferTsForLive = prefs.getBoolean(KEY_PREFER_TS, true)
    )

    fun save(creds: XtreamCredentials) {
        prefs.edit()
            .putString(KEY_HOST, creds.host.trim())
            .putString(KEY_USER, creds.username.trim())
            .putString(KEY_PASS, creds.password)
            .putString(KEY_M3U, creds.m3uUrl.trim())
            .putBoolean(KEY_PREFER_TS, creds.preferTsForLive)
            .apply()
    }

    /** Timestamp of the last successful full or foreground catalog sync. */
    fun loadLastSuccessfulSyncMillis(): Long = prefs.getLong(KEY_LAST_SUCCESSFUL_SYNC, 0L)

    fun saveLastSuccessfulSyncMillis(timestampMillis: Long) {
        prefs.edit().putLong(KEY_LAST_SUCCESSFUL_SYNC, timestampMillis).apply()
    }

    fun clearLastSuccessfulSyncMillis() {
        prefs.edit().remove(KEY_LAST_SUCCESSFUL_SYNC).apply()
    }

    fun loadLastSearchQuery(): String = prefs.getString(KEY_LAST_SEARCH, "").orEmpty()

    fun saveLastSearchQuery(query: String) {
        prefs.edit().putString(KEY_LAST_SEARCH, query).apply()
    }

    // Appearance (v22)
    fun loadSkinId(): String = prefs.getString(KEY_SKIN, "royal").orEmpty()
    fun loadAccentId(): String = prefs.getString(KEY_ACCENT, "auto").orEmpty()
    fun loadLargeText(): Boolean = prefs.getBoolean(KEY_LARGE_TEXT, false)

    fun saveAppearance(skinId: String, accentId: String, largeText: Boolean) {
        prefs.edit()
            .putString(KEY_SKIN, skinId)
            .putString(KEY_ACCENT, accentId)
            .putBoolean(KEY_LARGE_TEXT, largeText)
            .apply()
    }

    /** Last searches the user actually used, newest first. */
    fun loadRecentSearches(): List<String> =
        prefs.getString(KEY_RECENT_SEARCHES, "").orEmpty()
            .split("\n")
            .filter { it.isNotBlank() }

    fun pushRecentSearch(query: String): List<String> {
        val q = query.trim()
        if (q.length < 2) return loadRecentSearches()
        val updated = (listOf(q) + loadRecentSearches().filter { !it.equals(q, ignoreCase = true) }).take(8)
        prefs.edit().putString(KEY_RECENT_SEARCHES, updated.joinToString("\n")).apply()
        return updated
    }

    fun clearRecentSearches() {
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    /** Titles that appeared in a catch-up sync, kept as "new" for a few days. */
    fun loadNewItemIds(): Set<String> = loadNewItemMap().keys

    fun markNewItems(ids: List<String>): Set<String> {
        if (ids.isEmpty()) return loadNewItemIds()
        val now = System.currentTimeMillis()
        val map = loadNewItemMap().toMutableMap()
        ids.forEach { map[it] = now }
        val trimmed = map.entries.sortedByDescending { it.value }.take(MAX_NEW_ITEMS)
        prefs.edit().putString(KEY_NEW_ITEMS, trimmed.joinToString("\n") { "${it.key}\t${it.value}" }).apply()
        return trimmed.map { it.key }.toSet()
    }

    fun clearNewItems() {
        prefs.edit().remove(KEY_NEW_ITEMS).apply()
    }

    private fun loadNewItemMap(): Map<String, Long> {
        val cutoff = System.currentTimeMillis() - NEW_ITEM_DAYS * 24L * 60L * 60L * 1000L
        return prefs.getString(KEY_NEW_ITEMS, "").orEmpty()
            .split("\n")
            .mapNotNull { line ->
                val tab = line.lastIndexOf('\t')
                if (tab <= 0) return@mapNotNull null
                val at = line.substring(tab + 1).toLongOrNull() ?: return@mapNotNull null
                if (at < cutoff) null else line.substring(0, tab) to at
            }
            .toMap()
    }

    /** Player picture size (AspectRatioFrameLayout resize mode); 0 = fit. */
    fun loadResizeMode(): Int = prefs.getInt(KEY_RESIZE_MODE, 0)

    fun saveResizeMode(mode: Int) {
        prefs.edit().putInt(KEY_RESIZE_MODE, mode).apply()
    }

    fun loadFavorites(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet()).orEmpty().toSet()

    fun toggleFavorite(itemId: String): Set<String> {
        val updated = loadFavorites().toMutableSet()
        if (!updated.add(itemId)) updated.remove(itemId)
        prefs.edit().putStringSet(KEY_FAVORITES, updated).apply()
        return updated
    }

    fun loadRecents(): List<String> =
        prefs.getString(KEY_RECENTS, "").orEmpty()
            .split("|")
            .filter { it.isNotBlank() }

    fun pushRecent(itemId: String): List<String> {
        val updated = (listOf(itemId) + loadRecents().filter { it != itemId }).take(20)
        prefs.edit().putString(KEY_RECENTS, updated.joinToString("|")).apply()
        return updated
    }

    fun loadContinueWatching(): List<ResumeEntry> {
        val raw = prefs.getString(KEY_CONTINUE_WATCHING, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ResumeEntry>>() {}.type
            val list: List<ResumeEntry> = gson.fromJson(raw, type) ?: emptyList()
            list.filter { it.type != ContentType.LIVE && it.streamUrl.isNotBlank() }
                .sortedByDescending { it.updatedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Saves where [item] stopped. A finished episode is replaced by [next], the episode after it,
     * so the series stays in Continue Watching ready to go on. A stop in the first seconds
     * (a stream that never started, or a quick look) leaves the list as it was.
     */
    fun saveResumeEntry(
        item: MediaItemUi,
        positionMs: Long,
        durationMs: Long,
        next: MediaItemUi? = null
    ): List<ResumeEntry> {
        if (item.type == ContentType.LIVE || item.streamUrl.isBlank()) return loadContinueWatching()
        val current = loadContinueWatching().toMutableList()
        val nearEnd = durationMs > 0L && positionMs > durationMs - 20_000L
        val tooShort = positionMs < 10_000L
        if (tooShort && !nearEnd) return current

        current.removeAll { it.itemId == item.id || (item.seriesId != null && it.seriesId == item.seriesId && it.type == ContentType.SERIES) }

        val upNext = next?.takeIf {
            item.type == ContentType.SERIES && it.type == ContentType.SERIES &&
                it.streamUrl.isNotBlank() && it.seriesId != null && it.seriesId == item.seriesId
        }
        when {
            !nearEnd -> current.add(0, resumeEntryFor(item, positionMs, durationMs))
            upNext != null -> current.add(0, resumeEntryFor(upNext, 0L, 0L))
        }

        val trimmed = current.take(24)
        prefs.edit().putString(KEY_CONTINUE_WATCHING, gson.toJson(trimmed)).apply()
        return trimmed
    }

    /** Finished movies and series ([SimilarTitles.watchedKey]), left out of suggestions. */
    fun loadWatched(): Set<String> =
        prefs.getString(KEY_WATCHED, "").orEmpty().split("\n").filter { it.isNotBlank() }.toSet()

    fun markWatched(type: ContentType, title: String): Set<String> {
        val key = SimilarTitles.watchedKey(type, title)
        val current = loadWatched()
        if (key in current) return current
        val updated = (listOf(key) + current).take(MAX_WATCHED)
        prefs.edit().putString(KEY_WATCHED, updated.joinToString("\n")).apply()
        return updated.toSet()
    }

    /** Languages chosen in Settings > Languages; empty means every language. */
    fun loadLanguages(): Set<String> = prefs.getStringSet(KEY_LANGUAGES, emptySet())?.toSet() ?: emptySet()

    fun saveLanguages(languages: Set<String>) {
        prefs.edit().putStringSet(KEY_LANGUAGES, languages.toSet()).apply()
    }

    /** Takes a title off Continue Watching; for an episode, the whole series goes. */
    fun removeResumeEntry(entry: ResumeEntry): List<ResumeEntry> {
        val remaining = loadContinueWatching().filterNot {
            it.itemId == entry.itemId ||
                (entry.type == ContentType.SERIES && entry.seriesId != null && it.type == ContentType.SERIES && it.seriesId == entry.seriesId)
        }
        prefs.edit().putString(KEY_CONTINUE_WATCHING, gson.toJson(remaining)).apply()
        return remaining
    }

    private fun resumeEntryFor(item: MediaItemUi, positionMs: Long, durationMs: Long): ResumeEntry {
        val subtitle = if (item.type == ContentType.SERIES && item.season != null && item.episodeNum != null) {
            "${item.seriesTitle ?: item.category} • S${item.season}E${item.episodeNum}"
        } else {
            item.category
        }
        return ResumeEntry(
            itemId = item.id,
            title = item.title,
            subtitle = subtitle,
            type = item.type,
            streamUrl = item.streamUrl,
            logoUrl = item.logoUrl,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            updatedAtMs = System.currentTimeMillis(),
            seriesId = item.seriesId,
            seriesTitle = item.seriesTitle,
            season = item.season,
            episodeNum = item.episodeNum
        )
    }

    /**
     * One-time migration from the old position-based ids ("LIVE_123_57") to stable ids
     * ("LIVE_123") so existing favorites, recents and resume points keep working.
     * Episode ids ("ep_...") were already stable and are left untouched.
     */
    fun migrateLegacyItemIds() {
        if (prefs.getBoolean(KEY_ITEM_IDS_MIGRATED, false)) return
        val legacy = Regex("^(LIVE|MOVIE|SERIES)_(.+)_\\d+$")
        fun migrate(id: String): String =
            legacy.matchEntire(id)?.let { "${it.groupValues[1]}_${it.groupValues[2]}" } ?: id

        val favorites = loadFavorites().map(::migrate).toSet()
        val recents = loadRecents().map(::migrate).distinct()
        val resume = loadContinueWatching().map { it.copy(itemId = migrate(it.itemId)) }
            .distinctBy { it.itemId }
        prefs.edit()
            .putStringSet(KEY_FAVORITES, favorites)
            .putString(KEY_RECENTS, recents.joinToString("|"))
            .putString(KEY_CONTINUE_WATCHING, gson.toJson(resume))
            .putBoolean(KEY_ITEM_IDS_MIGRATED, true)
            .apply()
    }

    fun loadResumePosition(itemId: String): Long =
        loadContinueWatching().firstOrNull { it.itemId == itemId }?.positionMs ?: 0L

    companion object {

        private const val KEY_HOST = "xtream_host"
        private const val KEY_USER = "xtream_user"
        private const val KEY_PASS = "xtream_pass"
        private const val KEY_M3U = "m3u_url"
        private const val KEY_PREFER_TS = "prefer_ts"
        private const val KEY_LAST_SEARCH = "last_search_query"
        private const val KEY_LAST_SUCCESSFUL_SYNC = "last_successful_catalog_sync_ms"
        private const val KEY_FAVORITES = "favorite_item_ids"
        private const val KEY_RECENTS = "recent_item_ids"
        private const val KEY_CONTINUE_WATCHING = "continue_watching_v1"
        private const val KEY_WATCHED = "watched_titles_v1"
        private const val KEY_LANGUAGES = "preferred_languages"
        private const val KEY_ITEM_IDS_MIGRATED = "item_ids_stable_v2"
        private const val KEY_SKIN = "ui_skin"
        private const val KEY_ACCENT = "ui_accent"
        private const val KEY_LARGE_TEXT = "ui_large_text"
        private const val KEY_RECENT_SEARCHES = "recent_searches_v1"
        private const val KEY_NEW_ITEMS = "new_item_ids_v1"
        private const val KEY_RESIZE_MODE = "player_resize_mode"
        private const val NEW_ITEM_DAYS = 3L
        private const val MAX_NEW_ITEMS = 2000
        private const val MAX_WATCHED = 1000
    }
}
