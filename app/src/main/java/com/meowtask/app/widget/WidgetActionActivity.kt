package com.meowtask.app.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.meowtask.app.MainActivity
import com.meowtask.app.data.CloseKind
import com.meowtask.app.data.TaskActions
import com.meowtask.app.notify.ACTION_OPEN_TASK
import com.meowtask.app.notify.EXTRA_TASK_ID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

internal const val EXTRA_WIDGET_ACTION = "widgetAction"
internal const val EXTRA_WIDGET_TASK = "widgetTask"
internal const val WIDGET_OPEN = "open"
internal const val WIDGET_TOGGLE = "toggle"

/**
 * ウィジェットの行と ○ を受ける。画面は出さずに、すぐ閉じる。
 * 一覧の行は、押したときの行き先を 1 つしか持てないので、ここで分ける
 */
class WidgetActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_WIDGET_TASK)
        if (id != null) {
            when (intent.getStringExtra(EXTRA_WIDGET_ACTION)) {
                WIDGET_OPEN -> startActivity(
                    Intent(this, MainActivity::class.java)
                        .setAction(ACTION_OPEN_TASK)
                        .putExtra(EXTRA_TASK_ID, id)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
                WIDGET_TOGGLE -> {
                    val app = applicationContext
                    widgetScope.launch { toggle(app, id) }
                }
            }
        }
        finish()
    }

    /** 未完了なら完了にする。完了した直後（打ち消し線の間）なら戻す */
    private suspend fun toggle(context: Context, id: String) {
        val actions = TaskActions(context)
        val store = WidgetStore(context)
        val task = actions.locked { it.find(id) } ?: return
        if (task.closedAt == null) {
            val nextId = UUID.randomUUID().toString()
            // 先に控えておく。完了のすぐあとの描き直しから、打ち消し線で出すため
            store.setDone(id, Done(System.currentTimeMillis() + DONE_SHOWN_MS, nextId, task.updatedAt.toEpochMilli()))
            actions.close(id, CloseKind.DONE, nextId)
            delay(DONE_SHOWN_MS + 100)
            TaskListWidget.updateAll(context)
        } else {
            val done = store.recent()[id] ?: return
            actions.unclose(id, done.createdId, Instant.ofEpochMilli(done.updatedAt))
            store.setDone(id, null)
        }
    }
}
