#!/usr/bin/env python3
"""Hand-builds the Open Blast APK without the Android SDK.
Writes classes.dex (a WebView activity), a binary AndroidManifest.xml, a resources.arsc
holding the launcher icon, then zips everything. Signing is done afterwards with jarsigner."""
import struct, zlib, hashlib, zipfile, sys, os

PKG = "com.openblast.game"
ACT = PKG + ".MainActivity"
OUT = sys.argv[1]
HTML = sys.argv[2]
ICON = sys.argv[3]

# ------------------------------------------------------------------ DEX
def uleb(n):
    out = bytearray()
    while True:
        b = n & 0x7f; n >>= 7
        if n: out.append(b | 0x80)
        else: out.append(b); return bytes(out)

def mutf8(s):
    return s.encode("utf-8")  # all ASCII here

URL = "file:///android_asset/index.html"
strings = sorted({
    "<init>", "Landroid/app/Activity;", "Landroid/content/Context;", "Landroid/os/Bundle;",
    "Landroid/view/View;", "Landroid/webkit/WebSettings;", "Landroid/webkit/WebView;",
    "L" + ACT.replace(".", "/") + ";", "Ljava/lang/String;", "V", "VL", "VZ", "Z", "L",
    URL, "getSettings", "loadUrl", "onCreate", "setContentView",
    "setDomStorageEnabled", "setJavaScriptEnabled",
})
S = {s: i for i, s in enumerate(strings)}
types = sorted([s for s in strings if (s.startswith("L") and s.endswith(";")) or s in ("V", "Z")], key=lambda s: S[s])
T = {t: i for i, t in enumerate(types)}
MAIN = "L" + ACT.replace(".", "/") + ";"

# protos: (shorty, return, params)
protos = [
    ("V", "V", ()),
    ("L", "Landroid/webkit/WebSettings;", ()),
    ("VL", "V", ("Landroid/os/Bundle;",)),
    ("VL", "V", ("Landroid/content/Context;",)),
    ("VL", "V", ("Landroid/view/View;",)),
    ("VL", "V", ("Ljava/lang/String;",)),
    ("VZ", "V", ("Z",)),
]
protos.sort(key=lambda p: (T[p[1]], [T[x] for x in p[2]]))
PR = {(p[1], p[2]): i for i, p in enumerate(protos)}

methods = [
    ("Landroid/app/Activity;", "<init>", ("V", ())),
    ("Landroid/app/Activity;", "onCreate", ("V", ("Landroid/os/Bundle;",))),
    ("Landroid/app/Activity;", "setContentView", ("V", ("Landroid/view/View;",))),
    ("Landroid/webkit/WebSettings;", "setDomStorageEnabled", ("V", ("Z",))),
    ("Landroid/webkit/WebSettings;", "setJavaScriptEnabled", ("V", ("Z",))),
    ("Landroid/webkit/WebView;", "<init>", ("V", ("Landroid/content/Context;",))),
    ("Landroid/webkit/WebView;", "getSettings", ("Landroid/webkit/WebSettings;", ())),
    ("Landroid/webkit/WebView;", "loadUrl", ("V", ("Ljava/lang/String;",))),
    (MAIN, "<init>", ("V", ())),
    (MAIN, "onCreate", ("V", ("Landroid/os/Bundle;",))),
]
methods.sort(key=lambda m: (T[m[0]], S[m[1]], PR[m[2]]))
M = {(m[0], m[1]): i for i, m in enumerate(methods)}

def u16s(*units): return b"".join(struct.pack("<H", u) for u in units)
def op(o, aa=0): return o | (aa << 8)

def invoke(opc, regs, midx):
    A = len(regs); r = list(regs) + [0] * (5 - len(regs))
    return u16s(op(opc, (A << 4) | 0), midx, (r[3] << 12) | (r[2] << 8) | (r[1] << 4) | r[0])

