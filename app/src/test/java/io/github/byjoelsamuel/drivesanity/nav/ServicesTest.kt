package io.github.byjoelsamuel.drivesanity.nav

import io.github.byjoelsamuel.drivesanity.map.LatLon
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Being a polite guest of the free services, and being able to move off one without an app update. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ServicesTest {
    @After
    fun tearDown() = Services.setForTest(null)

    @Test
    fun `the list in the repo says the same as the app`() {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "services.json") }.first { it.exists() }
        assertEquals(Services.Kind.entries.associateWith { it.address }, Services.parse(file.readText()))
    }

    @Test
    fun `a changed address is used, an empty one switches off, and anything odd is ignored`() {
        Services.setForTest("""{"tiles":"https://maps.example.org/planet/","search":"","route":"http://not-safe.example.org","limits":7,"new":"x"}""")
        assertEquals("https://maps.example.org/planet", Services.url(Services.Kind.TILES))
        assertThrows(Services.Off::class.java) { Services.url(Services.Kind.SEARCH) }
        assertEquals(Services.Kind.ROUTE.address, Services.url(Services.Kind.ROUTE))
        assertEquals(Services.Kind.LIMITS.address, Services.url(Services.Kind.LIMITS))
        Services.setForTest("404: Not Found")
        assertEquals(Services.Kind.SEARCH.address, Services.url(Services.Kind.SEARCH))
    }

    @Test
    fun `a server that has had enough is left alone for as long as it asks`() {
        assertEquals(120_000L, Http.restFor(429, "120"))
        assertEquals("not asked again at once", 10_000L, Http.restFor(503, "0"))
        assertEquals(5 * 60_000L, Http.restFor(429, null))
        assertEquals("turned away", 60 * 60_000L, Http.restFor(403, null))
        assertNull(Http.restFor(200, null))
        assertNull(Http.restFor(404, null))
    }

    @Test
    fun `problems are said in words`() {
        assertEquals("the server is busy", Http.words(Http.Busy()))
        assertEquals("no internet", Http.words(UnknownHostException("nominatim.openstreetmap.org")))
        assertEquals("the server had a problem", Http.words(IOException("HTTP 500")))
        assertEquals("No road route to there", Nav.noRoute(IOException("HTTP 400")))
        assertEquals("No route yet: no internet", Nav.noRoute(UnknownHostException("x")))
    }

    @Test
    fun `speed limits are asked for a square at a time and read back from the phone`() {
        val here = SpeedLimit.squareAt(LatLon(40.7484, -73.9857))
        assertEquals("the same square a kilometre on", here, SpeedLimit.squareAt(LatLon(40.7570, -73.9800)))
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY) // where 1.5 is written 1,5
            assertEquals("40.7395,-74.0005,40.7705,-73.9595", here.box)
            assertEquals("-74.5,41.2,-73.5,40.2", Nav.box(LatLon(40.7484, -73.9857)))
        } finally {
            Locale.setDefault(before)
        }
        val roads = listOf(
            Road(Limit(25, true), listOf(LatLon(40.7, -73.9), LatLon(40.71, -73.91))),
            Road(Limit(100, false), listOf(LatLon(50.0, 8.0), LatLon(50.1, 8.1), LatLon(50.2, 8.2))),
        )
        assertEquals(roads, SpeedLimit.decode(SpeedLimit.encode(roads)))
        assertEquals(emptyList<Road>(), SpeedLimit.decode(SpeedLimit.encode(emptyList())))
    }
}
