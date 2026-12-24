package app.nikka.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.nikka.ICON_NAMES
import app.nikka.Item
import app.nikka.Store
import androidx.compose.ui.window.Dialog as Window

/** 開いているダイアログ */
sealed interface Dialog {
    class EditItem(val index: Int?, val routine: String) : Dialog
    class Confirm(val message: String, val run: () -> Unit) : Dialog
    class Pick(val options: List<Pair<String, String>>, val selected: String) : Dialog
}

@Composable
private fun Sheet(
    onDismiss: () -> Unit,
    color: Color = C.bg,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) = Window(
    onDismiss,
    DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = dismissible, dismissOnClickOutside = false),
) {
    val view = LocalView.current
    SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(.27f) }
    Column(
        Modifier.fillMaxWidth(.92f).widthIn(max = 400.dp).background(color, RoundedCornerShape(20.dp)).focusable(),
        content = content,
    )
}

private val input = Modifier.padding(top = 4.dp, bottom = 10.dp).fillMaxWidth()
    .background(Color.White, RoundedCornerShape(12.dp)).border(1.dp, C.l, RoundedCornerShape(12.dp))

@Composable
fun Field(value: String, onChange: (String) -> Unit, type: KeyboardType = KeyboardType.Text) = BasicTextField(
    value, onChange,
    modifier = input.padding(horizontal = 10.dp, vertical = 10.dp),
    textStyle = TextStyle(color = C.t, fontSize = 16.sp, fontFamily = Zen),
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = type),
)

@Composable
fun SelectField(text: String, onClick: () -> Unit) = Row(
    input.tap(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Txt(text, Modifier.weight(1f), size = 16.sp)
    PathIcon("M 6 9 l 6 6 6 -6", 20.dp, C.s, 2f)
}

@Composable
private fun Buttons(content: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
) { content() }

@Composable
fun Dialogs(ui: Ui) {
    Store.version // 変更があれば描き直す（読むことで購読する）
    val close = { ui.dialog = null }
    when (val d = ui.dialog) {
        null -> {}
        is Dialog.Confirm -> Sheet(close) {
            Column(Modifier.padding(20.dp)) {
                Txt(d.message)
                Buttons {
                    Pill("キャンセル", onClick = close)
                    Pill("実行する", primary = true) {
                        close()
                        d.run()
                    }
                }
            }
        }
        is Dialog.Pick -> Sheet(close) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                d.options.forEach { (id, name) ->
                    Box(
                        Modifier.fillMaxWidth().tap {
                            Store.act { s.cur = id }
                            close()
                        }.background(if (id == d.selected) C.now else Color.Transparent, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                    ) { Txt(name, size = 16.sp) }
                }
            }
        }
        is Dialog.EditItem -> ItemForm(ui, d, close)
    }
}