# MainActivity.<init>: regs=1 (p0=v0)
init_code = invoke(0x70, [0], M[("Landroid/app/Activity;", "<init>")]) + u16s(0x000e)
# MainActivity.onCreate: regs=5, p0=v3 (this), p1=v4 (bundle)
oc = b"".join([
    invoke(0x6f, [3, 4], M[("Landroid/app/Activity;", "onCreate")]),
    u16s(op(0x22, 0), T["Landroid/webkit/WebView;"]),                       # new-instance v0
    invoke(0x70, [0, 3], M[("Landroid/webkit/WebView;", "<init>")]),
    invoke(0x6e, [0], M[("Landroid/webkit/WebView;", "getSettings")]),
    u16s(op(0x0c, 1)),                                                       # move-result-object v1
    u16s(op(0x12, (1 << 4) | 2)),                                            # const/4 v2, 1
    invoke(0x6e, [1, 2], M[("Landroid/webkit/WebSettings;", "setJavaScriptEnabled")]),
    invoke(0x6e, [1, 2], M[("Landroid/webkit/WebSettings;", "setDomStorageEnabled")]),
    u16s(op(0x1a, 1), S[URL]),                                               # const-string v1
    invoke(0x6e, [0, 1], M[("Landroid/webkit/WebView;", "loadUrl")]),
    invoke(0x6e, [3, 0], M[("Landroid/app/Activity;", "setContentView")]),
    u16s(0x000e),
])

