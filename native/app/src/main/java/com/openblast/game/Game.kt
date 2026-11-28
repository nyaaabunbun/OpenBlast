package com.openblast.game

import android.content.SharedPreferences
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.roundToInt

const val N = 8

fun fits(b: IntArray, p: Piece, r: Int, c: Int): Boolean {
    if (r < 0 || c < 0 || r + p.h > N || c + p.w > N) return false
    for (i in 0 until p.n) if (b[(r + p.rs[i]) * N + c + p.cs[i]] != 0) return false
    return true
}

fun anyFit(b: IntArray, p: Piece): Boolean {
    for (r in 0..N - p.h) for (c in 0..N - p.w) if (fits(b, p, r, c)) return true
    return false
}

class Applied(val b: IntArray, val before: IntArray, val lines: Int, val cl: IntArray, val rows: IntArray, val cols: IntArray)

/** Place, then clear every full row and column. */
fun applyPiece(b: IntArray, p: Piece, r: Int, c: Int, v: Int): Applied {
    val nb = b.copyOf()
    for (i in 0 until p.n) nb[(r + p.rs[i]) * N + c + p.cs[i]] = v
    val rows = ArrayList<Int>(); val cols = ArrayList<Int>()
    for (i in 0 until N) {
        var fr = true; var fc = true
        for (j in 0 until N) { if (nb[i * N + j] == 0) fr = false; if (nb[j * N + i] == 0) fc = false }
        if (fr) rows.add(i); if (fc) cols.add(i)
    }
    val mark = BooleanArray(N * N)
    for (i in rows) for (j in 0 until N) mark[i * N + j] = true
    for (i in cols) for (j in 0 until N) mark[j * N + i] = true
    val before = nb.copyOf()
    val cl = ArrayList<Int>()
    for (k in 0 until N * N) if (mark[k]) { nb[k] = 0; cl.add(k) }
    return Applied(nb, before, rows.size + cols.size, cl.toIntArray(), rows.toIntArray(), cols.toIntArray())
}

/** Allocation-free version for the solver: writes the result into out, returns lines cleared. */
private fun applyLite(b: IntArray, p: Piece, r: Int, c: Int, out: IntArray): Int {
    System.arraycopy(b, 0, out, 0, N * N)
    for (i in 0 until p.n) out[(r + p.rs[i]) * N + c + p.cs[i]] = 1
    var fullR = 0; var fullC = 0
    for (i in 0 until N) {
        var fr = true; var fc = true
        for (j in 0 until N) { if (out[i * N + j] == 0) fr = false; if (out[j * N + i] == 0) fc = false }
        if (fr) fullR = fullR or (1 shl i); if (fc) fullC = fullC or (1 shl i)
    }
    if (fullR == 0 && fullC == 0) return 0
    for (i in 0 until N) for (j in 0 until N) if ((fullR shr i) and 1 == 1 || (fullC shr j) and 1 == 1) out[i * N + j] = 0
    return Integer.bitCount(fullR) + Integer.bitCount(fullC)
}

class Move(val k: Int, val r: Int, val c: Int)

private val BUFS = Array(4) { IntArray(N * N) }

/** Depth-first search over every order and position, applying clears between pieces.
 *  need=true also demands that at least one line clears along the way. */
fun solve(b: IntArray, rem: IntArray, need: Boolean, depth: Int = 0): Move? {
    if (rem.size == 1) {
        val p = PIECES[rem[0]]
        for (r in 0..N - p.h) for (c in 0..N - p.w) if (fits(b, p, r, c)) {
            if (!need || applyLite(b, p, r, c, BUFS[3]) > 0) return Move(0, r, c)
        }
        return null
    }
    val seen = HashSet<Int>()
    for (k in rem.indices) {
        val id = rem[k]; if (!seen.add(id)) continue
        val p = PIECES[id]
        val rest = IntArray(rem.size - 1); var j = 0
        for (q in rem.indices) if (q != k) rest[j++] = rem[q]
        val buf = BUFS[depth]
        for (r in 0..N - p.h) for (c in 0..N - p.w) if (fits(b, p, r, c)) {
            val lines = applyLite(b, p, r, c, buf)
            if (solve(buf, rest, need && lines == 0, depth + 1) != null) return Move(k, r, c)
        }
    }
    return null
}

