package com.openblast.game

import android.graphics.Color

private fun h(s: String) = Color.parseColor(s)

class Theme(
    val key: String, val name: String,
    val bg: Int, val ink: Int, val mute: Int, val caseC: Int, val well: Int, val btn: Int,
    val colors: IntArray, val light: Boolean = false, cink: Int? = null, cmute: Int? = null
) {
    /** text colour on board-coloured panels (score boxes, dialogs) */
    val cink: Int = cink ?: ink
    val cmute: Int = cmute ?: mute
}

private fun cols(vararg s: String) = IntArray(s.size) { h(s[it]) }

val THEMES = listOf(
    Theme("rainbow", "Rainbow", h("#0c0a12"), h("#f1eefa"), h("#a19bb3"), h("#14111c"), h("#201c2b"), h("#14111c"),
        cols("#ff4d4d", "#ff9a3c", "#ffd93d", "#5ee06a", "#3ad6d6", "#4d8bff", "#9b6bff", "#ff5fc1")),
    Theme("mono", "Grayscale", h("#0b0b0b"), h("#eeeeee"), h("#9a9a9a"), h("#1a1a1a"), h("#262626"), h("#111111"),
        cols("#f0f0f0", "#d2d2d2", "#b4b4b4", "#969696", "#787878", "#c3c3c3", "#e1e1e1", "#a5a5a5")),
    Theme("ocean", "Ocean", h("#04131d"), h("#e6f6ff"), h("#86a9bd"), h("#0a1e2c"), h("#11293b"), h("#04131d"),
        cols("#7fdbff", "#39cccc", "#2ecc9a", "#4d8bff", "#a3e4ff", "#1fa2c9", "#6c7dff", "#b8f2e6")),
    Theme("sunset", "Sunset", h("#1a0a12"), h("#fff0f3"), h("#c49aa8"), h("#250f19"), h("#341722"), h("#1a0a12"),
        cols("#ff5e5b", "#ff9f43", "#ffd166", "#ff7aa2", "#f15bb5", "#c86bfa", "#ffb4a2", "#e8505b")),
    Theme("forest", "Forest", h("#0a130b"), h("#eef6e8"), h("#97ad91"), h("#122014"), h("#1b2d1d"), h("#0a130b"),
        cols("#8bc34a", "#4caf50", "#cddc39", "#c9a37a", "#ffb74d", "#81c784", "#e6ee9c", "#5fa86a")),
    Theme("neon", "Arcade", h("#000000"), h("#ffffff"), h("#9a9a9a"), h("#070707"), h("#141414"), h("#000000"),
        cols("#ff2bd6", "#00f0ff", "#39ff14", "#ffe600", "#ff6a00", "#8a2bff", "#00ff9c", "#ff3355")),
    Theme("aurora", "Aurora", h("#050d14"), h("#e8fff8"), h("#8fb3ad"), h("#0a1820"), h("#12252e"), h("#050d14"),
        cols("#3dffb0", "#2de2e6", "#7a5cff", "#c45cff", "#ff6ec7", "#5effd1", "#4fa8ff", "#b8ff6e")),
    Theme("candy", "Candy", h("#fff1f6"), h("#3a2340"), h("#8a6b8f"), h("#3a2340"), h("#4b3052"), h("#3a2340"),
        cols("#ff8fab", "#ffb3c6", "#ffd6a5", "#fdffb6", "#caffbf", "#9bf6ff", "#a0c4ff", "#bdb2ff"), true, h("#ffffff"), h("#e9cfee")),
    Theme("paper", "Paper", h("#f4f1ea"), h("#1d1b18"), h("#6b665c"), h("#e4dfd3"), h("#d2ccbf"), h("#1d1b18"),
        cols("#e63946", "#f4a261", "#e9c46a", "#2a9d8f", "#457b9d", "#6a4c93", "#ef476f", "#06a77d"), true),
)

fun themeOf(k: String) = THEMES.firstOrNull { it.key == k } ?: THEMES[0]

