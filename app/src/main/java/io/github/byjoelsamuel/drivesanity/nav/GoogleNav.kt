package io.github.byjoelsamuel.drivesanity.nav

import android.app.Notification
import android.os.SystemClock
import android.service.notification.StatusBarNotification

/**
 * The directions Google Maps is giving on the phone, read from the notification it keeps up while it navigates: where
 * it's going, the next turn and how far away that is, and the time, distance and arrival time. It's only the words of
 * that one notification: no screen recording, no Google account and no key. The arrival time is Google's own, so it
 * includes traffic. Google doesn't publish what the notification looks like, so this reads it loosely, and any part it
 * can't make sense of is left out.
 */
object GoogleNav {
    const val PKG = "com.google.android.apps.maps"
    private const val STALE_MS = 3 * 60_000L

    /** What the notification said. Any part may be missing. */
    data class Info(
        val instruction: String,
        /** How far to the next turn, as Google wrote it ("0.3 mi", "250 ft"). */
        val toTurn: String?,
        val eta: String?,
        val timeLeft: String?,
        val distanceLeft: String?,
        val arrow: Arrow,
        /** Where it's going, as Google names it: a place, an address or "Home". */
        val destination: String? = null,
        val seenMs: Long = SystemClock.elapsedRealtime(),
    ) {
        /** "5.2 mi · 12 min · ETA 8:49 PM", with whatever of those there is. */
        val trip: String
            get() = listOfNotNull(distanceLeft, timeLeft, eta?.let { "ETA $it" }).joinToString(" · ")

        val metresLeft: Double? get() = distanceLeft?.let(::metres)
    }

    /** What it's saying now, or null once its notification has gone. */
    @Volatile var info: Info? = null
        private set

    /** The last thing it said, kept (in memory only) after the notification goes: opening this app in the car ends Google's route. */
    @Volatile var last: Info? = null
        private set

    /** When it last said something, and when this route of its began. */
    @Volatile var lastSeenMs = 0L
        private set

    @Volatile var startedMs = 0L
        private set

    /** Whether the person wants Google's route used here. Set from the saved setting. */
    @Volatile var enabled = true

    /** The directions to show now, or null when Google Maps isn't navigating (or hasn't said anything for a while). */
    fun current(nowMs: Long = SystemClock.elapsedRealtime()): Info? =
        info?.takeIf { enabled && nowMs - it.seenMs <= STALE_MS }

    /** Looks through what's on the notification shade for Google Maps' navigation notification. */
    fun refresh(active: Array<StatusBarNotification>?) = saw(
        active
            ?.filter { it.packageName == PKG && it.notification != null }
            ?.sortedByDescending { it.isOngoing }
            ?.firstNotNullOfOrNull { fromNotification(it.notification) },
    )

    /** Takes in the newest reading; null when there's no navigation notification any more. */
    internal fun saw(i: Info?, nowMs: Long = SystemClock.elapsedRealtime()) {
        if (i != null) {
            val before = last
            // A gap, or somewhere else to go, is a new route. One update without the name isn't.
            val elsewhere = before?.destination != null && i.destination != null && i.destination != before.destination
            val fresh = before == null || nowMs - lastSeenMs > STALE_MS || elsewhere
            if (fresh) startedMs = nowMs
            last = if (!fresh && i.destination == null) i.copy(destination = before?.destination) else i
            lastSeenMs = nowMs
        } else if (info != null) {
            lastSeenMs = nowMs // it was still up until just now
        }
        info = if (i == null) null else last
    }

    /** Notification access was switched off. */
    fun clear() {
        info = null
        last = null
        lastSeenMs = 0L
        startedMs = 0L
    }

