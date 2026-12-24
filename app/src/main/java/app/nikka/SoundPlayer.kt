package app.nikka

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.VibrationEffect
import android.os.Vibrator

/** 完了音と、設定画面の試し聴き */
object Sounds {
    private var player: MediaPlayer? = null

    fun stop() {
        player?.release()
        player = null
    }

    fun play(c: Context, sound: Sound, volume: Float, alarm: Boolean = false) {
        stop()
        val attrs = AudioAttributes.Builder()
            .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                c.resources.openRawResourceFd(sound.res).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setVolume(volume, volume)
                setOnCompletionListener { this@Sounds.stop() }
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        }.getOrNull()
    }

    fun chime(c: Context, s: AppState) {
        if (s.set.sound) play(c, DONES.find { it.key == s.set.doneSnd } ?: DONES[0], .5f)
        if (s.set.vib) {
            c.getSystemService(Vibrator::class.java)
                .vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
        }
        if (s.set.notify) Alarms.notifyDone(c)
    }
}