class Pack(val key: String, val name: String)

val PACKS = listOf(
    Pack("arcade", "Arcade"), Pack("chime", "Chimes"), Pack("retro", "8-bit"), Pack("soft", "Soft"),
    Pack("synth", "Synthwave"), Pack("marimba", "Marimba"), Pack("bubble", "Bubbles"), Pack("lofi", "Lo-fi"),
)

class Anim(
    val key: String, val name: String, val parts: Int, val spark: Int, val grav: Float, val decay: Float,
    val shake: Float, val beam: Boolean, val info: String,
    val soft: Boolean = false, val pixel: Boolean = false, val trail: Boolean = false, val shard: Boolean = false
)

val ANIMS = listOf(
    Anim("blast", "Blast", 6, 3, .28f, .017f, 1f, true, "Punchy pops, light beams and confetti. The default."),
    Anim("smooth", "Smooth", 3, 2, .06f, .011f, 0f, true, "Gentle fades and drifting sparkles. No screen shake.", soft = true),
    Anim("pixel", "Pixel", 8, 0, .4f, .02f, 1f, false, "Stepped, retro motion with chunky pixel debris.", pixel = true),
    Anim("neon", "Neon", 3, 9, .04f, .013f, .6f, true, "Glowing tiles, light trails and bright flashes.", trail = true),
    Anim("shatter", "Shatter", 12, 1, .5f, .012f, 1.4f, false, "Cleared tiles crack and fall as glass shards.", shard = true),
    Anim("jelly", "Jelly", 5, 2, .22f, .016f, .5f, true, "Squishy, springy landings and wobbly clears."),
)

fun animOf(k: String) = ANIMS.firstOrNull { it.key == k } ?: ANIMS[0]

const val INF = -1
const val NEED_ALWAYS = 0
const val NEED_COMBO = 1
const val NEED_NEVER = 2

class Diff(
    val key: String, val name: String, val w: FloatArray, val mult: Float, val undo: Int, val hints: Int,
    val grace: Int, val need: Int, val fairEach: Boolean, val info: String
)

val DIFFS = listOf(
    Diff("breeze", "Breeze", floatArrayOf(2.2f, 1.7f, 1f, .55f, .35f, .08f), .5f, INF, INF, 2, NEED_ALWAYS, false,
        "Mostly small pieces. Every set can clear a line. Your combo survives 2 sets without a clear. Unlimited undo. Scores ×0.5."),
    Diff("easy", "Easy", floatArrayOf(1.5f, 1.3f, 1f, .8f, .6f, .3f), .75f, 5, INF, 1, NEED_COMBO, false,
        "Smaller pieces. Your combo survives 1 set without a clear. 5 undos per game. Scores ×0.75."),
    Diff("normal", "Normal", floatArrayOf(1f, 1f, 1f, 1f, 1f, 1f), 1f, 1, INF, 0, NEED_COMBO, false,
        "The standard game. Every set fits and a live combo can always continue. 1 undo per game. Scores ×1."),
    Diff("hard", "Hard", floatArrayOf(.6f, .8f, 1f, 1.3f, 1.4f, 1.7f), 1.5f, 0, 3, 0, NEED_NEVER, false,
        "Bigger pieces. Sets always fit, but your combo is not protected. 3 hints, no undo. Scores ×1.5."),
    Diff("insane", "Insane", floatArrayOf(.3f, .6f, 1f, 1.5f, 1.8f, 2.6f), 2f, 0, 0, 0, NEED_NEVER, true,
        "Big pieces. Each piece fits on its own, but all three together might not. No hints, no undo. Scores ×2."),
)

fun diffOf(k: String) = DIFFS.firstOrNull { it.key == k } ?: DIFFS[2]

class Piece(val rs: IntArray, val cs: IntArray, val h: Int, val w: Int, val wt: Float) {
    val n get() = rs.size
}

