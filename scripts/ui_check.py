"""エミュレーターで画面の撮影と、アラーム・再起動の確認をする（GitHub Actions 用）。"""
import json, pathlib, re, subprocess, sys, time
import xml.etree.ElementTree as ET

OUT = pathlib.Path("ui-check"); OUT.mkdir(exist_ok=True)
PKG = "app.nikka"
DATA = f"/data/data/{PKG}/files/nikka-v1.json"
results = []

def adb(*args, data=None, check=False):
    return subprocess.run(["adb", *args], input=data, capture_output=True, check=check).stdout

def sh(cmd):
    return adb("shell", cmd).decode(errors="replace")

def shot(name):
    time.sleep(1.5)
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))

def nodes():
    for _ in range(5):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        try:
            return list(ET.fromstring(sh("cat /sdcard/ui.xml")).iter("node"))
        except ET.ParseError:
            time.sleep(1)
    return []

def box(n):
    return tuple(map(int, re.findall(r"\d+", n.get("bounds"))))

def center(n):
    x1, y1, x2, y2 = box(n)
    return (x1 + x2) // 2, (y1 + y2) // 2

def look(label, ns=None, part=False):
    for n in nodes() if ns is None else ns:
        for v in (n.get("text"), n.get("content-desc")):
            if v and (label in v if part else label == v):
                return n
    return None

def scroll(down=True):
    a, b = (1700, 900) if down else (900, 1700)
    sh(f"input swipe 540 {a} 540 {b} 400"); time.sleep(1)

def find(label, part=False):
    """見えなければ下へ、次に上へスクロールして探す。下部のナビに隠れる位置は避ける"""
    for move in (None, True, True, True, False, False, False, False):
        if move is not None:
            scroll(move)
        n = look(label, part=part)
        if n is not None:
            if center(n)[1] > 2100 and label not in ("ホーム", "記録"):
                scroll(True)
                n = look(label, part=part)
                if n is None:
                    continue
            return center(n)
    return None

def seen(label, part=False):
    """押した直後の画面に出ているか（画面を移動せずに調べる）"""
    time.sleep(.3)
    return look(label, part=part) is not None

def is_on(label):
    """ラベルを含む位置にある、選択中・ON の要素があるか"""
    ns = nodes()
    n = look(label, ns)
    if n is None:
        return None
    x, y = center(n)
    for m in ns:
        x1, y1, x2, y2 = box(m)
        if m.get("checkable") == "true" and x1 <= x <= x2 and y1 <= y <= y2:
            return m.get("checked") == "true"
    return False

def switch_on(label):
    """同じ行のスイッチの状態"""
    ns = nodes()
    n = look(label, ns)
    if n is None:
        return None
    y = center(n)[1]
    rows = [m for m in ns if m.get("checkable") == "true" and abs(center(m)[1] - y) < 90]
    return rows[0].get("checked") == "true" if rows else None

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
    time.sleep(.5)
    return json.loads(sh(f"cat {DATA}"))

def put_state(s):
    sh(f"am force-stop {PKG}")
    owner = sh(f"stat -c %u /data/data/{PKG}").strip()
    adb("shell", f"mkdir -p /data/data/{PKG}/files; cat > {DATA}",
        data=json.dumps(s, ensure_ascii=False).encode())
    sh(f"chown -R {owner}:{owner} /data/data/{PKG}/files; restorecon -R /data/data/{PKG}/files")

def fresh():
    sh(f"am force-stop {PKG}"); sh(f"rm -f {DATA}"); launch()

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
    put_state(s)
    launch()
    return target

def wait_ring(target):
    while int(sh("date +%s").strip()) < target + 8:
        time.sleep(3)
    return "AlarmService" in sh(f"dumpsys activity services {PKG}")

adb("root"); adb("wait-for-device")
adb("install", "-r", "app/build/outputs/apk/release/app-release.apk", check=True)
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
sh("settings put system screen_off_timeout 600000")
# エミュレーター側のアプリの「応答していません」が操作をふさがないようにする
sh("settings put global hide_error_dialogs 1")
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
time.sleep(5); adb("root"); adb("wait-for-device")
while sh("getprop sys.boot_completed").strip() != "1":
    time.sleep(3)
check("再起動後も鳴る", wait_ring(t))
shot("11-after-reboot")

# ドラッグで並べ替え
fresh()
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
s = state(); s["routines"][1]["on"] = True; s["cur"] = "go"
put_state(s)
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

