package com.openblast.game

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.text.Html
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.*
import kotlin.math.max
import kotlin.math.roundToInt

/** Square on/off switch (no rounded corners anywhere in this game). */
@SuppressLint("ViewConstructor")
class SquareToggle(ctx: Context, var on: Boolean, private val th: Theme, private val onChange: (Boolean) -> Unit) : View(ctx) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((52 * dp).toInt(), (30 * dp).toInt())
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.color = if (on) th.colors[5] else th.well; p.style = Paint.Style.FILL; c.drawRect(0f, 0f, w, h, p)
        p.color = th.cink; p.style = Paint.Style.STROKE; p.strokeWidth = 2 * dp; c.drawRect(dp, dp, w - dp, h - dp, p)
        p.style = Paint.Style.FILL; p.color = if (on) Color.WHITE else th.cink; p.alpha = if (on) 255 else 128
        val k = h - 10 * dp; val x = if (on) w - 5 * dp - k else 5 * dp
        c.drawRect(x, 5 * dp, x + k, 5 * dp + k, p); p.alpha = 255
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) { on = !on; invalidate(); onChange(on) }
        return true
    }
}

/** Eight tiles that land and then clear in the chosen animation style. */
@SuppressLint("ViewConstructor")
class PreviewView(ctx: Context, private val th: Theme) : View(ctx) {
    private val dp = resources.displayMetrics.density
    private val tiles = Tiles(dp); private val parts = Particles(); private val pose = Pose()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val bp = Paint(Paint.FILTER_BITMAP_FLAG)
    private var anim = ANIMS[0]; private var t0 = -1L; private var last = 0L
    override fun onMeasure(w: Int, h: Int) {
        val wd = MeasureSpec.getSize(w).coerceAtMost((340 * dp).toInt())
        setMeasuredDimension(wd, (wd - 12 * dp).roundToInt() / 8 + (12 * dp).roundToInt())
    }
    fun play(a: Anim) { anim = a; t0 = SystemClock.uptimeMillis(); invalidate() }
    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis(); val dt = if (last == 0L) 16f else (now - last).toFloat().coerceAtMost(50f); last = now
        val pad = 6 * dp; val g = 3 * dp; val cell = (width - pad * 2 - 7 * g) / 8; val cpx = max(4, cell.roundToInt())
        p.color = th.caseC; c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        val ms = if (t0 < 0) -1f else (now - t0).toFloat()
        for (i in 0 until 8) {
            val x = pad + i * (cell + g); val y = pad
            p.color = th.well; c.drawRect(x, y, x + cell, y + cell, p)
            if (ms < 0) continue
            val landAt = i * 70f; val clrAt = 900f + kotlin.math.abs(i - 3.5f) * 35
            pose.reset(); var draw = false
            if (ms in landAt..900f) draw = Motion.land(anim, ms - landAt, pose) || true
            else if (ms > 900f && ms < clrAt) draw = true
            else if (ms >= clrAt) draw = Motion.clear(anim, ms - clrAt, (i * 37 % 90 - 45).toFloat(), pose)
            if (draw) {
                val bm = tiles.get(th.colors[i], cpx, false)
                c.save(); c.translate(x + cell / 2 + pose.tx * cell, y + cell / 2 + pose.ty * cell); c.rotate(pose.rot); c.scale(pose.sx, pose.sy)
                bp.alpha = (pose.a.coerceIn(0f, 1f) * 255).toInt(); c.drawBitmap(bm, -cell / 2, -cell / 2, bp); bp.alpha = 255
                if (pose.flash > .01f) { p.color = Color.WHITE; p.alpha = (pose.flash * 255).toInt(); c.drawRect(-cell / 2, -cell / 2, cell / 2, cell / 2, p); p.alpha = 255 }
                c.restore()
            }
            val fire = clrAt + 90
            if (ms >= fire && ms - dt < fire) parts.burst(anim, x + cell / 2, y + cell / 2, cell, th.colors[i], 6, dp)
        }
        parts.update(dt / 16.67f, height + 200f)
        c.save(); c.clipRect(-200f, -200f, width + 200f, height + 400f); parts.draw(c, dp); c.restore()
        if (ms in 0f..2400f || parts.active) postInvalidateOnAnimation()
    }
}

