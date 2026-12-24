package app.nikka.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nikka.Alarms
import app.nikka.CTL
import app.nikka.Item
import app.nikka.Store

private val hillBack = PathParser().parsePathString("M0 55Q90 0 200 55T400 35V120H0z").toPath()
private val hillFront = PathParser().parsePathString("M0 90Q120 40 240 85T400 72V120H0z").toPath()

@Composable
fun Header(title: String, left: @Composable () -> Unit = {}, right: @Composable () -> Unit = {}, side: Int = 44) =
    Row(Modifier.padding(bottom = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.widthIn(min = side.dp)) { left() }
        Txt(title, Modifier.weight(1f), size = 15.sp, font = Jost, spacing = .06f, align = TextAlign.Center)
        Box(Modifier.widthIn(min = side.dp), contentAlignment = Alignment.CenterEnd) { right() }
    }

@Composable
fun RoundButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) = Box(
    Modifier.size(36.dp).tap(label, onClick)
        .softShadow(Color(0x145A4F3A), 10.dp, 2.dp, 18.dp)
        .background(C.white, CircleShape),
    contentAlignment = Alignment.Center,
) { content() }

@Composable
private fun Ctl(key: String, label: String, primary: Boolean = false, onClick: () -> Unit) {
    val size = if (primary) 52.dp else 40.dp
    Box(
        Modifier.size(size).tap(label, onClick)
            .then(if (primary) Modifier.softShadow(C.gd.copy(alpha = .6f), 18.dp, 8.dp, 26.dp, (-4).dp) else Modifier)
            .background(if (primary) C.gd else Color(0xDDFFFFFF), CircleShape),
        contentAlignment = Alignment.Center,
    ) { PathIcon(CTL.getValue(key), 18.dp, if (primary) C.white else C.gd, 1.8f) }
}

