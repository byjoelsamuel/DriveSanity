package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.map.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SharedPlaceTest {
    private val dir = "https://www.google.com/maps/dir/40.0,-75.0/Riverside+Park,+Main+St/@40.02,-75.01,13z/data=!4m9!4m8!1m1!4e1!1m5!1m1!1s0x0:0x1!2m2!1d-75.0421!2d40.0512!3e0"

    @Test
    fun splitsAShareIntoItsWordsAndItsLink() {
        val text = "Riverside Park\n1 Main St, Springfield\nhttps://maps.app.goo.gl/AbC123?g_st=ac"
        assertEquals("https://maps.app.goo.gl/AbC123?g_st=ac", SharedPlace.link(text))
        assertEquals(listOf("Riverside Park", "1 Main St, Springfield"), SharedPlace.words(text))
        assertNull(SharedPlace.link("just words"))
    }

    @Test
    fun readsTheEndOfDirectionsAndAPlacesPin() {
        assertEquals(SharedPlace.Target("Riverside Park, Main St", LatLon(40.0512, -75.0421)), SharedPlace.target(dir))
        val place = "https://www.google.com/maps/place/Riverside+Park/@40.05,-75.04,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x1!8m2!3d40.0512!4d-75.0421!16s"
        assertEquals(SharedPlace.Target("Riverside Park", LatLon(40.0512, -75.0421)), SharedPlace.target(place))
        assertEquals(LatLon(40.1, -75.2), SharedPlace.target("https://www.google.com/maps/dir/Home/40.1,-75.2/")!!.at)
        assertEquals(LatLon(40.1, -75.2), SharedPlace.target("https://www.google.com/maps/dir/?api=1&destination=40.1%2C-75.2")!!.at)
        assertEquals(SharedPlace.Target("1 Main St, Springfield", null), SharedPlace.target("https://maps.google.com/maps?q=1+Main+St,+Springfield&ftid=0x0:0x1"))
        assertNull(SharedPlace.target("https://maps.app.goo.gl/AbC123"))
    }

    @Test
    fun followsAShortLinkAndGooglesCookiePage() {
        val hops = mapOf("https://maps.app.goo.gl/AbC123" to dir)
        assertEquals(LatLon(40.0512, -75.0421), SharedPlace.follow("https://maps.app.goo.gl/AbC123") { hops[it] }!!.at)
        val consent = "https://consent.google.com/m?continue=" + java.net.URLEncoder.encode(dir, "UTF-8") + "&gl=DE"
        assertEquals(LatLon(40.0512, -75.0421), SharedPlace.follow("https://maps.app.goo.gl/x") { consent }!!.at)
        assertNull("round and round", SharedPlace.follow("https://maps.app.goo.gl/x") { it })
        assertNull("a dead end", SharedPlace.follow("https://maps.app.goo.gl/x") { null })
    }

    @Test
    fun onlyEverOpensGooglesOwnAddresses() {
        for (ok in listOf("https://maps.app.goo.gl/a", "https://goo.gl/maps/a", "https://www.google.com/maps", "https://maps.google.co.uk/", "https://www.google.de/maps")) assertTrue(ok, SharedPlace.ours(ok))
        for (no in listOf(
            "http://maps.app.goo.gl/a", "https://evil.example/maps/", "https://google.com.evil.example/", "https://notgoogle.com/", "https://www.google.com@evil.example/", "https://192.168.1.1/", "junk",
        )) assertFalse(no, SharedPlace.ours(no))
        val asked = ArrayList<String>()
        assertNull(SharedPlace.follow("https://maps.app.goo.gl/x") { asked += it; "https://evil.example/maps/dir/a/1.0,2.0" })
        assertEquals(listOf("https://maps.app.goo.gl/x"), asked)
    }

    @Test
    fun savedPlacesSurviveAndTheNewestComesFirst() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(Places.Saved(), Places.decode("not json"))
        Places.setHome(ctx, Place("1 Main St, Springfield", LatLon(40.0, -75.0)))
        for (i in 1..10) Places.used(ctx, Place("Place $i", LatLon(40.0 + i, -75.0)))
        Places.used(ctx, Place("Place 5", LatLon(45.0, -75.0)))
        Places.used(ctx, Places.all(ctx).home!!)
        val s = Places.all(ctx)
        assertEquals("Home", s.home!!.name)
        assertEquals(listOf("Place 5", "Place 10", "Place 9", "Place 8", "Place 7", "Place 6", "Place 4", "Place 3"), s.recent.map { it.name })
        assertEquals(s, Places.decode(Places.encode(s)))
        Places.clearRecent(ctx)
        assertEquals(Places.Saved(home = s.home), Places.all(ctx))
    }
}
