package io.github.byjoelsamuel.drivesanity.media

import io.github.byjoelsamuel.drivesanity.nav.Http
import io.github.byjoelsamuel.drivesanity.nav.Services
import java.io.IOException
import java.net.URLEncoder
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Time-synced lyrics for the Music screen, from LRCLIB (lrclib.net), an open lyrics database that needs no account or
 * key. Only asked for while lyrics are switched on: the song's title, artist, album and length are sent, nothing else.
 * Each song is asked about once; the last 20 answers are kept for the drive.
 */
object Lyrics {
    data class Line(val atMs: Long, val text: String)

    sealed interface State {
        data object Loading : State

        /** LRCLIB has no timed lyrics for this song. */
        data object None : State

        /** It couldn't be reached (no internet, say). Tried again on the next song, or after a minute. */
        data object Failed : State

        data class Ready(val lines: List<Line>) : State
    }

    private const val RETRY_MS = 60_000L
    private val cache = object : LinkedHashMap<String, State>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, State>?) = size > 20
    }
    private val failedAt = HashMap<String, Long>()

    @Volatile private var busyWith: String? = null

    fun key(np: NowPlaying) = "${np.title}\u0000${np.artist}"

    /** What's known about [np]'s lyrics; starts the lookup if it hasn't been made yet. Cheap to call every frame. */
    fun stateFor(np: NowPlaying, nowMs: Long = System.currentTimeMillis()): State {
        val k = key(np)
        synchronized(cache) {
            val have = cache[k]
            if (have != null && (have != State.Failed || nowMs - (failedAt[k] ?: 0L) < RETRY_MS)) return have
            if (busyWith == k) return State.Loading
            if (busyWith != null) return have ?: State.Loading
            busyWith = k
            cache[k] = State.Loading
        }
        val song = np.copy(art = null, appIcon = null)
        Http.io.execute {
            val result = try {
                fetch(song)
            } catch (_: Exception) {
                State.Failed
            }
            synchronized(cache) {
                cache[k] = result
                if (result == State.Failed) failedAt[k] = System.currentTimeMillis()
                busyWith = null
            }
        }
        return State.Loading
    }

    private fun fetch(np: NowPlaying): State {
        // The exact match first (it needs the album and the length), then a search by title and artist.
        if (np.album.isNotEmpty() && np.durationMs > 0) {
            try {
                val o = JSONObject(String(Http.get(getUrl(np))))
                parse(o.optString("syncedLyrics"))?.let { return State.Ready(it) }
            } catch (e: IOException) {
                if (e.message?.startsWith("HTTP 404") != true) throw e
            }
        }
        val results = JSONArray(String(Http.get(searchUrl(np))))
        return pick(results, np.durationMs)?.let { State.Ready(it) } ?: State.None
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun getUrl(np: NowPlaying) = "${Services.url(Services.Kind.LYRICS)}/get?track_name=${enc(np.title)}&artist_name=${enc(np.artist)}" +
        "&album_name=${enc(np.album)}&duration=${np.durationMs / 1000}"

    fun searchUrl(np: NowPlaying) = "${Services.url(Services.Kind.LYRICS)}/search?track_name=${enc(np.title)}&artist_name=${enc(np.artist)}"

    /** From search results: timed lyrics from the entry whose length is closest to the song's. */
    fun pick(results: JSONArray, durationMs: Long): List<Line>? {
        var best: List<Line>? = null
        var bestGap = Double.MAX_VALUE
        for (i in 0 until results.length()) {
            val o = results.optJSONObject(i) ?: continue
            val lines = parse(o.optString("syncedLyrics")) ?: continue
            val gap = if (durationMs > 0) abs(o.optDouble("duration", 0.0) - durationMs / 1000.0) else 0.0
            if (gap < bestGap) {
                best = lines
                bestGap = gap
            }
        }
        return best
    }

    private val stamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    /**
     * LRC text ("[01:02.50] words", sometimes several times on one line) → lines in time order. A gap in the song
     * shows as a note symbol, and so does the intro when the words start more than 3 seconds in. Null if it has no times.
     */
    fun parse(lrc: String?): List<Line>? {
        if (lrc.isNullOrBlank() || lrc == "null") return null
        val out = ArrayList<Line>()
        for (raw in lrc.lines()) {
            val stamps = stamp.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val words = raw.substring(stamps.last().range.last + 1).trim().ifEmpty { "♪" }
            for (m in stamps) {
                val (min, sec, frac) = m.destructured
                val ms = when (frac.length) { 0 -> 0; 1 -> frac.toInt() * 100; 2 -> frac.toInt() * 10; else -> frac.take(3).toInt() }
                out += Line(min.toLong() * 60_000 + sec.toLong() * 1000 + ms, words)
            }
        }
        if (out.isEmpty()) return null
        out.sortBy { it.atMs }
        if (out.first().atMs > 3000) out.add(0, Line(0, "♪"))
        return out
    }

    /** The line being sung at [positionMs]: the last one that has started. */
    fun indexAt(lines: List<Line>, positionMs: Long): Int {
        var lo = 0
        var hi = lines.size - 1
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (lines[mid].atMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    /** "Song (feat. Someone) - 2014 Remaster" → "Song". */
    fun shortTitle(title: String): String {
        val cut = title.replace(Regex("""\s*[(\[].*?[)\]]"""), "").substringBefore(" - ").trim()
        return cut.ifEmpty { title }
    }

    /** Lets a test put an answer in place. */
    internal fun setForTest(np: NowPlaying, state: State) {
        synchronized(cache) { cache[key(np)] = state }
    }

    internal fun clearForTest() {
        synchronized(cache) {
            cache.clear()
            failedAt.clear()
            busyWith = null
        }
    }
}
