package com.openblast.game

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager

class MainActivity : Activity() {
    lateinit var settings: Settings
    lateinit var game: Game
    lateinit var sound: Sound
    lateinit var view: GameView
    private lateinit var archivo: Typeface
    private lateinit var inter: Typeface
    private lateinit var interBold: Typeface

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val sp = getSharedPreferences("openblast", Context.MODE_PRIVATE)
        settings = Settings(sp)
        game = Game(sp, settings)
        sound = Sound(this, settings); sound.loadPack()
        archivo = font("fonts/ArchivoBlack-Regular.ttf", Typeface.DEFAULT_BOLD)
        inter = font("fonts/Inter.ttf", Typeface.DEFAULT)
        interBold = if (Build.VERSION.SDK_INT >= 28) Typeface.create(inter, 700, false) else Typeface.create(inter, Typeface.BOLD)
        game.start()
        view = GameView(this, game, settings, sound, archivo, inter, interBold)
        if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        setContentView(view)
        immersive()
    }

    private fun font(path: String, fallback: Typeface): Typeface = try { Typeface.createFromAsset(assets, path) } catch (e: Exception) { fallback }

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) immersive() }

    override fun onPause() { super.onPause(); view.cancelDrag(); game.save() }

    override fun onDestroy() { super.onDestroy(); sound.release() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { moveTaskToBack(true) } // keep the game alive instead of closing it

    fun showHelp() = Ui.help(this, themeOf(settings.theme), archivo, inter)
    fun showSettings() = Ui.settings(this, settings, game, archivo, inter, interBold)

    /** Theme or animation style changed. */
    fun onLookChanged() = view.applySettings()

    /** Each difficulty has its own game in progress: switch to it. */
    fun onDifficultyChanged() {
        val fresh = game.start()
        view.resetEffects(); view.restartDealAnim(); view.applySettings()
        if (fresh) sound.play("deal", 1f, 80)
    }
}
