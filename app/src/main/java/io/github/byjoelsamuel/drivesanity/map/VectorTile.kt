package io.github.byjoelsamuel.drivesanity.map

/**
 * Reads a map tile in the Mapbox Vector Tile format: a small protobuf file holding layers ("water", "transportation"),
 * each a list of shapes with a few words about them. Only what's needed to draw a road map is read.
 */
object VectorTile {
    enum class Shape { OTHER, POINT, LINE, AREA }

    /** One shape. [parts] are its lines or rings, each x, y, x, y… from 0 to 1 across the tile (a little beyond at the edges). */
    class Feature(val shape: Shape, val tags: Map<String, String>, val parts: List<FloatArray>)

    /** The shapes of each layer in [wanted]. Throws if [bytes] isn't a tile. */
    fun read(bytes: ByteArray, wanted: Set<String>): Map<String, List<Feature>> {
        val out = HashMap<String, List<Feature>>()
        val tile = Reader(bytes, 0, bytes.size)
        while (tile.more()) {
            val field = tile.field()
            if (field.number == 3 && field.wire == 2) {
                val layer = tile.block()
                val name = name(layer.copy())
                if (name in wanted) out[name] = layer(layer)
            } else {
                tile.skip(field.wire)
            }
        }
        return out
    }

    private fun name(r: Reader): String {
        while (r.more()) {
            val f = r.field()
            if (f.number == 1 && f.wire == 2) return r.text()
            r.skip(f.wire)
        }
        return ""
    }

    private fun layer(r: Reader): List<Feature> {
        val raw = ArrayList<Reader>()
        val keys = ArrayList<String>()
        val values = ArrayList<String>()
        var extent = 4096
        while (r.more()) {
            val f = r.field()
            when {
                f.number == 2 && f.wire == 2 -> raw += r.block()
                f.number == 3 && f.wire == 2 -> keys += r.text()
                f.number == 4 && f.wire == 2 -> values += value(r.block())
                f.number == 5 && f.wire == 0 -> extent = r.varint().toInt().coerceAtLeast(1)
                else -> r.skip(f.wire)
            }
        }
        return raw.map { feature(it, keys, values, extent.toFloat()) }
    }

    /** A value as text: words as they are, numbers and yes/no written out. */
    private fun value(r: Reader): String {
        var out = ""
        while (r.more()) {
            val f = r.field()
            when (f.number) {
                1 -> out = r.text()
                4, 5 -> out = r.varint().toString()
                6 -> out = zigzag(r.varint()).toString()
                7 -> out = (r.varint() != 0L).toString()
                else -> r.skip(f.wire)
            }
        }
        return out
    }

    private fun feature(r: Reader, keys: List<String>, values: List<String>, extent: Float): Feature {
        val tags = HashMap<String, String>()
        var shape = Shape.OTHER
        var parts: List<FloatArray> = emptyList()
        while (r.more()) {
            val f = r.field()
            when {
                f.number == 2 && f.wire == 2 -> {
                    val t = r.block()
                    while (t.more()) {
                        val k = t.varint().toInt()
                        val v = t.varint().toInt()
                        tags[keys[k]] = values[v]
                    }
                }
                f.number == 3 && f.wire == 0 -> shape = Shape.entries.getOrElse(r.varint().toInt()) { Shape.OTHER }
                f.number == 4 && f.wire == 2 -> parts = geometry(r.block(), extent)
                else -> r.skip(f.wire)
            }
        }
        return Feature(shape, tags, parts)
    }

    /** Pen movements: "move to" starts a new part, "line to" adds to it, each point given as steps from the last one. */
    private fun geometry(r: Reader, extent: Float): List<FloatArray> {
        val parts = ArrayList<FloatArray>()
        var pen = FloatArray(16)
        var n = 0
        var x = 0L
        var y = 0L
        fun finish() {
            if (n > 0) parts += pen.copyOf(n)
            n = 0
        }
        while (r.more()) {
            val command = r.varint().toInt()
            val op = command and 7
            if (op == 7) continue // close the ring: areas are drawn closed anyway
            repeat(command ushr 3) {
                if (op == 1) finish()
                x += zigzag(r.varint())
                y += zigzag(r.varint())
                if (n + 2 > pen.size) pen = pen.copyOf(pen.size * 2)
                pen[n++] = x / extent
                pen[n++] = y / extent
            }
        }
        finish()
        return parts
    }

    private fun zigzag(v: Long) = (v ushr 1) xor -(v and 1)

    private class Field(val number: Int, val wire: Int)

    /** Walks through protobuf bytes from [at] to [end]. */
    private class Reader(private val b: ByteArray, private var at: Int, private val end: Int) {
        fun more() = at < end

        fun copy() = Reader(b, at, end)

        fun field(): Field {
            val v = varint().toInt()
            return Field(v ushr 3, v and 7)
        }

        fun varint(): Long {
            var out = 0L
            var shift = 0
            while (true) {
                require(at < end && shift < 64) { "not a map tile" }
                val byte = b[at++].toInt()
                out = out or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) return out
                shift += 7
            }
        }

        fun block(): Reader {
            val size = varint()
            require(size in 0..(end - at)) { "not a map tile" }
            val start = at
            at += size.toInt()
            return Reader(b, start, at)
        }

        fun text(): String {
            val t = block()
            return String(b, t.at, t.end - t.at, Charsets.UTF_8)
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> at += 8
                2 -> block()
                5 -> at += 4
                else -> throw IllegalArgumentException("not a map tile")
            }
        }
    }
}
