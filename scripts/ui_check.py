"""エミュレーターで画面の撮影と、アラーム・再起動の確認をする（GitHub Actions 用）。"""
import json, pathlib, re, subprocess, sys, time
import xml.etree.ElementTree as ET

OUT = pathlib.Path("ui-check"); OUT.mkdir(exist_ok=True)
PKG = "app.nikka"
results = []

def adb(*args, data=None, check=False):
    return subprocess.run(["adb", *args], input=data, capture_output=True, check=check).stdout

def sh(cmd):
    return adb("shell", cmd).decode(errors="replace")

def shot(name):
    time.sleep(1.5)
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))

def find(label):
    for _ in range(8):
        sh("uiautomator dump /sdcard/ui.xml")
        try:
            root = ET.fromstring(sh("cat /sdcard/ui.xml"))
        except ET.ParseError:
            time.sleep(1); continue
        for n in root.iter("node"):
            if label in (n.get("text"), n.get("content-desc")):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                return (x1 + x2) // 2, (y1 + y2) // 2
        time.sleep(1)
    return None

def tap(label):
    p = find(label)
    check(f"「{label}」が表示されている", p is not None)
    if p:
        sh(f"input tap {p[0]} {p[1]}"); time.sleep(1)

def check(name, ok):
    if not ok or "表示されている" not in name:
        results.append((name, ok))
        print(("OK  " if ok else "NG  ") + name, flush=True)

def launch():
    sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(3)

def state():
    return json.loads(sh(f"run-as {PKG} cat files/nikka-v1.json"))

def set_alarm(minutes):
    """今から minutes 分後の時刻にアラームを置いて、アプリに予約させる"""
    sh(f"am force-stop {PKG}")
    now = int(sh("date +%s").strip())
    target = (now // 60 + minutes) * 60
    hhmm = sh(f"date -d @{target} +%H:%M").strip()
    item = dict(name="起きる", icon="bed", time=hhmm, type="time", min=5, auto=False, alarm=True)
    s = dict(routines=[dict(id="am", name="テスト", on=True, items=[
        dict(item, id="a"), dict(id="b", name="水を飲む", icon="cup", time="23:59", type="time", min=5, auto=False)])],
        cur="am", done={}, hist={}, run=None, set=dict(notify=False, sound=True, vib=True, h12=False))
    adb("shell", f"run-as {PKG} sh -c 'mkdir -p files; cat > files/nikka-v1.json'",
        data=json.dumps(s, ensure_ascii=False).encode())
    launch()
    return target

def wait_ring(target):
    while int(sh("date +%s").strip()) < target + 8:
        time.sleep(3)
    return "AlarmService" in sh(f"dumpsys activity services {PKG}")

adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk", check=True)
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
sh("settings put system screen_off_timeout 600000")
launch(); shot("01-home")
tap("ルーティンを編集"); shot("02-edit")
tap("起きる"); shot("03-item")
tap("変更"); shot("04-icons")
tap("閉じる"); tap("キャンセル"); tap("戻る")
tap("設定"); shot("05-settings")
sh("input swipe 500 1800 500 300 300"); shot("06-settings-bottom")
tap("記録"); shot("07-log")
tap("ホーム"); tap("開始"); shot("08-running")

# 画面を消した状態で鳴る → スヌーズ
t = set_alarm(2)
sh("input keyevent HOME"); sh("input keyevent SLEEP")
check("画面を消した状態で時刻に鳴る", wait_ring(t))
shot("09-ringing")
tap("5分後にもう一度")
check("スヌーズが予約される", state().get("snooze") is not None)

# 止めると次の項目へ
t = set_alarm(2)
sh("input keyevent HOME"); sh("input keyevent SLEEP")
check("アプリを閉じていても鳴る", wait_ring(t))
tap("アラームを止める"); sh("wm dismiss-keyguard"); time.sleep(3); shot("10-stopped")
s = state()
check("停止で完了になり、次の項目へ進む", any("a" in d for d in s["done"].values()) and (s.get("run") or {}).get("id") == "b")
check("停止後は鳴動が終わる", "AlarmService" not in sh(f"dumpsys activity services {PKG}"))

# 再起動後もアプリを開かずに鳴る
t = set_alarm(4)
adb("reboot"); adb("wait-for-device")
while sh("getprop sys.boot_completed").strip() != "1":
    time.sleep(3)
check("再起動後も鳴る", wait_ring(t))
shot("11-after-reboot")

# ドラッグで並べ替え
sh(f"am force-stop {PKG}"); sh(f"run-as {PKG} rm files/nikka-v1.json"); launch()
tap("ルーティンを編集")
grips = []
sh("uiautomator dump /sdcard/ui.xml")
for n in ET.fromstring(sh("cat /sdcard/ui.xml")).iter("node"):
    if n.get("text") == "⠿":
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        grips.append(((x1 + x2) // 2, (y1 + y2) // 2))
if len(grips) >= 3:
    sh(f"input swipe {grips[0][0]} {grips[0][1]} {grips[2][0]} {grips[2][1]} 1200"); time.sleep(2)
names = [x["name"] for x in state()["routines"][0]["items"]]
check("ドラッグで並べ替えできる", names[:3] == ["水を飲む", "朝食", "起きる"])
shot("12-reordered")

# 閉じて開き直しても残り時間が正しい
tap("戻る"); tap("朝の身支度")
sh(f"am force-stop {PKG}")
s = state(); s["routines"][1]["on"] = True; s["cur"] = "go"
adb("shell", f"run-as {PKG} sh -c 'cat > files/nikka-v1.json'", data=json.dumps(s, ensure_ascii=False).encode())
launch(); tap("開始")
end = state()["run"]["end"]
sh(f"am force-stop {PKG}"); time.sleep(20); launch()
now_ms = int(sh("date +%s").strip()) * 1000
shown = None
sh("uiautomator dump /sdcard/ui.xml")
for n in ET.fromstring(sh("cat /sdcard/ui.xml")).iter("node"):
    m = re.fullmatch(r"(\d\d):(\d\d)", n.get("text") or "")
    if m:
        shown = int(m[1]) * 60 + int(m[2])
check("閉じて開き直しても残り時間が正しい", shown is not None and abs(shown - (end - now_ms) / 1000) <= 8)
shot("13-restored")

(OUT / "logcat.txt").write_bytes(adb("logcat", "-d", "-b", "crash"))
(OUT / "results.txt").write_text("\n".join(("OK " if ok else "NG ") + n for n, ok in results) + "\n", encoding="utf-8")
sys.exit(0 if all(ok for _, ok in results) else 1)
