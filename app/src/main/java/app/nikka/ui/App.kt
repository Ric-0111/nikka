package app.nikka.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.nikka.Store
import kotlinx.coroutines.delay
import java.time.YearMonth

/** 画面側の状態 */
class Ui {
    var view by mutableStateOf("home")
    var mode by mutableStateOf("week")
    var month: YearMonth by mutableStateOf(YearMonth.now())
    var selected by mutableStateOf<String?>(null)
    var dialog by mutableStateOf<Dialog?>(null)
    var scrollRequest by mutableIntStateOf(0)

    fun go(v: String) {
        view = v
        scrollTop()
    }

    fun scrollTop() {
        scrollRequest++
    }
}

val LocalFrame = staticCompositionLocalOf { mutableIntStateOf(0) }

@Composable
fun App() {
    val ui = remember { Ui() }
    val frame = remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            if (Store.uiVisible) Store.tick()
            frame.intValue++
            delay(250)
        }
    }
    Store.version
    val scroll = rememberScrollState()
    LaunchedEffect(ui.scrollRequest) { scroll.scrollTo(0) }
    // 画面ごとに作り直し、最初の1コマから透明で始める
    val fade = remember(ui.view) { Animatable(0f) }
    LaunchedEffect(fade) { fade.animateTo(1f, tween(250)) }
    BackHandler(ui.view != "home") { ui.go("home") }

    CompositionLocalProvider(LocalFrame provides frame) {
        Box(Modifier.fillMaxSize().background(C.bg).imePadding()) {
            // focusable: ダイアログを閉じたとき、入力欄に勝手にフォーカスが移ってキーボードが出るのを防ぐ
            Box(Modifier.fillMaxSize().statusBarsPadding().focusable().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer { alpha = fade.value }
                        .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
                ) {
                    key(ui.view) {
                        when (ui.view) {
                            "edit" -> EditScreen(ui)
                            "log" -> LogScreen(ui)
                            "set" -> SettingsScreen(ui)
                            else -> HomeScreen(ui)
                        }
                    }
                }
            }
            Toast(Modifier.align(Alignment.BottomCenter))
            Nav(ui.view, ui, Modifier.align(Alignment.BottomCenter))
            Dialogs(ui)
            RingDialog(ui)
        }
    }
}

@Composable
private fun Nav(view: String, ui: Ui, modifier: Modifier) = Row(
    modifier.navigationBarsPadding().padding(bottom = 12.dp).width(160.dp)
        .softShadow(Color(0x402F362D), 34.dp, 12.dp, 40.dp, (-8).dp)
        .background(Color(0xF2FFFFFF), CircleShape).padding(4.dp),
) {
    listOf(Triple("home", "home", "ホーム"), Triple("log", "cal", "記録")).forEach { (target, icon, label) ->
        val on = view == target
        Box(
            Modifier.weight(1f).tap(label) { ui.go(target) }
                .background(if (on) Color(0xFFEDF1E7) else Color.Transparent, CircleShape).padding(8.dp),
            contentAlignment = Alignment.Center,
        ) { Ic(icon, 22.dp, if (on) C.gd else C.s) }
    }
}

@Composable
private fun Toast(modifier: Modifier) {
    val message = Store.toast ?: return
    LaunchedEffect(message) {
        delay(2500)
        Store.clearToast()
    }
    Box(
        modifier.navigationBarsPadding().padding(bottom = 80.dp, start = 20.dp, end = 20.dp)
            .background(Color(0xFF333333), CircleShape).padding(horizontal = 18.dp, vertical = 10.dp),
    ) { Txt(message.text, color = Color.White) }
}

@Composable
fun RingScreen(onStop: () -> Unit, onSnooze: () -> Unit, onGone: () -> Unit) {
    val v = Store.version
    LaunchedEffect(v) { if (Store.state.ring == null) onGone() }
    BackHandler { } // 戻る操作では止めない
    Box(Modifier.fillMaxSize().background(C.cream), contentAlignment = Alignment.Center) {
        key(v) { RingContent(onStop, onSnooze) }
    }
}
