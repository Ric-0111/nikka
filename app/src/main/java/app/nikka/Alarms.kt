package app.nikka

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings

class NikkaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Alarms.createChannels(this)
    }
}

object Alarms {
    const val CH_ALARM = "alarm"
    const val CH_DONE = "done"
    const val ACTION_FIRE = "app.nikka.FIRE"
    const val EXTRA_AT = "at"

    fun createChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ALARM, "アラーム", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // 音とバイブはサービスが鳴らす
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DONE, "項目の完了", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    private fun fire(c: Context, code: Int, at: Long): PendingIntent = PendingIntent.getBroadcast(
        c, code,
        Intent(c, AlarmReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_AT, at),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun canExact(c: Context) =
        Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** 予約を全部作り直す */
    fun schedule(c: Context, logic: Logic) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(fire(c, 1, 0))
        am.cancel(fire(c, 2, 0))
        val soon = System.currentTimeMillis() + 500
        logic.nextAlarmAt()?.let { t ->
            val at = maxOf(t, soon)
            val show = PendingIntent.getActivity(
                c, 3, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            if (canExact(c)) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), fire(c, 1, at))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire(c, 1, at))
        }
        logic.nextTimerAt()?.let { t ->
            val at = maxOf(t, soon)
            if (canExact(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire(c, 2, at))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire(c, 2, at))
        }
    }

    fun notificationsAllowed(c: Context) =
        c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun fullScreenAllowed(c: Context) =
        Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    /** 足りない許可の設定画面。すべて足りていれば null */
    fun missingPermission(c: Context): Pair<String, Intent>? {
        val pkg = Uri.parse("package:${c.packageName}")
        return when {
            !notificationsAllowed(c) -> "通知を許可してください" to
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            Build.VERSION.SDK_INT >= 31 && !canExact(c) -> "アラームとリマインダーを許可してください" to
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
            Build.VERSION.SDK_INT >= 34 && !fullScreenAllowed(c) -> "全画面表示を許可してください" to
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)
            else -> null
        }
    }

    fun notifyDone(c: Context) {
        if (!notificationsAllowed(c)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(c, 3, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(NotificationManager::class.java).notify(
            2,
            Notification.Builder(c, CH_DONE).setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Nikka").setContentText("項目を完了しました")
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}

/** 予約した時刻に起こされる */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val at = intent.getLongExtra(Alarms.EXTRA_AT, System.currentTimeMillis())
        Store.tick(since = at)
        Store.commit()
        Store.flush()
        // 完了音を鳴らし終えるまでプロセスを残す
        val pending = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({ pending.finish() }, 2500)
    }
}

/** 再起動・アプリ更新・時刻やタイムゾーンの変更・許可の変更後に予約し直す */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        // ここからは鳴動サービスを始めず、予約し直すだけにする
        Alarms.schedule(context, Store.logic)
    }
}

/** 通知のボタン */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        when (intent.action) {
            "stop" -> Store.act { quiet() }
            "snooze" -> Store.act { snooze() }
        }
        Store.flush()
    }
}

/** 鳴っている間だけ動くフォアグラウンドサービス */
class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null
    private var loops = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this)
        val logic = Store.logic
        val ring = logic.s.ring
        val item = ring?.let { logic.item(it.rid, it.i) }
        val note = notification(item?.let { it.name } ?: "アラーム")
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        else startForeground(1, note)
        if (item == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        if (player == null) play()
        return START_STICKY
    }

    private fun notification(name: String): Notification {
        val full = PendingIntent.getActivity(
            this, 4,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(a: String, label: String) = Notification.Action.Builder(
            null, label,
            PendingIntent.getBroadcast(
                this, a.hashCode(), Intent(this, ActionReceiver::class.java).setAction(a),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        ).build()
        val min = Store.state.set.snooze
        return Notification.Builder(this, Alarms.CH_ALARM)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(name)
            .setContentText("Nikka のアラーム")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
            .addAction(action("stop", "アラームを止める"))
            .apply { if (min > 0) addAction(action("snooze", "${min}分後にもう一度")) }
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
            .build()
    }

    private fun play() {
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "nikka:alarm").apply { acquire(60 * 60 * 1000L) }
        val set = Store.state.set
        val sound = ALARMS.find { it.key == set.alarmSnd } ?: ALARMS[0]
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                resources.openRawResourceFd(sound.res).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                isLooping = true
                prepare()
            }
        }.getOrNull()
        loops = 0
        // HTML と同じ「だんだん大きく」: 0.08 から 0.08 ずつ、最大 0.45（音声ファイルの最大を 0.45 とする）
        val step = object : Runnable {
            override fun run() {
                val v = if (set.fade) minOf(.45f, .08f + .08f * loops++) else .4f
                player?.setVolume(v / .45f, v / .45f)
                vibrate()
                handler.postDelayed(this, sound.periodMs.toLong())
            }
        }
        step.run()
        player?.start()
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        val vib = getSystemService(Vibrator::class.java)
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 300, 100, 300), -1)
        if (Build.VERSION.SDK_INT >= 33) {
            vib.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            vib.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        getSystemService(Vibrator::class.java).cancel()
        wake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        var running = false
            private set

        fun start(c: Context) {
            if (running) return
            runCatching { c.startForegroundService(Intent(c, AlarmService::class.java)) }
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, AlarmService::class.java))
        }
    }
}