@Composable
private fun Ring(progress: Float, content: @Composable () -> Unit) = Box(
    Modifier.size(204.dp)
        .softShadow(C.gd.copy(alpha = .28f), 34.dp, 14.dp, 102.dp, (-10).dp)
        .drawBehind {
            drawCircle(C.l)
            drawArc(C.g, -90f, progress * 3.6f, useCenter = true)
            drawCircle(C.white, radius = size.minDimension / 2 * .855f)
        },
    contentAlignment = Alignment.Center,
) {
    Column(Modifier.widthIn(max = 156.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero() {
    Store.version // 変更があれば描き直す（読むことで購読する）
    val frame = LocalFrame.current.intValue // 0.25秒ごとに描き直す
    val logic = Store.logic
    val s = logic.s
    val u = s.run
    val r = u?.let { logic.routine(it.rid) } ?: logic.current()
    val all = r.items.size
    val n = r.items.count { logic.isDone(it.id) }
    val x: Item? = when {
        u != null -> r.items.getOrNull(u.i)
        logic.active(r) -> r.items.find { !logic.isDone(it.id) }
        else -> null
    }
    val next = u?.let { r.items.getOrNull(it.i + 1) }
    val open = u != null && !u.wait && u.end == null
    val date = logic.date()

    Column(
        Modifier.padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(C.cream, Color(0xFFF3F5EA))))
                val h = 120.dp.toPx()
                translate(0f, size.height - h) {
                    scale(size.width / 400f, h / 120f, pivot = Offset.Zero) {
                        drawPath(hillBack, Color(0xFFD9E3D0))
                        drawPath(hillFront, Color(0xFFBCCDB1))
                    }
                }
            }
            .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt(
            "${date.monthValue}月${date.dayOfMonth}日 ${"月火水木金土日"[date.dayOfWeek.value - 1]}曜日",
            Modifier.padding(bottom = 8.dp), size = 12.sp, color = C.gd, spacing = .12f,
        )
        Ring(if (u == null && all > 0 && n == all) 100f else logic.progress()) {
            if (x == null) {
                Ic("leaf", 30.dp, C.gd, 1.4f, Modifier.padding(vertical = 4.dp))
                val message = if (!logic.active(r)) "今日はお休みです" else if (all > 0) "すべて完了しました" else "右上の鉛筆から項目を追加"
                Txt(message, size = 17.sp, weight = FontWeight.Bold, font = Jost, align = TextAlign.Center, lineHeight = 1.35f)
            } else {
                val live = u != null && !u.wait && !open
                val status = when {
                    u == null -> "次の項目"
                    u.wait -> "開始を待っています"
                    open -> "予定時刻を過ぎています"
                    u.left != null -> "一時停止中"
                    else -> "実行中"
                }
                Txt(status, size = 11.sp, color = C.s)
                Ic(x.icon, 30.dp, C.gd, 1.4f, Modifier.padding(vertical = 4.dp))
                Txt(x.name, size = 17.sp, weight = FontWeight.Bold, font = Jost, align = TextAlign.Center, lineHeight = 1.35f, maxLines = 2)
                Txt(if (live) logic.remain() else logic.label(x), size = 30.sp, font = Jost, lineHeight = 1.3f, tabular = true)
            }
        }
        Txt(
            "$n / $all 完了" + (next?.let { "・次は ${it.name}" } ?: ""),
            Modifier.padding(top = 8.dp), size = 12.sp, color = C.gd, weight = FontWeight.Bold, align = TextAlign.Center,
        )
        FlowRow(
            Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        ) {
            val mid = Modifier.align(Alignment.CenterVertically)
            if (x != null) {
                @Composable fun c(key: String, label: String, primary: Boolean = false, onClick: () -> Unit) =
                    Box(mid) { Ctl(key, label, primary, onClick) }
                when {
                    u == null -> c("play", "開始", true) { Store.act { start() } }
                    u.wait -> {
                        c("play", "開始", true) { Store.act { go() } }
                        c("skip", "スキップ") { Store.act { skip() } }
                    }
                    else -> {
                        c("check", "完了", true) { Store.act { complete() } }
                        if (x.type == "count") {
                            val paused = u.left != null
                            c(if (paused) "play" else "pause", if (paused) "再開" else "一時停止") { Store.act { pause() } }
                            c("reset", "リセット") { Store.act { reset() } }
                        }
                        c("skip", "スキップ") { Store.act { skip() } }
                        c("stop", "停止") { Store.act { stop() } }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(ui: Ui) {
    Store.version // 変更があれば描き直す（読むことで購読する）
    val context = LocalContext.current
    val logic = Store.logic
    val r = logic.current()
    Header(
        "今日のルーティン",
        left = { RoundButton("設定", { ui.go("set") }) { Ic("menu", 20.dp) } },
        right = { RoundButton("ルーティンを編集", { ui.go("edit") }) { Ic("pencil", 20.dp) } },
    )
    Hero()

    val needsAlarm = logic.s.routines.any { q -> q.on && q.items.any { it.alarm } }
    val missing = if (needsAlarm) Alarms.missingPermission(context) else null
    if (missing != null) {
        Card {
            ListRow {
                Column(Modifier.weight(1f)) {
                    Txt("アラームが正しく鳴りません")
                    Txt(missing.first, size = 11.sp, color = C.s)
                }
                Pill("設定へ", primary = true) { context.startActivity(missing.second) }
            }
        }
    }

    Row(
        Modifier.padding(top = 4.dp, bottom = 10.dp).fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        logic.s.routines.forEach { q ->
            val on = q === r
            Box(
                Modifier.alpha(if (!on && !logic.active(q)) .45f else 1f).heightIn(min = 36.dp)
                    .tap { Store.act { s.cur = q.id } }.semantics { this.selected = on }
                    .background(if (on) C.t else Color.Transparent, CircleShape)
                    .border(1.dp, if (on) C.t else Color(0xFFD9DDD2), CircleShape)
                    .padding(horizontal = 13.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) { Txt(q.name, size = 12.sp, color = if (on) C.white else C.t, maxLines = 1) }
        }
    }

    val shown = r.items.filter { logic.showDone || !logic.isDone(it.id) }
    if (shown.isNotEmpty()) {
        Card {
            shown.forEachIndexed { index, x -> key(x.id) {
                val done = logic.isDone(x.id)
                val now = logic.s.run?.id == x.id
                if (index > 0) Divider()
                ListRow(
                    if (now) Modifier.drawBehind {
                        // 左右に 6dp はみ出して塗る（HTML の .row.now と同じ）
                        val out = 6.dp.toPx()
                        drawRoundRect(C.now, Offset(-out, 0f), Size(size.width + out * 2, size.height), CornerRadius(12.dp.toPx()))
                    } else Modifier,
                ) {
                    Check(done, "${x.name}の完了") { Store.act { check(x.id) } }
                    RowIc(x.icon)
                    Column(Modifier.weight(1f)) {
                        Txt(x.name, color = if (done) C.doneText else C.t)
                        val tags = listOfNotNull("⏰ アラーム".takeIf { x.alarm }, "自動で次へ".takeIf { x.auto })
                        if (tags.isNotEmpty()) {
                            Txt(tags.joinToString("・"), size = 11.sp, color = if (done) C.doneText else C.s)
                        }
                    }
                    Txt(logic.label(x), size = 15.sp, color = C.gd, font = Jost, tabular = true, maxLines = 1)
                }
            } }
        }
    }

    val count = r.items.count { logic.isDone(it.id) }
    if (count > 0) {
        Box(Modifier.fillMaxWidth().padding(bottom = 10.dp), contentAlignment = Alignment.Center) {
            Txt(
                if (logic.showDone) "完了した項目を隠す" else "完了した項目を表示（$count）",
                Modifier.tap { Store.act { showDone = !showDone } }.padding(8.dp),
                size = 13.sp, color = C.s, font = Jost, spacing = .06f,
            )
        }
    }
}