class Slot(val id: Int, val g: Int)
class Call(val text: String, val big: Boolean, val delay: Int)

class Outcome {
    lateinit var applied: Applied
    var placed = IntArray(0)
    var piece: Piece? = null
    var r = 0; var c = 0; var color = 1
    var lines = 0; var streak = 0
    var pop: String? = null; var sub: String? = null
    val calls = ArrayList<Call>()
    var allClear = false; var dealt = false; var comboLost = false; var over = false
}

class Settings(private val sp: SharedPreferences) {
    var theme = sp.getString("theme", "rainbow")!!
    var pack = sp.getString("pack", "arcade")!!
    var anim = sp.getString("anim", "blast")!!
    var diff = sp.getString("diff", "normal")!!
    var sound = sp.getBoolean("sound", true)
    var volume = sp.getFloat("volume", .7f)
    var vibrate = sp.getBoolean("vibrate", true)
    var shake = sp.getBoolean("shake", true)
    var particles = sp.getBoolean("particles", true)
    var ghost = sp.getBoolean("ghost", true)
    var lift = sp.getString("lift", "medium")!!
    fun save() {
        sp.edit().putString("theme", theme).putString("pack", pack).putString("anim", anim).putString("diff", diff)
            .putBoolean("sound", sound).putFloat("volume", volume).putBoolean("vibrate", vibrate)
            .putBoolean("shake", shake).putBoolean("particles", particles).putBoolean("ghost", ghost)
            .putString("lift", lift).apply()
    }
    val liftCells get() = when (lift) { "small" -> .9f; "large" -> 2.4f; else -> 1.6f }
}

class Game(private val sp: SharedPreferences, val settings: Settings) {
    var board = IntArray(N * N)
    var tray = arrayOfNulls<Slot>(3)
    var score = 0; var streak = 0; var setClear = false
    var undosLeft = 0; var hintsLeft = 0; var graceUsed = 0
    var over = false; var best = 0
    private val hist = ArrayList<String>()
    // callout bookkeeping
    private var lastPlaceT = 0L; private var lastWasClear = false; var setT = 0L
    private var setClears = 0; private var cleanSets = 0; private var nextMile = 1000
    private var bestBefore = 0; private var bestAnnounced = false; private var playT0 = 0L
    private val timeMarks = HashSet<Int>()
    private var wt = FloatArray(PIECES.size); private var tot = 0f
    private val rnd = java.util.Random()

    val d get() = diffOf(settings.diff)
    val canUndo get() = d.undo != 0 && hist.isNotEmpty() && (undosLeft == INF || undosLeft > 0)

    fun setWeights() {
        val w = d.w
        for (i in PIECES.indices) wt[i] = PIECES[i].wt * w[sizeClass(PIECES[i].n)]
        tot = wt.sum()
    }

    private fun pick(): Int {
        var x = rnd.nextFloat() * tot
        for (i in PIECES.indices) { x -= wt[i]; if (x <= 0) return i }
        return 0
    }

    fun deal() {
        var ids: IntArray? = null
        val now = SystemClock.uptimeMillis()
        fun tryFor(need: Boolean, ms: Long): IntArray? {
            val t0 = SystemClock.uptimeMillis()
            while (SystemClock.uptimeMillis() - t0 < ms) {
                val t = intArrayOf(pick(), pick(), pick()); if (solve(board, t, need) != null) return t
            }
            repeat(120) {
                val t = IntArray(3) { SMALL[rnd.nextInt(SMALL.size)] }; if (solve(board, t, need) != null) return t
            }
            return null
        }
        if (d.fairEach) { // Insane: each piece fits on its own, the three together may not
            while (ids == null && SystemClock.uptimeMillis() - now < 120) {
                val t = intArrayOf(pick(), pick(), pick()); if (t.all { anyFit(board, PIECES[it]) }) ids = t
            }
        } else {
            if (d.need == NEED_ALWAYS || (d.need == NEED_COMBO && streak > 0)) ids = tryFor(true, 300)
            if (ids == null) ids = tryFor(false, 150)
        }
        if (ids == null) ids = intArrayOf(0, 0, 0) // three singles always fit: every row keeps a gap
        val order = (0 until 8).shuffled()
        tray = Array(3) { Slot(ids[it], order[it] + 1) }
    }

