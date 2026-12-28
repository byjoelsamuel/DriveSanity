package io.github.byjoelsamuel.drivesanity.map

import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reading a map tile, drawing it, and finding it on the server. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class VectorMapTest {
    // A tile written by hand: just enough protobuf to say what the reader has to understand.
    private fun varint(v: Int): ByteArray = ByteArrayOutputStream().also { o ->
        var left = v
        while (left > 0x7F) {
            o.write((left and 0x7F) or 0x80)
            left = left ushr 7
        }
        o.write(left)
    }.toByteArray()

    private fun block(field: Int, body: ByteArray) = varint(field shl 3 or 2) + varint(body.size) + body
    private fun number(field: Int, v: Int) = varint(field shl 3) + varint(v)
    private fun zig(v: Int) = varint((v shl 1) xor (v shr 31))
    private fun pack(vararg parts: ByteArray) = parts.fold(ByteArray(0)) { a, b -> a + b }

    private fun layer(name: String, type: Int, geometry: ByteArray, vararg tags: Pair<String, String>): ByteArray {
        val words = tags.indices.map { varint(it) + varint(it) }.fold(ByteArray(0)) { a, b -> a + b }
        val feature = pack(block(2, words), number(3, type), block(4, geometry))
        val keys = tags.map { block(3, it.first.toByteArray()) }.fold(ByteArray(0)) { a, b -> a + b }
        val values = tags.map { block(4, block(1, it.second.toByteArray())) }.fold(ByteArray(0)) { a, b -> a + b }
        return block(3, pack(block(1, name.toByteArray()), block(2, feature), keys, values, number(5, 4096), number(15, 2)))
    }

    /** From one point to another, both 0 to 4096. */
    private fun line(x0: Int, y0: Int, x1: Int, y1: Int) =
        pack(varint(1 shl 3 or 1), zig(x0), zig(y0), varint(1 shl 3 or 2), zig(x1 - x0), zig(y1 - y0))

    private val street = pack(
        layer("transportation", 2, line(0, 2048, 4096, 2048), "class" to "motorway"),
        layer("transportation_name", 2, line(0, 2048, 4096, 2048), "class" to "primary", "name" to "Oak Avenue"),
        layer("poi", 1, line(0, 0, 1, 1), "class" to "shop"),
    )

    @Test
    fun `a tile is read into shapes with their words, and layers nobody asked for are skipped`() {
        val read = VectorTile.read(street, setOf("transportation"))
        assertEquals(setOf("transportation"), read.keys)
        val road = read.getValue("transportation").single()
        assertEquals(VectorTile.Shape.LINE, road.shape)
        assertEquals("motorway", road.tags["class"])
        assertArrayEquals(floatArrayOf(0f, 0.5f, 1f, 0.5f), road.parts.single(), 1e-6f)
    }

    @Test
    fun `an empty tile is an empty map and rubbish is refused`() {
        assertTrue(VectorTile.read(ByteArray(0), setOf("water")).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { VectorTile.read(byteArrayOf(0x1A, 0x7F, 1, 2), setOf("water")) }
        assertThrows(IllegalArgumentException::class.java) { VectorTile.read("<html>not a tile</html>".toByteArray(), setOf("water")) }
    }

    @Test
    fun `roads are drawn, and zooming past the data draws a piece of it bigger`() {
        val s = TileArt.shapes(street, 14, 100, 200)
        val whole = TileArt.draw(s, 14, 100, 200, 14, 100, 200, 128)
        assertEquals(TileArt.Look.MOTORWAY.color, whole.getPixel(64, 64))
        assertEquals(TileArt.LAND, whole.getPixel(64, 10))
        // Two steps closer: the road runs along the top edge of the third row of pieces.
        assertEquals(TileArt.Look.MOTORWAY.color, TileArt.draw(s, 14, 100, 200, 16, 402, 802, 128).getPixel(64, 1))
        assertEquals(TileArt.LAND, TileArt.draw(s, 14, 100, 200, 16, 402, 800, 128).getPixel(64, 64))
        assertNotEquals(Color.TRANSPARENT, whole.getPixel(0, 0))
    }

    @Test
    fun `a street's name sits half way along it`() {
        val name = TileArt.shapes(street, 14, 100, 200).labels.single()
        assertEquals("Oak Avenue", name.text)
        assertEquals((100 + 0.5) / (1 shl 14), name.x, 1e-9)
        assertEquals((200 + 0.5) / (1 shl 14), name.y, 1e-9)
        assertArrayEquals(floatArrayOf(1f, 1f), TileArt.middle(floatArrayOf(0f, 0f, 1f, 0f, 1f, 2f)).let { floatArrayOf(it[0], it[1] * 2) }, 1e-6f)
    }

    @Test
    fun `tile addresses keep plain digits whatever language the phone is in`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))
            assertEquals("https://x.org/14/4823/6160.pbf", Tiles.address("https://x.org/{z}/{x}/{y}.pbf", 14, 4823, 6160))
        } finally {
            Locale.setDefault(before)
        }
        assertEquals("https://x.org/v1/{z}/{x}/{y}.pbf", Tiles.template("""{"tiles":["https://x.org/v1/{z}/{x}/{y}.pbf"]}"""))
        assertThrows(IllegalArgumentException::class.java) { Tiles.template("""{"tiles":["http://x.org/{z}/{x}/{y}.pbf"]}""") }
    }

    @Test
    fun `the saved map stays under its limit, losing the oldest first`() {
        val root = File.createTempFile("tiles", "").apply { delete(); mkdirs() }
        val now = System.currentTimeMillis()
        val files = (0..3).map { i -> File(root, "$i").apply { writeBytes(ByteArray(100)); setLastModified(now - i * 60_000L) } }
        assertEquals(2, Tiles.prune(root, now, most = 200))
        assertEquals(listOf(true, true, false, false), files.map { it.exists() })
        root.deleteRecursively()
    }

    @Test
    fun `a map point lands where it should when the map is turned`() {
        val f = MapFrame(14, 1000.0, 1000.0, 200f, 100f, 2f, heading = 90f)
        val at = FloatArray(2)
        f.toScreen(1010.0, 1000.0, at) // to the east, which is straight ahead when driving east
        assertArrayEquals(floatArrayOf(200f, 80f), at, 0.01f)
    }
}
