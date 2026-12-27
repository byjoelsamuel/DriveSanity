package io.github.byjoelsamuel.drivesanity.nav

import io.github.byjoelsamuel.drivesanity.map.LatLon
import java.net.URI
import java.net.URLDecoder

/**
 * A place or directions shared from Google Maps (Share → DriveSanity). The share is a few words and a short link; the
 * link leads to a long one that has the destination's position in it. Only Google's own addresses are ever opened, since
 * any app can send text here.
 */
object SharedPlace {
    /** What a link says about where to go: its position, or only its name. */
    data class Target(val name: String?, val at: LatLon?)

    private const val MAX_HOPS = 6
    private val LINK = Regex("""https://[^\s<>"]+""")
    private val PAIR = Regex("""^\s*(?:loc:)?(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)\s*$""")
    private const val COORD = """(-?\d{1,3}\.\d+)"""

    /** Google writes a stop's position into directions as longitude then latitude, and into a place as latitude then longitude. */
    private val STOP = Regex("""!1d$COORD!2d$COORD""")
    private val PIN = Regex("""!3d$COORD!4d$COORD""")
    private val GOOGLE = Regex("""(?:(?:www|maps|consent)\.)?google\.(?:com|[a-z]{2}|com?\.[a-z]{2})""")

    fun link(text: String): String? = LINK.find(text)?.value?.trimEnd('.', ',', ')')

    /** The words that came with the link: the place's name on the first line, its address after it. */
    fun words(text: String): List<String> = text.replace(LINK, "").lines().map { it.trim() }.filter { it.isNotEmpty() }

    internal fun ours(url: String): Boolean = runCatching {
        val u = URI(url.replace("|", "%7C"))
        val host = u.host?.lowercase().orEmpty()
        u.scheme == "https" && u.userInfo == null && (host == "maps.app.goo.gl" || host == "goo.gl" || GOOGLE.matches(host))
    }.getOrDefault(false)

    /** Follows a Google Maps link until one says where it goes. [next] gives where a link redirects to, or null. */
    fun follow(url: String, next: (String) -> String?): Target? {
        var at = url
        repeat(MAX_HOPS) {
            if (!ours(at)) return null
            target(at)?.let { return it }
            val to = next(at) ?: return null
            at = runCatching { URI(at).resolve(to).toString() }.getOrDefault(to)
        }
        return null
    }

    /** The destination written in a long Google Maps link, or null if this one doesn't say. */
    fun target(url: String): Target? {
        val query = url.substringAfter('?', "").substringBefore('#').split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to decode(it.substringAfter('=')) }
        // In Europe the first stop can be Google's cookie page, with the real link inside it.
        query["continue"]?.let { inner -> return if (ours(inner)) target(inner) else null }

        val path = url.substringBefore('?').substringAfter("/maps/", "")
        val parts = path.split('/').map(::decode)
        if (parts.first() == "dir" && parts.size > 2) {
            val stops = parts.drop(1).takeWhile { !it.startsWith("@") && !it.startsWith("data=") }
            val end = stops.lastOrNull { it.isNotBlank() }
            val at = end?.let(::pair) ?: STOP.findAll(path).lastOrNull()?.let { LatLon(it.groupValues[2].toDouble(), it.groupValues[1].toDouble()) }
            return made(end, at)
        }
        if (parts.first() == "place" && parts.size > 1) {
            val at = pair(parts[1]) ?: PIN.findAll(path).lastOrNull()?.let { LatLon(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
            return made(parts[1], at)
        }
        val said = listOf("destination", "daddr", "query", "q").firstNotNullOfOrNull { query[it]?.takeIf(String::isNotBlank) } ?: return null
        return made(said, pair(said))
    }

    private fun made(name: String?, at: LatLon?): Target? {
        val good = at?.takeIf { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }
        val words = name?.trim()?.takeIf { it.isNotEmpty() && pair(it) == null }
        return if (good == null && words == null) null else Target(words, good)
    }

    private fun pair(s: String): LatLon? = PAIR.find(s)?.let { LatLon(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }

    private fun decode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
}