    private fun resetHooks() {
        lastPlaceT = 0; lastWasClear = false; setT = SystemClock.uptimeMillis(); setClears = 0; cleanSets = 0
        nextMile = (score / 1000 + 1) * 1000; bestBefore = best; bestAnnounced = score >= best
        playT0 = SystemClock.uptimeMillis(); timeMarks.clear()
    }

    fun newGame() {
        score = 0; resetHooks(); hist.clear(); undosLeft = d.undo; hintsLeft = d.hints; graceUsed = 0
        board = IntArray(N * N); streak = 0; setClear = false; over = false
        deal(); save()
    }

    // ---- persistence: each difficulty keeps its own best score and game in progress
    private fun kb() = "best_" + settings.diff
    private fun ks() = "state_" + settings.diff
    fun loadBest() { best = sp.getInt(kb(), 0) }
    fun saveBest() { sp.edit().putInt(kb(), best).apply() }
    fun bestOf(diff: String) = sp.getInt("best_$diff", 0)
    fun resetBest() { best = score; saveBest() }

    private fun encode(): String = buildString {
        append(board.joinToString(",")); append('|')
        append(tray.joinToString(",") { if (it == null) "-" else "${it.id}:${it.g}" }); append('|')
        append("$score|$streak|${if (setClear) 1 else 0}|$undosLeft|$hintsLeft|$graceUsed|$setClears|$cleanSets")
    }

    private fun decode(s: String): Boolean = try {
        val f = s.split('|')
        val b = f[0].split(',').map { it.toInt() }.toIntArray()
        if (b.size != N * N) false else {
            board = b
            tray = f[1].split(',').map { if (it == "-") null else it.split(':').let { q -> Slot(q[0].toInt(), q[1].toInt()) } }.toTypedArray()
            score = f[2].toInt(); streak = f[3].toInt(); setClear = f[4] == "1"
            undosLeft = f[5].toInt(); hintsLeft = f[6].toInt(); graceUsed = f[7].toInt()
            setClears = f.getOrNull(8)?.toInt() ?: 0; cleanSets = f.getOrNull(9)?.toInt() ?: 0
            true
        }
    } catch (e: Exception) { false }

    fun save() { if (!over) sp.edit().putString(ks(), encode()).apply() }

    /** Resume this difficulty's game, or start a new one. Returns true if a new game was dealt. */
    fun start(): Boolean {
        setWeights(); loadBest(); over = false; hist.clear()
        val s = sp.getString(ks(), null)
        if (s != null && decode(s)) { val sc = setClears; val cs = cleanSets; resetHooks(); setClears = sc; cleanSets = cs; checkOver(); return false }
        newGame(); return true
    }

    private fun snapshot() { hist.add(encode()); if (hist.size > 40) hist.removeAt(0) }

    fun undo(): Boolean {
        if (!canUndo) return false
        decode(hist.removeAt(hist.size - 1))
        if (undosLeft != INF) undosLeft--
        over = false; save(); return true
    }

    fun useHint(): Pair<Int, Move>? {
        if (over || hintsLeft == 0) return null
        if (hintsLeft != INF) { hintsLeft--; save() }
        val slots = tray.indices.filter { tray[it] != null }
        val ids = slots.map { tray[it]!!.id }.toIntArray()
        val mv = (if (streak > 0 && !setClear) solve(board, ids, true) else null) ?: solve(board, ids, false) ?: return null
        return slots[mv.k] to mv
    }

    fun checkOver(): Boolean {
        val left = tray.filterNotNull()
        if (left.isNotEmpty() && left.none { anyFit(board, PIECES[it.id]) }) {
            over = true
            if (!canUndo) sp.edit().remove(ks()).apply()
            return true
        }
        return false
    }

    private fun pickOne(vararg a: String) = a[rnd.nextInt(a.size)]

