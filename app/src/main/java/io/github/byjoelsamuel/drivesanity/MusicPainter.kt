package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.PathParser
import io.github.byjoelsamuel.drivesanity.media.CoverLook
import io.github.byjoelsamuel.drivesanity.media.Lyrics
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * The Music screen. The cover's own colours fill the whole screen as a soft blur behind everything. In front
 * of that: the cover in a rounded square, the app's icon and name, the song and artist, the song's length drawn
 * as a waveform that fills in as it plays (the bars near the playhead move while it's playing), and the
 * previous, play or pause and next buttons, all part of the same picture.
 *
 * The buttons here are drawn, so they're always there; [hit] says which one a touch landed on. On a screen
 * that takes touches they work. Android Auto also puts its own copies of the three buttons down the right
 * edge when the knob is turned or the screen is touched (set up in DashScreen), and on a car that only has a
 * knob those are the ones that can be pressed, so a strip is left free for them at the right.
 */
class MusicPainter(context: Context) {
    private val app = context.applicationContext
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.35f) })
    }
    private val clip = Path()
    private val glyphPath = Path()
    private val noteGlyph = PathParser.createPathFromPathData("M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z") ?: Path()

    // The colours and blur worked out for the cover on screen.
    private var lookFor: Bitmap? = null
    private var lookAspect = 0f
    private var look: CoverLook.Look? = null

    /** [r] is where the words and the cover may go; [full] is the whole surface, which the backdrop fills right to its edges. */
    fun draw(c: Canvas, r: RectF, @Suppress("UNUSED_PARAMETER") s: Snapshot, @Suppress("UNUSED_PARAMETER") units: Units, full: RectF = r) {
        MediaWatcher.poll(app)
        render(c, r, MediaWatcher.now, MediaWatcher.access, SystemClock.uptimeMillis(), full)
    }

    internal fun render(c: Canvas, r: RectF, np: NowPlaying?, access: Boolean, clockMs: Long, backdrop: RectF = r) {
        val h = r.height()
        val w = r.width()

        // The backdrop: the cover's colours, blurred, darkened enough to keep the words readable. It runs to the
        // edges of the whole surface, so there's no box where the safe area ends.
        val cover = np?.art?.let { lookOf(it, backdrop.width() / backdrop.height()) }
        fill.shader = null
        fill.color = Colors.BG
        c.drawRect(backdrop, fill)
        if (cover != null) {
            c.drawBitmap(cover.backdrop, null, backdrop, backdropPaint)
            fill.shader = LinearGradient(
                backdrop.left, backdrop.top, backdrop.left, backdrop.bottom,
                intArrayOf(Color.argb(120, 8, 10, 12), Color.argb(150, 8, 10, 12), Color.argb(205, 8, 10, 12)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
            )
            c.drawRect(backdrop, fill)
            fill.shader = null
        }
        val accent = cover?.palette?.get(0) ?: np?.accent ?: Colors.ACCENT

        // The room: the left edge, a strip kept free at the right for the car's own buttons, and the top.
        val left = r.left + w * 0.05f
        val rightEdge = r.right - w * 0.11f
        // With lyrics on, the cover is a little smaller to leave room for the title under it.
        val lyricsOn = np != null && Prefs.lyrics(app)
        val art = if (lyricsOn) min(h * 0.6f, (rightEdge - left) * 0.34f) else min(h * 0.74f, (rightEdge - left) * 0.36f)
        val top = if (lyricsOn) r.top + (h - art - h * 0.12f) / 2 else r.top + (h - art) / 2 + h * 0.02f
        val artRect = RectF(left, top, left + art, top + art)

        if (cover == null && np != null) {
            fill.shader = RadialGradient(
                artRect.centerX(), artRect.centerY(), h * 0.95f,
                intArrayOf((accent and 0x00FFFFFF) or (0x34 shl 24), 0x00000000), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
            )
            c.drawRect(backdrop, fill)
            fill.shader = null
        }

        // A soft shadow under the cover so it lifts off the colour.
        fill.setShadowLayer(art * 0.09f, 0f, art * 0.03f, Color.argb(150, 0, 0, 0))
        fill.color = Colors.BOX
        val radius = art * 0.13f
        c.drawRoundRect(artRect, radius, radius, fill)
        fill.clearShadowLayer()

        if (np?.art != null) {
            c.save()
            clip.reset()
            clip.addRoundRect(artRect, radius, radius, Path.Direction.CW)
            c.clipPath(clip)
            c.drawBitmap(np.art, null, artRect, bmpPaint)
            c.restore()
        } else {
            glyph(c, noteGlyph, RectF(artRect).apply { inset(art * 0.3f, art * 0.3f) }, Colors.DIM)
        }

        val soft = Color.argb(215, 236, 236, 236)
        if (lyricsOn && np != null) {
            // The short title in small type under the cover, and the lyrics beside it.
            label(h * 0.05f, soft, Paint.Align.CENTER)
            c.drawText(fit(Lyrics.shortTitle(np.title), art), artRect.centerX(), artRect.bottom + h * 0.085f, text)
            lyrics(c, RectF(artRect.right + w * 0.05f, r.top + h * 0.06f, rightEdge, r.bottom - h * 0.06f), np, clockMs)
            return
        }

        // The words.
        val tx = artRect.right + w * 0.045f
        val tw = rightEdge - tx
        val icon = art * 0.105f
        if (np?.appIcon != null) {
            val ir = RectF(tx, top, tx + icon, top + icon)
            c.save()
            clip.reset()
            clip.addRoundRect(ir, icon * 0.24f, icon * 0.24f, Path.Direction.CW)
            c.clipPath(clip)
            c.drawBitmap(np.appIcon, null, ir, bmpPaint)
            c.restore()
        } else {
            fill.color = Colors.BOX
            c.drawRoundRect(RectF(tx, top, tx + icon, top + icon), icon * 0.24f, icon * 0.24f, fill)
            glyph(c, noteGlyph, RectF(tx, top, tx + icon, top + icon).apply { inset(icon * 0.2f, icon * 0.2f) }, Colors.DIM)
        }
        label(h * 0.046f, soft)
        c.drawText((np?.appName ?: "NOW PLAYING").uppercase().take(26), tx + icon + w * 0.015f, top + icon * 0.7f, text)

        if (np == null) {
            number(h * 0.1f, Colors.FG)
            c.drawText(fit(if (access) "Nothing playing" else "Allow notification access", tw), tx, top + art * 0.46f, text)
            label(h * 0.055f, soft)
            hint(c, if (access) "Start a song in YouTube Music, or any music app." else "On the phone: DriveSanity → Settings → Music.", tx, top + art * 0.62f, tw)
            return
        }
        // Sized from the cover as well as the screen, so in a narrow space the lines don't run into each other.
        number(min(h * 0.105f, art * 0.15f), Colors.FG)
        // The words and the waveform sit in the middle of the cover's height, with room to read.
        val low = art * 0.07f
        marquee(c, np.title, tx, top + art * 0.32f + low, tw, clockMs)
        label(min(h * 0.066f, art * 0.095f), soft)
        marquee(c, if (np.album.isNotEmpty() && np.artist.isNotEmpty()) "${np.artist} · ${np.album}" else np.artist.ifEmpty { np.album }, tx, top + art * 0.46f + low, tw, clockMs)

        waves(c, np, tx, tw, top + art * 0.595f + low * 2.6f, art * 0.11f, h, accent, clockMs)
    }

    /**
     * The lyrics of one song, laid out once: each line wrapped to the column's width at full size (up to three rows,
     * then "…"), with a spring for the scroll and one per line for how much it's the line being sung.
     */
    private class LyricsMotion(val key: String, val width: Int, val big: Float, val layouts: List<StaticLayout>) {
        val scroll = Spring()
        val emphasis = Array(layouts.size) { Spring() }
        var index = -1
        var lastMs = 0L
    }

    private var motion: LyricsMotion? = null
    private val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    /** Where the column has scrolled to, and how many rows line [i] wrapped onto, for tests. */
    internal fun lyricsScrollForTest(): Float? = motion?.scroll?.value

    internal fun lyricsRowsForTest(i: Int): Int? = motion?.layouts?.getOrNull(i)?.lineCount

    /**
     * The previous, current and next lines of the lyrics, centred in [b]. The line being sung is full white and full
     * size; the others are 70 % size and faded. Each line's position comes from the real heights of the lines above
     * it, so a long line that wraps onto two or three rows pushes its neighbours out of the way instead of running into
     * them. The scroll and the sizes follow springs ([Spring]), so a new line glides up and grows into place; a seek or
     * a new song jumps straight there.
     */
    private fun lyrics(c: Canvas, b: RectF, np: NowPlaying, clockMs: Long) {
        val lines = when (val st = Lyrics.stateFor(np)) {
            is Lyrics.State.Ready -> st.lines
            Lyrics.State.Loading -> return lyricsNote(c, b, "Finding lyrics…")
            Lyrics.State.None -> return lyricsNote(c, b, "No timed lyrics for this song")
            Lyrics.State.Failed -> return lyricsNote(c, b, "Lyrics need an internet connection")
        }
        val big = min(b.height() * 0.15f, b.width() * 0.075f)
        val width = b.width().toInt()
        val key = Lyrics.key(np)
        val m = motion?.takeIf { it.key == key && it.width == width && abs(it.big - big) < 0.5f && it.layouts.size == lines.size }
            ?: LyricsMotion(key, width, big, layoutLines(lines, width, big)).also { motion = it }

        val index = Lyrics.indexAt(lines, np.positionNow())
        val jump = m.index < 0 || abs(index - m.index) > 2
        m.index = index
        val dt = if (m.lastMs == 0L) 0L else clockMs - m.lastMs
        m.lastMs = clockMs

        val near = (index - 4).coerceAtLeast(0)..(index + 4).coerceAtMost(lines.size - 1)
        stepEmphasis(m, index, near, jump, dt)

        // Line centres down the column, from the real heights at the size each line is drawn now.
        val gap = big * 0.5f
        val scale = FloatArray(lines.size) { 0.7f + 0.3f * m.emphasis[it].value.coerceIn(0f, 1f) }
        val centre = FloatArray(lines.size)
        var y = 0f
        for (i in lines.indices) {
            val hgt = m.layouts[i].height * scale[i]
            centre[i] = y + hgt / 2f
            y += hgt + gap
        }
        if (jump) m.scroll.snap(centre[index]) else {
            m.scroll.target = centre[index]
            m.scroll.step(dt)
        }

        val at = lineAt(m.scroll.value, centre, index)
        c.save()
        c.clipRect(b)
        val half = b.height() / 2f
        for (i in near) {
            val layout = m.layouts[i]
            val s = scale[i]
            val d = centre[i] - m.scroll.value
            val top = b.centerY() + d - layout.height * s / 2f
            // Faded for the previous and next lines, full white for the one being sung; anything reaching the edge
            // of the column fades out as it goes.
            val edge = ((half - abs(d) - layout.height * s * 0.25f) / (big * 0.9f)).coerceIn(0f, 1f)
            val nearness = (1.9f - abs(i - at)).coerceIn(0f, 1f)
            val alpha = ((105f + 150f * m.emphasis[i].value.coerceIn(0f, 1f)) * edge * nearness).toInt()
            if (alpha <= 2) continue
            lyricPaint.color = Color.argb(alpha, 236, 236, 232)
            c.save()
            c.translate(b.left, top)
            c.scale(s, s)
            layout.draw(c)
            c.restore()
        }
        c.restore()
    }

    /** How much each nearby line is "the one being sung": springs towards 1 for it and 0 for the rest. */
    private fun stepEmphasis(m: LyricsMotion, index: Int, near: IntRange, jump: Boolean, dt: Long) {
        m.emphasis.forEachIndexed { i, e ->
            val goal = if (i == index) 1f else 0f
            if (jump || i !in near) {
                e.snap(goal)
            } else {
                e.target = goal
                e.step(dt)
            }
        }
    }

    /**
     * Where [scroll] is, counted in lines (2.4 is most of the way from line 2 to line 3), so that only the previous,
     * current and next lines show and the one leaving fades out as the new one arrives.
     */
    private fun lineAt(scroll: Float, centre: FloatArray, fallback: Int): Float {
        for (k in 0 until centre.size - 1) {
            if (scroll >= centre[k] && scroll <= centre[k + 1]) {
                return k + (scroll - centre[k]) / (centre[k + 1] - centre[k]).coerceAtLeast(1f)
            }
        }
        return fallback.toFloat()
    }

    private fun layoutLines(lines: List<Lyrics.Line>, width: Int, big: Float): List<StaticLayout> {
        lyricPaint.typeface = numbers
        lyricPaint.textSize = big
        lyricPaint.letterSpacing = 0f
        return lines.map { line ->
            StaticLayout.Builder.obtain(line.text, 0, line.text.length, lyricPaint, width.coerceAtLeast(1))
                .setMaxLines(3)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .setLineSpacing(0f, 0.92f)
                .build()
        }
    }

    private fun lyricsNote(c: Canvas, b: RectF, s: String) {
        label(b.height() * 0.07f, Color.argb(200, 236, 236, 236))
        c.drawText(fit(s, b.width()), b.left, b.centerY(), text)
    }

    /**
     * The song's length as a row of bars with a gently rolling shape that's the same for the same song. The
     * played part is in the cover's colour, the rest pale; with the song playing, the bars around the
     * playhead rise and fall.
     */
    private fun waves(c: Canvas, np: NowPlaying, x: Float, width: Float, cy: Float, maxHalf: Float, h: Float, accent: Int, clockMs: Long, showTimes: Boolean = true) {
        val n = (width / (h * 0.019f)).toInt().coerceIn(28, 96)
        val pitch = width / n
        val seed = np.title.hashCode() xor np.artist.hashCode()
        val p1 = ((seed ushr 2) and 255) / 40f
        val p2 = ((seed ushr 9) and 255) / 33f
        val p3 = ((seed ushr 16) and 255) / 27f
        val f = if (np.durationMs > 0) (np.positionNow().toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
        val head = f * n
        stroke.strokeWidth = pitch * 0.5f
        for (i in 0 until n) {
            var v = 0.52f + 0.26f * sin(i * 0.31f + p1) + 0.17f * sin(i * 0.83f + p2) + 0.09f * sin(i * 1.9f + p3)
            v = v.coerceIn(0.2f, 1f)
            val edge = min(i, n - 1 - i) / 4f
            v *= 0.55f + 0.45f * min(1f, edge)
            if (np.playing) {
                val d = abs(i + 0.5f - head)
                if (d < 7f) v *= 1f + 0.22f * (1f - d / 7f) * sin(clockMs * 0.011f + i * 0.8f)
            }
            val half = maxHalf * v.coerceIn(0.12f, 1.2f)
            val px = x + (i + 0.5f) * pitch
            stroke.color = if (i + 0.5f <= head) accent else Color.argb(80, 255, 255, 255)
            c.drawLine(px, cy - half, px, cy + half, stroke)
        }
        if (np.durationMs > 0) {
            // The playhead, a little taller than the bars around it.
            stroke.color = Colors.FG
            stroke.strokeWidth = pitch * 0.62f
            val px = x + f * width
            c.drawLine(px, cy - maxHalf * 1.3f, px, cy + maxHalf * 1.3f, stroke)
            if (!showTimes) return
            label(h * 0.046f, Color.argb(215, 236, 236, 236))
            c.drawText(clock(np.positionNow()), x, cy + maxHalf * 1.3f + h * 0.055f, text)
            label(h * 0.046f, Color.argb(215, 236, 236, 236), Paint.Align.RIGHT)
            c.drawText(clock(np.durationMs), x + width, cy + maxHalf * 1.3f + h * 0.055f, text)
        }
    }

    /** The player as a tall card, for the right-hand side of the map screen: cover, song, artist, waveform and buttons. */

    /**
     * [r] is where the words and the cover may go; [backdrop], when given, is the card itself, which can be taller
     * and wider than that (it runs from the top of the screen to the bottom, like the map beside it).
     */
    fun drawPanel(c: Canvas, r: RectF, backdrop: RectF = r) {
        MediaWatcher.poll(app)
        renderPanel(c, r, MediaWatcher.now, MediaWatcher.access, SystemClock.uptimeMillis(), backdrop)
    }

    internal fun renderPanel(c: Canvas, r: RectF, np: NowPlaying?, access: Boolean, clockMs: Long, card: RectF = r) {
        val w = r.width()
        val h = r.height()
        // A card of its own has rounded corners; one that fills its side of the screen is square, edge to edge.
        val radius = if (card == r) min(w, h) * 0.07f else 0f
        c.save()
        clip.reset()
        clip.addRoundRect(card, radius, radius, Path.Direction.CW)
        c.clipPath(clip)
        fill.shader = null
        fill.color = Color.rgb(16, 18, 20)
        c.drawRect(card, fill)
        val cover = np?.art?.let { lookOf(it, card.width() / card.height()) }
        if (cover != null) {
            c.drawBitmap(cover.backdrop, null, card, backdropPaint)
            fill.shader = LinearGradient(
                card.left, card.top, card.left, card.bottom,
                intArrayOf(Color.argb(110, 8, 10, 12), Color.argb(150, 8, 10, 12), Color.argb(210, 8, 10, 12)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
            )
            c.drawRect(card, fill)
            fill.shader = null
        }
        val accent = cover?.palette?.get(0) ?: np?.accent ?: Colors.ACCENT
        val soft = Color.argb(215, 236, 236, 236)
        val p = w * 0.07f
        val inner = w - 2 * p

        if (np == null) {
            val g = min(inner, h * 0.3f)
            glyph(c, noteGlyph, RectF(r.centerX() - g * 0.25f, r.top + h * 0.25f, r.centerX() + g * 0.25f, r.top + h * 0.25f + g * 0.5f), Colors.DIM)
            number(min(w * 0.075f, h * 0.05f), Colors.FG, Paint.Align.CENTER)
            c.drawText(fit(if (access) "Nothing playing" else "Allow notification access", inner), r.centerX(), r.top + h * 0.56f, text)
            label(min(w * 0.05f, h * 0.034f), soft, Paint.Align.CENTER)
            hint(c, if (access) "Start a song in any music app." else "On the phone: Settings → Music.", r.left + p, r.top + h * 0.62f, inner, centred = true)
            c.restore()
            return
        }

        // Top: the cover on the left; beside it the app, the time in big numbers, and whether it's playing.
        val art = min(h * 0.47f, inner * 0.5f)
        val artRect = RectF(r.left + p, r.top + p, r.left + p + art, r.top + p + art)
        fill.setShadowLayer(art * 0.08f, 0f, art * 0.03f, Color.argb(150, 0, 0, 0))
        fill.color = Colors.BOX
        val cr = art * 0.12f
        c.drawRoundRect(artRect, cr, cr, fill)
        fill.clearShadowLayer()
        if (np.art != null) {
            c.save()
            clip.reset()
            clip.addRoundRect(artRect, cr, cr, Path.Direction.CW)
            c.clipPath(clip)
            c.drawBitmap(np.art, null, artRect, bmpPaint)
            c.restore()
        } else {
            glyph(c, noteGlyph, RectF(artRect).apply { inset(art * 0.3f, art * 0.3f) }, Colors.DIM)
        }

        val x0 = artRect.right + p
        val colW = r.right - p - x0
        val icon = art * 0.15f
        if (np.appIcon != null) {
            val ir = RectF(x0, artRect.top, x0 + icon, artRect.top + icon)
            c.save()
            clip.reset()
            clip.addRoundRect(ir, icon * 0.24f, icon * 0.24f, Path.Direction.CW)
            c.clipPath(clip)
            c.drawBitmap(np.appIcon, null, ir, bmpPaint)
            c.restore()
        } else {
            fill.color = Colors.BOX
            c.drawRoundRect(RectF(x0, artRect.top, x0 + icon, artRect.top + icon), icon * 0.24f, icon * 0.24f, fill)
            glyph(c, noteGlyph, RectF(x0, artRect.top, x0 + icon, artRect.top + icon).apply { inset(icon * 0.2f, icon * 0.2f) }, Colors.DIM)
        }
        // The app's name beside its icon, when it fits whole; a clipped "YOUTUBE MU…" is worse than the icon alone.
        label(art * 0.085f, soft)
        val appName = np.appName.uppercase()
        if (text.measureText(appName) <= colW - icon * 1.3f) c.drawText(appName, x0 + icon * 1.3f, artRect.top + icon * 0.7f, text)

        // The time, big, so it can be read across the car; the length of the song under it.
        if (np.durationMs > 0) {
            number(min(art * 0.36f, colW / 3.1f), Colors.FG)
            c.drawText(clock(np.positionNow()), x0, artRect.top + art * 0.66f, text)
            label(art * 0.1f, soft)
            c.drawText("of ${clock(np.durationMs)}", x0, artRect.top + art * 0.8f, text)
        }
        // Playing or paused, since the buttons aren't on the picture.
        val stateY = artRect.bottom - art * 0.02f
        val sg = art * 0.1f
        fill.color = accent
        if (np.playing) {
            c.drawRoundRect(RectF(x0, stateY - sg, x0 + sg * 0.34f, stateY), sg * 0.08f, sg * 0.08f, fill)
            c.drawRoundRect(RectF(x0 + sg * 0.62f, stateY - sg, x0 + sg * 0.96f, stateY), sg * 0.08f, sg * 0.08f, fill)
        } else {
            glyphPath.reset()
            glyphPath.moveTo(x0, stateY - sg)
            glyphPath.lineTo(x0 + sg * 0.95f, stateY - sg / 2)
            glyphPath.lineTo(x0, stateY)
            glyphPath.close()
            c.drawPath(glyphPath, fill)
        }
        label(art * 0.095f, accent)
        c.drawText(if (np.playing) "PLAYING" else "PAUSED", x0 + sg * 1.35f, stateY - sg * 0.1f, text)

        // Below: the song and artist across the whole card, then the waveform. Long names scroll.
        val tx = r.left + p
        val titleY = artRect.bottom + h * 0.1f
        number(min(w * 0.075f, h * 0.068f), Colors.FG)
        marquee(c, np.title, tx, titleY, inner, clockMs)
        label(min(w * 0.052f, h * 0.042f), soft)
        marquee(c, if (np.album.isNotEmpty() && np.artist.isNotEmpty()) "${np.artist} · ${np.album}" else np.artist.ifEmpty { np.album }, tx, titleY + h * 0.07f, inner, clockMs)
        val maxHalf = h * 0.06f
        waves(c, np, tx, inner, titleY + h * 0.07f + h * 0.05f + maxHalf * 1.4f, maxHalf, h, accent, clockMs, showTimes = false)
        c.restore()
    }

    /** A soft glow in the cover's colour, spilling from the player's edge onto whatever is beside it (the map). */
    fun drawPanelGlow(c: Canvas, r: RectF, reach: Float) {
        val np = MediaWatcher.now ?: return
        val art = np.art ?: return
        val accent = lookOf(art, r.width() / r.height())?.palette?.get(0) ?: np.accent
        fill.shader = RadialGradient(
            r.left, r.centerY(), reach,
            intArrayOf((accent and 0x00FFFFFF) or (0x5A shl 24), (accent and 0x00FFFFFF) or (0x1E shl 24), 0x00000000),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(r.left - reach, r.top - reach * 0.2f, r.left, r.bottom + reach * 0.2f, fill)
        fill.shader = null
    }

    // When each long line was first drawn, so its scrolling starts from the beginning for a new song.
    private val marqueeSeen = HashMap<String, Long>()

    /**
     * Draws [s] on one line. If it's too long for [width] it slowly slides sideways to show all of it,
     * waits at the end, then starts again, so the whole name can be read.
     */
    private fun marquee(c: Canvas, s: String, x: Float, y: Float, width: Float, clockMs: Long) {
        val tw = text.measureText(s)
        if (tw <= width) {
            c.drawText(s, x, y, text)
            return
        }
        if (marqueeSeen.size > 24) marqueeSeen.clear()
        val start = marqueeSeen.getOrPut(s) { clockMs }
        val travel = tw - width + text.textSize * 0.6f
        val speed = text.textSize * 3.2f // pixels a second
        val hold = 1800L
        val scrollMs = (travel / speed * 1000).toLong()
        val t = (clockMs - start) % (hold + scrollMs + hold)
        val offset = when {
            t < hold -> 0f
            t < hold + scrollMs -> travel * (t - hold) / scrollMs
            else -> travel
        }
        c.save()
        c.clipRect(x, y - text.textSize * 1.1f, x + width, y + text.textSize * 0.4f)
        c.drawText(s, x - offset, y, text)
        c.restore()
    }

    private fun lookOf(art: Bitmap, aspect: Float): CoverLook.Look? {
        if (art !== lookFor || abs(aspect - lookAspect) > 0.05f) {
            lookFor = art
            lookAspect = aspect
            look = CoverLook.of(art, aspect)
        }
        return look
    }

    private fun glyph(c: Canvas, g: Path, b: RectF, color: Int) {
        fill.color = color
        c.save()
        c.translate(b.left, b.top)
        c.scale(b.width() / 24f, b.height() / 24f)
        c.drawPath(g, fill)
        c.restore()
    }

    private fun fit(s: String, width: Float): String = TextUtils.ellipsize(s, TextPaint(text), width, TextUtils.TruncateAt.END).toString()

    private fun hint(c: Canvas, s: String, x: Float, y: Float, width: Float, centred: Boolean = false) {
        var line = ""
        var yy = y
        for (word in s.split(' ')) {
            val t = if (line.isEmpty()) word else "$line $word"
            if (text.measureText(t) > width && line.isNotEmpty()) {
                c.drawText(line, if (centred) x + width / 2 else x, yy, text)
                yy += text.textSize * 1.4f
                line = word
            } else line = t
        }
        if (line.isNotEmpty()) c.drawText(line, if (centred) x + width / 2 else x, yy, text)
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    private fun label(size: Float, color: Int = Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = labels; text.letterSpacing = 0.04f; text.textSize = size; text.color = color; text.textAlign = align
    }

    private fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers; text.letterSpacing = 0f; text.textSize = size; text.color = color; text.textAlign = align
    }
}
