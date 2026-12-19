package io.github.byjoelsamuel.drivesanity.obd

/**
 * Manufacturer-specific readings (mode 22) that some Mazdas answer and the standard data doesn't carry. None of these
 * is confirmed on the 2023 Mazda3: they come from what owners of other Mazdas and Ford-built gearboxes have reported.
 * So each is asked once when advanced reads are on, and only the ones the car answers with a sane value are kept and
 * read again. A reply in a shape the app doesn't expect is kept as raw bytes for the car report, not turned into a
 * number.
 *
 * Only reads: CommandGuard lets mode 22 through with advanced reads on, and refuses every write.
 */
object MazdaReads {
    enum class Kind { TEMP_C }

    class Read(
        val id: String,
        val label: String,
        val header: String,
        val request: String,
        val kind: Kind,
        private val decode: (IntArray) -> Float?,
        private val sane: ClosedFloatingPointRange<Float>,
    ) {
        val did: Int get() = request.substring(2).toInt(16)

        /** The value, or null if the reply isn't a positive answer to this request with a believable number in it. */
        fun value(raw: String): Float? {
            val data = data(raw) ?: return null
            return decode(data)?.takeIf { it in sane }
        }

        /** The data bytes after "62 <did>", or null when the car refused (7F) or sent something else. */
        fun data(raw: String): IntArray? {
            val hi = did shr 8
            val lo = did and 0xFF
            for (bytes in Elm.replies(raw)) {
                val answers = bytes.size >= 4 && bytes[0] == 0x62
                if (answers && bytes[1] == hi && bytes[2] == lo) return bytes.copyOfRange(3, bytes.size)
            }
            return null
        }
    }

    /** One or two bytes: one byte is A − 40 °C, two are (A×256 + B) / 16 °C, the form Ford-built gearboxes use. */
    private fun temp(d: IntArray): Float? = when (d.size) {
        1 -> d[0] - 40f
        2 -> (d[0] * 256 + d[1]) / 16f
        else -> null
    }

    val candidates = listOf(
        Read("trans_temp", "Transmission fluid", "7E1", "221E1C", Kind.TEMP_C, ::temp, -40f..150f),
        Read("oil_temp", "Engine oil", "7E0", "221310", Kind.TEMP_C, ::temp, -40f..160f),
    )

    /** What happened when each candidate was first asked: the value, or the raw reply when it didn't make sense. */
    data class Found(val read: Read, val first: Float?, val raw: String) {
        val works get() = first != null
    }

    /** One line per candidate for the car report and Settings. */
    fun describe(found: List<Found>): List<String> = found.map { f ->
        val what = "${f.read.label} (${f.read.header} ${f.read.request})"
        if (f.works) {
            "$what: answered, ${"%.0f".format(f.first)} °C"
        } else {
            "$what: " + Elm.lines(f.raw).joinToString(" ").ifEmpty { "no reply" } + " (not used)"
        }
    }
}