    fun place(i: Int, r: Int, c: Int): Outcome {
        val o = Outcome()
        snapshot()
        val t = tray[i]!!; val p = PIECES[t.id]; val mult = d.mult
        val fill = board.count { it != 0 } / 64f
        val a = applyPiece(board, p, r, c, t.g)
        o.applied = a; o.piece = p; o.r = r; o.c = c; o.color = t.g; o.lines = a.lines
        o.placed = IntArray(p.n) { (r + p.rs[it]) * N + c + p.cs[it] }
        var gain = max(1, (p.n * mult).roundToInt()); var cd = 0
        val now = SystemClock.uptimeMillis()
        val quick = lastPlaceT > 0 && now - lastPlaceT < 1800; lastPlaceT = now
        if (a.lines > 0) {
            streak++; setClear = true; setClears++
            val g = (a.lines * a.lines * 10 * streak * mult).roundToInt(); gain += g
            val words = mapOf(2 to "Double!", 3 to "Triple!", 4 to "Quad!", 5 to "Mega blast!", 6 to "Ultra blast!")
            var txt = (if (a.lines > 1) words[minOf(6, a.lines)] else pickOne("Nice!", "Sweet!", "Clean!", "Smooth!", "Tidy!")) + " +" + g
            o.allClear = a.b.all { it == 0 }
            if (o.allClear) { val bc = (300 * mult).roundToInt(); gain += bc; txt = "Board clear! +" + (g + bc) }
            o.pop = txt; o.sub = if (streak > 1) "Combo ×$streak" else null
            val ms = mapOf(3 to "On fire!", 5 to "Unstoppable!", 8 to "Blazing!", 10 to "Combo ×10!", 15 to "Untouchable!",
                20 to "Legendary run!", 25 to "Combo ×25!", 30 to "Are you even human?", 40 to "Combo ×40!", 50 to "Absolute machine!")
            val m = ms[streak] ?: if (streak > 50 && streak % 10 == 0) "Combo ×$streak!" else null
            if (m != null) { cd += 250; o.calls.add(Call(m, true, cd)) }
            if (a.rows.isNotEmpty() && a.cols.isNotEmpty()) { cd += 220; o.calls.add(Call("Cross clear!", false, cd)) }
            if (fill >= .6f) { cd += 220; o.calls.add(Call(pickOne("Clutch save!", "Close call!", "Out of the fire!"), false, cd)) }
            if (quick && lastWasClear) { cd += 220; o.calls.add(Call(pickOne("Quick hands!", "Rapid fire!", "Speed demon!"), false, cd)) }
        }
        lastWasClear = a.lines > 0
        val setDone = tray.count { it != null } == 1
        if (setDone) {
            if (setClears == 3) { val pb = (100 * mult).roundToInt(); gain += pb; cd += 260; o.calls.add(Call("Perfect set! +$pb", true, cd)) }
            if (now - setT < 6000) { cd += 220; o.calls.add(Call("Lightning set!", false, cd)) }
            if (setClear) {
                cleanSets++
                if (cleanSets == 3 || cleanSets == 5 || (cleanSets >= 10 && cleanSets % 10 == 0)) { cd += 220; o.calls.add(Call("$cleanSets clean sets in a row", false, cd)) }
            } else cleanSets = 0
            setClears = 0
        }
        score += gain
        if (score >= nextMile) {
            var m = nextMile
            while (score >= nextMile) { m = nextMile; nextMile += if (nextMile < 10000) 1000 else 5000 }
            cd += 260; o.calls.add(Call(String.format("%,d points!", m), m % 5000 == 0, cd))
        }
        if (!bestAnnounced && bestBefore > 0 && score > bestBefore) { bestAnnounced = true; cd += 280; o.calls.add(Call("New best score!", true, cd)) }
        val mins = (now - playT0) / 60000.0; var tm = 0
        for (mk in intArrayOf(3, 5, 10, 15, 20, 30, 45, 60)) if (mins >= mk && timeMarks.add(mk)) tm = mk
        if (tm > 0) { cd += 220; o.calls.add(Call("$tm minutes in, still going", false, cd)) }
        if (score > best) { best = score; saveBest() }
        tray[i] = null
        board = a.b
        if (tray.all { it == null }) {
            if (setClear) graceUsed = 0
            else if (streak > 0) {
                if (graceUsed < d.grace) { graceUsed++; o.calls.add(Call("Combo saved by a spare set", false, 200)) }
                else { streak = 0; graceUsed = 0; o.comboLost = true }
            }
            setClear = false; deal(); setT = now; o.dealt = true
        }
        o.streak = streak
        o.over = checkOver()
        if (!o.over) save()
        return o
    }
}
