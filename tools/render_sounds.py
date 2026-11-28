#!/usr/bin/env python3
"""Pre-renders every Open Blast sound pack to WAV files for the native app.

The synthesis mirrors the web version's Web Audio code (oscillator + exponential
envelope, optional pitch glide, low-pass sweep, band-passed noise, bell partials),
so both editions sound the same. Pure Python, no dependencies.

Usage: python3 tools/render_sounds.py OUT_DIR
Writes OUT_DIR/<pack>/<event>.wav, 22.05 kHz mono 16-bit.
"""
import math, os, random, struct, sys, wave

SR = 22050
random.seed(7)

PENTA = [0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24]
PACKS = {
    "arcade": dict(wave="triangle", mul=1, len=1, scale=PENTA, noise=.8, step=.055, pF=170, pW="square"),
    "chime": dict(wave="sine", mul=2, len=2.2, scale=[0, 4, 7, 11, 12, 16, 19, 23, 24, 28, 31], noise=0, step=.075, bell=1, pF=392, pW="sine"),
    "retro": dict(wave="square", mul=1, len=.6, scale=[0, 3, 5, 7, 10, 12, 15, 17, 19, 22, 24], noise=.5, step=.04, pF=110, pW="square"),
    "soft": dict(wave="sine", mul=.75, len=1.4, scale=PENTA, noise=0, step=.085, vol=.85, pF=200, pW="sine"),
    "synth": dict(wave="sawtooth", mul=.5, len=1.6, scale=[0, 7, 12, 15, 19, 24, 27, 31, 36, 39, 43], noise=.4, step=.06, lp=1, pF=98, pW="sawtooth"),
    "marimba": dict(wave="sine", mul=1, len=.75, scale=PENTA, noise=0, step=.06, partial=4, pF=262, pW="sine"),
    "bubble": dict(wave="sine", mul=1.2, len=.7, scale=PENTA, noise=0, step=.05, glide=1.7, pF=300, pW="sine"),
    "lofi": dict(wave="triangle", mul=.5, len=1.3, scale=[0, 3, 7, 10, 12, 15, 19, 22, 24, 27, 31], noise=.6, step=.09, lp=1, vol=.9, pF=80, pW="triangle"),
}


class Mix:
    def __init__(self):
        self.buf = []

    def ensure(self, n):
        if len(self.buf) < n:
            self.buf.extend([0.0] * (n - len(self.buf)))

    def add(self, start, samples):
        i0 = int(start * SR)
        self.ensure(i0 + len(samples))
        b = self.buf
        for i, v in enumerate(samples):
            b[i0 + i] += v


def osc(kind, ph):
    x = ph % 1.0
    if kind == "sine":
        return math.sin(2 * math.pi * x)
    if kind == "square":
        return 1.0 if x < .5 else -1.0
    if kind == "sawtooth":
        return 2 * x - 1
    return 4 * abs(x - .5) - 1  # triangle


def biquad(kind, f, q):
    w = 2 * math.pi * min(f, SR * .45) / SR
    a = math.sin(w) / (2 * q); c = math.cos(w)
    if kind == "lowpass":
        b0, b1, b2 = (1 - c) / 2, 1 - c, (1 - c) / 2
    else:  # bandpass, constant 0 dB peak
        b0, b1, b2 = a, 0, -a
    a0, a1, a2 = 1 + a, -2 * c, 1 - a
    return b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0


def tone(pk, mix, f, dur, kind, vol, delay=0.0, slide=None):
    """Oscillator with 8 ms attack and exponential decay to silence at dur, like the web engine."""
    v = max(.0002, .22 * vol)
    n = int((dur + .03) * SR)
    out = [0.0] * n
    ph = 0.0
    lp = pk.get("lp") and kind != "sine"
    z1 = z2 = 0.0
    coef = None
    for i in range(n):
        t = i / SR
        k = min(1.0, t / dur) if dur > 0 else 1
        fr = f * (slide ** k) if slide else f
        ph += fr / SR
        s = osc(kind, ph)
        if t < .008:
            g = .0001 * (v / .0001) ** (t / .008)
        elif t < dur:
            g = v * (.0001 / v) ** ((t - .008) / max(1e-4, dur - .008))
        else:
            g = 0.0
        if lp:
            if i % 32 == 0:
                fc = (f * 8) * ((max(80, f * 1.2) / (f * 8)) ** k)
                coef = biquad("lowpass", fc, 6)
            b0, b1, b2, a1, a2 = coef
            y = b0 * s + z1
            z1 = b1 * s - a1 * y + z2
            z2 = b2 * s - a2 * y
            s = y * .5
        out[i] = s * g
    mix.add(delay, out)