private val SH = listOf(
    "X" to 4f,
    "XX" to 4f, "X|X" to 4f,
    "XXX" to 4f, "X|X|X" to 4f,
    "XXXX" to 3f, "X|X|X|X" to 3f,
    "XXXXX" to 2f, "X|X|X|X|X" to 2f,
    "XX|XX" to 4f,
    "XXX|XXX|XXX" to .6f,
    "XXX|XXX" to 2f, "XX|XX|XX" to 2f,
    "XX|X." to 3f, "XX|.X" to 3f, "X.|XX" to 3f, ".X|XX" to 3f,
    "X.|X.|XX" to 2f, ".X|.X|XX" to 2f, "XX|X.|X." to 2f, "XX|.X|.X" to 2f,
    "XXX|X.." to 2f, "XXX|..X" to 2f, "X..|XXX" to 2f, "..X|XXX" to 2f,
    "XXX|.X." to 2f, ".X.|XXX" to 2f, "X.|XX|X." to 2f, ".X|XX|.X" to 2f,
    ".XX|XX." to 2f, "XX.|.XX" to 2f, "X.|XX|.X" to 2f, ".X|XX|X." to 2f,
    "XXX|X..|X.." to 1.5f, "XXX|..X|..X" to 1.5f, "X..|X..|XXX" to 1.5f, "..X|..X|XXX" to 1.5f,
)

val PIECES: List<Piece> = SH.map { (s, wt) ->
    val rows = s.split('|')
    val rs = ArrayList<Int>(); val cs = ArrayList<Int>()
    rows.forEachIndexed { r, row -> row.forEachIndexed { c, ch -> if (ch == 'X') { rs.add(r); cs.add(c) } } }
    Piece(rs.toIntArray(), cs.toIntArray(), rows.size, rows[0].length, wt)
}

/** size class used by difficulty weights: 1-2 cells, 3, 4, 5, 6, 9 */
fun sizeClass(n: Int) = when (n) { 1, 2 -> 0; 3 -> 1; 4 -> 2; 5 -> 3; 6 -> 4; else -> 5 }

val SMALL: IntArray = PIECES.indices.filter { PIECES[it].n <= 3 }.toIntArray()

const val HOW_TO = """<b>How to play</b><br>
• Drag a piece from the tray onto the board. Pieces can't be rotated.<br>
• Fill a whole row or column and it clears. Rows and columns can clear at the same time.<br>
• You get three pieces at a time. Place all three to get the next set.<br>
• The game ends when none of the pieces you have left fit anywhere.<br><br>
<b>Fair sets</b><br>
Every set is checked before you get it: there is always at least one way to place all three, counting lines the first pieces clear (Insane is the exception).<br><br>
<b>Combos and scoring</b><br>
• Each clear raises your combo: ×1, ×2, ×3 and up.<br>
• Clear at least one line with each set of three to keep it. A set with no clear resets it.<br>
• While a combo is live, every new set can always continue it (Breeze, Easy and Normal).<br>
• 1 point per block placed, 10 × lines² × combo for a clear, +300 for emptying the board and +100 for a perfect set, all multiplied by the difficulty.<br><br>
<b>Difficulty</b><br>
• <b>Breeze</b>: lots of small pieces, every set can clear a line, combos survive 2 sets without a clear, unlimited undo. ×0.5.<br>
• <b>Easy</b>: smaller pieces, combos survive 1 set without a clear, 5 undos per game. ×0.75.<br>
• <b>Normal</b>: the standard game, 1 undo per game. ×1.<br>
• <b>Hard</b>: bigger pieces, combos not protected, 3 hints, no undo. ×1.5.<br>
• <b>Insane</b>: big pieces, the three together might not fit, no hints, no undo. ×2.<br>
Each difficulty keeps its own best score and game in progress.<br><br>
<b>Tips</b><br>
• Rows and columns that a drop would clear light up while you hover.<br>
• Under Combo, <b>Clear to keep</b> means this set still needs a clear; <b>Safe this set</b> means your combo is secure.<br>
• Bonus callouts reward fast play, clutch saves, cross clears, perfect sets, clean-set streaks and milestones."""
