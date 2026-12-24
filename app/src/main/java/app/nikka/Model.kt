package app.nikka

import org.json.JSONArray
import org.json.JSONObject

// 保存形式は HTML の localStorage / 書き出し JSON と同じ。

data class Item(
    var id: String,
    var name: String,
    var icon: String,
    var time: String,
    var type: String = "time",
    var min: Int = 5,
    var auto: Boolean = false,
    var alarm: Boolean = false,
)

data class Routine(
    var id: String,
    var name: String,
    var on: Boolean = true,
    /** 0=日 … 6=土。null は毎日 */
    var days: MutableList<Int>? = null,
    val items: MutableList<Item> = mutableListOf(),
)

data class Run(
    var rid: String,
    var i: Int,
    var id: String,
    var start: Long,
    var end: Long?,
    var left: Long? = null,
    var wait: Boolean = false,
)

data class Ring(val rid: String, val i: Int)
data class Snooze(val rid: String, val i: Int, val at: Long)
data class Hist(val d: Int, val t: Int)

data class Settings(
    var notify: Boolean = false,
    var sound: Boolean = true,
    var vib: Boolean = true,
    var h12: Boolean = false,
    var alarmSnd: String? = null,
    var doneSnd: String? = null,
    var fade: Boolean = true,
    var snooze: Int = 5,
)

class AppState(
    val routines: MutableList<Routine>,
    var cur: String,
    val done: MutableMap<String, MutableMap<String, Boolean>> = mutableMapOf(),
    val hist: MutableMap<String, Hist> = mutableMapOf(),
    var run: Run? = null,
    val set: Settings = Settings(),
    var ring: Ring? = null,
    var snooze: Snooze? = null,
    val fired: MutableSet<String> = mutableSetOf(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("routines", JSONArray(routines.map { r ->
            JSONObject().put("id", r.id).put("name", r.name).put("on", r.on).apply {
                r.days?.let { put("days", JSONArray(it)) }
                put("items", JSONArray(r.items.map { x ->
                    JSONObject().put("id", x.id).put("name", x.name).put("icon", x.icon)
                        .put("time", x.time).put("type", x.type).put("min", x.min)
                        .put("auto", x.auto).put("alarm", x.alarm)
                }))
            }
        }))
        put("cur", cur)
        put("done", JSONObject().also { o -> done.forEach { (k, v) -> o.put(k, JSONObject(v as Map<*, *>)) } })
        put("hist", JSONObject().also { o -> hist.forEach { (k, h) -> o.put(k, JSONObject().put("d", h.d).put("t", h.t)) } })
        put("run", run?.let {
            JSONObject().put("rid", it.rid).put("i", it.i).put("id", it.id).put("start", it.start)
                .put("end", it.end ?: JSONObject.NULL).put("left", it.left ?: JSONObject.NULL).put("wait", it.wait)
        } ?: JSONObject.NULL)
        put("set", JSONObject().put("notify", set.notify).put("sound", set.sound).put("vib", set.vib)
            .put("h12", set.h12).put("fade", set.fade).put("snooze", set.snooze).apply {
                set.alarmSnd?.let { put("alarmSnd", it) }
                set.doneSnd?.let { put("doneSnd", it) }
            })
        ring?.let { put("ring", JSONObject().put("rid", it.rid).put("i", it.i)) }
        snooze?.let { put("snooze", JSONObject().put("rid", it.rid).put("i", it.i).put("at", it.at)) }
        put("fired", JSONObject().also { o -> fired.forEach { o.put(it, true) } })
    }

    companion object {
        /** 形式が違うときは例外を投げる */
        fun fromJson(j: JSONObject): AppState {
            val rs = j.getJSONArray("routines")
            require(rs.length() > 0)
            val s = j.getJSONObject("set")
            val state = AppState(
                routines = rs.objects().map { r ->
                    Routine(
                        id = r.getString("id"),
                        name = r.getString("name"),
                        on = r.optBoolean("on", true),
                        days = r.optJSONArray("days")?.let { a -> MutableList(a.length()) { a.getInt(it) } },
                        items = r.getJSONArray("items").objects().map { x ->
                            val time = x.optString("time", "08:00")
                            Item(
                                id = x.getString("id"),
                                name = x.getString("name"),
                                icon = x.optString("icon", "book"),
                                time = if (TIME.matches(time)) time else "08:00",
                                type = x.optString("type", "time"),
                                min = x.optInt("min", 5).coerceIn(1, 1440),
                                auto = x.optBoolean("auto"),
                                alarm = x.optBoolean("alarm"),
                            )
                        }.toMutableList(),
                    )
                }.toMutableList(),
                cur = j.optString("cur"),
                set = Settings(
                    notify = s.optBoolean("notify"),
                    sound = s.optBoolean("sound", true),
                    vib = s.optBoolean("vib", true),
                    h12 = s.optBoolean("h12"),
                    alarmSnd = s.optString("alarmSnd").ifEmpty { null },
                    doneSnd = s.optString("doneSnd").ifEmpty { null },
                    fade = s.optBoolean("fade", true),
                    snooze = s.optInt("snooze", 5),
                ),
            )
            val done = j.getJSONObject("done")
            done.keys().forEach { day ->
                val o = done.getJSONObject(day)
                state.done[day] = o.keys().asSequence().associateWith { o.optBoolean(it) }.toMutableMap()
            }
            val hist = j.getJSONObject("hist")
            hist.keys().forEach { day ->
                val o = hist.getJSONObject(day)
                state.hist[day] = Hist(o.optInt("d"), o.optInt("t"))
            }
            j.optJSONObject("run")?.let { u ->
                state.run = Run(
                    u.getString("rid"), u.getInt("i"), u.getString("id"), u.optLong("start"),
                    u.longOrNull("end"), u.longOrNull("left"), u.optBoolean("wait"),
                )
            }
            j.optJSONObject("ring")?.let { state.ring = Ring(it.getString("rid"), it.getInt("i")) }
            j.optJSONObject("snooze")?.let { state.snooze = Snooze(it.getString("rid"), it.getInt("i"), it.getLong("at")) }
            j.optJSONObject("fired")?.keys()?.forEach { state.fired.add(it) }
            return state
        }

        private val TIME = Regex("([01]\\d|2[0-3]):[0-5]\\d")
        private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
        private fun JSONObject.longOrNull(k: String) = if (isNull(k)) null else getDouble(k).toLong()
    }
}
