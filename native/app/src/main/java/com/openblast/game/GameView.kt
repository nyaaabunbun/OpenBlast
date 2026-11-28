package com.openblast.game

import android.annotation.SuppressLint
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

@SuppressLint("ViewConstructor")
class GameView(
    private val act: MainActivity, val game: Game, private val settings: Settings, private val sound: Sound,
    private val archivo: Typeface, private val inter: Typeface, private val interBold: Typeface
) : View(act) {
    private val dp = resources.displayMetrics.density
    private var th = themeOf(settings.theme)
    private var an = animOf(settings.anim)
    private val tiles = Tiles(dp)
    private val parts = Particles()
    private val pose = Pose()

    // ---------------------------------------------------------------- layout
    private var pad = 0f; private var cw = 0f; private var cp = 0f; private var gap = 0f
    private var hH = 0f; private var sH = 0f; private var bH = 0f; private var tH = 0f; private var ib = 0f
    private var titleSize = 0f; private var numSize = 0f; private var lblSize = 0f; private var btnSize = 0f
    private val header = RectF(); private val caseR = RectF(); private val trayR = RectF(); private val statsR = RectF()
    private val btnRow = RectF()
    private var bx = 0f; private var by = 0f; private var bs = 0f; private var cell = 0f; private var cgap = 0f; private var step = 0f
    private var cellPx = 1
    private val slotR = Array(3) { RectF() }; private val miniR = Array(3) { RectF() }
    private var miniSize = 0f
    private val statR = Array(3) { RectF() }
    private val bHint = RectF(); private val bUndo = RectF(); private val bNew = RectF()
    private val bTag = RectF(); private val bHelp = RectF(); private val bSet = RectF()
    private val bOverUndo = RectF(); private val bAgain = RectF()
    private var boardBmp: Bitmap? = null
    private var glowBmp: Bitmap? = null; private var glowKey = ""

    // ---------------------------------------------------------------- paints
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bmpP = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimP = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f); postConcat(ColorMatrix().apply { setScale(.45f, .45f, .45f, 1f) }) })
    }
    private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE }
    private val rmat = Matrix()

    // ---------------------------------------------------------------- animation state
    private val landT = LongArray(64) { -1 }
    private val clrT = LongArray(64) { -1 }; private val clrCol = IntArray(64); private val clrRot = FloatArray(64)
    private val dimT = LongArray(64) { -1 }
    private val waveT = LongArray(64) { -1 }; private val waveCol = IntArray(64)
    private val dealT = LongArray(3) { -1 }
    private val ghost = BooleanArray(64); private var ghostCol = 0
    private val hit = BooleanArray(64); private val hintC = BooleanArray(64); private var hintUntil = 0L
    private val hitRows = ArrayList<Int>(); private val hitCols = ArrayList<Int>()

    private class Beam(val row: Boolean, val idx: Int, val origin: Float, val col: Int, val t0: Long)
    private val beams = ArrayList<Beam>()
    private class Burst(val t: Long, val k: Int, val col: Int, val n: Int)
    private val bursts = ArrayList<Burst>()
    private class Callout(val text: String, val big: Boolean, val col: Int, val t0: Long)
    private val calls = ArrayList<Callout>()
    private var callN = 0

    private var popT = -1L; private var popText = ""; private var popSub: String? = null
    private var popCols = IntArray(0); private var popRot = FloatArray(0)
    private var shakeT = -1L; private var shakeLv = 0
    private var ringAng = 0f
    private var lastFrame = 0L
    private var shown = 0; private var twFrom = 0; private var twTo = 0; private var twT = 0L; private var bumpT = -1L
    private var overT = -1L
    private var pressed = 0 // id of the button under the finger
    private val rnd = java.util.Random()

    // ---------------------------------------------------------------- drag
    private inner class Drag(val i: Int, val pc: Piece, val col: Int, val fx: Float, val fy: Float, val lift: Float) {
        var x = 0f; var y = 0f; var left = 0f; var top = 0f; var tilt = 0f; var vt = 0f; var sc = .82f; var px = 0f
        var key = Int.MIN_VALUE; var tr = -1; var tc = -1; var overBoard = false
        val w get() = pc.w * cell + (pc.w - 1) * cgap
        val h get() = pc.h * cell + (pc.h - 1) * cgap
    }
    private var drag: Drag? = null

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
        shown = game.score; twFrom = shown; twTo = shown
        restartDealAnim()
    }

    private fun now() = SystemClock.uptimeMillis()
    private fun col(v: Int) = th.colors[(v - 1).mod(8)]
    private fun cx(k: Int) = bx + (k % N) * step
    private fun cy(k: Int) = by + (k / N) * step

    fun applySettings() {
        th = themeOf(settings.theme); an = animOf(settings.anim)
        tiles.clear(); boardBmp = null; glowKey = ""
        layoutAll(); invalidate()
    }

    fun restartDealAnim() { val t = now(); for (i in 0..2) dealT[i] = t + i * 90L }

    fun resetEffects() {
        landT.fill(-1); clrT.fill(-1); dimT.fill(-1); waveT.fill(-1); beams.clear(); bursts.clear(); calls.clear()
        ghost.fill(false); hit.fill(false); hintC.fill(false); hitRows.clear(); hitCols.clear(); popT = -1; overT = if (game.over) now() else -1
        twTo = game.score; if (game.score < shown) { shown = game.score; twFrom = shown }
        if (game.over) startDim()
    }

    // ---------------------------------------------------------------- layout
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { layoutAll() }

    private fun cl(v: Float, a: Float, b: Float) = max(a, min(b, v))

    private fun layoutAll() {
        val W = width.toFloat(); val H = height.toFloat(); if (W <= 0 || H <= 0) return
        pad = 14 * dp; val g0 = 12 * dp
        cp = cl(W * .024f, 8 * dp, 14 * dp)
        val maxW = min(W, 1000 * dp) - pad * 2
        cw = maxW; tH = 0f; gap = g0
        repeat(3) {
            ib = cl(cw * .1f, 44 * dp, 56 * dp); titleSize = cl(cw * .085f, 30 * dp, 56 * dp); hH = max(ib, titleSize * 1.15f)
            numSize = cl(cw * .065f, 22 * dp, 40 * dp); lblSize = cl(cw * .03f, 13 * dp, 16 * dp)
            val spad = cl(cw * .022f, 8 * dp, 16 * dp); sH = spad * 2 + numSize * 1.15f + lblSize * 1.5f
            bH = cl(cw * .1f, 46 * dp, 64 * dp); btnSize = cl(cw * .036f, 16 * dp, 20 * dp)
            val fixed = hH + sH + bH + pad * 2 + cp * 2 + 6 * dp + g0 * 4
            var t = cl(maxW * .27f, 110 * dp, 200 * dp); var b = 0f
            repeat(2) { b = max(240 * dp, min(maxW - cp * 2, H - fixed - t)); t = cl((b + cp * 2) * .27f, 110 * dp, 220 * dp) }
            cw = b + cp * 2; var left = H - (fixed + t + b)
            if (left > 0) { val add = max(0f, min(left * .6f, cw * .5f - t)); t += add; left -= add }
            tH = t; gap = g0 + cl(left / 5, 0f, 28 * dp)
        }
        val total = hH + gap + cw + gap + tH + gap + sH + gap + bH
        var y = max(pad, (H - total) / 2); val x0 = (W - cw) / 2
        header.set(x0, y, x0 + cw, y + hH); y += hH + gap
        caseR.set(x0, y, x0 + cw, y + cw); y += cw + gap
        bx = x0 + cp; by = caseR.top + cp; bs = cw - cp * 2; cgap = 3 * dp
        cell = (bs - 7 * cgap) / 8; step = cell + cgap; cellPx = max(4, cell.roundToInt())
        trayR.set(x0, y, x0 + cw, y + tH); y += tH + gap
        val sw = (cw - 20 * dp) / 3
        for (i in 0..2) slotR[i].set(x0 + i * (sw + 10 * dp), trayR.top, x0 + i * (sw + 10 * dp) + sw, trayR.bottom)
        miniSize = cl(min((sw - 28 * dp) / 5.2f, tH / 5.2f), 12 * dp, 44 * dp) // 5-long bars keep a margin
        statsR.set(x0, y, x0 + cw, y + sH); y += sH + gap
        for (i in 0..2) statR[i].set(x0 + i * (sw + 10 * dp), statsR.top, x0 + i * (sw + 10 * dp) + sw, statsR.bottom)
        btnRow.set(x0, y, x0 + cw, y + bH)
        layoutButtons()
        // header buttons, right to left
        val hy = header.centerY()
        bSet.set(header.right - ib, hy - ib / 2, header.right, hy + ib / 2)
        bHelp.set(bSet.left - 8 * dp - ib, bSet.top, bSet.left - 8 * dp, bSet.bottom)
        tp.typeface = interBold; tp.textSize = 13 * dp * max(1f, cw / (420 * dp))
        val tw = tp.measureText(game.d.name) + 20 * dp; val tagH = max(32 * dp, ib * .62f)
        bTag.set(bHelp.left - 8 * dp - tw, hy - tagH / 2, bHelp.left - 8 * dp, hy + tagH / 2)
        val ow = min(cw * .7f, 280 * dp); val oh = max(46 * dp, bH * .9f)
        bOverUndo.set(caseR.centerX() - ow / 2, caseR.centerY() + 30 * dp, caseR.centerX() + ow / 2, caseR.centerY() + 30 * dp + oh)
        bAgain.set(bOverUndo.left, bOverUndo.bottom + 10 * dp, bOverUndo.right, bOverUndo.bottom + 10 * dp + oh)
        boardBmp = null; glowKey = ""; tiles.clear()
    }

    private fun layoutButtons() {
        val showUndo = game.d.undo != 0
        val n = if (showUndo) 3 else 2
        val w = (cw - (n - 1) * 10 * dp) / n
        var x = btnRow.left
        bHint.set(x, btnRow.top, x + w, btnRow.bottom); x += w + 10 * dp
        if (showUndo) { bUndo.set(x, btnRow.top, x + w, btnRow.bottom); x += w + 10 * dp } else bUndo.setEmpty()
        bNew.set(x, btnRow.top, x + w, btnRow.bottom)
    }

    /** Empty grid painted once: case background and every well. */
    private fun boardBitmap(): Bitmap {
        boardBmp?.let { return it }
        val s = cw.roundToInt().coerceAtLeast(1)
        val bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm); val q = Paint()
        q.color = th.caseC; c.drawRect(0f, 0f, s.toFloat(), s.toFloat(), q)
        for (k in 0 until 64) {
            val x = cp + (k % N) * step; val y = cp + (k / N) * step
            q.color = th.well; c.drawRect(x, y, x + cell, y + cell, q)
            q.color = 0x47000000; c.drawRect(x, y, x + cell, y + 2 * dp, q)
            q.color = 0x0fffffff; c.drawRect(x, y + cell - dp, x + cell, y + cell, q)
        }
        boardBmp = bm; return bm
    }

    /** Drop shadow and combo heat glow around the board, rendered small and scaled up. */
    private fun glowBitmap(heat: Float): Bitmap? {
        val key = "${cw.toInt()}:${heat.toInt()}:${th.key}"
        if (key == glowKey) return glowBmp
        glowBmp?.recycle()
        val m = 70 * dp; val sc = .25f
        val s = ((cw + m * 2) * sc).roundToInt().coerceAtLeast(4)
        val bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm); c.scale(sc, sc); val q = Paint(Paint.ANTI_ALIAS_FLAG)
        q.color = 0x59000000; q.maskFilter = BlurMaskFilter(25 * dp, BlurMaskFilter.Blur.NORMAL)
        c.drawRect(m, m + 18 * dp, m + cw, m + cw + 18 * dp, q)
        if (heat > 0) {
            q.color = th.colors[6]; q.maskFilter = BlurMaskFilter(max(1f, heat * dp / 2), BlurMaskFilter.Blur.NORMAL)
            val sp = heat * dp / 5; c.drawRect(m - sp, m - sp, m + cw + sp, m + cw + sp, q)
        }
        glowBmp = bm; glowKey = key; return bm
    }

    // ---------------------------------------------------------------- frame
    override fun onDraw(c: Canvas) {
        val t = now()
        val dt = if (lastFrame == 0L) 16f else min(50f, (t - lastFrame).toFloat()); lastFrame = t
        update(t, dt)
        c.drawColor(th.bg)
        drawHeader(c, t)
        drawCase(c, t)
        drawTray(c, t)
        drawStats(c, t)
        drawButtons(c, t)
        drawDrag(c)
        parts.draw(c, dp)
        postInvalidateOnAnimation()
    }

    private fun update(t: Long, dt: Float) {
        ringAng = (ringAng + dt * 360f / (if (game.streak >= 3) 1200f else 5000f)) % 360f
        val it = bursts.iterator()
        while (it.hasNext()) { val b = it.next(); if (t >= b.t) { burstAt(b.k, b.col, b.n); it.remove() } }
        parts.update(dt / 16.67f, height.toFloat())
        drag?.let { d ->
            d.tilt += (d.vt - d.tilt) * .22f; d.vt *= .82f; d.sc += (1 - d.sc) * .3f
        }
        if (twTo != game.score) { twFrom = shown; twTo = game.score; twT = t; if (twTo > twFrom) bumpT = t }
        val dur = min(700f, 200f + (twTo - twFrom) * 2f)
        if (twTo < twFrom) shown = twTo else { val k = ((t - twT) / dur).coerceIn(0f, 1f); shown = (twFrom + (twTo - twFrom) * (1 - (1 - k).pow(3))).roundToInt() }
        if (hintUntil in 1 until t) { hintC.fill(false); hintUntil = 0; if (drag == null) ghost.fill(false) }
        calls.removeAll { t - it.t0 > (if (it.big) 2550 else 2050) }
        beams.removeAll { t - it.t0 > 1000 }
    }

    private fun burstAt(k: Int, color: Int, n: Int) {
        if (!settings.particles) return
        parts.burst(an, cx(k) + cell / 2 + shakeX, cy(k) + cell / 2 + shakeY, cell, color, n, dp)
    }

    // ---------------------------------------------------------------- header
    private fun gradShader(x0: Float, len: Float, periodMs: Float, t: Long): Shader {
        val cols = IntArray(9) { th.colors[it % 8] }
        val sh = LinearGradient(x0, 0f, x0 + len, 0f, cols, null, Shader.TileMode.REPEAT)
        rmat.reset(); rmat.setTranslate(-((t % periodMs.toLong()) / periodMs) * len, 0f); sh.setLocalMatrix(rmat)
        return sh
    }

    private fun drawHeader(c: Canvas, t: Long) {
        tp.textAlign = Paint.Align.LEFT; tp.typeface = archivo; tp.textSize = titleSize
        val title = "Open Blast"; val tw = tp.measureText(title)
        val base = header.centerY() + titleSize * .36f
        if (th.light) { tp.style = Paint.Style.STROKE; tp.strokeWidth = 3 * dp; tp.color = th.ink; tp.shader = null; c.drawText(title, header.left, base, tp); tp.style = Paint.Style.FILL }
        tp.shader = gradShader(header.left, tw * 2, 6000f, t); c.drawText(title, header.left, base, tp); tp.shader = null
        tp.textAlign = Paint.Align.CENTER
        outlineBtn(c, bTag, pressed == 7); tp.typeface = interBold; tp.textSize = 13 * dp * max(1f, cw / (420 * dp)); tp.color = th.ink
        c.drawText(game.d.name, bTag.centerX(), bTag.centerY() + tp.textSize * .36f, tp)
        outlineBtn(c, bHelp, pressed == 5); tp.textSize = ib * .36f; c.drawText("?", bHelp.centerX(), bHelp.centerY() + tp.textSize * .36f, tp)
        outlineBtn(c, bSet, pressed == 6)
        // sliders icon
        val s = ib / 44f; val ox = bSet.left + (ib - 22 * s) / 2; val oy = bSet.top + (ib - 22 * s) / 2
        p.color = th.ink; p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f * s
        c.drawLine(ox + 4 * s, oy + 7 * s, ox + 14 * s, oy + 7 * s, p); c.drawLine(ox + 18 * s, oy + 7 * s, ox + 20 * s, oy + 7 * s, p)
        c.drawLine(ox + 4 * s, oy + 17 * s, ox + 8 * s, oy + 17 * s, p); c.drawLine(ox + 12 * s, oy + 17 * s, ox + 20 * s, oy + 17 * s, p)
        c.drawRect(ox + 14 * s, oy + 4.5f * s, ox + 18 * s, oy + 9.5f * s, p); c.drawRect(ox + 8 * s, oy + 14.5f * s, ox + 12 * s, oy + 19.5f * s, p)
        p.style = Paint.Style.FILL
    }

    private fun outlineBtn(c: Canvas, r: RectF, down: Boolean) {
        c.save(); if (down) c.scale(.94f, .94f, r.centerX(), r.centerY())
        p.style = Paint.Style.STROKE; p.strokeWidth = 2 * dp; p.color = th.ink
        c.drawRect(r.left + dp, r.top + dp, r.right - dp, r.bottom - dp, p); p.style = Paint.Style.FILL
        c.restore()
    }

    // ---------------------------------------------------------------- board
    private var shakeX = 0f; private var shakeY = 0f

    private fun drawCase(c: Canvas, t: Long) {
        // shake
        shakeX = 0f; shakeY = 0f
        if (shakeT >= 0) {
            val dur = when (shakeLv) { 1 -> 250f; 2 -> 400f; else -> 550f }
            val u = (t - shakeT) / dur
            if (u >= 1f) shakeT = -1 else {
                val st = floatArrayOf(0f, .2f, .4f, .6f, .8f, 1f)
                shakeX = kf(u, st, floatArrayOf(0f, -4f, 4f, -3f, 2f, 0f), E.ease) * dp
                shakeY = kf(u, st, floatArrayOf(0f, 2f, -3f, -2f, 3f, 0f), E.ease) * dp
            }
        }
        val heat = min(44f, game.streak * 4f)
        glowBitmap(heat)?.let { g ->
            val m = 70 * dp
            c.drawBitmap(g, null, RectF(caseR.left - m, caseR.top - m, caseR.right + m, caseR.bottom + m), bmpP)
        }
        c.save(); c.translate(shakeX, shakeY)
        // spinning colour frame: a rotated sweep gradient, 3dp ring
        val sw = SweepGradient(caseR.centerX(), caseR.centerY(), IntArray(9) { th.colors[it % 8] }, null)
        rmat.reset(); rmat.setRotate(ringAng, caseR.centerX(), caseR.centerY()); sw.setLocalMatrix(rmat)
        p.shader = sw; c.drawRect(caseR.left - 3 * dp, caseR.top - 3 * dp, caseR.right + 3 * dp, caseR.bottom + 3 * dp, p); p.shader = null
        c.drawBitmap(boardBitmap(), caseR.left, caseR.top, null)
        drawCells(c, t)
        drawHits(c, t)
        drawBeams(c, t)
        drawPop(c, t)
        drawCalls(c, t)
        drawOver(c, t)
        c.restore()
    }

    private fun drawTile(c: Canvas, color: Int, x: Float, y: Float, ps: Pose?, glow: Boolean, alpha: Float = 1f) {
        val bm = tiles.get(color, cellPx, glow); val gp = if (glow) tiles.glowPad else 0f
        if (ps == null) { bmpP.alpha = (alpha * 255).toInt(); c.drawBitmap(bm, x - gp, y - gp, bmpP); bmpP.alpha = 255; return }
        c.save()
        c.translate(x + cell / 2 + ps.tx * cell, y + cell / 2 + ps.ty * cell)
        if (ps.rot != 0f) c.rotate(ps.rot)
        c.scale(ps.sx, ps.sy)
        bmpP.alpha = (ps.a.coerceIn(0f, 1f) * alpha * 255).toInt()
        c.drawBitmap(bm, -cell / 2 - gp, -cell / 2 - gp, bmpP); bmpP.alpha = 255
        if (ps.flash > 0.01f) {
            if (an.key == "neon") { bmpP.alpha = (ps.flash * 255).toInt(); val hb = tiles.halo(color, cellPx); val hp = (hb.width - cellPx) / 2f
                c.drawBitmap(hb, -cell / 2 - hp, -cell / 2 - hp, bmpP); bmpP.alpha = 255 }
            p.color = Color.WHITE; p.alpha = (ps.flash * (if (an.key == "neon") .55f else 1f) * 255).toInt()
            c.drawRect(-cell / 2, -cell / 2, cell / 2, cell / 2, p); p.alpha = 255
        }
        c.restore()
    }

    private fun drawCells(c: Canvas, t: Long) {
        val b = game.board
        for (k in 0 until 64) {
            val x = cx(k); val y = cy(k)
            // clearing tile (cell already empty in the game)
            if (clrT[k] >= 0) {
                if (t < clrT[k]) { drawTile(c, clrCol[k], x, y, null, true); continue }
                if (Motion.clear(an, (t - clrT[k]).toFloat(), clrRot[k], pose.reset())) { drawTile(c, clrCol[k], x, y, pose, false); continue }
                clrT[k] = -1
            }
            if (waveT[k] >= 0 && b[k] == 0) {
                val u = (t - waveT[k]) / 1000f
                if (u in 0f..1f) { val a = kf(u, floatArrayOf(0f, .3f, 1f), floatArrayOf(0f, .95f, 0f), E.easeOut)
                    bmpP.alpha = (a * 200).toInt(); val hb = tiles.halo(waveCol[k], cellPx); val hp = (hb.width - cellPx) / 2f
                    c.drawBitmap(hb, x - hp, y - hp, bmpP); bmpP.alpha = 255; p.color = waveCol[k]; p.alpha = (a * 255).toInt(); c.drawRect(x, y, x + cell, y + cell, p); p.alpha = 255 }
                else if (u > 1f) waveT[k] = -1
            }
            val v = b[k]
            if (v != 0) {
                if (landT[k] >= 0) {
                    if (Motion.land(an, (t - landT[k]).toFloat(), pose.reset())) { drawTile(c, col(v), x, y, pose, true); continue }
                    landT[k] = -1
                }
                drawTile(c, col(v), x, y, null, true)
                if (dimT[k] >= 0 && t >= dimT[k]) {
                    val u = ((t - dimT[k]) / 600f).coerceIn(0f, 1f)
                    dimP.alpha = (u * 255).toInt(); c.drawBitmap(tiles.get(col(v), cellPx, false), x, y, dimP)
                }
            } else if (ghost[k]) {
                val ph = (t % 1800) / 900f; val tri = if (ph < 1) ph else 2 - ph
                p.color = ghostCol; p.alpha = ((.32f + .3f * E.easeInOut.at(tri)) * 255).toInt()
                c.drawRect(x, y, x + cell, y + cell, p); p.alpha = 255
            }
            if (hintC[k]) {
                dash.strokeWidth = 3 * dp; dash.pathEffect = DashPathEffect(floatArrayOf(5 * dp, 4 * dp), 0f)
                c.drawRect(x + 1.5f * dp, y + 1.5f * dp, x + cell - 1.5f * dp, y + cell - 1.5f * dp, dash)
            }
        }
    }

    private fun drawHits(c: Canvas, t: Long) {
        if (hitRows.isEmpty() && hitCols.isEmpty()) return
        for (k in 0 until 64) if (hit[k]) {
            val x = cx(k); val y = cy(k)
            p.color = 0x33ffffff; c.drawRect(x, y, x + cell, y + cell, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2 * dp; p.color = 0xd9ffffff.toInt()
            c.drawRect(x + dp, y + dp, x + cell - dp, y + cell - dp, p); p.style = Paint.Style.FILL
        }
        val u = (t % 800) / 800f
        for (r in hitRows) {
            val y = by + r * step; val w = bs
            c.save(); c.clipRect(bx, y, bx + w, y + cell)
            val off = bx - w + u * 2 * w
            p.shader = LinearGradient(off, 0f, off + w, 0f, intArrayOf(0, 0x99ffffff.toInt(), 0), floatArrayOf(.35f, .5f, .65f), Shader.TileMode.CLAMP)
            c.drawRect(bx, y, bx + w, y + cell, p); p.shader = null; c.restore()
        }
        for (col in hitCols) {
            val x = bx + col * step; val h = bs
            c.save(); c.clipRect(x, by, x + cell, by + h)
            val off = by - h + u * 2 * h
            p.shader = LinearGradient(0f, off, 0f, off + h, intArrayOf(0, 0x99ffffff.toInt(), 0), floatArrayOf(.35f, .5f, .65f), Shader.TileMode.CLAMP)
            c.drawRect(x, by, x + cell, by + h, p); p.shader = null; c.restore()
        }
    }

    private fun drawBeams(c: Canvas, t: Long) {
        val dur = if (an.key == "neon") 950f else 600f
        for (b in beams) {
            val u = (t - b.t0) / dur; if (u < 0 || u > 1) continue
            val e = B_BEAM.at(u)
            val grow = kf(e, floatArrayOf(0f, .55f, 1f), floatArrayOf(0f, 1f, 1f), null)
            val thin = kf(e, floatArrayOf(0f, .55f, 1f), floatArrayOf(1f, 1f, .15f), null)
            val a = kf(e, floatArrayOf(0f, .55f, 1f), floatArrayOf(1f, 1f, 0f), null)
            val len = bs; val wid = cell
            c.save()
            if (b.row) {
                val y = by + b.idx * step + cell / 2; val ox = bx + len * b.origin
                c.translate(ox, y); c.scale(grow, thin)
                p.shader = LinearGradient(0f, -wid / 2, 0f, wid / 2, intArrayOf(0, Color.WHITE, 0), null, Shader.TileMode.CLAMP)
                p.alpha = (a * 255).toInt()
                c.drawRect(bx - ox, -wid / 2, bx + len - ox, wid / 2, p)
                p.shader = LinearGradient(bx - ox, 0f, bx + len - ox, 0f, intArrayOf(0, b.col, 0), null, Shader.TileMode.CLAMP)
                p.alpha = (a * 200).toInt(); c.drawRect(bx - ox, -wid * .9f, bx + len - ox, wid * .9f, p)
            } else {
                val x = bx + b.idx * step + cell / 2; val oy = by + len * b.origin
                c.translate(x, oy); c.scale(thin, grow)
                p.shader = LinearGradient(-wid / 2, 0f, wid / 2, 0f, intArrayOf(0, Color.WHITE, 0), null, Shader.TileMode.CLAMP)
                p.alpha = (a * 255).toInt()
                c.drawRect(-wid / 2, by - oy, wid / 2, by + len - oy, p)
                p.shader = LinearGradient(0f, by - oy, 0f, by + len - oy, intArrayOf(0, b.col, 0), null, Shader.TileMode.CLAMP)
                p.alpha = (a * 200).toInt(); c.drawRect(-wid * .9f, by - oy, wid * .9f, by + len - oy, p)
            }
            p.shader = null; p.alpha = 255; c.restore()
        }
    }

    // ---------------------------------------------------------------- popups
    private fun showPop(text: String, sub: String?) {
        popText = text; popSub = sub; popT = now()
        val off = rnd.nextInt(8)
        popCols = IntArray(text.length) { th.colors[(it + off) % 8] }
        popRot = FloatArray(text.length) { (rnd.nextFloat() - .5f) * 50 }
    }

    private fun drawPop(c: Canvas, t: Long) {
        if (popT < 0) return
        val ms = (t - popT).toFloat(); if (ms > 1350) { popT = -1; return }
        val u = ms / 1350f
        val em = cl(width * .085f, 26 * dp, 44 * dp) * max(1f, cw / (500 * dp))
        val bh = em * 1.1f * (if (popSub != null) 1.55f else 1f)
        val ry = kf(u, floatArrayOf(0f, .7f, 1f), floatArrayOf(0f, -.1f, -.45f), B_RISE) * bh
        val ca = if (u < .7f) 1f else 1 - (u - .7f) / .3f
        tp.typeface = archivo; tp.textSize = em; tp.textAlign = Paint.Align.LEFT
        val widths = FloatArray(popText.length) { tp.measureText(popText, it, it + 1) }
        val total = widths.sum()
        var x = caseR.centerX() - total / 2
        val base = caseR.top + cw * .44f + ry + (if (popSub != null) -em * .2f else em * .35f)
        val dl = Motion.letterDelay(an)
        for (i in popText.indices) {
            val ch = popText[i]; val w = widths[i]
            if (ch != ' ') {
                Motion.letter(an, ms - i * dl, em, popRot[i], pose.reset())
                val a = (pose.a * ca).coerceIn(0f, 1f)
                if (a > 0.01f) {
                    c.save(); c.translate(x + w / 2, base - em * .35f + pose.ty); c.rotate(pose.rot); c.scale(pose.sx, pose.sy)
                    val s = ch.toString()
                    if (an.key == "neon") tp.setShadowLayer(8 * dp, 0f, 0f, th.colors[4]) else tp.clearShadowLayer()
                    if (an.key != "neon") { tp.color = 0xbf000000.toInt(); tp.alpha = (a * 191).toInt()
                        val o = if (an.key == "pixel") 3 * dp else 0f; c.drawText(s, -w / 2 + o, em * .35f + 3 * dp, tp) }
                    tp.color = popCols[i]; tp.alpha = (a * 255).toInt(); c.drawText(s, -w / 2, em * .35f, tp)
                    tp.clearShadowLayer(); c.restore()
                }
            }
            x += w
        }
        popSub?.let { s ->
            val sm = (ms - 180) / 500f
            if (sm > 0) {
                val e = Bez(.2f, 1.6f, .4f, 1f).at(sm.coerceIn(0f, 1f)); val a = (min(1f, sm * 2.5f) * ca).coerceIn(0f, 1f)
                tp.textAlign = Paint.Align.CENTER; tp.textSize = em * .5f
                c.save(); c.translate(caseR.centerX(), base + em * .75f + .35f * em * (1 - e)); c.scale(.2f + .8f * e, .2f + .8f * e)
                tp.color = Color.BLACK; tp.alpha = (a * 191).toInt(); c.drawText(s, 0f, 2 * dp, tp)
                tp.color = Color.WHITE; tp.alpha = (a * 255).toInt(); c.drawText(s, 0f, 0f, tp); c.restore()
            }
        }
        tp.alpha = 255; tp.textAlign = Paint.Align.CENTER
    }

    private fun addCall(text: String, big: Boolean, delay: Int) {
        val t0 = now() + delay
        calls.add(Callout(text, big, th.colors[callN++ % 8], t0))
        if (big) { sound.play("fanfare", 1f, delay.toLong()); postDelayed({ sound.buzz(20, 30, 20) }, delay.toLong()) }
        else sound.play("call" + (callN % 4), 1f, delay.toLong())
    }

    private fun drawCalls(c: Canvas, t: Long) {
        var y = caseR.top + 12 * dp
        val visible = calls.filter { t >= it.t0 }.takeLast(3)
        for (co in visible) {
            val ms = (t - co.t0).toFloat(); val life = if (co.big) 2200f else 1700f
            val size = if (co.big) cl(width * .056f, 18 * dp, 27 * dp) else cl(width * .044f, 15 * dp, 20 * dp)
            tp.typeface = archivo; tp.textSize = size * max(1f, cw / (560 * dp)); tp.textAlign = Paint.Align.CENTER
            val tw = tp.measureText(co.text); val bw = tw + 28 * dp + (if (co.big) 0f else 5 * dp); val bh2 = tp.textSize * 1.15f + 14 * dp
            var tx: Float; var sk: Float; var a: Float
            val pixel = an.key == "pixel"
            if (ms < 450) { var e = (ms / 450f); e = if (pixel) steps(e, 4) else B_COIN.at(e); tx = -48 * dp * (1 - e); sk = -14 * (1 - e); a = min(1f, ms / 120f) }
            else if (ms > life) { var e = ((ms - life) / 350f).coerceIn(0f, 1f); e = if (pixel) steps(e, 3) else E.easeIn.at(e); tx = 48 * dp * e; sk = 14 * e; a = 1 - e }
            else { tx = 0f; sk = 0f; a = 1f }
            val cx0 = caseR.centerX() + tx
            c.save(); c.translate(cx0, y + bh2 / 2); c.skew(tan(Math.toRadians(sk.toDouble())).toFloat(), 0f)
            val l = -bw / 2; val r = bw / 2; val tp0 = -bh2 / 2; val bt = bh2 / 2
            if (co.big) { p.shader = gradShader(l, bw * 2, 2000f, t); p.alpha = (a * 255).toInt(); c.drawRect(l, tp0, r, bt, p); p.shader = null; tp.color = th.btn }
            else {
                p.color = 0xd90a0810.toInt(); p.alpha = (a * 217).toInt(); c.drawRect(l, tp0, r, bt, p)
                p.color = co.col; p.alpha = (a * 255).toInt(); c.drawRect(l, tp0, l + 5 * dp, bt, p); tp.color = Color.WHITE
            }
            tp.alpha = (a * 255).toInt(); c.drawText(co.text, (if (co.big) 0f else 2.5f * dp), tp.textSize * .36f, tp); tp.alpha = 255; p.alpha = 255
            c.restore()
            y += bh2 + 6 * dp
        }
    }

    private fun drawOver(c: Canvas, t: Long) {
        if (!game.over || overT < 0) return
        val a = ((t - overT - 500) / 600f).coerceIn(0f, 1f); if (a <= 0f) return
        p.color = 0xdb0c0a12.toInt(); p.alpha = (a * 219).toInt(); c.drawRect(caseR, p); p.alpha = 255
        tp.typeface = archivo; tp.textSize = 34 * dp * max(1f, cw / (500 * dp)); tp.textAlign = Paint.Align.CENTER
        val tw = tp.measureText("Out of moves")
        tp.shader = gradShader(caseR.centerX() - tw / 2, tw * 2, 3000f, t); tp.alpha = (a * 255).toInt()
        c.drawText("Out of moves", caseR.centerX(), caseR.centerY() - 40 * dp, tp); tp.shader = null
        tp.typeface = inter; tp.textSize = 16 * dp * max(1f, cw / (500 * dp)); tp.color = 0xffbbbbbb.toInt(); tp.alpha = (a * 255).toInt()
        c.drawText("Final score ${game.score}" + if (game.score >= game.best && game.score > 0) " — new best" else "", caseR.centerX(), caseR.centerY(), tp)
        if (game.canUndo) { outlineBtnOn(c, bOverUndo, Color.WHITE, a); tp.typeface = interBold; tp.textSize = btnSize; tp.color = Color.WHITE; tp.alpha = (a * 255).toInt()
            c.drawText("Undo last move", bOverUndo.centerX(), bOverUndo.centerY() + btnSize * .36f, tp) }
        p.shader = gradShader(bAgain.left, bAgain.width() * 2, 8000f, t); p.alpha = (a * 255).toInt(); c.drawRect(bAgain, p); p.shader = null; p.alpha = 255
        tp.typeface = interBold; tp.textSize = btnSize; tp.color = th.btn; tp.alpha = (a * 255).toInt()
        c.drawText("Play again", bAgain.centerX(), bAgain.centerY() + btnSize * .36f, tp); tp.alpha = 255
    }

    private fun outlineBtnOn(c: Canvas, r: RectF, color: Int, a: Float) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 2 * dp; p.color = color; p.alpha = (a * 255).toInt()
        c.drawRect(r.left + dp, r.top + dp, r.right - dp, r.bottom - dp, p); p.style = Paint.Style.FILL; p.alpha = 255
    }

    // ---------------------------------------------------------------- tray, stats, buttons
    private fun drawTray(c: Canvas, t: Long) {
        val ms = cl(miniSize, 12 * dp, 44 * dp); val mg = 2 * dp; val mpx = max(4, ms.roundToInt())
        for (i in 0..2) {
            val r = slotR[i]
            p.color = th.caseC; c.drawRect(r, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp; p.color = 0x0fffffff; c.drawRect(r, p); p.style = Paint.Style.FILL
            val s = game.tray[i] ?: continue
            val pc = PIECES[s.id]
            val pw = pc.w * ms + (pc.w - 1) * mg; val ph = pc.h * ms + (pc.h - 1) * mg
            val x0 = r.centerX() - pw / 2; val y0 = r.centerY() - ph / 2
            miniR[i].set(x0, y0, x0 + pw, y0 + ph)
            if (drag?.i == i) continue
            val dead = !anyFit(game.board, pc)
            pose.reset(); var animating = false
            if (dealT[i] >= 0) { animating = Motion.deal(an, (t - dealT[i]).toFloat(), dp, pose); if (!animating) dealT[i] = -1 }
            c.save()
            if (animating) { c.translate(r.centerX(), r.centerY() + pose.ty); c.rotate(pose.rot); c.scale(pose.sx, pose.sy); c.translate(-r.centerX(), -r.centerY()) }
            bmpP.alpha = ((if (dead) .25f else 1f) * pose.a.coerceIn(0f, 1f) * 255).toInt()
            val bm = tiles.get(col(s.g), mpx, false)
            for (q in 0 until pc.n) c.drawBitmap(bm, null, RectF(x0 + pc.cs[q] * (ms + mg), y0 + pc.rs[q] * (ms + mg), x0 + pc.cs[q] * (ms + mg) + ms, y0 + pc.rs[q] * (ms + mg) + ms), bmpP)
            bmpP.alpha = 255; c.restore()
            if (dead) { tp.typeface = inter; tp.textSize = 13 * dp; tp.color = th.cmute; c.drawText("no room", r.centerX(), r.bottom - 8 * dp, tp) }
        }
    }

    private fun drawStats(c: Canvas, t: Long) {
        val d = game.d
        val labels = arrayOf("Score", "", "Best · " + d.name)
        for (i in 0..2) {
            val r = statR[i]; p.color = th.caseC; c.drawRect(r, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp; p.color = 0x0fffffff; c.drawRect(r, p); p.style = Paint.Style.FILL
            val numY = r.top + (r.height() - numSize * 1.15f - lblSize * 1.5f) / 2 + numSize * .95f
            tp.typeface = archivo; tp.textSize = numSize; tp.color = th.cink; tp.shader = null
            val txt = when (i) { 0 -> shown.toString(); 1 -> if (game.streak > 0) "×${game.streak}" else "—"; else -> game.best.toString() }
            c.save()
            if (i == 0 && bumpT >= 0) { val u = (t - bumpT) / 300f; if (u > 1) bumpT = -1 else { val s = 1 + .25f * kf(u, floatArrayOf(0f, .4f, 1f), floatArrayOf(0f, 1f, 0f), E.easeOut); c.scale(s, s, r.centerX(), numY - numSize * .35f) } }
            if (i == 1 && game.streak >= 2) { val w = tp.measureText(txt); tp.shader = gradShader(r.centerX() - w / 2, w * 2, 1500f, t) }
            c.drawText(txt, r.centerX(), numY, tp); tp.shader = null; c.restore()
            tp.typeface = inter; tp.textSize = lblSize; tp.color = th.cmute
            var lbl = labels[i]
            if (i == 1) {
                val graceLeft = d.grace - game.graceUsed
                lbl = if (game.streak > 0) (if (game.setClear) "Safe this set" else if (graceLeft > 0) (if (graceLeft == 1) "1 spare set" else "$graceLeft spare sets") else "Clear to keep") else "Combo"
                if (game.streak > 0) { if (game.setClear) tp.color = th.colors[3] else { tp.color = th.colors[0]; val ph = (t % 2000) / 1000f; tp.alpha = ((1 - .55f * (if (ph < 1) ph else 2 - ph)) * 255).toInt() } }
            }
            c.drawText(lbl, r.centerX(), numY + lblSize * 1.45f, tp); tp.alpha = 255
        }
    }

    private fun drawButtons(c: Canvas, t: Long) {
        tp.typeface = interBold; tp.textSize = btnSize
        val hint = if (game.hintsLeft == INF) "Hint" else "Hint (${game.hintsLeft})"
        fun outline(r: RectF, label: String, enabled: Boolean, id: Int) {
            c.save(); if (pressed == id) c.scale(.96f, .96f, r.centerX(), r.centerY())
            val a = if (enabled) 1f else .35f
            p.style = Paint.Style.STROKE; p.strokeWidth = 2 * dp; p.color = th.ink; p.alpha = (a * 255).toInt()
            c.drawRect(r.left + dp, r.top + dp, r.right - dp, r.bottom - dp, p); p.style = Paint.Style.FILL; p.alpha = 255
            tp.color = th.ink; tp.alpha = (a * 255).toInt(); c.drawText(label, r.centerX(), r.centerY() + btnSize * .36f, tp); tp.alpha = 255
            c.restore()
        }
        outline(bHint, hint, game.hintsLeft != 0 && !game.over, 1)
        if (!bUndo.isEmpty) outline(bUndo, if (game.undosLeft == INF) "Undo" else "Undo (${game.undosLeft})", game.canUndo, 2)
        c.save(); if (pressed == 3) c.scale(.96f, .96f, bNew.centerX(), bNew.centerY())
        p.shader = gradShader(bNew.left, bNew.width() * 2, 8000f, t); c.drawRect(bNew, p); p.shader = null
        tp.color = th.btn; c.drawText("New game", bNew.centerX(), bNew.centerY() + btnSize * .36f, tp); c.restore()
    }

    private fun drawDrag(c: Canvas) {
        val d = drag ?: return
        c.save()
        c.translate(d.left + d.w / 2, d.top + d.h / 2); c.rotate(d.tilt); c.scale(d.sc, d.sc); c.translate(-d.w / 2, -d.h / 2)
        p.color = 0x55000000
        for (q in 0 until d.pc.n) { val x = d.pc.cs[q] * step; val y = d.pc.rs[q] * step; c.drawRect(x + 2 * dp, y + 10 * dp, x + cell + 2 * dp, y + cell + 10 * dp, p) }
        val bm = tiles.get(d.col, cellPx, false)
        for (q in 0 until d.pc.n) c.drawBitmap(bm, d.pc.cs[q] * step, d.pc.rs[q] * step, null)
        c.restore()
    }

    // ---------------------------------------------------------------- input
    private fun hitBtn(x: Float, y: Float): Int = when {
        game.over && overT >= 0 && game.canUndo && bOverUndo.contains(x, y) -> 8
        game.over && overT >= 0 && bAgain.contains(x, y) -> 9
        bHint.contains(x, y) -> 1
        !bUndo.isEmpty && bUndo.contains(x, y) -> 2
        bNew.contains(x, y) -> 3
        bHelp.contains(x, y) -> 5
        bSet.contains(x, y) -> 6
        bTag.contains(x, y) -> 7
        else -> 0
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x; val y = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = hitBtn(x, y)
                if (pressed == 0 && !game.over) {
                    for (i in 0..2) if (slotR[i].contains(x, y) && game.tray[i] != null) { startDrag(i, e); break }
                }
            }
            MotionEvent.ACTION_MOVE -> { drag?.let { moveDrag(x, y) }; if (pressed != 0 && hitBtn(x, y) != pressed) pressed = 0 }
            MotionEvent.ACTION_UP -> {
                if (drag != null) endDrag(true)
                else if (pressed != 0 && hitBtn(x, y) == pressed) onButton(pressed)
                pressed = 0
            }
            MotionEvent.ACTION_CANCEL -> { endDrag(false); pressed = 0 }
        }
        return true
    }

    private fun startDrag(i: Int, e: MotionEvent) {
        val s = game.tray[i] ?: return; val pc = PIECES[s.id]
        val mouse = e.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE
        var fx = .5f; var fy = .5f
        if (!mouse) { val m = miniR[i]; fx = ((e.x - m.left) / m.width()).coerceIn(0f, 1f); fy = ((e.y - m.top) / m.height()).coerceIn(0f, 1f) }
        val d = Drag(i, pc, col(s.g), fx, fy, if (mouse) 0f else step * settings.liftCells)
        d.px = e.x; drag = d
        sound.play("pick"); sound.buzz(8)
        moveDrag(e.x, e.y)
    }

    private fun moveDrag(x: Float, y: Float) {
        val d = drag ?: return
        d.left = x - d.fx * d.w; d.top = y - d.fy * d.h - d.lift
        d.vt = ((x - d.px) * .9f / dp * 1.2f).coerceIn(-9f, 9f); d.px = x
        val c = ((d.left - bx) / step).roundToInt(); val r = ((d.top - by) / step).roundToInt()
        d.overBoard = r > -d.pc.h && c > -d.pc.w && r < N && c < N
        val ok = fits(game.board, d.pc, r, c); val key = if (ok) r * N + c else -1
        if (key == d.key) return
        d.key = key; clearMarks()
        if (ok) {
            d.tr = r; d.tc = c
            if (settings.ghost) {
                val a = applyPiece(game.board, d.pc, r, c, 1)
                ghostCol = d.col
                for (q in 0 until d.pc.n) ghost[(r + d.pc.rs[q]) * N + c + d.pc.cs[q]] = true
                for (k in a.cl) hit[k] = true
                a.rows.forEach { hitRows.add(it) }; a.cols.forEach { hitCols.add(it) }
            }
        } else { d.tr = -1; d.tc = -1 }
    }

    private fun clearMarks() { ghost.fill(false); hit.fill(false); hintC.fill(false); hitRows.clear(); hitCols.clear() }

    private fun endDrag(commit: Boolean) {
        val d = drag ?: return
        drag = null; clearMarks()
        if (commit && d.tr >= 0) doPlace(d.i, d.tr, d.tc)
        else if (commit && d.overBoard) sound.play("nope")
    }

    private fun onButton(id: Int) {
        when (id) {
            1 -> hint()
            2, 8 -> if (game.undo()) { sound.play("click"); resetEffects(); restartDealAnim(); showPop("Undo", null) }
            3, 9 -> { sound.play("click"); game.newGame(); resetEffects(); restartDealAnim(); sound.play("deal", 1f, 80) }
            5 -> { sound.play("click"); act.showHelp() }
            6, 7 -> { sound.play("click"); act.showSettings() }
        }
    }

    private fun hint() {
        if (game.over || game.hintsLeft == 0) return
        sound.play("click")
        val h = game.useHint()
        clearMarks()
        if (h == null) { showPop("No safe line left", null); return }
        val s = game.tray[h.first] ?: return; val pc = PIECES[s.id]; val mv = h.second
        ghostCol = col(s.g)
        for (q in 0 until pc.n) { val k = (mv.r + pc.rs[q]) * N + mv.c + pc.cs[q]; ghost[k] = true; hintC[k] = true }
        hintUntil = now() + 1800
    }

    fun shake(n: Int) {
        val lv = (n * an.shake).roundToInt(); if (!settings.shake || lv <= 0) return
        shakeLv = min(3, lv); shakeT = now()
    }

    private fun startDim() { val t = now(); for (k in 0 until 64) if (game.board[k] != 0) dimT[k] = t + (k / N) * 60L }

    private fun doPlace(i: Int, r: Int, c: Int) {
        val o = game.place(i, r, c)
        val t = now()
        sound.play("place")
        val a = o.applied
        for (k in o.placed) if (game.board[k] != 0) landT[k] = t
        if (o.lines > 0) {
            showPop(o.pop ?: "", o.sub)
            shake(o.lines + if (o.streak > 2) 1 else 0)
            sound.clear(o.lines, o.streak)
            if (o.allClear) sound.play("allclear")
            if (o.lines > 1) sound.buzz(30, 40, 50) else sound.buzz(35)
            val pcs = o.piece!!; val crr = r + pcs.h / 2f; val ccc = c + pcs.w / 2f
            if (an.beam) {
                for ((n, row) in a.rows.withIndex()) beams.add(Beam(true, row, ccc / 8f, th.colors[(row + n) % 8], t))
                for ((n, cl) in a.cols.withIndex()) beams.add(Beam(false, cl, crr / 8f, th.colors[(cl + 3 + n) % 8], t))
            }
            var maxD = 0
            for (k in a.cl) {
                val dist = hypot((k / N) + .5f - crr, (k % N) + .5f - ccc); val dly = (dist * 35).roundToInt(); maxD = max(maxD, dly)
                clrT[k] = t + dly; clrCol[k] = col(a.before[k]); clrRot[k] = (rnd.nextFloat() - .5f) * 90; landT[k] = -1
                bursts.add(Burst(t + dly + 90, k, clrCol[k], if (o.streak > 2) 9 else 6))
            }
            if (o.allClear) { val w0 = t + maxD + 440; for (k in 0 until 64) { waveT[k] = w0 + ((k / N) + (k % N)) * 45L; waveCol[k] = th.colors[((k / N) + (k % N)) % 8] } }
        } else sound.buzz(12)
        for (call in o.calls) addCall(call.text, call.big, call.delay)
        if (o.comboLost) { showPop("Combo lost", null); sound.play("lost") }
        if (o.dealt) { restartDealAnim(); sound.play("deal", 1f, if (o.lines > 0) 380 else 120) }
        if (o.over) { overT = t; startDim(); sound.play("over"); sound.buzz(60, 80, 120) }
    }

    fun cancelDrag() { endDrag(false) }
}
