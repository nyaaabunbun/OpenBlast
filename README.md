# Open Blast

A block-placing puzzle game for the browser and Android. Drag pieces onto an 8×8 board and fill rows or columns to clear them.

## What makes it different

- **No impossible sets.** Before each set of three pieces is dealt, the game searches every order and position to make sure all three can be placed. Lines cleared by the first pieces count, so a set that only fits after a clear still counts.
- **Combos you can keep.** Each line clear raises the combo multiplier (×1, ×2, ×3…). The combo resets only if a whole set of three goes by without a clear. While a combo is live, every new set is guaranteed to be able to continue it.
- **37 piece shapes**: singles, bars of 2 to 5 in both directions, 2×2, 2×3, 3×2, a rare 3×3, small and large L shapes, T, S and Z.
- **5 difficulties**: Breeze, Easy, Normal, Hard and Insane. Each changes the piece mix, how protected your combo is, undo and hint limits, and a score multiplier (×0.5 to ×2), and keeps its own best score and game in progress.
- **6 animation styles**: Blast, Smooth, Pixel, Neon, Shatter and Jelly. Each changes landings, clears, particles, screen shake, popups and how new pieces arrive, with a live preview in Settings.
- **9 themes**: Rainbow, Grayscale, Ocean, Sunset, Forest, Arcade, Aurora, Candy and Paper.
- **Sound effects** synthesised in the browser (no audio files) in 8 packs: Arcade, Chimes, 8-bit, Soft, Synthwave, Marimba, Bubbles and Lo-fi. Volume control, plus vibration on phones.
- **Callouts** that reward combos (On fire!, Unstoppable!…), speed, clutch saves, cross clears, perfect sets (+100 bonus), clean-set streaks, score milestones, a new best and time played.
- **Touch-friendly dragging**: on a touchscreen the piece keeps the spot you grabbed it by and rides a little above your finger (adjustable in Settings). With a mouse it's centred on the cursor.
- Settings for screen shake, particles, the landing preview and touch lift; a How to play screen; Hint button, best score, and a game in progress that is saved between visits.

## Scoring

- 1 point per block placed.
- Clearing `n` lines at once: `10 × n² × combo`.
- Clearing the whole board: +300. A perfect set (every piece clears a line): +100.
- Everything is multiplied by the difficulty: Breeze ×0.5, Easy ×0.75, Normal ×1, Hard ×1.5, Insane ×2.

## Layout

| Path | What it is |
| --- | --- |
| `web/index.html` | The whole game: one self-contained HTML file. Open it in any browser. |
| `android/build.py` | Writes the APK by hand (no Android SDK): a tiny WebView activity in `classes.dex`, a binary `AndroidManifest.xml` and a `resources.arsc` for the icon. |
| `android/verify.py` | Decodes the generated `classes.dex` and checks its checksums, so mistakes show up before signing. |
| `android/build.sh` | Builds and signs `android/build/OpenBlast.apk`. |
| `android/icon.png` | Launcher icon. |

## Building the APK

Needs `python3` and a JDK (`keytool`, `jarsigner`).

```sh
android/build.sh path/to/your.keystore
```

If no keystore is given, a new one is created in `android/build/`. Keep the same key for every release, or Android will refuse to install an update over the old version. Keystores are git-ignored, so never commit one.

The app targets Android 5.0 and later (API 21, target SDK 29), runs full screen in portrait, and works offline. The title font loads from Google Fonts when online and falls back to a system font otherwise.

## Installing

Download `OpenBlast.apk` from [Releases](../../releases), open it on your phone and allow installs from that source. Android may show a Play Protect warning because the app isn't from the Play Store; choose **More details → Install anyway**.
