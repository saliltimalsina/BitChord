package com.music.bitchord.data.canvas

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * miss would put another band's logo on the page.
 *
 * Made to be there before the page is: answers are kept on disk (a miss for a
 * week, a hit for a month), the same artist is never looked up twice at once,
 * and [prefetch] — run for whatever is playing and for artists in search
 * results — also pulls the images into Coil's cache, so opening the page
 * draws them on the first frame. Off without a key (FANART_API_KEY in
 * local.properties).
 */
object FanartArtRepository {
    private const val USER_AGENT = "Prism/1.0 (personal music player)"
    private const val PREFS = "prism_fanart"
    private const val HIT_TTL_MS = 30L * 24 * 60 * 60 * 1000
    private const val MISS_TTL_MS = 7L * 24 * 60 * 60 * 1000

    /** MusicBrainz allows one request a second; anything faster is refused. */
    private const val MB_SPACING_MS = 1100L

    private val memory = ConcurrentHashMap<String, FanartArt>()
    private val misses = ConcurrentHashMap.newKeySet<String>()
    private val inFlight = ConcurrentHashMap<String, Deferred<FanartArt?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mbLock = Mutex()
    private var lastMbCall = 0L
    @Volatile private var prefs: SharedPreferences? = null

    val enabled: Boolean get() = BuildConfig.PRISM && BuildConfig.FANART_API_KEY.isNotBlank()

    /** What is already known for [name], from memory or disk, without waiting. */
    fun cached(context: Context, name: String): FanartArt? {
        if (!enabled) return null
        val key = key(name)
        memory[key]?.let { return it }
        return readDisk(context, key)
    }

    suspend fun artFor(context: Context, name: String): FanartArt? {
        if (!enabled || name.isBlank()) return null
        val key = key(name)
        memory[key]?.let { return it }
        if (key in misses) return null
        readDisk(context, key)?.let { return it }
        if (key in misses) return null
        val job = inFlight.computeIfAbsent(key) {
            scope.async {
                try {
                    lookUp(context, name, key)
                } finally {
                    inFlight.remove(key)
                }
            }
        }
        return job.await()
    }

    /**
     * Looks [name] up and warms the image cache with its logo and photo,
     * without anyone waiting on it.
     */
    fun prefetch(context: Context, name: String) {
        if (!enabled || name.isBlank()) return
        val app = context.applicationContext
        scope.async {
            val art = artFor(app, name) ?: return@async
            val loader = SingletonImageLoader.get(app)
            // The logo at the size the header asks for (its own), so the
            // header's request is a memory hit rather than a fresh decode.
            art.logoUrl?.let { url ->
                loader.enqueue(ImageRequest.Builder(app).data(url).size(coil3.size.Size.ORIGINAL).build())
            }
            art.backgroundUrl?.let { url -> loader.enqueue(ImageRequest.Builder(app).data(url).build()) }
        }
    }

    /** The lead name out of a credit line: "A, B & C feat. D" is A. */
    fun leadArtist(credit: String): String =
        credit.split(LEAD_SPLIT).firstOrNull()?.trim().orEmpty()

    private val LEAD_SPLIT = Regex("""\s*(,|&|\bfeat\.?|\bft\.?|\bx\b|\bwith\b|•)\s*""", RegexOption.IGNORE_CASE)

    private suspend fun lookUp(context: Context, name: String, key: String): FanartArt? {
        // MusicBrainz refuses bursts (503) from a shared connection; a refusal
        // is worth two more tries a moment later rather than a blank header.
        var found: Result<FanartArt?> = Result.failure(IllegalStateException("not tried"))
        for (attempt in 0 until 3) {
            found = runCatching {
                val mbid = musicBrainzId(name) ?: return@runCatching null
                fanart(mbid)
            }
            if (found.isSuccess) break
            delay(1_500L * (attempt + 1))
        }
        // A network failure is tried again next time; a clean answer is kept.
        if (found.isSuccess) {
            val art = found.getOrNull()
            if (art != null) memory[key] = art else misses += key
            writeDisk(context, key, art)
        }
        return found.getOrNull()
    }

    private fun key(name: String) = name.trim().lowercase()

    private fun prefs(context: Context): SharedPreferences =
        prefs ?: context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }

    private fun readDisk(context: Context, key: String): FanartArt? {
        val raw = prefs(context).getString(key, null) ?: return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val age = System.currentTimeMillis() - json.optLong("at")
        val logo = json.optString("logo").takeIf { it.isNotBlank() }
        val bg = json.optString("bg").takeIf { it.isNotBlank() }
        if (logo == null && bg == null) {
            if (age < MISS_TTL_MS) misses += key
            return null
        }
        if (age > HIT_TTL_MS) return null
        return FanartArt(logo, bg).also { memory[key] = it }
    }

    private fun writeDisk(context: Context, key: String, art: FanartArt?) {
        val json = JSONObject()
            .put("at", System.currentTimeMillis())
            .put("logo", art?.logoUrl.orEmpty())
            .put("bg", art?.backgroundUrl.orEmpty())
        prefs(context).edit().putString(key, json.toString()).apply()
    }

    private suspend fun musicBrainzId(name: String): String? {
        val query = URLEncoder.encode("artist:\"$name\"", "UTF-8")
        val body = mbLock.withLock {
            val wait = lastMbCall + MB_SPACING_MS - SystemClock.elapsedRealtime()
            if (wait > 0) delay(wait)
            try {
                get("https://musicbrainz.org/ws/2/artist/?query=$query&fmt=json&limit=5")
            } finally {
                lastMbCall = SystemClock.elapsedRealtime()
            }
        } ?: return null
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