object Ui {
    private fun dp(ctx: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    fun square(color: Int, stroke: Int = 0, sw: Int = 0) = GradientDrawable().apply { setColor(color); cornerRadius = 0f; if (sw > 0) setStroke(sw, stroke) }

    private fun baseDialog(act: MainActivity, th: Theme): Pair<Dialog, LinearLayout> {
        val d = Dialog(act)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val outer = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(th.caseC) }
        val bar = View(act).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, th.colors + th.colors[0]).apply { cornerRadius = 0f }
        }
        outer.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 4f).toInt()))
        val scroll = ScrollView(act)
        val body = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; val p = dp(act, 20f).toInt(); setPadding(p, p, p, p) }
        scroll.addView(body)
        outer.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        d.setContentView(outer)
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val m = act.resources.displayMetrics
            val wide = m.widthPixels > dp(act, 600f)
            w.setLayout(if (wide) dp(act, 560f).toInt() else ViewGroup.LayoutParams.MATCH_PARENT, (m.heightPixels * .9f).toInt())
            w.setGravity(if (wide) Gravity.CENTER else Gravity.BOTTOM)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND); w.setDimAmount(.6f)
        }
        return d to body
    }

    private fun text(act: MainActivity, th: Theme, s: CharSequence, size: Float, tf: Typeface, color: Int = th.cink) = TextView(act).apply {
        text = s; setTextColor(color); textSize = size; typeface = tf; setLineSpacing(0f, 1.25f)
    }

    private fun lp(top: Float, act: MainActivity) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(act, top).toInt() }

    private fun choice(act: MainActivity, th: Theme, label: String, sel: Boolean, tf: Typeface, onClick: () -> Unit) = TextView(act).apply {
        text = label; gravity = Gravity.CENTER; textSize = 14f; typeface = tf
        setTextColor(if (sel) th.btn else th.cink)
        background = if (sel) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, th.colors).apply { cornerRadius = 0f; setStroke(dp(act, 2f).toInt(), th.cink) }
                     else square(th.well)
        minHeight = dp(act, 48f).toInt(); setPadding(4, 4, 4, 4)
        setOnClickListener { onClick() }
    }

    private fun grid(act: MainActivity, cols: Int, views: List<View>): LinearLayout {
        val g = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        val gap = dp(act, 8f).toInt()
        views.chunked(cols).forEachIndexed { ri, row ->
            val r = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
            for (ci in 0 until cols) {
                val v = row.getOrNull(ci) ?: View(act)
                r.addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (ci > 0) leftMargin = gap })
            }
            g.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (ri > 0) topMargin = gap })
        }
        return g
    }

    @Suppress("DEPRECATION")
    fun help(act: MainActivity, th: Theme, archivo: Typeface, inter: Typeface) {
        val (d, body) = baseDialog(act, th)
        body.addView(text(act, th, "How to play", 26f, archivo))
        val html = if (Build.VERSION.SDK_INT >= 24) Html.fromHtml(HOW_TO, Html.FROM_HTML_MODE_LEGACY) else Html.fromHtml(HOW_TO)
        body.addView(text(act, th, html, 15f, inter), lp(12f, act))
        body.addView(gradientButton(act, th, "Got it", inter) { d.dismiss() }, lp(18f, act))
        d.show()
    }

    private fun gradientButton(act: MainActivity, th: Theme, label: String, tf: Typeface, onClick: () -> Unit) = TextView(act).apply {
        text = label; gravity = Gravity.CENTER; textSize = 16f; typeface = tf; setTextColor(th.btn)
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, th.colors).apply { cornerRadius = 0f }
        minHeight = dp(act, 48f).toInt(); setOnClickListener { onClick() }
    }

    private fun row(act: MainActivity, th: Theme, label: String, small: String?, inter: Typeface, right: View): LinearLayout {
        val r = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(act, 52f).toInt() }
        val col = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(act, th, label, 15f, inter))
        if (small != null) col.addView(text(act, th, small, 13f, inter, th.cmute))
        r.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(right)
        return r
    }

    /** Settings sheet. Rebuilds itself when the theme changes so its own colours follow. */
    fun settings(act: MainActivity, s: Settings, g: Game, archivo: Typeface, inter: Typeface, interBold: Typeface, scrollTo: Int = 0) {
        val th = themeOf(s.theme)
        val (d, body) = baseDialog(act, th)
        val scroll = body.parent as ScrollView
        fun h3(t: String) = text(act, th, t, 16f, interBold)
        fun reopen() { val y = scroll.scrollY; d.dismiss(); settings(act, s, g, archivo, inter, interBold, y) }

        body.addView(text(act, th, "Settings", 26f, archivo))
        // difficulty
        body.addView(h3("Difficulty"), lp(14f, act))
        val diffInfo = text(act, th, "", 14f, inter, th.cmute)
        fun diffText() = g.d.info + " Best: " + g.bestOf(s.diff) + "."
        diffInfo.text = diffText()
        body.addView(grid(act, 5, DIFFS.map { df -> choice(act, th, df.name, df.key == s.diff, interBold) {
            if (df.key != s.diff) { g.save(); s.diff = df.key; s.save(); act.onDifficultyChanged(); reopen() } } }), lp(8f, act))
        body.addView(diffInfo, lp(8f, act))
        // animations
        body.addView(h3("Animations"), lp(18f, act))
        val prev = PreviewView(act, th)
        val animInfo = text(act, th, animOf(s.anim).info, 14f, inter, th.cmute)
        val animViews = ArrayList<TextView>()
        ANIMS.forEach { a -> animViews.add(choice(act, th, a.name, a.key == s.anim, interBold) {
            s.anim = a.key; s.save(); act.onLookChanged()
            ANIMS.forEachIndexed { i, b -> val sel = b.key == s.anim; animViews[i].setTextColor(if (sel) th.btn else th.cink)
                animViews[i].background = if (sel) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, th.colors).apply { cornerRadius = 0f; setStroke(dp(act, 2f).toInt(), th.cink) } else square(th.well) }
            animInfo.text = a.info; prev.play(a); act.sound.play("place"); act.sound.clear(1, 2, 900)
        }) }
        body.addView(grid(act, 3, animViews), lp(8f, act))
        body.addView(animInfo, lp(8f, act))
        body.addView(prev, lp(8f, act))
        // theme
        body.addView(h3("Theme"), lp(18f, act))
        body.addView(grid(act, 2, THEMES.map { t ->
            LinearLayout(act).apply {
                orientation = LinearLayout.VERTICAL; val pd = dp(act, 10f).toInt(); setPadding(pd, pd, pd, pd)
                background = square(th.well, th.cink, if (t.key == s.theme) dp(act, 2f).toInt() else 0)
                val sw = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
                for (i in 0 until 5) sw.addView(View(act).apply { setBackgroundColor(t.colors[i]) },
                    LinearLayout.LayoutParams(dp(act, 18f).toInt(), dp(act, 18f).toInt()).apply { rightMargin = dp(act, 3f).toInt() })
                addView(sw)
                addView(text(act, th, t.name, 14f, interBold), lp(6f, act))
                setOnClickListener { s.theme = t.key; s.save(); act.onLookChanged(); act.sound.play("click"); reopen() }
            }
        }), lp(8f, act))
        // sound and feel
        body.addView(h3("Sound and feel"), lp(18f, act))
        body.addView(row(act, th, "Sound effects", null, inter, SquareToggle(act, s.sound, th) { s.sound = it; s.save(); if (it) act.sound.play("click") }))
        body.addView(text(act, th, "Sound pack · tap to hear it", 15f, inter), lp(8f, act))
        val packViews = ArrayList<TextView>()
        PACKS.forEach { pk -> packViews.add(choice(act, th, pk.name, pk.key == s.pack, interBold) {
            s.pack = pk.key; s.save(); act.sound.loadPack()
            PACKS.forEachIndexed { i, b -> val sel = b.key == s.pack; packViews[i].setTextColor(if (sel) th.btn else th.cink)
                packViews[i].background = if (sel) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, th.colors).apply { cornerRadius = 0f; setStroke(dp(act, 2f).toInt(), th.cink) } else square(th.well) }
            act.sound.play("place", 1f, 150); act.sound.clear(2, 3, 300)
        }) }
        body.addView(grid(act, 3, packViews), lp(8f, act))
        val vol = SeekBar(act).apply {
            max = 20; progress = (s.volume * 20).roundToInt()
            thumb = square(th.colors[5]).apply { setSize(dp(act, 18f).toInt(), dp(act, 18f).toInt()) }
            progressDrawable?.setColorFilter(th.colors[5], PorterDuff.Mode.SRC_IN)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, v: Int, user: Boolean) { if (user) { s.volume = v / 20f; s.save() } }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) { act.sound.clear(1, 1) }
            })
        }
        body.addView(row(act, th, "Volume", null, inter, vol.also { it.layoutParams = LinearLayout.LayoutParams(dp(act, 170f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT) }))
        body.addView(row(act, th, "Vibration", null, inter, SquareToggle(act, s.vibrate, th) { s.vibrate = it; s.save(); if (it) act.sound.buzz(30) }))
        body.addView(row(act, th, "Screen shake", null, inter, SquareToggle(act, s.shake, th) { s.shake = it; s.save(); if (it) act.view.shake(2) }))
        body.addView(row(act, th, "Clear particles", null, inter, SquareToggle(act, s.particles, th) { s.particles = it; s.save() }))
        body.addView(row(act, th, "Landing preview", "Shadow and line highlight while dragging", inter, SquareToggle(act, s.ghost, th) { s.ghost = it; s.save() }))
        val lifts = listOf("small" to "Low", "medium" to "Mid", "large" to "High")
        val seg = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
        val segViews = ArrayList<TextView>()
        lifts.forEach { (k, l) ->
            val tv = TextView(act).apply { text = l; gravity = Gravity.CENTER; textSize = 14f; typeface = interBold; setTextColor(th.cink)
                val pd = dp(act, 12f).toInt(); setPadding(pd, 0, pd, 0); minHeight = dp(act, 40f).toInt()
                background = square(th.well, th.cink, if (k == s.lift) dp(act, 2f).toInt() else 0)
                setOnClickListener { s.lift = k; s.save(); act.sound.play("click")
                    lifts.forEachIndexed { i, (kk, _) -> segViews[i].background = square(th.well, th.cink, if (kk == s.lift) dp(act, 2f).toInt() else 0) } } }
            segViews.add(tv); seg.addView(tv)
        }
        body.addView(row(act, th, "Touch lift", "How far above your finger a piece rides", inter, seg))
        // reset best (tap twice)
        var armed = false
        val reset = TextView(act).apply {
            text = "Reset best score (${g.d.name})"; gravity = Gravity.CENTER; textSize = 15f; typeface = interBold; setTextColor(Color.parseColor("#ff6b6b"))
            background = square(Color.TRANSPARENT, Color.parseColor("#ff6b6b"), dp(act, 2f).toInt()); minHeight = dp(act, 46f).toInt()
            val pd = dp(act, 14f).toInt(); setPadding(pd, 0, pd, 0)
            setOnClickListener {
                if (!armed) { armed = true; text = "Tap again to reset"; postDelayed({ armed = false; text = "Reset best score (${g.d.name})" }, 2500); return@setOnClickListener }
                armed = false; g.resetBest(); text = "Best score reset (${g.d.name})"; diffInfo.text = diffText(); act.sound.play("lost")
            }
        }
        body.addView(reset, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(act, 16f).toInt() })
        body.addView(gradientButton(act, th, "Done", interBold) { d.dismiss() }, lp(18f, act))
        d.show()
        if (scrollTo > 0) scroll.post { scroll.scrollTo(0, scrollTo) }
    }
}
