package com.openblast.game

import android.graphics.*
import kotlin.math.*

/** CSS-style cubic-bezier timing function. */
class Bez(private val x1: Float, private val y1: Float, private val x2: Float, private val y2: Float) {
    private fun bx(t: Float) = 3 * x1 * t * (1 - t) * (1 - t) + 3 * x2 * t * t * (1 - t) + t * t * t
    private fun by(t: Float) = 3 * y1 * t * (1 - t) * (1 - t) + 3 * y2 * t * t * (1 - t) + t * t * t
    private fun dx(t: Float) = 3 * x1 * (1 - t) * (1 - t) + 6 * (x2 - x1) * t * (1 - t) + 3 * (1 - x2) * t * t
    fun at(x: Float): Float {
        if (x <= 0f) return 0f; if (x >= 1f) return 1f
        var t = x
        repeat(8) { val d = dx(t); if (abs(d) < 1e-5f) return@repeat; t -= (bx(t) - x) / d; t = t.coerceIn(0f, 1f) }
        return by(t)
    }
}

object E {
    val linear = Bez(0f, 0f, 1f, 1f)
    val ease = Bez(.25f, .1f, .25f, 1f)
    val easeIn = Bez(.42f, 0f, 1f, 1f)
    val easeOut = Bez(0f, 0f, .58f, 1f)
    val easeInOut = Bez(.42f, 0f, .58f, 1f)
}

fun steps(u: Float, n: Int) = floor(u * n).coerceAtMost(n.toFloat()) / n

/** Keyframe track: stops (0..1) with values; easing applied per segment, like CSS. */
fun kf(t: Float, stops: FloatArray, vals: FloatArray, ez: Bez?, stepN: Int = 0): Float {
    if (t <= stops[0]) return vals[0]
    for (i in 1 until stops.size) if (t <= stops[i]) {
        var u = (t - stops[i - 1]) / (stops[i] - stops[i - 1])
        u = if (stepN > 0) steps(u, stepN) else ez?.at(u) ?: u
        return vals[i - 1] + (vals[i] - vals[i - 1]) * u
    }
    return vals.last()
}

/** Pose of one animated tile: scale x/y, offset (in tile sizes), rotation, opacity, flash. */
class Pose { var sx = 1f; var sy = 1f; var tx = 0f; var ty = 0f; var rot = 0f; var a = 1f; var flash = 0f
    fun reset(): Pose { sx = 1f; sy = 1f; tx = 0f; ty = 0f; rot = 0f; a = 1f; flash = 0f; return this } }

private val B_BLAST_LAND = Bez(.22f, 1.4f, .36f, 1f)
private val B_DISSOLVE = Bez(.55f, 0f, .8f, .3f)
private val B_SHATTER = Bez(.5f, 0f, 1f, .5f)
private val B_JELLY = Bez(.3f, 1.6f, .4f, 1f)
private val B_DEAL = Bez(.3f, 1.5f, .5f, 1f)
private val B_DEAL_SH = Bez(.3f, 1.6f, .5f, 1f)
private val B_CH = Bez(.2f, 1.6f, .4f, 1f)
private val B_CH_SH = Bez(.3f, 1.8f, .5f, 1f)
val B_RISE = Bez(.3f, 0f, .3f, 1f)
val B_COIN = Bez(.2f, 1.4f, .4f, 1f)
val B_BEAM = Bez(.2f, .7f, .3f, 1f)

object Motion {
    fun landDur(a: Anim) = when (a.key) { "smooth" -> 380; "pixel" -> 300; "neon" -> 550; "shatter" -> 260; "jelly" -> 650; else -> 420 }
    fun clearDur(a: Anim) = when (a.key) { "pixel" -> 480; "neon" -> 650; "shatter" -> 520; "jelly" -> 580; else -> 550 }

