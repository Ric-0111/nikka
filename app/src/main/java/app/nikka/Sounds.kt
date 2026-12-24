// tools/gen_assets.py が生成。直接編集しない。
package app.nikka

class Sound(val key: String, val label: String, val res: Int, val periodMs: Int)

val ALARMS = listOf(
    Sound("morning", "朝の光", R.raw.alarm_morning, 2440),
    Sound("music", "オルゴール", R.raw.alarm_music, 3000),
    Sound("forest", "森のさんぽ", R.raw.alarm_forest, 2580),
    Sound("breeze", "そよ風", R.raw.alarm_breeze, 3300),
    Sound("march", "げんき", R.raw.alarm_march, 2770),
    Sound("bell", "ベル", R.raw.alarm_bell, 1500),
    Sound("bird", "小鳥", R.raw.alarm_bird, 1620),
    Sound("digital", "電子音", R.raw.alarm_digital, 1440),
)

val DONES = listOf(
    Sound("chime", "チャイム", R.raw.done_chime, 620),
    Sound("drop", "しずく", R.raw.done_drop, 580),
    Sound("pop", "ポン", R.raw.done_pop, 500),
    Sound("shine", "きらり", R.raw.done_shine, 710),
    Sound("marimba", "木琴", R.raw.done_marimba, 700),
    Sound("fanfare", "やったね", R.raw.done_fanfare, 830),
    Sound("soft", "やさしい", R.raw.done_soft, 700),
)