    /** What a notification says, or null if it isn't directions. */
    fun fromNotification(n: Notification): Info? {
        val e = n.extras ?: return null
        val lines = buildList {
            for (key in listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_INFO_TEXT, Notification.EXTRA_SUMMARY_TEXT)) {
                e.getCharSequence(key)?.toString()?.let { add(it) }
            }
            e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.lines()?.let { addAll(it) }
        }
        return parse(lines)
    }

    private const val NUMBER = """\d+(?:[.,]\d+)?"""
    private val DISTANCE = Regex("""$NUMBER\s?(?:mi|miles?|km|kilomet(?:er|re)s?|ft|feet|foot|m|met(?:er|re)s?|yd|yards?)\b""", RegexOption.IGNORE_CASE)
    private val DURATION = Regex("""(?:\d+\s?(?:h|hr|hrs|hours?)\s?)?\d+\s?(?:min|mins|minutes?)\b|\d+\s?(?:h|hr|hrs|hours?)\b""", RegexOption.IGNORE_CASE)
    private val CLOCK = Regex("""\b\d{1,2}:\d{2}(?:\s?[AaPp]\.?[Mm]\.?)?""")
    private val FILLER = Regex("""(?i)\b(eta|arrive|arriving|arrival|at|by|in|left|remaining|to go)\b""")

    /** Between the parts of a line: a dot, a bar, or a dash with a space either side (a dash inside a name stays). */
    private val BETWEEN = Regex("""\s*[·•|\n]\s*|\s+[-–—]\s+""")

    private fun pieces(line: String) = line.split(BETWEEN).map { it.trim().trim('(', ')', ',', '–', '—').trim() }.filter { it.isNotEmpty() }

    private fun onlyNumbers(piece: String) = piece.replace(CLOCK, "").replace(DURATION, "").replace(DISTANCE, "")
        .replace(FILLER, "").replace(Regex("""[\s().,:/-]"""), "").isEmpty()

    /**
     * Where it's going: the words on the line that ends in the arrival time and nothing else ("Home - 8:49 PM ETA").
     * That's how the notification is known to have looked; when no line does, there's no telling, so null.
     */
    internal fun destinationIn(lines: List<String>): String? = lines.firstNotNullOfOrNull { line ->
        val parts = pieces(line)
        val named = parts.dropLast(1)
        val endsInArrival = parts.lastOrNull()?.let { CLOCK.containsMatchIn(it) && onlyNumbers(it) } == true
        if (!endsInArrival || named.isEmpty() || named.any(::onlyNumbers)) null else named.joinToString(" - ").takeIf { it.length > 1 }
    }

    /** The directions in a few lines of notification text, or null if they don't look like directions. */
    fun parse(rawLines: List<String>): Info? {
        val destination = destinationIn(rawLines)
        // Split "12 min (5.2 mi) · ETA 8:49 PM" into its pieces.
        val pieces = rawLines
            .filter { destination == null || destinationIn(listOf(it)) == null }
            .flatMap(::pieces).distinct()

        var eta: String? = rawLines.firstOrNull { destinationIn(listOf(it)) != null }?.let { CLOCK.findAll(it).last().value.trim() }
        var timeLeft: String? = null
        var distanceLeft: String? = null
        val bareDistances = ArrayList<String>()
        val words = ArrayList<String>()
        for (piece in pieces) {
            val clock = CLOCK.find(piece)
            val dur = DURATION.find(piece)
            val dist = DISTANCE.find(piece)
            val numbers = onlyNumbers(piece)
            when {
                clock != null && numbers -> eta = eta ?: clock.value.trim()
                dur != null && numbers -> {
                    timeLeft = timeLeft ?: dur.value.trim()
                    // "12 min (5.2 mi)" gives the distance left alongside the time left.
                    if (dist != null) distanceLeft = distanceLeft ?: dist.value.trim()
                }
                dist != null && numbers -> bareDistances += dist.value.trim()
                else -> words += piece
            }
        }
        // A bare distance is how far to the next turn; a second one is how far to the end.
        val toTurn = bareDistances.firstOrNull()
        if (distanceLeft == null) distanceLeft = bareDistances.getOrNull(1)
        // The instruction is the wordiest of what's left (a "250 ft" in front of it is split off).
        var instruction = words.maxByOrNull { it.length } ?: return null
        var turnFromText = toTurn
        if (turnFromText == null) {
            DISTANCE.find(instruction)?.takeIf { it.range.first == 0 }?.let { m ->
                turnFromText = m.value.trim()
                instruction = instruction.removeRange(m.range).trim().trimStart('-', '–', ',', ' ').ifEmpty { instruction }
            }
        }
        // Google Maps also posts reviews, timeline and traffic notes; those have no distance, time or arrival.
        if (instruction.length < 3 || listOfNotNull(turnFromText, eta, timeLeft, distanceLeft).isEmpty()) return null
        return Info(instruction, turnFromText, eta, timeLeft, distanceLeft, arrowFor(instruction), destination)
    }

    /** "5.2 mi" in metres. A comma is a decimal point unless exactly three digits follow it ("1,200 ft"). */
    internal fun metres(text: String): Double? {
        val digits = Regex(NUMBER).find(text)?.value ?: return null
        val n = (if (Regex("""\d+,\d{3}""").matches(digits)) digits.replace(",", "") else digits.replace(',', '.')).toDoubleOrNull() ?: return null
        val unit = text.substringAfter(digits).trim().lowercase()
        return when {
            unit.startsWith("mi") -> n * 1609.344
            unit.startsWith("k") -> n * 1000
            unit.startsWith("f") -> n * 0.3048
            unit.startsWith("y") -> n * 0.9144
            unit.startsWith("m") -> n
            else -> null
        }
    }

    /** The picture to draw for an instruction, judged from its words. */
    fun arrowFor(text: String): Arrow {
        val t = text.lowercase()
        return when {
            "u-turn" in t || "u turn" in t -> Arrow.UTURN
            "arrive" in t || "destination" in t -> Arrow.ARRIVE
            "slight left" in t || "bear left" in t || "keep left" in t -> Arrow.SLIGHT_LEFT
            "slight right" in t || "bear right" in t || "keep right" in t -> Arrow.SLIGHT_RIGHT
            "left" in t -> Arrow.LEFT
            "right" in t -> Arrow.RIGHT
            else -> Arrow.STRAIGHT
        }
    }
}