@Composable
private fun ItemForm(ui: Ui, d: Dialog.EditItem, close: () -> Unit) {
    val context = LocalContext.current
    val logic = Store.logic
    val original = remember(d) {
        d.index?.let { logic.item(d.routine, it) }?.copy()
            ?: Item(logic.uid(), "", "book", "08:00")
    }
    var name by remember(d) { mutableStateOf(original.name) }
    var icon by remember(d) { mutableStateOf(original.icon) }
    var type by remember(d) { mutableStateOf(original.type) }
    var time by remember(d) { mutableStateOf(original.time) }
    var min by remember(d) { mutableStateOf(original.min.toString()) }
    var alarm by remember(d) { mutableStateOf(original.alarm) }
    var auto by remember(d) { mutableStateOf(original.auto) }
    var pickIcon by remember(d) { mutableStateOf(false) }
    var pickType by remember(d) { mutableStateOf(false) }
    var error by remember(d) { mutableStateOf<String?>(null) }

    Sheet(close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
            Txt("項目名")
            Field(name, { name = it })
            Card {
                ListRow(Modifier.tap { pickIcon = true }) {
                    RowIc(icon)
                    Txt(ICON_NAMES[icon] ?: "本", Modifier.weight(1f))
                    Txt("変更", size = 15.sp, color = C.gd, font = Jost)
                }
            }
            Txt("方式")
            SelectField(if (type == "count") "カウントダウン" else "時間指定") { pickType = true }
            if (type == "count") {
                Txt("所要時間（分）")
                Field(min, { min = it.filter(Char::isDigit).take(4) }, KeyboardType.Number)
            } else {
                Txt("時刻")
                SelectField(logic.fmt(time)) {
                    val (h, m) = time.split(":").map(String::toInt)
                    TimePickerDialog(context, { _, hh, mm -> time = "%02d:%02d".format(hh, mm) }, h, m, !logic.s.set.h12).show()
                }
            }
            SwitchRow("アラーム", alarm, sub = "電源を切っている間は鳴りません") { alarm = it }
            SwitchRow("自動で次の項目を開始", auto) { auto = it }
            error?.let { Txt(it, size = 12.sp, color = C.red) }
            Buttons {
                if (d.index != null) Pill("削除") {
                    ui.dialog = Dialog.Confirm("この項目を削除しますか？") { Store.act {
                        s.cur = d.routine
                        deleteItem(d.index)
                    } }
                }
                Pill("キャンセル", onClick = close)
                Pill("保存", primary = true) {
                    val minutes = min.toIntOrNull()
                    error = when {
                        name.isBlank() -> "項目名を入力してください"
                        type == "count" && (minutes == null || minutes !in 1..1440) -> "所要時間は1〜1440分で入力してください"
                        else -> null
                    }
                    if (error == null) {
                        val item = original.copy(
                            name = name, icon = icon, type = type, time = time,
                            min = (minutes ?: original.min).coerceIn(1, 1440), alarm = alarm, auto = auto,
                        )
                        Store.act {
                            s.cur = d.routine
                            saveItem(d.index, item)
                        }
                        close()
                    }
                }
            }
        }
    }

    if (pickType) Sheet({ pickType = false }) {
        Column(Modifier.padding(12.dp)) {
            listOf("time" to "時間指定", "count" to "カウントダウン").forEach { (value, label) ->
                Box(
                    Modifier.fillMaxWidth().tap {
                        type = value
                        pickType = false
                    }.background(if (value == type) C.now else Color.Transparent, RoundedCornerShape(12.dp)).padding(14.dp),
                ) { Txt(label, size = 16.sp) }
            }
        }
    }

    if (pickIcon) Sheet({ pickIcon = false }) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
            Txt("アイコンを選ぶ")
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                ICON_NAMES.entries.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (i in 0..3) {
                            val e = row.getOrNull(i)
                            if (e == null) Spacer(Modifier.weight(1f)) else {
                                val on = e.key == icon
                                Column(
                                    Modifier.weight(1f).heightIn(min = 60.dp).tap {
                                        icon = e.key
                                        pickIcon = false
                                    }.background(if (on) C.now else Color.White, RoundedCornerShape(16.dp))
                                        .border(2.dp, if (on) C.g else Color.Transparent, RoundedCornerShape(16.dp))
                                        .padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Ic(e.key)
                                    Txt(e.value, size = 10.sp, color = C.s, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            Buttons { Pill("閉じる") { pickIcon = false } }
        }
    }
}

/** アラームが鳴っているときの画面の中身 */
@Composable
fun RingContent(onStop: () -> Unit, onSnooze: () -> Unit) {
    val logic = Store.logic
    val ring = logic.s.ring ?: return
    val x = logic.item(ring.rid, ring.i) ?: return
    val now = java.time.LocalTime.now()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt(logic.fmt("%02d:%02d".format(now.hour, now.minute)))
        Ic(x.icon, 64.dp, C.gd, 1.4f, Modifier.padding(vertical = 4.dp))
        Txt(x.name, Modifier.padding(top = 6.dp, bottom = 24.dp), size = 21.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Pill("アラームを止める", primary = true, horizontal = 32.dp, vertical = 14.dp, onClick = onStop)
        val min = logic.s.set.snooze
        if (min > 0) {
            Txt("${min}分後にもう一度", Modifier.padding(top = 10.dp).tap(onClick = onSnooze).padding(8.dp), size = 13.sp, color = C.s, font = Jost)
        }
    }
}

@Composable
fun RingDialog(ui: Ui) {
    Store.version // 変更があれば描き直す（読むことで購読する）
    if (Store.state.ring == null) return
    Sheet({}, color = C.cream, dismissible = false) {
        RingContent(
            onStop = {
                Store.act { quiet() }
                ui.dialog = null
                ui.go("home")
            },
            onSnooze = { Store.act { snooze() } },
        )
    }
}
