package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import io.github.byjoelsamuel.drivesanity.obd.Dtc
import io.github.byjoelsamuel.drivesanity.obd.Obd
import io.github.byjoelsamuel.drivesanity.obd.Pid
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The OBD2 screen: the check-engine lamp and fault codes, live engine readings, and facts about
 * the car and the adapter. Meant for parked or slow moments, so it's text-heavy.
 */
class DiagPainter(context: Context) {
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = numbers }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun label(size: Float, color: Int = Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = labels
        text.letterSpacing = 0.06f
        text.textSize = size
        text.color = color
        text.textAlign = align
    }

    private fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers
        text.letterSpacing = 0f
        text.textSize = size
        text.color = color
        text.textAlign = align
    }

    private var g = CarKit.Grid(RectF(0f, 0f, 800f, 480f))

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units) {
        fill.color = Colors.BG
        c.drawRect(r, fill)
        g = CarKit.Grid(r)
        val inner = g.inner
        val headH = g.minText * 1.5f
        header(c, RectF(inner.left, inner.top, inner.right, inner.top + headH))
        val body = RectF(inner.left, inner.top + headH + g.gap, inner.right, inner.bottom)
        // Three platters: fault codes, live readings, the car and the adapter.
        if (g.pane == CarKit.Pane.SPLIT) {
            // No room for the car and the adapter's details beside other cards; the full screen and the phone have them.
            val top = body.height() * 0.38f
            faults(c, section(c, RectF(body.left, body.top, body.right, body.top + top), "FAULT CODES"))
            liveData(c, section(c, RectF(body.left, body.top + top + g.gap, body.right, body.bottom), "LIVE DATA"), units)
        } else if (g.pane != CarKit.Pane.TALL) {
            val w = body.width() - 2 * g.gap
            val narrow = g.pane == CarKit.Pane.NORMAL
            val w1 = w * if (narrow) 0.29f else 0.38f
            val w2 = w * if (narrow) 0.34f else 0.31f
            val x2 = body.left + w1 + g.gap
            val x3 = x2 + w2 + g.gap
            faults(c, section(c, RectF(body.left, body.top, body.left + w1, body.bottom), "FAULT CODES"))
            liveData(c, section(c, RectF(x2, body.top, x2 + w2, body.bottom), "LIVE DATA"), units)
            carInfo(c, section(c, RectF(x3, body.top, body.right, body.bottom), "CAR"), s, units)
        } else {
            val third = (body.height() - 2 * g.gap) / 3f
            fun band(i: Int) = RectF(body.left, body.top + i * (third + g.gap), body.right, body.top + i * (third + g.gap) + third)
            faults(c, section(c, band(0), "FAULT CODES"))
            liveData(c, section(c, band(1), "LIVE DATA"), units)
            carInfo(c, section(c, band(2), "CAR"), s, units)
        }
    }

    private fun header(c: Canvas, b: RectF) {
        val h = b.height()
        number(h * 0.82f)
        c.drawText("OBD2", b.left, b.bottom - h * 0.14f, text)
        val live = Obd.status.link == Obd.Link.LIVE
        label(g.minText * 1.1f, if (live) Colors.GOOD else Colors.SAND, Paint.Align.RIGHT)
        c.drawText(if (live) "● ${Obd.status.detail}" else Obd.describe(), b.right, b.bottom - h * 0.2f, text)
    }

    /** A platter with a caption at its top; returns the space under the caption. */
    private fun section(c: Canvas, b: RectF, name: String): RectF {
        val box = CarKit.platter(c, b, g, fill)
        val size = g.minText
        label(size)
        c.drawText(name, box.left, box.top + size * 0.9f, text)
        return RectF(box.left, box.top + size * 1.7f, box.right, box.bottom)
    }

    // ---- fault codes ----

    private fun faults(c: Canvas, b: RectF) {
        val top = b.top
        val rowH = b.height() / 5.5f
        val report = Obd.dtcReport
        val demo = io.github.byjoelsamuel.drivesanity.demo.Demo.active
        if (Obd.status.link != Obd.Link.LIVE && !demo) {
            note(c, b, top, "Connect the adapter.")
            return
        }
        // Nothing is read, or shown, until it's asked for with the Read codes button on the top row.
        if (report == null) {
            note(
                c, b, top,
                when (Obd.codesState) {
                    Obd.CodesState.NOT_ASKED -> "Press Read codes."
                    Obd.CodesState.READING -> "Reading…"
                    Obd.CodesState.FAILED -> "No answer. Press Read codes."
                    Obd.CodesState.DONE -> if (demo) "The demo has no fault codes." else "Reading…"
                },
            )
            return
        }
        // The check-engine lamp.
        val lampOn = report.milOn == true
        fill.color = when (report.milOn) { true -> Colors.RED; false -> Colors.GOOD; null -> Colors.DIM }
        c.drawCircle(b.left + rowH * 0.3f, top + rowH * 0.5f, rowH * 0.22f, fill)
        label(max(rowH * 0.34f, g.minText), Colors.FG)
        c.drawText("CHECK ENGINE", b.left + rowH * 0.75f, top + rowH * 0.45f, text)
        number(rowH * 0.5f, if (lampOn) Colors.RED else Colors.GOOD, Paint.Align.RIGHT)
        c.drawText(when (report.milOn) { true -> "ON"; false -> "OFF"; null -> "–" }, b.right, top + rowH * 0.52f, text)

        val codes = report.all
        var y = top + rowH * 1.25f
        if (codes.isEmpty()) {
            number(rowH * 0.5f, Colors.GOOD)
            c.drawText("No fault codes", b.left, y + rowH * 0.45f, text)
        } else {
            val fit = max(1, ((b.bottom - y - rowH * 0.9f) / (rowH * 1.1f)).toInt())
            for (code in codes.take(fit)) {
                number(rowH * 0.5f, Colors.FG)
                c.drawText(code, b.left, y + rowH * 0.45f, text)
                label(rowH * 0.3f)
                val x = b.left + rowH * 2.1f
                val desc = TextUtils.ellipsize(Dtc.describe(code), text, b.right - x, TextUtils.TruncateAt.END)
                c.drawText(desc, 0, desc.length, x, y + rowH * 0.42f, text)
                y += rowH * 1.1f
            }
            if (codes.size > fit) {
                label(rowH * 0.3f)
                c.drawText("+${codes.size - fit} more", b.left, y + rowH * 0.4f, text)
            }
        }
        label(g.minText)
        val ago = ((System.currentTimeMillis() - report.readAtMs) / 1000).coerceAtLeast(0)
        c.drawText(
            "Stored ${report.stored.size} · Pending ${report.pending.size} · Permanent ${report.permanent.size} · read ${if (ago < 90) "${ago}s" else "${ago / 60}m"} ago",
            b.left, b.bottom - rowH * 0.1f, text,
        )
    }

    /** A sentence, wrapped to the platter, so it never runs into the next one. */
    private fun note(c: Canvas, b: RectF, top: Float, msg: String) {
        label(g.minText * 1.1f, Colors.FG)
        text.letterSpacing = 0f
        CarKit.wrapped(c, msg, b.left, top + g.minText * 0.3f, b.width(), text)
    }

    // ---- live data ----

    private fun liveData(c: Canvas, b: RectF, units: Units) {
        val top = b.top
        val rows = mutableListOf<Pair<String, String>>()
        fun add(name: String, pid: Pid, fmt: (Float) -> String) {
            Obd.extra(pid)?.let { rows += name to fmt(it) }
        }
        add("SHORT FUEL TRIM", Pid.TRIM_SHORT) { "%+.1f %%".format(it) }
        add("LONG FUEL TRIM", Pid.TRIM_LONG) { "%+.1f %%".format(it) }
        add("AIR FLOW", Pid.MAF) { "%.1f g/s".format(it) }
        add("MANIFOLD", Pid.MAP) { "%.0f kPa".format(it) }
        add("TIMING", Pid.TIMING) { "%.0f°".format(it) }
        add("AIR / FUEL", Pid.LAMBDA) { "%.1f : 1".format(it * 14.7f) }
        add("OUTSIDE", Pid.AMBIENT) { if (units == Units.MPH) "${(it * 9 / 5 + 32).roundToInt()}°F" else "${it.roundToInt()}°C" }
        add("ENGINE ON", Pid.RUNTIME) { "%d:%02d".format((it / 60).toInt(), (it % 60).toInt()) }
        for ((read, v) in Obd.mazdaValues()) {
            rows += read.label.uppercase() to if (units == Units.MPH) "${(v * 9 / 5 + 32).roundToInt()}°F" else "${v.roundToInt()}°C"
        }
        if (rows.isEmpty()) {
            note(c, b, top, if (Obd.status.link == Obd.Link.LIVE) "Waiting for readings…" else "Not connected.")
            return
        }
        // As many as there's room for without one row running into the next.
        val fit = max(1, ((b.bottom - top) / (g.minText * 1.35f)).toInt())
        val shown = rows.take(fit)
        val rowH = (b.bottom - top) / max(shown.size, min(fit, 6))
        shown.forEachIndexed { i, (name, value) -> kv(c, b, top + i * rowH, rowH, name, value) }
    }

    // ---- car and adapter ----

    private fun carInfo(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val top = b.top
        val rowH = (b.bottom - top) / 7f
        val live = Obd.status.link == Obd.Link.LIVE
        var i = 0
        fun row(name: String, value: String) = kv(c, b, top + i++ * rowH, rowH, name, value)
        row("PROTOCOL", Obd.protocol.ifEmpty { "–" })
        row("BATTERY", s.volts?.let { "%.1f V".format(it) } ?: "–")
        row("VIN", Obd.vin ?: "–")
        row("READINGS", if (live) Obd.supported.size.toString() else "–")
        row("RESTARTS", Obd.reconnects.toString())

        // Tires, as on the other screens.
        val ty = top + i * rowH + rowH * 0.1f
        label(max(rowH * 0.34f, g.minText))
        c.drawText("TIRES ${Tpms.unit(units)}", b.left, ty + rowH * 0.4f, text)
        val cellW = b.width() / 4f
        for (k in 0 until 4) {
            val psi = s.tires.getOrNull(k)
            val color = when {
                psi == null -> Colors.DIM
                Tpms.level(psi) == 2 -> Colors.RED
                Tpms.level(psi) == 1 -> Colors.SAND
                else -> Colors.FG
            }
            val x = b.left + k * cellW + cellW / 2
            number(rowH * 0.62f, color, Paint.Align.CENTER)
            c.drawText(Tpms.text(psi, units), x, ty + rowH * 1.2f, text)
            label(max(rowH * 0.3f, g.minText), Colors.DIM, Paint.Align.CENTER)
            c.drawText(Tpms.NAMES[k], x, ty + rowH * 1.62f, text)
        }
    }

    /** A small caption on the left, its value on the right. */
    private fun kv(c: Canvas, b: RectF, y: Float, rowH: Float, name: String, value: String) {
        label(max(rowH * 0.32f, g.minText))
        c.drawText(name, b.left, y + rowH * 0.6f, text)
        val room = b.width() - text.measureText(name) - g.minText * 0.5f
        number(max(rowH * 0.44f, g.minText * 1.1f), if (value == "–") Colors.DIM else Colors.FG, Paint.Align.RIGHT)
        // A long value is written smaller before it's cut short.
        if (text.measureText(value) > room) text.textSize = max(g.minText * 0.9f, text.textSize * room / text.measureText(value))
        val v = TextUtils.ellipsize(value, text, room, TextUtils.TruncateAt.MIDDLE)
        c.drawText(v, 0, v.length, b.right, y + rowH * 0.62f, text)
    }
}
