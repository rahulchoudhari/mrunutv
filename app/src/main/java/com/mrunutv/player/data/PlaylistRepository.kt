package com.mrunutv.player.data

import android.content.Context
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.InputStreamReader
import java.net.URLEncoder
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Properties

class PlaylistRepository(context: Context) {
    private val cacheRoot = File(context.filesDir, "xtream_cache").apply { mkdirs() }
    private val okHttpClient = HttpClientProvider.shared

    private fun accountDir(creds: XtreamCredentials): File {
        val safeKey = "${creds.host.trimEnd('/')}_${creds.username}"
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "_")
            .take(48)
            .ifBlank { "default" }
        return File(cacheRoot, safeKey).apply { mkdirs() }
    }

    private fun actionFor(type: ContentType): String = when (type) {
        ContentType.LIVE -> "get_live_streams"
        ContentType.MOVIE -> "get_vod_streams"
        ContentType.SERIES -> "get_series"
    }

    private fun categoryActionFor(type: ContentType): String = when (type) {
        ContentType.LIVE -> "get_live_categories"
        ContentType.MOVIE -> "get_vod_categories"
        ContentType.SERIES -> "get_series_categories"
    }

    private fun cacheFileFor(creds: XtreamCredentials, action: String): File =
        File(accountDir(creds), "${action}.json")

    fun hasCache(creds: XtreamCredentials, type: ContentType): Boolean {
        val f = cacheFileFor(creds, actionFor(type))
        return f.exists() && f.length() > 0L
    }

    fun getLastUpdatedMillis(creds: XtreamCredentials, type: ContentType): Long {
        val f = cacheFileFor(creds, actionFor(type))
        return if (f.exists()) f.lastModified() else 0L
    }

    /** Oldest timestamp among catalogs that already have a usable cache. */
    fun getOldestCachedUpdateMillis(creds: XtreamCredentials): Long? =
        ContentType.values()
            .filter { hasCache(creds, it) }
            .map { getLastUpdatedMillis(creds, it) }
            .filter { it > 0L }
            .minOrNull()

    suspend fun loadCachedOnly(
        creds: XtreamCredentials,
        type: ContentType
    ): Result<List<MediaItemUi>> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheFile = cacheFileFor(creds, actionFor(type))
            if (!cacheFile.exists() || cacheFile.length() == 0L) {
                return@runCatching emptyList()
            }
            val categories = loadCategoriesMap(creds, type, forceRefresh = false)
            streamParse(cacheFile, creds, type, categories)
        }
    }

    suspend fun fetchAccountInfo(creds: XtreamCredentials): Result<AccountInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${creds.host.trimEnd('/')}/player_api.php?username=${enc(creds.username)}&password=${enc(creds.password)}"
                val req = Request.Builder().url(url).header("User-Agent", "MrunuTv/11.0").build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body?.string().orEmpty()
                    val root = JsonParser.parseString(body)
                    if (!root.isJsonObject) error("Invalid account payload")
                    val obj = root.asJsonObject
                    val ui = obj.get("user_info")?.takeIf { it.isJsonObject }?.asJsonObject
                        ?: error("Missing user_info")
                    AccountInfo(
                        username = ui.get("username").asNullableString() ?: creds.username,
                        status = ui.get("status").asNullableString() ?: "Unknown",
                        expDateEpochSeconds = ui.get("exp_date").asNullableString()?.toLongOrNull(),
                        activeCons = ui.get("active_cons").asNullableString() ?: "0",
                        maxCons = ui.get("max_connections").asNullableString() ?: "1"
                    )
                }
            }
        }

    suspend fun loadSection(
        creds: XtreamCredentials,
        type: ContentType,
        forceRefresh: Boolean = false
    ): Result<List<MediaItemUi>> = withContext(Dispatchers.IO) {
        runCatching {
            val categories = loadCategoriesMap(creds, type, forceRefresh)
            val action = actionFor(type)
            val cacheFile = cacheFileFor(creds, action)
            if (forceRefresh || !cacheFile.exists() || cacheFile.length() == 0L) {
                downloadAtomically(creds, action, cacheFile)
            }
            streamParse(cacheFile, creds, type, categories)
        }
    }

    /** Returns every provider category in provider order, including empty categories. */
    suspend fun loadCategories(
        creds: XtreamCredentials,
        type: ContentType,
        forceRefresh: Boolean = false,
        items: List<MediaItemUi> = emptyList()
    ): Result<List<CategoryUi>> = withContext(Dispatchers.IO) {
        runCatching {
            val action = categoryActionFor(type)
            val file = cacheFileFor(creds, action)
            if (forceRefresh || !file.exists() || file.length() == 0L) {
                downloadAtomically(creds, action, file)
            }
            val counts = items.groupingBy { it.categoryId }.eachCount()
            val result = mutableListOf<CategoryUi>()
            file.inputStream().use { fis ->
                JsonReader(InputStreamReader(fis, Charsets.UTF_8)).use { reader ->
                    if (reader.peek() != JsonToken.BEGIN_ARRAY) error("Invalid category response")
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var id = ""
                        var name = ""
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "category_id" -> id = reader.nextStringSafe()
                                "category_name" -> name = reader.nextStringSafe()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        if (id.isNotBlank() && name.isNotBlank()) {
                            result.add(CategoryUi(id, name, counts[id] ?: 0))
                        }
                    }
                    reader.endArray()
                }
            }
            result
        }
    }

    private fun loadCategoriesMap(
        creds: XtreamCredentials,
        type: ContentType,
        forceRefresh: Boolean
    ): Map<String, String> {
        val action = categoryActionFor(type)
        val cacheFile = cacheFileFor(creds, action)
        return try {
            if (forceRefresh || !cacheFile.exists() || cacheFile.length() == 0L) {
                downloadAtomically(creds, action, cacheFile)
            }
            val map = mutableMapOf<String, String>()
            cacheFile.inputStream().use { fis ->
                JsonReader(InputStreamReader(fis, Charsets.UTF_8)).use { reader ->
                    if (reader.peek() != JsonToken.BEGIN_ARRAY) return emptyMap()
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var id = ""
                        var name = ""
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "category_id" -> id = reader.nextStringSafe()
                                "category_name" -> name = reader.nextStringSafe()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        if (id.isNotBlank() && name.isNotBlank()) map[id] = name
                    }
                    reader.endArray()
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun downloadAtomically(creds: XtreamCredentials, action: String, target: File) {
        fetchIfChanged(creds, action, target)
    }

    private fun metaFileFor(target: File) = File(target.parentFile, "${target.name}.meta")

    private fun readMeta(target: File): Properties {
        val props = Properties()
        val f = metaFileFor(target)
        if (f.exists()) runCatching { f.inputStream().use { props.load(it) } }
        return props
    }

    private fun writeMeta(target: File, props: Properties) {
        runCatching { metaFileFor(target).outputStream().use { props.store(it, null) } }
    }

    /**
     * Catch-up download. The Xtream API has no "changes since" call, so the best a client can do:
     * 1. Send If-None-Match / If-Modified-Since from the last sync. A panel that supports them
     *    answers 304 and nothing is downloaded.
     * 2. Otherwise download (OkHttp asks for gzip) and compare a SHA-256 of the body with the
     *    last sync. If it is identical, the cached file and the lists in memory are kept as is.
     * Either way the cache file's timestamp is refreshed, so "Synced ..." and the 12-hour
     * schedule count from this check.
     */
    private fun fetchIfChanged(creds: XtreamCredentials, action: String, target: File): FetchOutcome {
        val url = "${creds.host.trimEnd('/')}/player_api.php?username=${enc(creds.username)}&password=${enc(creds.password)}&action=$action"
        val haveCache = target.exists() && target.length() > 0L
        val oldMeta = if (haveCache) readMeta(target) else Properties()
        val builder = Request.Builder().url(url).header("User-Agent", "MrunuTv/11.0")
        if (haveCache) {
            oldMeta.getProperty(META_ETAG)?.let { builder.header("If-None-Match", it) }
            oldMeta.getProperty(META_LAST_MODIFIED)?.let { builder.header("If-Modified-Since", it) }
        }
        return okHttpClient.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 304 && haveCache) {
                target.setLastModified(System.currentTimeMillis())
                return FetchOutcome.NOT_MODIFIED
            }
            if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.message}")
            val body = resp.body ?: error("Empty response")
            val parent = target.parentFile ?: error("Missing cache directory")
            parent.mkdirs()
            val tmpFile = File(parent, "${target.name}.tmp")
            val digest = MessageDigest.getInstance("SHA-256")
            DigestInputStream(body.byteStream(), digest).use { input ->
                tmpFile.outputStream().use { out -> input.copyTo(out) }
            }
            if (!tmpFile.exists() || tmpFile.length() == 0L) {
                tmpFile.delete()
                error("Downloaded empty payload for $action")
            }
            val sha = digest.digest().joinToString("") { b -> "%02x".format(b) }
            val newMeta = Properties().apply {
                setProperty(META_SHA256, sha)
                resp.header("ETag")?.let { setProperty(META_ETAG, it) }
                resp.header("Last-Modified")?.let { setProperty(META_LAST_MODIFIED, it) }
            }
            if (haveCache && sha == oldMeta.getProperty(META_SHA256)) {
                tmpFile.delete()
                target.setLastModified(System.currentTimeMillis())
                writeMeta(target, newMeta)
                return FetchOutcome.SAME_CONTENT
            }
            if (target.exists() && !target.delete()) {
                val backup = File(parent, "${target.name}.old")
                if (backup.exists()) backup.delete()
                target.renameTo(backup)
                if (!tmpFile.renameTo(target)) {
                    tmpFile.copyTo(target, overwrite = true)
                    tmpFile.delete()
                }
                backup.delete()
            } else if (!tmpFile.renameTo(target)) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }
            writeMeta(target, newMeta)
            FetchOutcome.DOWNLOADED
        }
    }

    /** Identifies the cached catalog contents, so an unchanged file isn't parsed again. */
    fun cacheFingerprint(creds: XtreamCredentials, type: ContentType): String? {
        val f = cacheFileFor(creds, actionFor(type))
        if (!f.exists() || f.length() == 0L) return null
        return readMeta(f).getProperty(META_SHA256) ?: "len:${f.length()}"
    }

    /** Background refresh: brings the cached files up to date without parsing them. */
    suspend fun refreshSection(creds: XtreamCredentials, type: ContentType): Result<FetchOutcome> =
        withContext(Dispatchers.IO) {
            runCatching {
                val catFile = cacheFileFor(creds, categoryActionFor(type))
                runCatching { fetchIfChanged(creds, categoryActionFor(type), catFile) }
                fetchIfChanged(creds, actionFor(type), cacheFileFor(creds, actionFor(type)))
            }
        }

    /**
     * On-demand sync that catches up instead of starting over: when the provider's catalog is
     * unchanged the current list is returned as is; otherwise the new list is compared with
     * the old one by item id to report what was added and removed.
     */
    suspend fun syncSection(
        creds: XtreamCredentials,
        type: ContentType,
        previous: List<MediaItemUi>
    ): Result<SectionSync> = withContext(Dispatchers.IO) {
        runCatching {
            val catAction = categoryActionFor(type)
            val catOutcome = runCatching { fetchIfChanged(creds, catAction, cacheFileFor(creds, catAction)) }
                .getOrDefault(FetchOutcome.NOT_MODIFIED)
            val action = actionFor(type)
            val cacheFile = cacheFileFor(creds, action)
            val listOutcome = fetchIfChanged(creds, action, cacheFile)
            if (previous.isNotEmpty() && listOutcome != FetchOutcome.DOWNLOADED && catOutcome != FetchOutcome.DOWNLOADED) {
                return@runCatching SectionSync(previous, listOutcome, emptyList(), 0)
            }
            val categories = loadCategoriesMap(creds, type, forceRefresh = false)
            val items = streamParse(cacheFile, creds, type, categories)
            val oldIds = previous.mapTo(HashSet()) { it.id }
            val newIds = items.mapTo(HashSet()) { it.id }
            val added = if (previous.isEmpty()) emptyList() else items.filter { it.id !in oldIds }.map { it.id }
            val removed = previous.count { it.id !in newIds }
            SectionSync(items, listOutcome, added, removed)
        }
    }

    /** Movie details for the detail page (get_vod_info). */
    suspend fun loadVodInfo(
        creds: XtreamCredentials,
        vodId: String
    ): Result<MediaDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${creds.host.trimEnd('/')}/player_api.php?username=${enc(creds.username)}&password=${enc(creds.password)}&action=get_vod_info&vod_id=${enc(vodId)}"
            val req = Request.Builder().url(url).header("User-Agent", "MrunuTv/11.0").build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.message}")
                val root = JsonParser.parseString(resp.body?.string().orEmpty())
                val info = root.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("info")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?: error("No movie information")
                parseDetails(info)
            }
        }
    }

    private fun parseDetails(info: JsonObject): MediaDetails {
        fun str(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
            info.get(key).asNullableString()?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
        }
        val backdrop = info.get("backdrop_path")?.let { el ->
            if (el.isJsonArray) el.asJsonArray.firstOrNull()?.asNullableString() else el.asNullableString()
        }?.takeIf { it.startsWith("http", ignoreCase = true) }
        return MediaDetails(
            plot = str("plot", "description"),
            genre = str("genre"),
            releaseDate = str("releasedate", "releaseDate", "release_date", "year"),
            rating = str("rating"),
            cast = str("cast", "actors"),
            director = str("director"),
            duration = str("duration"),
            backdropUrl = backdrop,
            posterUrl = str("movie_image", "cover_big", "cover")
        )
    }

    /** Series details and all episodes (get_series_info), read in one streaming pass. */
    suspend fun loadSeriesInfo(
        creds: XtreamCredentials,
        seriesId: String,
        seriesCover: String?
    ): Result<SeriesInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${creds.host.trimEnd('/')}/player_api.php?username=${enc(creds.username)}&password=${enc(creds.password)}&action=get_series_info&series_id=${enc(seriesId)}"
            val req = Request.Builder().url(url).header("User-Agent", "MrunuTv/11.0").build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.message}")
                val body = resp.body ?: error("Empty series info response")
                val episodes = mutableListOf<SeriesEpisodeUi>()
                var details: MediaDetails? = null
                val base = creds.host.trimEnd('/')

                JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    if (reader.peek() != JsonToken.BEGIN_OBJECT) return@use
                    reader.beginObject()
                    while (reader.hasNext()) {
                        val field = reader.nextName()
                        if (field == "info" && reader.peek() == JsonToken.BEGIN_OBJECT) {
                            val infoEl = JsonParser.parseReader(reader)
                            if (infoEl.isJsonObject) {
                                details = runCatching { parseDetails(infoEl.asJsonObject) }.getOrNull()
                            }
                        } else if (field == "episodes" && reader.peek() == JsonToken.BEGIN_OBJECT) {
                            reader.beginObject()
                            while (reader.hasNext()) {
                                val seasonNum = reader.nextName().toIntOrNull() ?: 1
                                if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        parseEpisodeObject(reader, seasonNum, base, creds, seriesCover)?.let {
                                            episodes.add(it)
                                        }
                                    }
                                    reader.endArray()
                                } else {
                                    reader.skipValue()
                                }
                            }
                            reader.endObject()
                        } else {
                            reader.skipValue()
                        }
                    }
                    reader.endObject()
                }
                SeriesInfo(
                    details = details,
                    episodes = episodes.sortedWith(compareBy<SeriesEpisodeUi> { it.season }.thenBy { it.episodeNum })
                )
            }
        }
    }

    private fun parseEpisodeObject(
        reader: JsonReader,
        seasonNum: Int,
        base: String,
        creds: XtreamCredentials,
        seriesCover: String?
    ): SeriesEpisodeUi? {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            return null
        }
        var epId = ""
        var epNum = 0
        var title = ""
        var ext = "mp4"
        var cover: String? = seriesCover

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> epId = reader.nextStringSafe()
                "episode_num" -> epNum = reader.nextStringSafe().toIntOrNull() ?: 0
                "title" -> title = reader.nextStringSafe()
                "container_extension" -> ext = reader.nextStringSafe().ifBlank { "mp4" }
                "info" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            if (reader.nextName() == "movie_image") {
                                val img = reader.nextStringSafe()
                                if (img.isNotBlank()) cover = img
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (epId.isBlank()) return null
        val streamUrl = "$base/series/${creds.username}/${creds.password}/$epId.$ext"
        val cleanTitle = title.ifBlank { "Episode $epNum" }
        return SeriesEpisodeUi(
            id = "ep_${seasonNum}_${epId}",
            season = seasonNum,
            episodeNum = epNum,
            title = cleanTitle,
            streamUrl = streamUrl,
            coverUrl = cover
        )
    }

    private fun streamParse(
        file: File,
        creds: XtreamCredentials,
        type: ContentType,
        categories: Map<String, String>
    ): List<MediaItemUi> {
        val results = mutableListOf<MediaItemUi>()
        val base = creds.host.trimEnd('/')
        val primaryLiveExt = if (creds.preferTsForLive) "ts" else "m3u8"
        val fallbackLiveExt = if (creds.preferTsForLive) "m3u8" else "ts"

        file.inputStream().use { fis ->
            JsonReader(InputStreamReader(fis, Charsets.UTF_8)).use { reader ->
                if (reader.peek() != JsonToken.BEGIN_ARRAY) return results
                reader.beginArray()
                // Item ids must stay the same across catalog refreshes: favorites, recents and
                // resume positions are stored by id. The old id included the item's position in
                // the provider response, so any added/removed item shifted every later id.
                val usedIds = HashSet<String>()
                val languages = Languages.Detector()
                while (reader.hasNext()) {
                    var streamId = ""
                    var name = ""
                    var icon: String? = null
                    var catId = ""
                    var ext = "mp4"
                    var added = 0L
                    var rating: Double? = null
                    var rating5: Double? = null
                    var year: Int? = null
                    var genre: String? = null

                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "stream_id", "series_id" -> streamId = reader.nextStringSafe()
                            "name" -> name = reader.nextStringSafe()
                            "stream_icon", "cover" -> icon = reader.nextStringSafe().ifBlank { null }
                            "category_id" -> catId = reader.nextStringSafe()
                            "container_extension" -> ext = reader.nextStringSafe().ifBlank { "mp4" }
                            "added", "last_modified" -> {
                                val v = reader.nextStringSafe().toLongOrNull() ?: 0L
                                if (v > added) added = v
                            }
                            "rating" -> rating = reader.nextStringSafe().toDoubleOrNull()?.takeIf { it > 0.0 }
                            "rating_5based" -> rating5 = reader.nextStringSafe().toDoubleOrNull()?.takeIf { it > 0.0 }
                            "year" -> year = reader.nextStringSafe().take(4).toIntOrNull() ?: year
                            "releaseDate", "release_date", "releasedate" -> {
                                val y = reader.nextStringSafe().take(4).toIntOrNull()
                                if (year == null) year = y
                            }
                            "genre" -> genre = reader.nextStringSafe().trim().ifBlank { null }
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()

                    if (name.isNotBlank() && streamId.isNotBlank()) {
                        val url = when (type) {
                            ContentType.LIVE -> "$base/live/${creds.username}/${creds.password}/$streamId.$primaryLiveExt"
                            ContentType.MOVIE -> "$base/movie/${creds.username}/${creds.password}/$streamId.$ext"
                            ContentType.SERIES -> ""
                        }
                        val fallback = when (type) {
                            ContentType.LIVE -> "$base/live/${creds.username}/${creds.password}/$streamId.$fallbackLiveExt"
                            else -> null
                        }
                        val resolvedCategory = categories[catId] ?: catId.ifBlank { type.name }
                        var stableId = "${type.name}_$streamId"
                        if (!usedIds.add(stableId)) {
                            // Same stream listed in several categories: still needs a unique list key.
                            stableId = "${type.name}_$streamId~c$catId"
                            var n = 2
                            while (!usedIds.add(stableId)) {
                                stableId = "${type.name}_$streamId~c$catId~$n"
                                n++
                            }
                        }
                        results.add(
                            MediaItemUi(
                                id = stableId,
                                rawId = streamId,
                                title = name,
                                categoryId = catId,
                                category = resolvedCategory,
                                logoUrl = icon,
                                streamUrl = url,
                                fallbackUrl = fallback,
                                type = type,
                                containerExtension = ext,
                                addedEpochSeconds = added,
                                rating = (rating ?: rating5?.times(2.0))?.coerceAtMost(10.0),
                                year = (year ?: yearFromTitle(name))?.takeIf { it in 1900..2100 },
                                genre = genre,
                                language = languages.detect(name, resolvedCategory)
                            )
                        )
                    }
                }
                reader.endArray()
            }
        }
        return results
    }

    /** Many providers put the year in the title, e.g. "Dune: Part Two (2024)". */
    private fun yearFromTitle(title: String): Int? =
        YEAR_IN_TITLE.findAll(title).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()

    private fun JsonElement?.asNullableString(): String? {
        if (this == null || this.isJsonNull) return null
        return try {
            if (this.isJsonPrimitive) this.asString else null
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonReader.nextStringSafe(): String = try {
        when (peek()) {
            JsonToken.STRING, JsonToken.NUMBER -> nextString()
            JsonToken.NULL -> { nextNull(); "" }
            else -> { skipValue(); "" }
        }
    } catch (_: Exception) {
        try { skipValue() } catch (_: Exception) {}
        ""
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private companion object {
        const val META_SHA256 = "sha256"
        const val META_ETAG = "etag"
        const val META_LAST_MODIFIED = "lastModified"
        val YEAR_IN_TITLE = Regex("[(\\[]((?:19|20)\\d{2})[)\\]]")
    }
}
