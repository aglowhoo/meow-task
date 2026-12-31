package com.meowtask.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.meowtask.app.data.CloseKind
import com.meowtask.app.data.TaskActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 受け取った処理が終わるまで、アプリを止めないようにしてもらう */
private fun BroadcastReceiver.run(block: suspend () -> Unit) {
    val result = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            block()
        } finally {
            result.finish()
        }
    }
}

/** 予約の時刻が来たときと、通知の「完了」を押したとき */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actions = TaskActions(context)
        val id = intent.getStringExtra(EXTRA_TASK_ID)
        when (intent.action) {
            ACTION_REMIND -> if (id != null) run { actions.ring(id) }
            ACTION_COMPLETE -> if (id != null) run { actions.close(id, CloseKind.DONE) }
            ACTION_MORNING -> run { actions.ringMorning() }
        }
    }
}

/** 再起動やアプリの更新、時刻の変更で消えたりずれたりする予約を、入れ直す */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> run { TaskActions(context).rescheduleAll() }
        }
    }
}
