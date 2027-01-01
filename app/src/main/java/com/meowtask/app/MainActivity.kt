package com.meowtask.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import com.meowtask.app.notify.ACTION_OPEN_TASK
import com.meowtask.app.notify.EXTRA_TASK_ID
import com.meowtask.app.ui.MainViewModel
import com.meowtask.app.ui.MeowApp
import com.meowtask.app.ui.MeowTheme
import kotlinx.coroutines.delay

/** 起動の動きの長さ。これより早く画面ができても、動きが終わるまで起動画面を出しておく */
private const val SPLASH_ANIMATION_MS = 1100L
private const val REDRAW_DELAY_MS = 300L
private const val REDRAW_FRAMES = 60

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val dark = isSystemInDarkTheme()
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            // 端末によって（moto g64）、テーマを切り替えたあと画面が止まっていると、下の操作の線が前の色のまま残り、
            // 見えなくなる。端末は描き直しが続いたときに下の色を読み直すので、少しの間、描き直しを続ける
            LaunchedEffect(dark) {
                delay(REDRAW_DELAY_MS)
                repeat(REDRAW_FRAMES) {
                    withFrameNanos {}
                    window.decorView.invalidate()
                }
            }
            MeowTheme(dark, vm.palette) {
                MeowApp(vm)
            }
        }
        if (savedInstanceState == null) {
            holdSplashUntilAnimationEnds()
            receive(intent)
        }

        // 起動画面はふわっと消す
        splashScreen.setOnExitAnimationListener { splashView ->
            splashView.animate()
                .alpha(0f)
                .setDuration(220)
                .withEndAction { splashView.remove() }
                .start()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    /** ほかのアプリからの「共有」と、通知を押したのを受け取る。最近使ったアプリから開き直したときは、前の分を受け取らない */
    private fun receive(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == ACTION_OPEN_TASK) intent.getStringExtra(EXTRA_TASK_ID)?.let(vm::openTask)
        if (intent.action != Intent.ACTION_SEND) return
        vm.receiveShared(
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(),
            intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(),
        )
    }

    /** 最初の描画を待たせることで、起動画面の動きを最後まで見せる（コールドスタートのときだけ効く） */
    private fun holdSplashUntilAnimationEnds() {
        val readyAt = Process.getStartUptimeMillis() + SPLASH_ANIMATION_MS
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (SystemClock.uptimeMillis() < readyAt) {
                    content.postInvalidateDelayed(16)
                    return false
                }
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }
}
