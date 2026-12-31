package com.meowtask.app.widget

import android.appwidget.AppWidgetManager
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meowtask.app.data.Project
import com.meowtask.app.data.Task
import com.meowtask.app.data.TaskActions
import com.meowtask.app.data.taskDatabase
import com.meowtask.app.ui.AddPanel
import com.meowtask.app.ui.LocalMeowColors
import com.meowtask.app.ui.MeowTheme
import com.meowtask.app.ui.rememberAddState
import com.meowtask.app.ui.rememberPermissionCheck
import com.meowtask.app.ui.savedPalette
import com.meowtask.app.ui.savedTemperatureNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** ウィジェットの追加ボタンで、アプリを開かずにホーム画面の上に出すポップアップ（仕様書 7.2） */
class AddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        val store = WidgetStore(this)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val dao = taskDatabase(this).dao()
        val names = savedTemperatureNames()
        val palette = savedPalette()
        val projectsFlow = dao.projects()

        setContent {
            MeowTheme(isSystemInDarkTheme(), palette) {
                val c = LocalMeowColors.current
                val loaded by projectsFlow.collectAsStateWithLifecycle(null)
                // 読み込むまでは、選んであるプロジェクトが分からないので出さない
                val projects: List<Project> = loaded ?: return@MeowTheme
                val state = rememberAddState(remember { store.draft })
                var projectId by rememberSaveable { mutableStateOf(store.project(widgetId)) }
                var saved by rememberSaveable { mutableStateOf(false) }
                val checkPermission = rememberPermissionCheck(onClosed = { finish() })

                Box(
                    Modifier.fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f))
                        .pointerInput(Unit) { detectTapGestures { finish() } },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    // 通知の許可を知らせる間は、入力の欄を隠す
                    if (saved) return@Box
                    AddPanel(
                        state = state,
                        projects = projects,
                        baseProjectId = projects.firstOrNull { it.id == projectId }?.id,
                        temperatureName = { names[it] ?: it.label },
                        onAdd = { task, keepOpen ->
                            val alarm = task.remindAt != null || task.repeatTime != null
                            add(task, announce = !keepOpen)
                            if (!keepOpen) {
                                if (alarm) {
                                    saved = true
                                    checkPermission()
                                } else {
                                    finish()
                                }
                            }
                        },
                        onClose = ::finish,
                        onCreateProject = ::createProject,
                        onPickProject = { projectId = it },
                        onTextChange = { store.draft = it },
                        modifier = Modifier
                            .statusBarsPadding()
                            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                            .background(c.background)
                            // 欄の中を押しても閉じないようにする
                            .pointerInput(Unit) { detectTapGestures {} }
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(top = 2.dp),
                    )
                }
            }
        }
    }

    /** ほかの画面に移ったら閉じる。打ちかけの文字は残してある */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    private fun add(task: Task, announce: Boolean) {
        val app = applicationContext
        widgetScope.launch {
            TaskActions(app).add(task)
            if (announce) withContext(Dispatchers.Main) { Toast.makeText(app, "追加しました", Toast.LENGTH_SHORT).show() }
        }
    }

    private fun createProject(name: String) {
        val app = applicationContext
        widgetScope.launch {
            TaskActions(app).locked { it.upsertProject(Project(UUID.randomUUID().toString(), name, it.nextProjectOrder())) }
        }
    }
}
