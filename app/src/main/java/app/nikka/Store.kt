package app.nikka

import android.annotation.SuppressLint
import android.content.Context
import android.util.AtomicFile
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** アプリ全体で1つの状態。すべてメインスレッドから使う。 */
/** 同じ文章でも別のメッセージとして扱う */
class Message(val text: String)

@SuppressLint("StaticFieldLeak")
object Store {
    private lateinit var app: Context
    private lateinit var file: AtomicFile
    lateinit var logic: Logic
        private set

    /** 画面を描き直すための番号 */
    var version by mutableIntStateOf(0)
        private set
    /** 画面内に出す一時メッセージ */
    var toast by mutableStateOf<Message?>(null)
        private set
    var uiVisible = false

    val state get() = logic.s

    fun showToast(text: String) {
        toast = Message(text)
    }

    fun clearToast() {
        toast = null
    }

    fun init(context: Context) {
        if (::logic.isInitialized) return
        app = context.applicationContext
        file = AtomicFile(File(app.filesDir, "nikka-v1.json"))
        val saved = runCatching {
            AppState.fromJson(JSONObject(file.readFully().decodeToString()))
        }.getOrNull()
        logic = Logic(
            saved ?: Logic.initial(),
            onChime = { Sounds.chime(app, state) },
            onToast = { msg ->
                if (uiVisible) showToast(msg) else Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
            },
        )
        logic.selectActive()
    }

    private val io = Executors.newSingleThreadExecutor()

    /** 中身はここで確定し、ファイルへの書き込みだけを順番に後ろで行う */
    private fun write() {
        val bytes = state.toJson().toString().toByteArray()
        io.execute {
            val out = file.startWrite()
            try {
                out.write(bytes)
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
            }
        }
    }

    /** 書き込みの完了を待つ。プロセスが終了されうる直前に呼ぶ */
    fun flush() {
        io.submit {}.get()
    }

    /** 保存・予約のし直し・再描画 */
    fun commit() {
        write()
        Alarms.schedule(app, logic)
        if (state.ring != null) AlarmService.start(app) else AlarmService.stop(app)
        version++
    }

    fun act(block: Logic.() -> Unit) {
        logic.block()
        commit()
    }

    fun tick(since: Long = logic.now()) {
        if (logic.tick(since)) commit()
        else if (state.ring != null && !AlarmService.running) AlarmService.start(app)
    }

    fun replace(s: AppState) {
        logic.s = s
        commit()
    }
}
