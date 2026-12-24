package app.nikka.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nikka.ALARMS
import app.nikka.AppState
import app.nikka.CTL
import app.nikka.DONES
import app.nikka.Sound
import app.nikka.Sounds
import app.nikka.Store
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

@Composable
private fun BackButton(ui: Ui) = RoundButton("戻る", { ui.go("home") }) {
    PathIcon(CTL.getValue("back"), 20.dp, C.icon, 1.7f)
}

@Composable
private fun Segments(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) =
    Row(Modifier.padding(bottom = 12.dp).fillMaxWidth().background(androidx.compose.ui.graphics.Color(0xFFEEEDE6), CircleShape).padding(4.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).tap { onSelect(value) }.semantics { this.selected = on }
                    .then(if (on) Modifier.softShadow(androidx.compose.ui.graphics.Color(0x11000000), 8.dp, 2.dp, 20.dp).background(C.white, CircleShape) else Modifier)
                    .padding(9.dp),
                contentAlignment = Alignment.Center,
            ) { Txt(label, color = if (on) C.gd else C.t, weight = if (on) FontWeight.Bold else FontWeight.Normal, font = Jost, spacing = .06f) }
        }
    }

@Composable
fun EditScreen(ui: Ui) {
    Store.version // 変更があれば描き直す（読むことで購読する）
    val logic = Store.logic
    val r = logic.current()
    Header(
        "ルーティン編集",
        left = { BackButton(ui) },
        right = { Pill("完了", primary = true, horizontal = 12.dp, vertical = 8.dp) { ui.go("home") } },
        side = 60,
    )
    Txt("変更は自動で保存されます", Modifier.fillMaxWidth().padding(bottom = 16.dp), color = C.s, align = TextAlign.Center)
    Wide("＋ 新しいルーティーンを作る") {
        Store.act { newRoutine() }
        ui.scrollTop()
    }
    Txt("編集するルーティーン", size = 13.sp, color = C.s)
    SelectField(r.name + if (r.on) "" else "（無効）") {
        ui.dialog = Dialog.Pick(logic.s.routines.map { it.id to it.name + if (it.on) "" else "（無効）" }, r.id)
    }
    Txt("名前", size = 13.sp, color = C.s)
    key(r.id) {
        var name by remember { mutableStateOf(r.name) }
        Field(name, {
            name = it
            Store.act { rename(it) }
        })
    }
    Txt("繰り返し", size = 13.sp, color = C.s)
    Segments(listOf("all" to "毎日", "some" to "毎週 曜日指定"), if (r.days == null) "all" else "some") {
        Store.act { repeatAll(it == "all") }
    }
    r.days?.let { days ->
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(1, 2, 3, 4, 5, 6, 0).forEach { w ->
                val on = w in days
                Box(
                    Modifier.size(40.dp).tap { Store.act { toggleWeekday(w) } }.semantics { this.selected = on }.background(if (on) C.gd else C.l, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Txt("日月火水木金土"[w].toString(), color = if (on) C.white else C.t) }
            }
        }
    }
    SwitchRow("このルーティーンを有効にする", r.on) { Store.act { setEnabled(it) } }

    // 並べ替え：つまみをドラッグして、離した位置の項目へ移動
    val bounds = remember(r.id) { HashMap<Int, ClosedFloatingPointRange<Float>>() }
    var dragging by remember(r.id) { mutableStateOf<Int?>(null) }
    r.items.forEachIndexed { i, x ->
        key(r.id, x.id) {
            var gripTop by remember { mutableStateOf(0f) }
            val index by rememberUpdatedState(i)
            Card(
                Modifier.alpha(if (dragging == i) .5f else 1f).onGloballyPositioned {
                    val top = it.positionInWindow().y
                    bounds[i] = top..(top + it.size.height)
                },
                padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                ListRow {
                    Box(
                        Modifier.onGloballyPositioned { gripTop = it.positionInWindow().y }
                            .pointerInput(x.id) {
                                var y = 0f
                                detectDragGestures(
                                    onDragStart = {
                                        dragging = index
                                        y = gripTop + it.y
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        y = gripTop + change.position.y
                                    },
                                    onDragEnd = {
                                        val to = bounds.entries.find { y in it.value }?.key
                                        dragging = null
                                        if (to != null) Store.act { move(index, to) }
                                    },
                                    onDragCancel = { dragging = null },
                                )
                            }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                    ) { Txt("⠿", color = androidx.compose.ui.graphics.Color(0xFF999999)) }
                    RowIc(x.icon)
                    Txt(x.name, Modifier.weight(1f).tap { ui.dialog = Dialog.EditItem(i, r.id) }.padding(vertical = 8.dp))
                    Box(Modifier.background(C.l, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp)) {
                        Txt(logic.label(x), font = Jost, maxLines = 1)
                    }
                    Txt("›")
                }
            }
        }
    }
    Wide("＋ 項目を追加") { ui.dialog = Dialog.EditItem(null, r.id) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        Pill("複製") { Store.act { duplicate() } }
        Pill("削除") {
            if (logic.canDeleteRoutine()) {
                ui.dialog = Dialog.Confirm("このルーティーンを削除しますか？") {
                    Store.act {
                        s.cur = r.id
                        deleteRoutine()
                    }
                }
            }
        }
    }
}

