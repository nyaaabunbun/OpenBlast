package com.openblast.game

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.min
import kotlin.math.pow

/** Plays the pre-rendered WAVs bundled in assets/sounds/<pack>/. Clear chimes are pitched up with the combo. */
class Sound(private val ctx: Context, private val settings: Settings) {
    private val pool: SoundPool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val ids = HashMap<String, Int>()
    private var loaded = ""
    private val main = Handler(Looper.getMainLooper())
    private val vib: Vibrator? = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    private val names = listOf("pick", "place", "nope", "allclear", "deal", "lost", "over", "fanfare", "click",
        "clear1", "clear2", "clear3", "clear4", "clear5", "clear6", "call0", "call1", "call2", "call3")

    fun loadPack() {
        if (loaded == settings.pack) return
        ids.values.forEach { pool.unload(it) }; ids.clear()
        for (n in names) {
            try { ctx.assets.openFd("sounds/${settings.pack}/$n.wav").use { ids[n] = pool.load(it, 1) } } catch (e: Exception) { }
        }
        loaded = settings.pack
    }

    fun play(name: String, rate: Float = 1f, delayMs: Long = 0) {
        if (!settings.sound || settings.volume <= 0f) return
        val id = ids[name] ?: return
        val v = settings.volume
        if (delayMs > 0) main.postDelayed({ pool.play(id, v, v, 1, 0, rate) }, delayMs)
        else pool.play(id, v, v, 1, 0, rate)
    }

    fun clear(lines: Int, streak: Int, delayMs: Long = 0) {
        val rate = 2f.pow(min(streak - 1, 12) / 12f).coerceIn(.5f, 2f)
        play("clear" + lines.coerceIn(1, 6), rate, delayMs)
    }

    fun buzz(vararg pattern: Long) {
        if (!settings.vibrate || vib == null) return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                if (pattern.size == 1) vib.vibrate(VibrationEffect.createOneShot(pattern[0], VibrationEffect.DEFAULT_AMPLITUDE))
                else vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0) + pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                if (pattern.size == 1) vib.vibrate(pattern[0]) else vib.vibrate(longArrayOf(0) + pattern, -1)
            }
        } catch (e: Exception) { }
    }

    fun release() { pool.release() }
}
