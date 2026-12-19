package io.github.byjoelsamuel.drivesanity.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MazdaReadsTest {
    private val trans = MazdaReads.candidates.first { it.id == "trans_temp" }
    private val oil = MazdaReads.candidates.first { it.id == "oil_temp" }

    @Test
    fun `decodes one and two byte temperatures`() {
        assertEquals(50f, trans.value("621E1C5A")!!, 0.01f) // 0x5A - 40
        assertEquals(80f, trans.value("62 1E 1C 05 00")!!, 0.01f) // 0x0500 / 16
        assertEquals(95f, oil.value("6213 1087")!!, 0.01f)
    }

    @Test
    fun `refusals, other replies and silly values are not used`() {
        assertNull(trans.value("7F2231")) // the car said no
        assertNull(trans.value("NO DATA"))
        assertNull(trans.value("6213105A")) // an answer to a different request
        assertNull(trans.value("621E1C010203")) // three bytes: a shape the app doesn't know
        assertNull(trans.value("621E1CFF00")) // 4080 °C
    }

    @Test
    fun `only asks at the car's addresses with advanced reads on, and goes back after`() {
        val sent = mutableListOf<String>()
        val link = object : ObdTransport {
            private var last = ""
            override fun send(text: String) {
                last = text.trim()
                sent += last
            }
            override fun readReply(timeoutMs: Long) = when (last) {
                "221E1C" -> "621E1C5A\r\r>"
                "221310" -> "7F2231\r\r>"
                else -> "OK\r\r>"
            }
            override fun close() {}
        }
        val off = ObdSession(link) { false }
        assertTrue(runCatching { off.mazda(MazdaReads.candidates) }.isFailure)
        assertTrue(sent.isEmpty())

        val on = ObdSession(link) { true }
        val raws = on.mazda(MazdaReads.candidates)
        assertEquals(listOf("ATSH7E1", "221E1C", "ATSH7E0", "221310", "ATSH7DF"), sent)
        val found = MazdaReads.candidates.zip(raws).map { (r, raw) -> MazdaReads.Found(r, r.value(raw), raw) }
        assertTrue(found[0].works)
        assertFalse(found[1].works)
        val lines = MazdaReads.describe(found)
        assertEquals("Transmission fluid (7E1 221E1C): answered, 50 °C", lines[0])
        assertEquals("Engine oil (7E0 221310): 7F2231 (not used)", lines[1])
    }

    @Test
    fun `writes stay blocked even with advanced reads on`() {
        for (bad in listOf("2E1E1C00", "04", "14FFFFFF", "2F1E1C03", "3101FF00", "1003", "1101")) {
            assertFalse(bad, CommandGuard.allowed(bad, advanced = true))
        }
    }
}
