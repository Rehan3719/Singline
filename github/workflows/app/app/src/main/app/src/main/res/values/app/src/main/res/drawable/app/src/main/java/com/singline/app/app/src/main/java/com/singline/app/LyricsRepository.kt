package com.singline.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

data class LyricLine(
    val timeMs: Long,
    val text: String
)

sealed interface LyricsResult {
    data class Synced(val lines: List<LyricLine>) : LyricsResult
    data class Plain(val lines: List<String>) : LyricsResult
    data object NotFound : LyricsResult
    data class Error(val message: String) : LyricsResult
}

object LyricsRepository {
    private const val BASE_URL = "https://lrclib.net"
    private const val USER_AGENT = "Singline/1.0 (Android)"
    private val cache = mutableMapOf<String, LyricsResult>()

    private val timestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?]""")

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        forceRefresh: Boolean = false
    ): LyricsResult = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext LyricsResult.NotFound

        val cacheKey = "${cleanArtist.lowercase()}|${cleanTitle.lowercase()}"
        if (!forceRefresh) {
            cache[cacheKey]?.let { return@withContext it }
        }

        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else null

        val result = try {
            // 1. Exact match via /api/get (LRCLIB requires duration within ±2s for exact hits)
            val exact = fetchExact(cleanTitle, cleanArtist, album, durationSec)
            when (exact) {
                is LyricsResult.Synced -> exact
                else -> {
                    // 2. Fallback to /api/search so slightly different durations or editions still match
                    val searched = fetchSearch(cleanTitle, cleanArtist, durationSec)
                    when {
                        searched is LyricsResult.Synced -> searched
                        exact is LyricsResult.Plain -> exact
                        searched is LyricsResult.Plain -> searched
                        else -> LyricsResult.NotFound
                    }
                }
            }
        } catch (e: Exception) {
            LyricsResult.Error(e.message ?: "Network error while contacting LRCLIB")
        }

        if (result !is LyricsResult.Error) {
            cache[cacheKey] = result
        }
        result
    }

    private fun fetchExact(
        title: String,
        artist: String,
        album: String?,
        durationSec: Int?
    ): LyricsResult {
        val params = buildList {
            add("track_name=${encode(title)}")
            add("artist_name=${encode(artist)}")
            if (!album.isNullOrBlank()) add("album_name=${encode(album)}")
            if (durationSec != null) add("duration=$durationSec")
        }.joinToString("&")

        val body = httpGet("$BASE_URL/api/get?$params") ?: return LyricsResult.NotFound
        return parseRecord(JSONObject(body))
    }

    private fun fetchSearch(
        title: String,
        artist: String,
        durationSec: Int?
    ): LyricsResult {
        val params = buildList {
            add("track_name=${encode(title)}")
            if (artist.isNotBlank()) add("artist_name=${encode(artist)}")
        }.joinToString("&")

        val body = httpGet("$BASE_URL/api/search?$params") ?: return LyricsResult.NotFound
        val array = JSONArray(body)
        if (array.length() == 0) return LyricsResult.NotFound

        val candidates = (0 until array.length()).map { array.getJSONObject(it) }

        val bestSynced = candidates
            .filter { !it.optString("syncedLyrics").isNullOrBlank() && it.optString("syncedLyrics") != "null" }
            .minByOrNull { obj ->
                val d = obj.optDouble("duration", -1.0)
                if (durationSec != null && d > 0.0) abs(d - durationSec) else 0.0
            }

        if (bestSynced != null) {
            val parsed = parseRecord(bestSynced)
            if (parsed is LyricsResult.Synced) return parsed
        }

        val bestPlain = candidates
            .firstOrNull { !it.optString("plainLyrics").isNullOrBlank() && it.optString("plainLyrics") != "null" }
        if (bestPlain != null) {
            return parseRecord(bestPlain)
        }

        return LyricsResult.NotFound
    }

    private fun parseRecord(obj: JSONObject): LyricsResult {
        val syncedRaw = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        if (syncedRaw != null) {
            val lines = parseLrc(syncedRaw)
            if (lines.isNotEmpty()) return LyricsResult.Synced(lines)
        }

        val plainRaw = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
        if (plainRaw != null) {
            val lines = plainRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isNotEmpty()) return LyricsResult.Plain(lines)
        }

        return LyricsResult.NotFound
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        for (line in raw.lines()) {
            val matches = timestampRegex.findAll(line).toList()
            if (matches.isEmpty()) continue
            val text = line.replace(timestampRegex, "").trim()
            val display = if (text.isEmpty()) "♪" else text

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> fracRaw.toLong() * 100L
                    2 -> fracRaw.toLong() * 10L
                    else -> fracRaw.take(3).toLong()
                }
                val timeMs = (minutes * 60_000L) + (seconds * 1_000L) + millis
                result.add(LyricLine(timeMs, display))
            }
        }
        return result.sortedBy { it.timeMs }
    }

    private fun httpGet(urlString: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