def noise(mix, dur, vol, delay=0.0, freq=1200):
    n = int(dur * SR)
    out = [0.0] * n
    z1 = z2 = 0.0
    coef = None
    for i in range(n):
        k = i / n
        if i % 32 == 0:
            coef = biquad("bandpass", freq * (3 ** k), 1)
        b0, b1, b2, a1, a2 = coef
        x = (random.random() * 2 - 1) * (1 - k)
        y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        out[i] = y * .18 * vol
    mix.add(delay, out)


def note(pk, mix, semi, dur, vol=1, delay=0, base=330):
    f = base * pk["mul"] * 2 ** (semi / 12)
    tone(pk, mix, f, dur * pk["len"], pk["wave"], vol * pk.get("vol", 1), delay, pk.get("glide"))
    if pk.get("bell"):
        tone(pk, mix, f * 2.76, dur * pk["len"] * .45, "sine", vol * .22, delay)
    if pk.get("partial"):
        tone(pk, mix, f * pk["partial"], dur * pk["len"] * .25, "sine", vol * .3, delay)


def events(pk):
    sc = pk["scale"]
    ev = {}

    def ev_pick(m): tone(pk, m, 520 * pk["mul"], .07 * min(pk["len"], 1.4), pk["wave"], .4 * pk.get("vol", 1), 0, 1.5)

    def ev_place(m):
        tone(pk, m, pk["pF"], .1 * min(pk["len"], 1.5), pk["pW"], .3 * pk.get("vol", 1), 0, .55)
        tone(pk, m, pk["pF"] / 2, .14, "sine", .6 * pk.get("vol", 1))
        if pk["noise"]: noise(m, .05, .3 * pk["noise"], 0, 2400)

    def ev_nope(m): tone(pk, m, 150 * pk["mul"], .14, "sawtooth", .18, 0, .7)

    def clear(lines):
        def f(m):
            n = min(3 + lines, 8)
            for i in range(n): note(pk, m, sc[i], .18, .55, i * pk["step"], 330)
            note(pk, m, -12, .3, .6, 0, 330)
            if pk["noise"]: noise(m, .35, pk["noise"], 0, 900)
        return f

    def ev_all(m):
        for i in range(10):
            note(pk, m, sc[i % len(sc)] + (24 if i >= len(sc) else 0), .25, .35, .25 + i * pk["step"], 523)
        if pk["noise"]: noise(m, .8, .7 * pk["noise"], .2, 600)

    def ev_deal(m):
        for i in range(3): note(pk, m, sc[i + 4], .05, .3, i * .09, 330)

    def ev_lost(m): note(pk, m, 7, .16, .4, 0, 330); note(pk, m, 2, .3, .4, .13, 330)

    def ev_over(m):
        for i, sm in enumerate([7, 4, 0, -5]): note(pk, m, sm, .32, .3, i * .18, 330)

    def call(level):
        def f(m):
            note(pk, m, sc[min(level + 5, len(sc) - 1)], .12, .35, 0, 523)
            note(pk, m, sc[min(level + 7, len(sc) - 1)], .16, .3, .07, 523)
        return f

    def ev_fan(m):
        for i, k in enumerate([0, 2, 4, 5]): note(pk, m, sc[k], .22, .4, i * .09, 523)
        for k in [0, 2, 4]: note(pk, m, sc[k], .6, .25, .4, 523)

    def ev_click(m): tone(pk, m, 900, .03, "square", .12)

    ev.update(pick=ev_pick, place=ev_place, nope=ev_nope, allclear=ev_all, deal=ev_deal, lost=ev_lost,
              over=ev_over, fanfare=ev_fan, click=ev_click)
    for L in range(1, 7): ev["clear%d" % L] = clear(L)
    for L in range(4): ev["call%d" % L] = call(L)
    return ev


def write(path, buf):
    # soft-limit peaks so stacked notes never clip, keep quiet sounds untouched
    out = bytearray()
    for v in buf:
        v = math.tanh(v * 1.4) / 1.4 if abs(v) > .5 else v
        out += struct.pack("<h", max(-32767, min(32767, int(v * 32767 * 1.6))))
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(bytes(out))


def main():
    out = sys.argv[1]
    total = 0
    for name, pk in PACKS.items():
        d = os.path.join(out, name); os.makedirs(d, exist_ok=True)
        for ev, fn in events(pk).items():
            m = Mix(); fn(m)
            # trim trailing near-silence
            b = m.buf
            end = len(b)
            while end > 0 and abs(b[end - 1]) < 1e-4: end -= 1
            write(os.path.join(d, ev + ".wav"), b[:end + 64])
            total += 1
    print("rendered", total, "sounds into", out)


if __name__ == "__main__":
    main()
