package com.music.bitchord.data.canvas

import com.music.bitchord.BuildConfig
import com.music.bitchord.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** fanart.tv's artwork for an artist: a transparent title logo and a wide photo. */
data class FanartArt(val logoUrl: String?, val backgroundUrl: String?) {
    companion object {
        /** fanart.tv's logos are all cut to 800×310 (HD) or 400×155. */
        const val LOGO_ASPECT = 800f / 310f
    }
}

/**
 * Prism's second source of artist logos and photos, after Apple Music.
 *
 * fanart.tv keys its music art by MusicBrainz id, so the artist's name is
 * looked up there first, and only an exact name match is trusted — a near
 * miss would put another band's logo on the page. Answers, misses included,
 * are kept for the life of the process. Off without a key (FANART_API_KEY in
 * local.properties).
 */
object FanartArtRepository {
    private const val USER_AGENT = "Prism/1.0 (personal music player)"
    private val cache = ConcurrentHashMap<String, Result<FanartArt?>>()

    val enabled: Boolean get() = BuildConfig.PRISM && BuildConfig.FANART_API_KEY.isNotBlank()

    fun cached(name: String): FanartArt? = cache[key(name)]?.getOrNull()

    suspend fun artFor(name: String): FanartArt? {
        if (!enabled || name.isBlank()) return null
        cache[key(name)]?.let { return it.getOrNull() }
        val found = withContext(Dispatchers.IO) {
            runCatching {
                val mbid = musicBrainzId(name) ?: return@runCatching null
                fanart(mbid)
            }
        }
        // A network failure is retried next time; a clean miss is remembered.
        if (found.isSuccess) cache[key(name)] = found
        return found.getOrNull()
    }

    private fun key(name: String) = name.trim().lowercase()

    private fun musicBrainzId(name: String): String? {
        val query = URLEncoder.encode("artist:\"$name\"", "UTF-8")
        val body = get("https://musicbrainz.org/ws/2/artist/?query=$query&fmt=json&limit=5") ?: return null
        val artists = JSONObject(body).optJSONArray("artists") ?: return null
        val wanted = key(name)
        for (i in 0 until artists.length()) {
            val artist = artists.getJSONObject(i)
            if (artist.optInt("score") < 90) continue
            val names = buildList {
                add(artist.optString("name"))
                artist.optJSONArray("aliases")?.let { aliases ->
                    for (j in 0 until aliases.length()) add(aliases.getJSONObject(j).optString("name"))
                }
            }
            if (names.any { key(it) == wanted }) return artist.optString("id").takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun fanart(mbid: String): FanartArt? {
        val body = get(
            "https://webservice.fanart.tv/v3/music/$mbid?api_key=${BuildConfig.FANART_API_KEY}",
        ) ?: return null
        val json = JSONObject(body)
        val logo = json.optJSONArray("hdmusiclogo").best() ?: json.optJSONArray("musiclogo").best()
        val background = json.optJSONArray("artistbackground").best()
        if (logo == null && background == null) return null
        return FanartArt(logoUrl = logo, backgroundUrl = background)
    }

    /** The most-liked image's url, preferring English or language-free art. */
    private fun JSONArray?.best(): String? {
        if (this == null || length() == 0) return null
        val all = (0 until length()).map { getJSONObject(it) }
        val preferred = all.filter { it.optString("lang").let { lang -> lang.isBlank() || lang == "en" || lang == "00" } }
        return (preferred.ifEmpty { all })
            .maxByOrNull { it.optString("likes").toIntOrNull() ?: 0 }
            ?.optString("url")
            ?.takeIf { it.isNotBlank() }
    }

    private fun get(url: String): String? {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        Http.client.newCall(request).execute().use { response ->
            // Busy (MusicBrainz allows one call a second) is a failure to retry,
            // not an answer to remember.
            if (response.code == 429 || response.code >= 500) error("HTTP ${response.code}")
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }
}