@Composable
fun LogScreen(ui: Ui) {
    Store.version // 変更があれば描き直す（読むことで購読する）
    val logic = Store.logic
    val today = logic.date()
    val month: YearMonth = ui.month
    val week = ui.mode == "week"
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    val days: List<LocalDate> =
        if (week) (0L..6L).map { monday.plusDays(it) } else (1..month.lengthOfMonth()).map { month.atDay(it) }
    val past = days.filter { !it.isAfter(today) && logic.s.hist[logic.day(it)] != null }
    val avg = if (past.isEmpty()) 0 else Math.round(past.sumOf { logic.rate(logic.day(it)) }.toDouble() / past.size).toInt()
    val selected = ui.selected ?: logic.day()

    Header("記録")
    Segments(listOf("week" to "週間", "month" to "月間"), ui.mode) {
        ui.mode = it
        ui.month = YearMonth.from(logic.date())
    }
    Card {
        Txt(if (week) "今週の達成率" else "${month.monthValue}月の達成率")
        Row(verticalAlignment = Alignment.Bottom) {
            Txt("$avg", size = 42.sp, weight = FontWeight.Light, font = Jost, lineHeight = 1.2f)
            Txt("%", Modifier.padding(bottom = 8.dp))
        }
        Row(
            Modifier.fillMaxWidth().height(120.dp).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (week) 10.dp else 2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            days.forEachIndexed { i, d ->
                val rate = logic.rate(logic.day(d))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.widthIn(max = 10.dp).fillMaxWidth().height(maxOf(3f, rate * .8f).dp)
                            .background(if (rate > 0) C.g else C.l, CircleShape),
                    )
                    if (week) Txt("月火水木金土日"[i].toString(), size = 12.sp)
                }
            }
        }
        if (days.none { logic.rate(logic.day(it)) > 0 }) Txt("項目を完了すると、ここに記録されます", size = 11.sp, color = C.s)
    }
    Card {
        ListRow {
            Txt("🔥")
            Txt("連続達成", Modifier.weight(1f))
            Txt("${logic.streak()}日", weight = FontWeight.Bold)
        }
    }
    Card {
        ListRow {
            Pill("‹") { ui.month = month.minusMonths(1) }
            Txt("${month.year}年${month.monthValue}月の記録", Modifier.weight(1f), weight = FontWeight.Bold, align = TextAlign.Center)
            Pill("›") { ui.month = month.plusMonths(1) }
        }
        Row(Modifier.fillMaxWidth()) {
            "月火水木金土日".forEach { Txt(it.toString(), Modifier.weight(1f), size = 12.sp, font = Jost, align = TextAlign.Center) }
        }
        val cells: List<Int?> = List(month.atDay(1).dayOfWeek.value - 1) { null } + (1..month.lengthOfMonth()).toList()
        cells.chunked(7).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                for (i in 0..6) {
                    val n = row.getOrNull(i)
                    Box(Modifier.weight(1f).height(42.dp), contentAlignment = Alignment.Center) {
                        if (n != null) {
                            val k = logic.day(month.atDay(n))
                            val on = k == selected
                            Column(
                                Modifier.fillMaxWidth().height(42.dp).tap { ui.selected = k }.semantics { this.selected = on }
                                    .background(if (on) C.gd else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Txt("$n", font = Jost, color = if (on) C.white else C.t)
                                val rate = logic.rate(k)
                                Box(Modifier.size(6.dp).background(if (rate == 100) C.g else if (rate > 0) C.gl else C.l, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
    Card {
        ListRow {
            val h = logic.s.hist[selected]
            Txt(selected)
            Txt(h?.let { "${it.d} / ${it.t} 項目" } ?: "記録なし", Modifier.weight(1f))
            Txt("${logic.rate(selected)}%", weight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SoundCard(icon: String, title: String, sounds: List<Sound>, selected: String, onPick: (Sound) -> Unit) =
    Card(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(icon, 18.dp)
            Spacer(Modifier.width(8.dp))
            Txt(title, size = 13.sp, weight = FontWeight.Bold)
        }
        sounds.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0..2) {
                    val sound = row.getOrNull(i)
                    if (sound == null) Spacer(Modifier.weight(1f)) else {
                        val on = sound.key == selected
                        Box(
                            Modifier.weight(1f).heightIn(min = 40.dp).tap { onPick(sound) }.semantics { this.selected = on }
                                .background(if (on) C.gd else C.soft, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Txt(sound.label, size = 12.sp, color = if (on) C.white else C.t) }
                    }
                }
            }
        }
    }

@Composable
private fun Tile(modifier: Modifier, icon: String, label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) =
    Column(
        modifier.tap(onClick = onClick).background(C.white, RoundedCornerShape(16.dp)).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Ic(icon, 22.dp, if (color == C.red) C.red else C.icon)
        Txt(label, size = 11.sp, color = color)
    }

@Composable
fun SettingsScreen(ui: Ui) {
    Store.version // 変更があれば描き直す（読むことで購読する）
    val context = LocalContext.current
    val logic = Store.logic
    val set = logic.s.set

    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Store.act { } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Store.state.toJson().toString().toByteArray()) }
        }.onSuccess { Store.showToast("書き出しました") }.onFailure { Store.showToast("書き出せませんでした") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            AppState.fromJson(JSONObject(text))
        }.onSuccess {
            it.ring = null
            it.snooze = null
            Store.replace(it)
            Store.showToast("読み込みました")
        }.onFailure { Store.showToast("Nikkaのデータではありません") }
    }

    Header("設定", left = { BackButton(ui) })
    Card {
        SwitchRow("通知", set.notify, "bell") { on ->
            Store.act { s.set.notify = on }
            if (on && Build.VERSION.SDK_INT >= 33) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        Divider()
        SwitchRow("効果音", set.sound, "music") { Store.act { s.set.sound = it } }
        Divider()
        SwitchRow("バイブレーション", set.vib, "phone") { Store.act { s.set.vib = it } }
        Divider()
        SwitchRow("12時間表示", set.h12, "clock") { Store.act { s.set.h12 = it } }
    }
    SoundCard("sun", "アラーム音", ALARMS, set.alarmSnd ?: "morning") {
        Store.act { s.set.alarmSnd = it.key }
        Sounds.play(context, it, .67f, alarm = true)
    }
    Card {
        SwitchRow("音をだんだん大きく", set.fade, "vol") { Store.act { s.set.fade = it } }
        Divider()
        ListRow {
            RowIc("moon")
            Txt("スヌーズ", Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 5, 10).forEach { m ->
                    val on = set.snooze == m
                    Box(
                        Modifier.widthIn(min = 46.dp).heightIn(min = 36.dp).tap { Store.act { s.set.snooze = m } }.semantics { this.selected = on }
                            .background(if (on) C.gd else C.soft, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Txt(if (m > 0) "${m}分" else "なし", size = 12.sp, color = if (on) C.white else C.t) }
                }
            }
        }
    }
    SoundCard("star", "完了音", DONES, set.doneSnd ?: "chime") {
        Store.act { s.set.doneSnd = it.key }
        Sounds.play(context, it, .9f)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile(Modifier.weight(1f), "up", "書き出し", C.t) { exporter.launch("nikka-data.json") }
        Tile(Modifier.weight(1f), "down", "読み込み", C.t) { importer.launch(arrayOf("*/*")) }
        Tile(Modifier.weight(1f), "trash", "初期化", C.red) {
            ui.dialog = Dialog.Confirm("すべてのデータを初期化しますか？") { Store.replace(app.nikka.Logic.initial()) }
        }
    }
    Txt("電源を切っている間、アラームは鳴りません", Modifier.fillMaxWidth().padding(top = 16.dp), size = 11.sp, color = C.s, align = TextAlign.Center)
}
