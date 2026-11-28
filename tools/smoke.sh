#!/bin/bash
# Emulator smoke test (Pixel 6 profile, 1080x2400): launch, play, open menus, collect screenshots, crashes and frame stats.
set -x
out=pub
adb install -r $out/debug.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell am start -W -n com.openblast.game/.MainActivity
sleep 8
adb exec-out screencap -p > $out/smoke1-start.png
adb shell dumpsys gfxinfo com.openblast.game reset > /dev/null
# board: left 62.6, top 298.5, step 120.3 ; tray slot centres y 1616 at x 196 / 524 / 853 ; touch lift = 1.6 cells (192 px)
drop() { # slot_x col row
  local x=$(python3 -c "print(int(62.6+($2+.5)*120.3))") y=$(python3 -c "print(int(298.5+($3+.5)*120.3+192))")
  adb shell input swipe $1 1616 $x $y 700; sleep 1.6
}
drop 196 1 6; drop 524 4 6; drop 853 6 2
adb exec-out screencap -p > $out/smoke2-placed.png
for r in 0 1 2; do drop 196 $((r*2)) 3; drop 524 $((r*2+1)) 5; drop 853 5 $((r*2)); done
adb exec-out screencap -p > $out/smoke3-more.png
adb shell dumpsys gfxinfo com.openblast.game > $out/gfxinfo.txt
adb shell input tap 985 129; sleep 2   # settings
adb exec-out screencap -p > $out/smoke4-settings.png
adb shell input swipe 540 1800 540 700 400; sleep 1
adb exec-out screencap -p > $out/smoke5-settings-scrolled.png
adb shell input keyevent BACK; sleep 1
adb shell input tap 862 129; sleep 2   # how to play
adb exec-out screencap -p > $out/smoke6-help.png
adb shell input keyevent BACK; sleep 1
adb shell pidof com.openblast.game > $out/alive.txt || echo "NOT RUNNING" > $out/alive.txt
adb logcat -d -b crash > $out/crash.txt
adb logcat -d -v brief | grep -iE "openblast|AndroidRuntime|FATAL" | tail -300 > $out/logcat.txt
exit 0
