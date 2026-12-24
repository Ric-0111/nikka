package app.nikka

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class LogicTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private var now = at("2026-12-24T06:00:00")
    private var chimes = 0
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun logic(s: AppState = Logic.initial()) = Logic(s, { now }, { zone }, { chimes++ }, {})

    @Test
    fun timeItemEndsAtItsTime() {
        val l = logic()
        l.start()
        assertEquals(at("2026-12-24T07:00:00"), l.s.run!!.end)
        now = at("2026-12-24T06:30:00")
        assertEquals("30:00", l.remain())
        assertEquals(50f, l.progress(), .1f)
    }

    @Test
    fun pastTimeItemWaitsForManualCompletion() {
        now = at("2026-12-24T08:00:00")
        val l = logic()
        l.start()
        assertNull(l.s.run!!.end)
        assertEquals("--:--", l.remain())
    }

    @Test
    fun countdownChainsOnlyWhenAuto() {
        val l = logic()
        l.s.cur = "go"
        l.current().on = true
        l.start()
        now += 10 * 60_000L
        l.tick()
        assertEquals(1, l.s.run!!.i)
        assertNotNull(l.s.run!!.end)
        now += 5 * 60_000L
        l.tick()
        assertEquals(2, l.s.run!!.i)
        now += 5 * 60_000L
        l.tick()
        assertNull(l.s.run)
        assertEquals(3, l.done().size)
    }

    @Test
    fun nonAutoItemWaitsForStart() {
        val l = logic()
        l.s.cur = "go"
        l.current().on = true
        l.current().items[0].auto = false
        l.start()
        l.complete()
        assertTrue(l.s.run!!.wait)
        assertEquals(1, chimes)
    }

    @Test
    fun alarmRingsSnoozesAndStops() {
        val l = logic()
        l.current().items[0].alarm = true
        l.tick()
        assertEquals(at("2026-12-24T07:00:00"), l.nextAlarmAt())
        now = at("2026-12-24T07:00:00")
        l.tick(since = now)
        assertNotNull(l.s.ring)
        assertNull(l.nextAlarmAt())
        l.snooze()
        assertEquals(at("2026-12-24T07:05:00"), l.nextAlarmAt())
        now = at("2026-12-24T07:05:00")
        l.tick(since = now)
        assertNotNull(l.s.ring)
        l.quiet()
        assertTrue(l.isDone("init0"))
        assertEquals("init1", l.s.run!!.id)
        assertEquals(at("2026-12-25T07:00:00"), l.nextAlarmAt())
    }

    @Test
    fun lateDeliveryStillRings() {
        val l = logic()
        l.current().items[0].alarm = true
        l.tick()
        now = at("2026-12-24T07:02:10")
        l.tick(since = at("2026-12-24T07:00:00"))
        assertNotNull(l.s.ring)
    }

    @Test
    fun inactiveWeekdayHasNoAlarmAndNoRate() {
        val l = logic()
        val r = l.current()
        r.items[0].alarm = true
        r.days = mutableListOf(5) // 金曜だけ。2026-12-24 は木曜
        assertEquals(at("2026-12-25T07:00:00"), l.nextAlarmAt())
        l.record()
        assertEquals(0, l.s.hist["2026-12-24"]!!.t)
    }

    @Test
    fun jsonRoundTripAndHtmlExport() {
        val l = logic()
        l.start()
        l.check("init1")
        val text = l.s.toJson().toString()
        assertEquals(text, AppState.fromJson(JSONObject(text)).toJson().toString())
        val html = """{"routines":[{"id":"a","name":"n","on":true,"items":[{"id":"x","name":"y","icon":"bed",
            "time":"07:00","type":"time","min":5,"auto":false}]}],"cur":"a","done":{},"hist":{},"run":null,
            "set":{"notify":false,"sound":true,"vib":true,"h12":false}}"""
        val s = AppState.fromJson(JSONObject(html))
        assertEquals(5, s.set.snooze)
        assertNull(s.run)
    }

    @Test(expected = Exception::class)
    fun rejectsForeignJson() {
        AppState.fromJson(JSONObject("{\"a\":1}"))
    }
}
