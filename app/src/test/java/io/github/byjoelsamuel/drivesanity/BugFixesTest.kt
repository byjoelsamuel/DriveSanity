package io.github.byjoelsamuel.drivesanity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.map.Tiles
import io.github.byjoelsamuel.drivesanity.nav.Nav
import io.github.byjoelsamuel.drivesanity.obd.Elm
import io.github.byjoelsamuel.drivesanity.obd.Obd
import io.github.byjoelsamuel.drivesanity.obd.Pid
import java.io.File
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** One test for each fault found going through the code for 1.2.0, so none of them comes back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BugFixesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val day = 24L * 3600 * 1000

    @Test
    fun `the engine's readings are found when the gearbox answers first`() {
        val gearbox = "410098188001"
        val engine = "4100BE3FA813"
        val both = Elm.supported("$gearbox\r$engine\r>", 0)
        assertEquals(both, Elm.supported("$engine\r$gearbox\r>", 0))
        for (pid in listOf(Pid.RPM, Pid.COOLANT, Pid.LOAD, Pid.INTAKE, Pid.THROTTLE)) assertTrue("$pid", pid.code in both)
    }

    @Test
    fun `the dip while the starter turns isn't a low battery`() {
        fun warns(rpm: Float?, volts: Float) = Alerts.active(
            Snapshot(0f, 4f, null, emptyList(), true, false, false, true, rpm = rpm, volts = volts), Units.KMH, null,
        ).any { "BATTERY" in it.text }
        assertFalse("cranking", warns(220f, 10.4f))
        assertTrue("engine off and really flat", warns(0f, 11.2f))
        assertTrue("running but not charging", warns(900f, 12.1f))
        assertFalse("running and charging", warns(900f, 14.1f))
    }

    @Test
    fun `asking for fault codes ends in an answer when the link drops`() {
        Obd.requestReadCodes()
        assertEquals(Obd.CodesState.READING, Obd.codesState)
        Obd.codesNotRead()
        assertEquals(Obd.CodesState.FAILED, Obd.codesState)
        Obd.clearCodes()
        Obd.codesNotRead()
        assertEquals("nobody asked, so nothing failed", Obd.CodesState.NOT_ASKED, Obd.codesState)
    }

    @Test
    fun `clearing the map cache empties it, and its size counts every tile`() {
        val root = File(ctx.cacheDir, "tiles")
        val tile = File(root, "c15/9000/12000.png").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(500)) }
        assertEquals(500L, Tiles.cacheBytes(ctx))
        Tiles.clear(ctx)
        assertFalse(tile.exists())
        assertEquals(0L, Tiles.cacheBytes(ctx))
    }

    @Test
    fun `old tiles are used without signal, refreshed with it, and thrown away after two months`() {
        val now = System.currentTimeMillis()
        val root = File(ctx.cacheDir, "tiles-test").apply { deleteRecursively() }
        val file = File(root, "c15/1/2.png").apply { parentFile!!.mkdirs(); writeText("old"); setLastModified(now - 8 * day) }
        assertEquals("old", String(Tiles.saved(file, now) { throw IOException("no signal") }))
        assertEquals("new", String(Tiles.saved(file, now) { "new".toByteArray() }))
        assertArrayEquals("saved for next time", "new".toByteArray(), file.readBytes())
        assertThrows(IOException::class.java) { Tiles.saved(File(root, "c15/1/3.png"), now) { throw IOException("no signal") } }
        file.setLastModified(now - 61 * day)
        assertEquals(1, Tiles.prune(root, now))
        assertFalse(file.exists())
    }

    @Test
    fun `a recording is on disk as it happens, not only when it stops`() {
        val dir = File(ctx.filesDir, "log-test").apply { deleteRecursively() }
        val log = TripLog.open(dir)
        log.write(null, 10f, null)
        assertEquals("the heading and one row", 2, log.file.readLines().size)
        assertFalse(log.failed)
        // Writing to a file that can't take any more must not throw: this runs inside the sensor callback.
        log.close()
        log.write(null, 11f, null)
        assertTrue(log.failed)
        log.close()
    }

    @Test
    fun `a route that failed is asked for again, less and less often`() {
        assertFalse("nothing has failed", Nav.retryDue(0, 0, 1_000_000))
        assertFalse(Nav.retryDue(1, 0, 20_000))
        assertTrue(Nav.retryDue(1, 0, 31_000))
        assertFalse(Nav.retryDue(3, 0, 100_000))
        assertTrue(Nav.retryDue(3, 0, 121_000))
        assertTrue("never gives up for good", Nav.retryDue(50, 0, 481_000))
    }

    @Test
    fun `seven-segment digits understand a decimal comma`() {
        assertEquals(SevenSegment.split("13.8"), SevenSegment.split("13,8"))
        assertEquals(listOf('1' to false, '3' to true, '8' to false), SevenSegment.split("13,8"))
    }
}
