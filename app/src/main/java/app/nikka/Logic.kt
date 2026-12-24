package app.nikka

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.roundToInt

/** HTML の JavaScript と同じ動き。画面や Android の機能には依存しない。 */
class Logic(
    var s: AppState,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val onChime: () -> Unit = {},
    private val onToast: (String) -> Unit = {},
) {
    var showDone = false
    private var lastDay: String? = null
    private var lastChime = 0L

    fun now() = clock()
    fun date(at: Long = clock()): LocalDate = Instant.ofEpochMilli(at).atZone(zone()).toLocalDate()
    fun day(d: LocalDate = date()) = d.toString()
    private fun at(d: LocalDate, hhmm: String) =
        d.atTime(LocalTime.parse(hhmm)).atZone(zone()).toInstant().toEpochMilli()

    fun routine(id: String?) = s.routines.find { it.id == id }
    fun current(): Routine = routine(s.cur) ?: s.routines[0]
    fun active(r: Routine, d: LocalDate = date()) = r.on && (r.days?.contains(d.dayOfWeek.value % 7) ?: true)
    fun done(): MutableMap<String, Boolean> = s.done.getOrPut(day()) { mutableMapOf() }
    fun isDone(id: String) = s.done[day()]?.get(id) == true
    fun item(rid: String, i: Int) = routine(rid)?.items?.getOrNull(i)

    fun fmt(t: String): String {
        if (!s.set.h12) return t.removePrefix("0")
        val (h, m) = t.split(":")
        val hh = h.toInt()
        return (if (hh < 12) "午前" else "午後") + (hh % 12).let { if (it == 0) 12 else it } + ":" + m
    }

    fun label(x: Item) = if (x.type == "count") "${x.min}分" else fmt(x.time)

    fun sync() {
        val u = s.run ?: return
        val r = routine(u.rid)
        val i = r?.items?.indexOfFirst { it.id == u.id } ?: -1
        if (i < 0 || !r!!.on) s.run = null else u.i = i
    }

    fun record() {
        val ids = s.routines.filter { active(it) }.flatMap { r -> r.items.map { it.id } }
        s.hist[day()] = Hist(ids.count { isDone(it) }, ids.size)
    }

    fun rate(k: String): Int {
        val h = s.hist[k] ?: return 0
        return if (h.t > 0) (h.d * 100.0 / h.t).roundToInt() else 0
    }

    fun streak(): Int {
        var d = date()
        var n = 0
        if (rate(day(d)) < 100) d = d.minusDays(1)
        repeat(1000) {
            val h = s.hist[day(d)]
            val skip = if (h != null) h.t == 0 else s.routines.none { active(it, d) && it.items.isNotEmpty() }
            if (!skip) {
                if (rate(day(d)) < 100) return n
                n++
            }
            d = d.minusDays(1)
        }
        return n
    }

    /* タイマー: 終了予定時刻を保存し、現在時刻との差で計算する */
    fun begin(rid: String, i: Int, from: Long = clock()) {
        val x = item(rid, i) ?: run { s.run = null; return }
        val end = if (x.type == "count") from + x.min * 60_000L
        else at(date(from), x.time).takeIf { it > from }
        s.run = Run(rid, i, x.id, from, end)
    }

    private fun chime() {
        if (clock() - lastChime < 500) return
        lastChime = clock()
        onChime()
    }

    fun finish(mark: Boolean, from: Long = clock()) {
        val u = s.run ?: return
        val r = routine(u.rid)
        val x = r?.items?.getOrNull(u.i) ?: run { s.run = null; return }
        if (mark) {
            done()[x.id] = true
            record()
            chime()
        }
        if (u.i + 1 >= r.items.size) {
            s.run = null
            onToast("ルーティーン完了です")
            return
        }
        begin(u.rid, u.i + 1, from)
        if (mark && !x.auto) s.run?.let { it.wait = true; it.end = null }
    }

    private fun firedKey(id: String) = day() + id

    private fun ring(rid: String, i: Int) {
        val x = item(rid, i) ?: return
        s.ring = Ring(rid, i)
        s.fired.add(firedKey(x.id))
    }

    /** since 以降に時刻が来たアラームを鳴らす（通常は現在の「分」の頭から） */
    private fun checkAlarms(since: Long) {
        if (s.ring != null) return
        val now = clock()
        s.snooze?.let {
            if (now >= it.at) {
                s.snooze = null
                if (item(it.rid, it.i) != null) return ring(it.rid, it.i)
            }
        }
        val minute = Instant.ofEpochMilli(now).truncatedTo(ChronoUnit.MINUTES).toEpochMilli()
        val from = minOf(since, minute)
        for (r in s.routines.filter { active(it) }) {
            r.items.forEachIndexed { i, x ->
                if (x.alarm && x.type == "time" && at(date(), x.time) in from..now &&
                    !isDone(x.id) && firedKey(x.id) !in s.fired
                ) return ring(r.id, i)
            }
        }
    }

    /** 時間経過の反映。状態が変わったら true */
    fun tick(since: Long = clock()): Boolean {
        var changed = false
        val today = day()
        if (lastDay != today) {
            record()
            s.fired.removeAll { !it.startsWith(today) }
            lastDay = today
            changed = true
        }
        val ringBefore = s.ring
        if (s.ring != null && item(s.ring!!.rid, s.ring!!.i) == null) s.ring = null
        checkAlarms(since)
        var n = 0
        while (s.ring == null && n++ < 50) {
            val u = s.run ?: break
            val end = u.end ?: break
            if (u.left != null || u.wait || clock() < end) break
            if (s.snooze?.let { it.rid == u.rid && it.i == u.i } == true) break
            if (item(u.rid, u.i)?.alarm == true) {
                ring(u.rid, u.i)
                break
            }
            finish(true, end)
            changed = true
        }
        return changed || ringBefore != s.ring
    }

    fun progress(): Float {
        val u = s.run ?: return 0f
        if (u.wait) return 0f
        val end = u.end ?: return 100f
        val x = item(u.rid, u.i) ?: return 0f
        val total = if (x.type == "count") x.min * 60_000L else end - u.start
        val left = u.left ?: (end - clock())
        return if (total > 0) ((1 - left.toFloat() / total) * 100).coerceIn(0f, 100f) else 0f
    }

    fun remain(): String {
        val u = s.run ?: return ""
        val ms = u.left ?: u.end?.let { it - clock() } ?: return "--:--"
        val sec = maxOf(0L, ceil(ms / 1000.0).toLong())
        val h = sec / 3600
        val tail = "%02d:%02d".format(sec / 60 % 60, sec % 60)
        return if (h > 0) "$h:$tail" else tail
    }

    /* ---- バックグラウンドで次に起きる時刻 ---- */

    /** 次にアラームを鳴らす時刻。過ぎている分は「今」を返す */
    fun nextAlarmAt(): Long? {
        if (s.ring != null) return null
        val now = clock()
        val times = mutableListOf<Long>()
        s.snooze?.let { times.add(maxOf(now, it.at)) }
        val today = date()
        for (r in s.routines) for (x in r.items) {
            if (!x.alarm || x.type != "time") continue
            for (n in 0L..7L) {
                val d = today.plusDays(n)
                if (!active(r, d)) continue
                if (n == 0L && (isDone(x.id) || firedKey(x.id) in s.fired)) continue
                val t = at(d, x.time)
                if (t > now) {
                    times.add(t)
                    break
                }
            }
        }
        val u = s.run
        if (u?.end != null && u.left == null && !u.wait && item(u.rid, u.i)?.alarm == true &&
            s.snooze?.let { it.rid == u.rid && it.i == u.i } != true
        ) times.add(maxOf(now, u.end!!))
        return times.minOrNull()
    }

    /** アラームなしのタイマーが終わる時刻 */
    fun nextTimerAt(): Long? {
        val u = s.run ?: return null
        val end = u.end ?: return null
        if (s.ring != null || u.left != null || u.wait || item(u.rid, u.i)?.alarm == true) return null
        return maxOf(clock(), end)
    }

    /* ---- 操作 ---- */

    fun quiet() {
        s.snooze = null
        val a = s.ring ?: return
        s.ring = null
        val x = item(a.rid, a.i) ?: return
        if (!isDone(x.id)) {
            if (s.run?.id != x.id) begin(a.rid, a.i)
            finish(true)
        }
        s.cur = a.rid
    }

    fun snooze() {
        val a = s.ring ?: return
        val min = s.set.snooze
        if (min <= 0) return
        s.snooze = Snooze(a.rid, a.i, clock() + min * 60_000L)
        s.ring = null
        onToast("${min}分後にもう一度鳴ります")
    }

    fun start() {
        val r = current()
        begin(r.id, maxOf(0, r.items.indexOfFirst { !isDone(it.id) }))
    }

    fun go() = s.run?.let { begin(it.rid, it.i) }
    fun reset() = go()
    fun pause() {
        val u = s.run ?: return
        val left = u.left
        if (left == null) u.left = (u.end ?: return) - clock()
        else {
            u.end = clock() + left
            u.left = null
        }
    }

    fun complete() = finish(true)
    fun skip() = finish(false)
    fun stop() {
        s.run = null
    }

    fun check(id: String) {
        if (s.run?.id == id && !isDone(id)) return finish(true)
        done()[id] = !isDone(id)
        record()
        if (isDone(id)) chime()
    }

    fun uid(): String = (1..7).map { "0123456789abcdefghijklmnopqrstuvwxyz".random() }.joinToString("")

    /** 項目の追加（index=null）と編集 */
    fun saveItem(index: Int?, v: Item) {
        val items = current().items
        val old = index?.let { items.getOrNull(it) }
        if (old == null) items.add(v) else items[index] = v
        if (old != null && s.run?.id == v.id && (v.time != old.time || v.min != old.min || v.type != old.type)) {
            begin(s.run!!.rid, index)
        }
        // 時刻を変えた項目は、今日もう鳴っていても鳴り直せるようにする
        if (old != null && v.time != old.time) s.fired.remove(firedKey(v.id))
        sync()
        record()
    }

    fun deleteItem(i: Int) {
        val items = current().items
        if (i !in items.indices) return
        items.removeAt(i)
        sync()
        record()
    }

    fun move(from: Int, to: Int) {
        val a = current().items
        if (from !in a.indices || to !in a.indices) return
        a.add(to, a.removeAt(from))
        sync()
    }

    fun newRoutine() {
        val r = Routine(uid(), "新しいルーティーン")
        s.routines.add(r)
        s.cur = r.id
    }

    fun repeatAll(all: Boolean) {
        val r = current()
        if (all) r.days = null else r.days = r.days ?: mutableListOf(date().dayOfWeek.value % 7)
        record()
    }

    fun toggleWeekday(w: Int) {
        val a = current().days ?: return
        if (w !in a) a.add(w) else if (a.size > 1) a.remove(w) else onToast("1つ以上選んでください")
        record()
    }

    fun rename(name: String) {
        current().name = name.trim().ifEmpty { current().name }
    }

    fun setEnabled(on: Boolean) {
        current().on = on
        sync()
        record()
    }

    fun duplicate() {
        val r = current()
        val c = Routine(uid(), r.name + " のコピー", false, r.days?.toMutableList(),
            r.items.map { it.copy(id = uid()) }.toMutableList())
        s.routines.add(c)
        s.cur = c.id
    }

    fun canDeleteRoutine(): Boolean {
        if (s.routines.size < 2) {
            onToast("最後の1件は削除できません")
            return false
        }
        return true
    }

    fun deleteRoutine() {
        s.routines.remove(current())
        s.cur = s.routines[0].id
        sync()
        record()
    }

    /** 起動時：今日動くルーティーンを選ぶ */
    fun selectActive() {
        if (s.run == null && !active(current())) s.cur = s.routines.find { active(it) }?.id ?: s.cur
    }

    companion object {
        fun initial(): AppState {
            var n = 0
            fun item(name: String, icon: String, time: String, auto: Boolean = false, type: String = "time", min: Int = 5) =
                Item("init${n++}", name, icon, time, type, min, auto)
            return AppState(
                routines = mutableListOf(
                    Routine("am", "毎日のルーティーン", true, null, mutableListOf(
                        item("起きる", "bed", "07:00"), item("水を飲む", "cup", "07:10"), item("朝食", "meal", "07:30"),
                        item("作業開始", "pc", "09:00"), item("散歩", "shoe", "12:00"), item("寝る準備", "moon", "22:30"),
                    )),
                    Routine("go", "朝の身支度", false, null, mutableListOf(
                        item("歯磨き", "cup", "07:00", true, "count", 10), item("着替え", "shirt", "07:00", true, "count", 5),
                        item("洗顔", "cup", "07:00", false, "count", 5),
                    )),
                ),
                cur = "am",
            )
        }
    }
}