def code_item(regs, ins, outs, insns):
    return struct.pack("<HHHHII", regs, ins, outs, 0, 0, len(insns) // 2) + insns

def align4(b):
    return b + b"\0" * ((-len(b)) % 4)

HDR = 0x70
n_s, n_t, n_p, n_m, n_c = len(strings), len(types), len(protos), len(methods), 1
off = HDR
string_ids_off = off; off += 4 * n_s
type_ids_off = off; off += 4 * n_t
proto_ids_off = off; off += 12 * n_p
method_ids_off = off; off += 8 * n_m
class_defs_off = off; off += 32 * n_c
data_off = off

data = bytearray()
def here(): return data_off + len(data)

# code items (4-aligned)
code1_off = here(); data += align4(code_item(1, 1, 1, init_code))
code2_off = here(); data += align4(code_item(5, 2, 2, oc))
n_code = 2
# type lists
tl_off = {}
tl_start = here(); n_tl = 0
for p in protos:
    if p[2] and p[2] not in tl_off:
        tl_off[p[2]] = here(); n_tl += 1
        data += align4(struct.pack("<I", len(p[2])) + b"".join(struct.pack("<H", T[x]) for x in p[2]))
# string data
sd_start = here(); sd_off = []
for s in strings:
    sd_off.append(here()); data += uleb(len(s)) + mutf8(s) + b"\0"
# class data
cd_off = here()
dm = M[(MAIN, "<init>")]; vm = M[(MAIN, "onCreate")]
data += uleb(0) + uleb(0) + uleb(1) + uleb(1)
data += uleb(dm) + uleb(0x10001) + uleb(code1_off)
data += uleb(vm) + uleb(0x1) + uleb(code2_off)
while len(data) % 4: data += b"\0"
# map list
map_off = here()
items = [
    (0x0000, 1, 0), (0x0001, n_s, string_ids_off), (0x0002, n_t, type_ids_off),
    (0x0003, n_p, proto_ids_off), (0x0005, n_m, method_ids_off), (0x0006, n_c, class_defs_off),
    (0x2001, n_code, code1_off), (0x1001, n_tl, tl_start), (0x2002, n_s, sd_start),
    (0x2000, 1, cd_off), (0x1000, 1, map_off),
]
data += struct.pack("<I", len(items)) + b"".join(struct.pack("<HHII", t, 0, n, o) for t, n, o in items)

body = bytearray()
body += b"".join(struct.pack("<I", o) for o in sd_off)
body += b"".join(struct.pack("<I", S[t]) for t in types)
for sh, ret, params in protos:
    body += struct.pack("<III", S[sh], T[ret], tl_off[params] if params else 0)
for cls, name, proto in methods:
    body += struct.pack("<HHI", T[cls], PR[proto], S[name])
body += struct.pack("<IIIIIIII", T[MAIN], 0x1, T["Landroid/app/Activity;"], 0, 0xffffffff, 0, cd_off, 0)
assert HDR + len(body) == data_off
file_size = data_off + len(data)
hdr = bytearray(b"dex\n035\0" + b"\0" * 24)
hdr += struct.pack("<III", file_size, HDR, 0x12345678)
hdr += struct.pack("<II", 0, 0)       # link
hdr += struct.pack("<I", map_off)
hdr += struct.pack("<II", n_s, string_ids_off)
hdr += struct.pack("<II", n_t, type_ids_off)
hdr += struct.pack("<II", n_p, proto_ids_off)
hdr += struct.pack("<II", 0, 0)       # fields
hdr += struct.pack("<II", n_m, method_ids_off)
hdr += struct.pack("<II", n_c, class_defs_off)
hdr += struct.pack("<II", len(data), data_off)
assert len(hdr) == HDR, len(hdr)
dex = bytearray(hdr + body + data)
dex[12:32] = hashlib.sha1(dex[32:]).digest()
dex[8:12] = struct.pack("<I", zlib.adler32(bytes(dex[12:])) & 0xffffffff)

# ------------------------------------------------------------------ string pools
def string_pool(strs, utf8=False):
    offs, blob = [], bytearray()
    for s in strs:
        offs.append(len(blob))
        if utf8:
            b = s.encode("utf-8"); assert len(s) < 128 and len(b) < 128
            blob += bytes([len(s), len(b)]) + b + b"\0"
        else:
            e = s.encode("utf-16-le"); assert len(s) < 0x8000
            blob += struct.pack("<H", len(s)) + e + b"\0\0"
    while len(blob) % 4: blob += b"\0"
    hs = 28
    strings_start = hs + 4 * len(strs)
    size = strings_start + len(blob)
    return struct.pack("<HHIIIIII", 0x0001, hs, size, len(strs), 0, 0x100 if utf8 else 0, strings_start, 0) + \
        b"".join(struct.pack("<I", o) for o in offs) + bytes(blob)

# ------------------------------------------------------------------ resources.arsc (one drawable: the icon)
ICON_PATH = "res/drawable/icon.png"
ICON_ID = 0x7f010000
def arsc():
    values = string_pool([ICON_PATH], utf8=True)
    typestr = string_pool(["drawable"])
    keystr = string_pool(["icon"])
    spec = struct.pack("<HHIBBHI", 0x0202, 16, 16 + 4, 1, 0, 0, 1) + struct.pack("<I", 0)
    config = struct.pack("<I", 64) + b"\0" * 60
    t_hdr = 8 + 1 + 1 + 2 + 4 + 4 + len(config)
    entries_start = t_hdr + 4
    entry = struct.pack("<HHI", 8, 0, 0) + struct.pack("<HBBI", 8, 0, 0x03, 0)
    ttype = struct.pack("<HHIBBHII", 0x0201, t_hdr, entries_start + len(entry), 1, 0, 0, 1, entries_start) + config + struct.pack("<I", 0) + entry
    name = PKG.encode("utf-16-le"); name += b"\0" * (256 - len(name))
    pkg_hdr = 288
    type_off = pkg_hdr
    key_off = type_off + len(typestr)
    pkg_body = typestr + keystr + spec + ttype
    pkg = struct.pack("<HHII", 0x0200, pkg_hdr, pkg_hdr + len(pkg_body), 0x7f) + name + \
        struct.pack("<IIIII", type_off, 1, key_off, 1, 0) + pkg_body
    assert len(pkg) == pkg_hdr + len(pkg_body)
    total = 12 + len(values) + len(pkg)
    return struct.pack("<HHII", 0x0002, 12, total, 1) + values + pkg

# ------------------------------------------------------------------ binary AndroidManifest.xml
ATTR = [  # (name, resource id) — order defines the resource map
    ("theme", 0x01010000), ("label", 0x01010001), ("icon", 0x01010002), ("name", 0x01010003),
    ("exported", 0x01010010), ("screenOrientation", 0x0101001e), ("configChanges", 0x0101001f),
    ("minSdkVersion", 0x0101020c), ("versionCode", 0x0101021b), ("versionName", 0x0101021c),
    ("targetSdkVersion", 0x01010270), ("hardwareAccelerated", 0x010102d3),
]
NS = "http://schemas.android.com/apk/res/android"
pool = [a for a, _ in ATTR]
def si(s):
    if s not in pool: pool.append(s)
    return pool.index(s)
STR, INT, BOOL, REF, HEX = 0x03, 0x10, 0x12, 0x01, 0x11
FULLSCREEN = 0x01030007  # @android:style/Theme.NoTitleBar.Fullscreen
VERSION_CODE, VERSION_NAME = 8, "1.4.1"
tree = ("manifest", [(None, "package", STR, PKG), (NS, "versionCode", INT, VERSION_CODE), (NS, "versionName", STR, VERSION_NAME)], [
    ("uses-sdk", [(NS, "minSdkVersion", INT, 21), (NS, "targetSdkVersion", INT, 29)], []),
    ("uses-permission", [(NS, "name", STR, "android.permission.VIBRATE")], []),
    ("application", [(NS, "label", STR, "Open Blast"), (NS, "icon", REF, ICON_ID), (NS, "theme", REF, FULLSCREEN),
                     (NS, "hardwareAccelerated", BOOL, True)], [
        ("activity", [(NS, "name", STR, ACT), (NS, "exported", BOOL, True), (NS, "screenOrientation", INT, 1),
                      (NS, "configChanges", HEX, 0x04a0)], [
            ("intent-filter", [], [
                ("action", [(NS, "name", STR, "android.intent.action.MAIN")], []),
                ("category", [(NS, "name", STR, "android.intent.category.LAUNCHER")], []),
            ]),
        ]),
    ]),
])
# intern everything first so indices are stable
si("android"); si(NS)
def walk(n):
    si(n[0])
    for ns, a, t, v in n[1]:
        si(a)
        if t == STR: si(v)
    for c in n[2]: walk(c)
walk(tree)
NONE = 0xffffffff
rid = {a: r for a, r in ATTR}
def element(n, out):
    tag, attrs, kids = n
    attrs = sorted(attrs, key=lambda x: rid.get(x[1], 0xffffffff) if x[0] else -1)
    ab = bytearray()
    for ns, a, t, v in attrs:
        raw = si(v) if t == STR else NONE
        data = si(v) if t == STR else (0xffffffff if (t == BOOL and v) else int(v))
        ab += struct.pack("<IIIHBBI", si(ns) if ns else NONE, si(a), raw, 8, 0, t, data)
    body = struct.pack("<IIHHHHHH", NONE, si(tag), 20, 20, len(attrs), 0, 0, 0) + ab
    out += struct.pack("<HHIII", 0x0102, 16, 16 + len(body), 1, NONE) + body
    for k in kids: element(k, out)
    out += struct.pack("<HHIIIII", 0x0103, 16, 24, 1, NONE, NONE, si(tag))
nodes = bytearray()
nodes += struct.pack("<HHIIIII", 0x0100, 16, 24, 1, NONE, si("android"), si(NS))
element(tree, nodes)
nodes += struct.pack("<HHIIIII", 0x0101, 16, 24, 1, NONE, si("android"), si(NS))
sp = string_pool(pool)
resmap = struct.pack("<HHI", 0x0180, 8, 8 + 4 * len(ATTR)) + b"".join(struct.pack("<I", r) for _, r in ATTR)
axml = struct.pack("<HHI", 0x0003, 8, 8 + len(sp) + len(resmap) + len(nodes)) + sp + resmap + bytes(nodes)

# ------------------------------------------------------------------ zip
with zipfile.ZipFile(OUT, "w") as z:
    z.writestr(zipfile.ZipInfo("AndroidManifest.xml", (2026, 1, 1, 0, 0, 0)), axml, zipfile.ZIP_DEFLATED)
    z.writestr(zipfile.ZipInfo("classes.dex", (2026, 1, 1, 0, 0, 0)), bytes(dex), zipfile.ZIP_DEFLATED)
    z.writestr(zipfile.ZipInfo("resources.arsc", (2026, 1, 1, 0, 0, 0)), arsc(), zipfile.ZIP_STORED)
    z.write(ICON, ICON_PATH, zipfile.ZIP_STORED)
    z.write(HTML, "assets/index.html", zipfile.ZIP_DEFLATED)
open(OUT + ".dex", "wb").write(dex)
open(OUT + ".axml", "wb").write(axml)
print("dex", len(dex), "manifest", len(axml), "ok")