    /** Landing. ms = time since land. */
    fun land(a: Anim, ms: Float, p: Pose): Boolean {
        val t = ms / landDur(a); if (t >= 1f && ms >= 350) return false
        val u = t.coerceIn(0f, 1f)
        when (a.key) {
            "smooth" -> { val e = E.easeOut.at(u); p.a = .15f + .85f * e; val s = .86f + .14f * e; p.sx = s; p.sy = s }
            "pixel" -> { val s = 1.3f - .3f * steps(u, 3); p.sx = s; p.sy = s }
            "neon" -> { val s = 1.12f - .12f * E.easeOut.at(u); p.sx = s; p.sy = s }
            "shatter" -> { p.ty = kf(u, floatArrayOf(0f, .8f, 1f), floatArrayOf(-.35f, .05f, 0f), E.easeIn); p.a = .5f + .5f * E.easeIn.at(u) }
            "jelly" -> {
                val st = floatArrayOf(0f, .3f, .55f, .75f, 1f)
                p.sx = kf(u, st, floatArrayOf(1.35f, .85f, 1.08f, .97f, 1f), B_JELLY); p.sy = kf(u, st, floatArrayOf(.65f, 1.2f, .94f, 1.03f, 1f), B_JELLY)
            }
            else -> { val s = kf(u, floatArrayOf(0f, .55f, 1f), floatArrayOf(1.18f, .95f, 1f), B_BLAST_LAND); p.sx = s; p.sy = s }
        }
        val f = (ms / 350f).coerceIn(0f, 1f); p.flash = .55f * (1f - E.easeOut.at(f))
        return true
    }

    /** Clearing. ms = time since this tile's clear began (after its delay). rot = shatter's random spin. */
    fun clear(a: Anim, ms: Float, rot: Float, p: Pose): Boolean {
        val dur = clearDur(a).toFloat(); if (ms >= max(dur, 550f)) return false
        val u = (ms / dur).coerceIn(0f, 1f)
        when (a.key) {
            "smooth" -> { val e = E.easeIn.at(u); p.a = 1 - e; val s = 1 - .1f * e; p.sx = s; p.sy = s }
            "pixel" -> { val s = kf(u, floatArrayOf(0f, .5f, 1f), floatArrayOf(1f, .6f, 0f), null, 4); p.sx = s; p.sy = s; p.a = 1 - steps(u, 4) }
            "neon" -> { val e = E.easeOut.at(u); val s = 1 + .35f * e; p.sx = s; p.sy = s; p.a = 1 - e }
            "shatter" -> {
                val st = floatArrayOf(0f, .15f, 1f)
                p.tx = kf(u, st, floatArrayOf(0f, .05f, 0f), B_SHATTER); p.ty = kf(u, st, floatArrayOf(0f, -.07f, 1.5f), B_SHATTER)
                p.rot = kf(u, st, floatArrayOf(0f, 4f, rot), B_SHATTER); val s = kf(u, st, floatArrayOf(1f, 1f, .6f), B_SHATTER); p.sx = s; p.sy = s
                p.a = 1 - B_SHATTER.at(u)
            }
            "jelly" -> {
                val st = floatArrayOf(0f, .25f, .5f, 1f)
                p.sx = kf(u, st, floatArrayOf(1f, 1.25f, .8f, 0f), E.easeIn); p.sy = kf(u, st, floatArrayOf(1f, .75f, 1.3f, 1.6f), E.easeIn); p.a = 1 - E.easeIn.at(u)
            }
            else -> {
                val s = kf(u, floatArrayOf(0f, .18f, 1f), floatArrayOf(1f, 1.1f, .1f), B_DISSOLVE); p.sx = s; p.sy = s
                p.rot = 45f * B_DISSOLVE.at(u); p.a = 1 - B_DISSOLVE.at(u)
            }
        }
        val f = (ms / 550f).coerceIn(0f, 1f)
        p.flash = when (a.key) {
            "smooth" -> kf(f, floatArrayOf(0f, .3f, 1f), floatArrayOf(0f, .3f, 0f), E.easeOut)
            "pixel" -> kf(f, floatArrayOf(0f, .18f, .6f, 1f), floatArrayOf(0f, .75f, 0f, 0f), null, 3)
            else -> kf(f, floatArrayOf(0f, .18f, .6f, 1f), floatArrayOf(0f, .75f, 0f, 0f), E.easeOut)
        }
        return true
    }

