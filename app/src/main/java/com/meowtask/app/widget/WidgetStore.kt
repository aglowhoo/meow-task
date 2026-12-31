package com.meowtask.app.widget

import android.content.Context
import androidx.core.content.edit

private const val KEY_PROJECT = "project_"
private const val KEY_DONE = "done_"
private const val KEY_DRAFT = "add_draft"

/** 完了したあと、打ち消し線で残しておく時間 */
internal const val DONE_SHOWN_MS = 4000L

/** 完了した直後のタスクを戻すのに要るもの。createdId は作った繰り返しの次の回、updatedAt は完了する前の更新日時 */
data class Done(val until: Long, val createdId: String, val updatedAt: Long)

/** ウィジェットごとの選んだプロジェクトと、ウィジェットから使う一時的な控え */
class WidgetStore(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("meow_widgets", Context.MODE_PRIVATE)

    fun project(widgetId: Int): String? = sp.getString(KEY_PROJECT + widgetId, null)

    fun setProject(widgetId: Int, projectId: String?) = sp.edit {
        if (projectId == null) remove(KEY_PROJECT + widgetId) else putString(KEY_PROJECT + widgetId, projectId)
    }

    fun remove(widgetId: Int) = setProject(widgetId, null)

    /** 打ち消し線で残すタスク。時間が過ぎた分は消す */
    fun recent(): Map<String, Done> {
        val now = System.currentTimeMillis()
        val expired = mutableListOf<String>()
        val result = buildMap {
            for ((key, value) in sp.all) {
                if (!key.startsWith(KEY_DONE)) continue
                val parts = (value as? String)?.split('|')
                val until = parts?.getOrNull(0)?.toLongOrNull()
                val updatedAt = parts?.getOrNull(2)?.toLongOrNull()
                if (until == null || updatedAt == null || until <= now) expired += key
                else put(key.removePrefix(KEY_DONE), Done(until, parts[1], updatedAt))
            }
        }
        if (expired.isNotEmpty()) sp.edit { expired.forEach(::remove) }
        return result
    }

    fun setDone(taskId: String, done: Done?) = sp.edit {
        if (done == null) remove(KEY_DONE + taskId)
        else putString(KEY_DONE + taskId, "${done.until}|${done.createdId}|${done.updatedAt}")
    }

    /** 追加のポップアップで、追加せずに閉じたときの打ちかけの文字 */
    var draft: String
        get() = sp.getString(KEY_DRAFT, "").orEmpty()
        set(value) = sp.edit { if (value.isBlank()) remove(KEY_DRAFT) else putString(KEY_DRAFT, value) }
}
