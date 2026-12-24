package app.nikka

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import app.nikka.ui.App
import app.nikka.ui.RingScreen

private fun ComponentActivity.lightBars() = enableEdgeToEdge(
    statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
    navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        lightBars()
        super.onCreate(savedInstanceState)
        Store.init(this)
        setContent { App() }
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
    }

    override fun onResume() {
        super.onResume()
        Store.uiVisible = true
        Store.tick()
        Store.commit() // 許可の状態が変わっていることがあるので予約し直す
    }

    override fun onPause() {
        Store.uiVisible = false
        super.onPause()
    }

    override fun onStop() {
        Store.flush()
        super.onStop()
    }
}

/** ロック中でも表示する、アラームの画面 */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        lightBars()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Store.init(this)
        setContent {
            RingScreen(
                onStop = {
                    Store.act { quiet() }
                    openApp()
                },
                onSnooze = {
                    Store.act { snooze() }
                    finish()
                },
                onGone = { finish() },
            )
        }
    }

    /** 停止後はアプリを開く。ロック中なら解除を促す */
    private fun openApp() {
        val open = {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) return open()
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                open()
            }

            override fun onDismissCancelled() = finish()
            override fun onDismissError() = finish()
        })
    }
}