    /** New tray piece arriving. dp = density for pixel offsets. */
    fun deal(a: Anim, ms: Float, dp: Float, p: Pose): Boolean {
        val dur = when (a.key) { "smooth" -> 550f; "pixel" -> 400f; "neon" -> 600f; "shatter" -> 400f; "jelly" -> 700f; else -> 450f }
        if (ms < 0) { p.a = 0f; return true }
        if (ms >= dur) return false
        val u = ms / dur
        when (a.key) {
            "smooth" -> { val e = E.easeOut.at(u); p.a = e; p.ty = 14 * dp * (1 - e) }
            "pixel" -> { val e = steps(u, 4); p.a = e; p.ty = 28 * dp * (1 - e) }
            "neon" -> { val e = E.easeOut.at(u); p.a = e; val s = 1.25f - .25f * e; p.sx = s; p.sy = s }
            "shatter" -> { val e = B_DEAL_SH.at(u); p.a = min(1f, e); p.ty = -40 * dp * (1 - e); p.rot = -10 * (1 - e) }
            "jelly" -> {
                val st = floatArrayOf(0f, .4f, .7f, 1f)
                p.sx = kf(u, st, floatArrayOf(0f, 1.2f, .92f, 1f), B_JELLY); p.sy = kf(u, st, floatArrayOf(0f, .8f, 1.08f, 1f), B_JELLY)
            }
            else -> { val e = B_DEAL.at(u); p.a = min(1f, u * 3); p.ty = 30 * dp * (1 - e); val s = .4f + .6f * e; p.sx = s; p.sy = s; p.rot = -12 * (1 - e) }
        }
        return true
    }

    fun letterDelay(a: Anim) = when (a.key) { "smooth" -> 22f; "pixel" -> 40f; "neon" -> 30f; "shatter" -> 24f; "jelly" -> 28f; else -> 26f }

    /** One popup letter. em = font size in px, r = random tilt for Shatter. */
    fun letter(a: Anim, ms: Float, em: Float, r: Float, p: Pose) {
        val dur = when (a.key) { "smooth" -> 450f; "pixel" -> 320f; "neon" -> 650f; "shatter" -> 480f; "jelly" -> 700f; else -> 550f }
        if (ms <= 0) { p.a = 0f; return }
        val u = (ms / dur).coerceIn(0f, 1f)
        when (a.key) {
            "smooth" -> { val e = E.easeOut.at(u); p.a = e; p.ty = .35f * em * (1 - e) }
            "pixel" -> { val e = steps(u, 3); p.a = e; p.ty = -.8f * em * (1 - e) }
            "neon" -> { p.a = kf(u, floatArrayOf(0f, .6f, 1f), floatArrayOf(0f, 1f, 1f), E.easeOut); val s = kf(u, floatArrayOf(0f, .6f, 1f), floatArrayOf(1.6f, .95f, 1f), E.easeOut); p.sx = s; p.sy = s }
            "shatter" -> { val e = B_CH_SH.at(u); p.a = min(1f, u * 2.5f); p.ty = -1.3f * em * (1 - e); p.rot = r * (1 - e) }
            "jelly" -> {
                val st = floatArrayOf(0f, .4f, .7f, 1f)
                p.sx = kf(u, st, floatArrayOf(0f, 1.3f, .9f, 1f), B_JELLY); p.sy = kf(u, st, floatArrayOf(1.6f, .7f, 1.1f, 1f), B_JELLY)
                p.a = kf(u, floatArrayOf(0f, .4f, 1f), floatArrayOf(0f, 1f, 1f), B_JELLY)
            }
            else -> { val e = B_CH.at(u); p.a = min(1f, u * 2.5f); p.ty = .7f * em * (1 - e); val s = .2f + .8f * e; p.sx = s; p.sy = s; p.rot = -24 * (1 - e) }
        }
    }
}

