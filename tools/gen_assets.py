"""design/ の見本から、アプリ用のアイコン(Kotlin)・音(WAV)・ランチャー画像を生成する。"""
import math, pathlib, re, struct, wave
from PIL import Image

root = pathlib.Path(__file__).resolve().parent.parent
html = (root / "design/nikka-prototype.html").read_text(encoding="utf-8")
res = root / "app/src/main/res"

def pairs(block):
    return re.findall(r"(\w+):'([^']*)'", block)

# ---- SVGパス（円弧フラグの詰め書きは Android が読めないので展開する） ----
ARGS = dict(M=2, L=2, H=1, V=1, C=6, S=4, Q=4, T=2, A=7, Z=0)
NUM = re.compile(r"[\s,]*([+-]?(?:\d+\.?\d*|\.\d+)(?:e[+-]?\d+)?)")
def normalize(d):
    out, i, cmd = [], 0, None
    while i < len(d):
        ch = d[i]
        if ch in " ,":
            i += 1; continue
        if ch.upper() in ARGS:
            cmd = ch; i += 1; out.append(ch)
            if ch.upper() == "Z": continue
        for k in range(ARGS[cmd.upper()]):
            while d[i] in " ,": i += 1
            if cmd.upper() == "A" and k in (3, 4):
                out.append(d[i]); i += 1
            else:
                m = NUM.match(d, i); out.append(m.group(1)); i = m.end()
    return " ".join(out)

icons = {}
for block in re.findall(r"(?:const ICON=|Object\.assign\(ICON,)\{(.*?)\}\)?;", html):
    icons.update(pairs(block))
icons["menu"] = re.search(r"ICON\.menu='([^']*)'", html).group(1)
names = pairs(re.search(r"const NAMES=\{(.*?)\};", html).group(1))
ctl = pairs(re.search(r"const P=\{(.*?)\};", html).group(1))

def kmap(name, items):
    body = "".join(f'    "{k}" to "{v}",\n' for k, v in items)
    return f"val {name}: Map<String, String> = linkedMapOf(\n{body})\n\n"

(root / "app/src/main/java/app/nikka/Icons.kt").write_text(
    "// tools/gen_assets.py が生成。直接編集しない。\npackage app.nikka\n\n"
    + kmap("ICON", [(k, normalize(v)) for k, v in icons.items()])
    + kmap("ICON_NAMES", names)
    + kmap("CTL", [(k, normalize(v)) for k, v in ctl]).rstrip() + "\n", encoding="utf-8")

# ---- 音（HTMLの mel() と play() と同じ：三角波、0.45秒で指数減衰） ----
RATE = 44100
def mel(notes, gap):
    out = [(440 * 2 ** ((int(m) - 69) / 12), i * gap) for i, m in enumerate(notes.split())]
    return [x for x in out if x[0] > 20]

def render(path, notes, length, peak):
    buf = [0.0] * int(length * RATE)
    for f, t in notes:
        start = int(t * RATE)
        for n in range(int(0.45 * RATE)):
            if start + n >= len(buf): break
            s = n / RATE
            env = (0.001 ** (s / 0.45))
            tri = 2 * abs(2 * ((f * s + 0.25) % 1) - 1) - 1
            buf[start + n] += tri * env * min(1.0, s / 0.002)
    top = max(1.0, max(abs(v) for v in buf))
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(v / top * peak * 32767)) for v in buf))

raw = res / "raw"; raw.mkdir(parents=True, exist_ok=True)
info = {}
for const, prefix, peak in (("ALARMS", "alarm", 0.9), ("DONES", "done", 0.6)):
    block = re.search(const + r"=\{(.*?)\};\n", html).group(1)
    info[const] = []
    for key, label, notes, gap in re.findall(r"(\w+):\['([^']*)',mel\('([^']*)'(?:,([\d.]+))?\)\]", block):
        m = mel(notes, float(gap or 0.18))
        last = m[-1][1]
        # アラームは HTML と同じ繰り返し周期（最後の音の開始 + 0.9秒）
        length = last + 0.9 if const == "ALARMS" else last + 0.5
        render(raw / f"{prefix}_{key}.wav", m, length, peak)
        info[const].append((key, label, int(round(length * 1000))))

def sounds(name, rows):
    body = "".join(f'    Sound("{k}", "{l}", R.raw.{p}_{k}, {ms}),\n' for p, k, l, ms in rows)
    return f"val {name} = listOf(\n{body})\n\n"

(root / "app/src/main/java/app/nikka/Sounds.kt").write_text(
    "// tools/gen_assets.py が生成。直接編集しない。\npackage app.nikka\n\n"
    "class Sound(val key: String, val label: String, val res: Int, val periodMs: Int)\n\n"
    + sounds("ALARMS", [("alarm", *x) for x in info["ALARMS"]])
    + sounds("DONES", [("done", *x) for x in info["DONES"]]).rstrip() + "\n", encoding="utf-8")

# ---- ランチャーアイコン ----
src = root / "design/icon/android"
fg = Image.open(src / "ic_launcher_foreground.png").convert("RGBA")
bg = Image.open(src / "ic_launcher_background.png").convert("RGBA")
for name, scale in dict(mdpi=1, hdpi=1.5, xhdpi=2, xxhdpi=3, xxxhdpi=4).items():
    d = res / f"mipmap-{name}"; d.mkdir(parents=True, exist_ok=True)
    size = int(108 * scale)
    fg.resize((size, size), Image.LANCZOS).save(d / "ic_launcher_foreground.png")
    bg.resize((size, size), Image.LANCZOS).save(d / "ic_launcher_background.png")
    both = Image.alpha_composite(bg, fg)
    w = both.width
    crop = both.crop((w // 6, w // 6, w - w // 6, w - w // 6))  # 中央72dpが見える範囲
    crop.resize((int(48 * scale),) * 2, Image.LANCZOS).save(d / "ic_launcher.png")

v26 = res / "mipmap-anydpi-v26"; v26.mkdir(exist_ok=True)
(v26 / "ic_launcher.xml").write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <background android:drawable="@mipmap/ic_launcher_background" />\n'
    '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
    '</adaptive-icon>\n')
print(len(icons), "icons,", len(names), "names,", {k: len(v) for k, v in info.items()})