# ---- 全ボタン：押した直後に画面へ反映されるか ----
def expect(name, ok):
    results.append((name, bool(ok)))
    print(("OK  " if ok else "NG  ") + name, flush=True)
    if not ok:
        (OUT / f"ng-{len(results):02}.png").write_bytes(adb("exec-out", "screencap", "-p"))

def press(label, part=False):
    p = find(label, part)
    if p is None:
        expect(f"「{label}」を押せる", False)
        return False
    sh(f"input tap {p[0]} {p[1]}"); time.sleep(.6)
    return True

def type_text(s):
    sh(f"input text {s}"); time.sleep(.8)

def keyboard():
    return "mInputShown=true" in sh("dumpsys input_method")

def top():
    for _ in range(4):
        sh("input swipe 540 600 540 2000 100")
    time.sleep(1)

def home_buttons():
    fresh()
    press("起きるの完了")
    expect("ホーム: チェックすると件数がすぐ変わる", seen("1 / 6 完了", True))
    expect("ホーム: 「完了した項目を表示」がすぐ出る", find("完了した項目を表示（1）"))
    press("完了した項目を表示（1）")
    expect("ホーム: 完了した項目の表示を切り替えられる", seen("完了した項目を隠す"))
    press("完了した項目を隠す")
    top()
    press("朝の身支度")
    expect("ホーム: ルーティーンの切り替えがすぐ反映", is_on("朝の身支度") and seen("今日はお休みです"))
    s = state(); s["routines"][1]["on"] = True; s["cur"] = "go"; put_state(s); launch()
    press("開始"); expect("タイマー: 開始がすぐ反映", seen("実行中") and seen("一時停止"))
    press("一時停止"); expect("タイマー: 一時停止がすぐ反映", seen("一時停止中") and seen("再開"))
    press("再開"); expect("タイマー: 再開がすぐ反映", seen("実行中"))
    time.sleep(3)
    press("リセット"); expect("タイマー: リセットがすぐ反映", seen("10:00") or seen("09:5", True))
    press("スキップ"); expect("タイマー: スキップで次の項目へ", seen("着替え・", True) is False and seen("次は 洗顔", True))
    press("完了"); expect("タイマー: 完了で次の項目へ", seen("開始を待っています") or seen("実行中"))
    press("停止"); expect("タイマー: 停止がすぐ反映", seen("次の項目") and seen("開始"))

def edit_buttons():
    fresh()
    press("ルーティンを編集")
    press("＋ 項目を追加"); expect("編集: 項目の追加画面が開く", seen("項目名"))
    y = look("項目名")
    sh(f"input tap 540 {box(y)[3] + 70}"); time.sleep(1.5)
    type_text("zzadd")
    if keyboard():
        sh("input keyevent BACK"); time.sleep(.8)
    press("保存"); time.sleep(1)
    expect("編集: 保存後にキーボードが勝手に出ない", not keyboard())
    expect("編集: 追加した項目がすぐ一覧に出る", find("zzadd"))
    press("zzadd")
    press("時間指定"); press("カウントダウン")
    expect("編集: 方式の切り替えがすぐ反映", seen("所要時間（分）"))
    press("変更"); press("お気に入り")
    expect("編集: アイコンの変更がすぐ反映", seen("お気に入り"))
    expect("編集: 選択画面を閉じてもキーボードが出ない", not keyboard())
    press("アラーム"); expect("編集: アラームのスイッチが切り替わる", switch_on("アラーム") is True)
    press("自動で次の項目を開始"); expect("編集: 自動開始のスイッチが切り替わる", switch_on("自動で次の項目を開始") is True)
    press("保存")
    expect("編集: 変更した内容がすぐ一覧に出る", find("5分"))
    press("zzadd"); press("削除"); press("実行する")
    expect("編集: 削除した項目がすぐ消える", not seen("zzadd"))
    top()
    press("毎週 曜日指定"); expect("編集: 曜日指定がすぐ出る", seen("月") and seen("日"))
    before = is_on("月"); press("月")
    ok = is_on("月") != before
    if not ok:  # 1つだけ選ばれているときは外せないので、別の曜日で確かめる
        before = is_on("火"); press("火"); ok = is_on("火") != before
    expect("編集: 曜日の選択がすぐ反映", ok)
    press("毎日"); expect("編集: 毎日に戻すと曜日が消える", not seen("水"))
    press("このルーティーンを有効にする")
    expect("編集: 無効にするとすぐ反映", switch_on("このルーティーンを有効にする") is False and seen("（無効）", True))
    press("このルーティーンを有効にする")
    expect("編集: 有効に戻せる", switch_on("このルーティーンを有効にする") is True)
    top(); press("＋ 新しいルーティーンを作る")
    expect("編集: 新しいルーティーンがすぐ表示される", seen("新しいルーティーン"))
    press("複製"); top()
    expect("編集: 複製がすぐ表示される", seen("のコピー", True))
    press("削除"); press("実行する"); top()
    expect("編集: ルーティーンの削除がすぐ反映", not seen("のコピー", True))
    press("毎日のルーティーン"); press("朝の身支度（無効）")
    expect("編集: 選んだルーティーンの項目がすぐ出る", seen("歯磨き"))
    press("完了"); expect("編集: 完了でホームに戻る", seen("今日のルーティン"))