/** Pre-rendered bevelled tiles, one bitmap per colour and size: drawing a tile is a single bitmap blit. */
class Tiles(private val dp: Float) {
    private val cache = HashMap<Long, Bitmap>()
    var glowPad = 0f; private set

    fun clear() { cache.values.forEach { it.recycle() }; cache.clear() }

    fun get(color: Int, size: Int, glow: Boolean): Bitmap {
        val key = (color.toLong() shl 20) or (size.toLong() shl 1) or (if (glow) 1L else 0L)
        return cache.getOrPut(key) { make(color, size, glow) }
    }

    private fun make(color: Int, size: Int, glow: Boolean): Bitmap {
        val pad = if (glow) (10 * dp).roundToInt() else 0
        if (glow) glowPad = pad.toFloat()
        val bm = Bitmap.createBitmap(size + pad * 2, size + pad * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val s = size.toFloat(); val o = pad.toFloat()
        if (glow) {
            p.color = color; p.alpha = 150; p.maskFilter = BlurMaskFilter(5 * dp, BlurMaskFilter.Blur.NORMAL)
            c.drawRect(o + 2 * dp, o + 2 * dp, o + s - 2 * dp, o + s - 2 * dp, p); p.maskFilter = null
        }
        p.alpha = 255; p.color = color; c.drawRect(o, o, o + s, o + s, p)
        p.shader = LinearGradient(o, o, o + s, o + s, intArrayOf(0x38ffffff, 0x00ffffff, 0x00ffffff), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(o, o, o + s, o + s, p); p.shader = null
        val b = max(2f, s * .075f)
        p.color = 0x2effffff; c.drawRect(o, o, o + b, o + s, p)          // left light
        p.color = 0x2e000000; c.drawRect(o + s - b, o, o + s, o + s, p)  // right shade
        p.color = 0x73ffffff; c.drawRect(o, o, o + s, o + b, p)          // top light
        p.color = 0x52000000; c.drawRect(o, o + s - b, o + s, o + s, p)  // bottom shade
        return bm
    }

    /** Soft glow square used by Neon flashes. */
    fun halo(color: Int, size: Int): Bitmap {
        val key = (color.toLong() shl 20) or (size.toLong() shl 1) or (1L shl 60)
        return cache.getOrPut(key) {
            val pad = (24 * dp).roundToInt()
            val bm = Bitmap.createBitmap(size + pad * 2, size + pad * 2, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = color; p.maskFilter = BlurMaskFilter(14 * dp, BlurMaskFilter.Blur.NORMAL)
            c.drawRect(pad - 6 * dp, pad - 6 * dp, pad + size + 6 * dp, pad + size + 6 * dp, p)
            bm
        }
    }
}

/** Confetti, sparks, pixel debris and glass shards. Frame-rate independent. */
class Particles {
    private class P(
        var x: Float, var y: Float, var vx: Float, var vy: Float, val s: Float, var r: Float, val vr: Float,
        var life: Float, val c: Int, val g: Float, val dk: Float, val sp: Boolean, val px: Boolean, val tri: Boolean
    ) { val hx = FloatArray(5); val hy = FloatArray(5); var hn = 0 }

    private val list = ArrayList<P>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val path = Path()
    private val rnd = java.util.Random()
    private var trail = false
    val active get() = list.isNotEmpty()

    fun burst(a: Anim, cx: Float, cy: Float, w: Float, col: Int, n: Int, k: Float) {
        trail = a.trail
        val cnt = (n * a.parts / 6f).roundToInt()
        repeat(cnt) {
            val ang = if (a.shard) (-PI / 2 + (rnd.nextFloat() - .5) * 2.2).toFloat() else (rnd.nextFloat() * PI * 2).toFloat()
            val v = ((if (a.soft) 1f else 2f) + rnd.nextFloat() * (if (a.soft) 2.5f else 6f)) * k
            list.add(P(cx + if (a.shard) (rnd.nextFloat() - .5f) * w * .6f else 0f, cy, cos(ang) * v, sin(ang) * v - (if (a.shard) 1f else if (a.soft) 1f else 3f) * k,
                (if (a.shard) w * .28f else 3f * k) + rnd.nextFloat() * w * (if (a.pixel) .15f else .22f),
                if (a.pixel) 0f else rnd.nextFloat() * 6, if (a.pixel) 0f else (rnd.nextFloat() - .5f) * (if (a.shard) .25f else .4f),
                1f, if (rnd.nextFloat() < .2f && !a.shard) Color.WHITE else col, a.grav * k, a.decay, false, a.pixel, a.shard))
        }
        repeat(a.spark) {
            val ang = (rnd.nextFloat() * PI * 2).toFloat(); val v = ((if (a.trail) 2f else 1f) + rnd.nextFloat() * (if (a.trail) 4f else 3f)) * k
            list.add(P(cx, cy, cos(ang) * v, sin(ang) * v - 1.5f * k, ((if (a.trail) 4f else 6f) + rnd.nextFloat() * 6) * k, 0f, .2f, 1f, col, a.grav * .5f * k, a.decay * 1.8f, true, false, false))
        }
        while (list.size > 420) list.removeAt(0)
    }

    fun update(dt: Float, maxY: Float) {
        val it = list.iterator()
        val damp = .98f.pow(dt)
        while (it.hasNext()) {
            val p = it.next()
            if (trail) { val i = p.hn % 5; p.hx[i] = p.x; p.hy[i] = p.y; p.hn++ }
            p.x += p.vx * dt; p.y += p.vy * dt; p.vy += p.g * dt; p.vx *= damp; p.r += p.vr * dt; p.life -= p.dk * dt
            if (p.life <= 0 || p.y > maxY + 60) it.remove()
        }
    }

    fun draw(c: Canvas, dp: Float) {
        for (pass in 0..1) for (p in list) {
            if (p.sp != (pass == 1)) continue
            val pt = if (p.sp) add else paint
            val g = 4 * dp // pixel-pack grid
            val x = if (p.px) (p.x / g).roundToInt() * g else p.x
            val y = if (p.px) (p.y / g).roundToInt() * g else p.y
            val sz = if (p.px) max(g, (p.s / g).roundToInt() * g) else p.s * if (p.sp) p.life else 1f
            pt.color = p.c
            if (trail && p.sp && p.hn > 1) {
                val k = min(p.hn, 5)
                for (j in 0 until k) { val i = (p.hn - 1 - j + 5) % 5; pt.alpha = (p.life * 255 * (1 - (j + 1) / 6f) * .6f).toInt().coerceIn(0, 255)
                    val s2 = sz * (1 - j * .15f); c.drawRect(p.hx[i] - s2 / 2, p.hy[i] - s2 / 2, p.hx[i] + s2 / 2, p.hy[i] + s2 / 2, pt) }
            }
            pt.alpha = (p.life * 255).toInt().coerceIn(0, 255)
            c.save(); c.translate(x, y); if (p.r != 0f) c.rotate(Math.toDegrees(p.r.toDouble()).toFloat())
            if (p.tri) {
                path.reset(); path.moveTo(-sz / 2, sz / 2); path.lineTo(sz / 2, sz / 3); path.lineTo(-sz / 6, -sz / 2); path.close()
                c.drawPath(path, pt); pt.color = 0x59ffffff; c.drawRect(-sz / 2, sz / 2 - 2 * dp, -sz / 2 + sz * .6f, sz / 2, pt)
            } else c.drawRect(-sz / 2, -sz / 2, sz / 2, sz / 2, pt)
            c.restore()
        }
    }
}