def log_buttons():
    fresh()
    press("起きるの完了"); press("記録")
    expect("記録: 完了が達成率に反映", find("1 / 6 項目"))
    press("月間"); expect("記録: 月間に切り替わる", is_on("月間") and seen("月の達成率", True))
    top()
    month = time.strptime(sh("date +%Y-%m-%d").strip(), "%Y-%m-%d")
    prev = f"{month.tm_year if month.tm_mon > 1 else month.tm_year - 1}年{month.tm_mon - 1 or 12}月の記録"
    press("‹"); expect("記録: 前の月に移る", seen(prev))
    press("›"); expect("記録: 次の月に戻る", seen(f"{month.tm_year}年{month.tm_mon}月の記録"))
    press("1"); expect("記録: 日付を選ぶと下に出る", find(f"{month.tm_year}-{month.tm_mon:02}-01"))
    top(); press("週間"); expect("記録: 週間に切り替わる", seen("今週の達成率"))
    press("ホーム"); expect("ナビ: ホームに戻る", seen("今日のルーティン"))

def setting_buttons():
    fresh()
    press("設定")
    for label in ("通知", "効果音", "バイブレーション", "12時間表示", "音をだんだん大きく"):
        find(label)
        before = switch_on(label)
        press(label)
        if label == "通知" and look("Allow") is not None:
            press("Allow")
        expect(f"設定: {label} のスイッチがすぐ切り替わる", before is not None and switch_on(label) == (not before))
    for label in ("オルゴール", "なし", "10分", "やったね", "ベル"):
        press(label)
        expect(f"設定: {label} の選択がすぐ反映", is_on(label))
    press("書き出し"); time.sleep(2)
    if look("SAVE") is not None or look("Save") is not None:
        press("SAVE" if look("SAVE") is not None else "Save")
        expect("設定: 書き出し", seen("書き出しました"))
        press("初期化"); press("実行する"); top()
        expect("設定: 初期化がすぐ反映", switch_on("12時間表示") is False)
        press("読み込み"); time.sleep(2)
        if press("nikka-data.json"):
            time.sleep(1); top()
            expect("設定: 読み込みがすぐ反映", switch_on("12時間表示") is True)
    else:
        expect("設定: 書き出しの保存画面が開く", False)
    sh("input keyevent BACK"); time.sleep(1)

def ring_in_app():
    set_alarm(2)
    press("ルーティンを編集")
    target = int(sh("date +%s").strip()) + 150
    shown = False
    while int(sh("date +%s").strip()) < target and not shown:
        time.sleep(3)
        shown = look("アラームを止める") is not None
    expect("アプリを開いていると、どの画面でもアラームの画面が出る", shown)
    if shown:
        press("アラームを止める")
        expect("止めるとすぐ閉じてホームに戻り、完了になる", seen("今日のルーティン") and seen("1 / 2 完了", True))

for part in (home_buttons, edit_buttons, log_buttons, setting_buttons, ring_in_app):
    try:
        part()
    except Exception as e:
        expect(f"{part.__name__} が最後まで実行できる（{type(e).__name__}: {e}）", False)

crash = adb("logcat", "-d", "-b", "crash")
check("アプリが異常終了していない", PKG.encode() not in crash)
(OUT / "logcat.txt").write_bytes(adb("logcat", "-d", "-b", "crash"))
(OUT / "results.txt").write_text("\n".join(("OK " if ok else "NG ") + n for n, ok in results) + "\n", encoding="utf-8")
sys.exit(0 if all(ok for _, ok in results) else 1)
