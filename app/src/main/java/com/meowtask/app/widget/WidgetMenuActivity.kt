package com.meowtask.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowtask.app.data.Project
import com.meowtask.app.data.Task
import com.meowtask.app.data.inProject
import com.meowtask.app.data.isNotStarted
import com.meowtask.app.data.taskDatabase
import com.meowtask.app.ui.LocalMeowColors
import com.meowtask.app.ui.MeowTheme
import com.meowtask.app.ui.savedPalette
import kotlinx.coroutines.launch
import java.time.LocalDate

/** ウィジェットの左上を押したときに、その下に出すプロジェクトのメニュー（仕様書 7.1） */
class WidgetMenuActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val store = WidgetStore(this)
        val dao = taskDatabase(this).dao()
        val palette = savedPalette()

        setContent {
            MeowTheme(isSystemInDarkTheme(), palette) {
                val content by produceState<Pair<List<Project>, List<Task>>?>(null) {
                    value = dao.allProjects() to dao.openTasksNow().filterNot { it.isNotStarted(LocalDate.now()) }
                }
                Anchored {
                    val (projects, tasks) = content ?: return@Anchored
                    val selected = projects.firstOrNull { it.id == store.project(widgetId) }?.id
                    Menu(projects, tasks, selected) { id ->
                        store.setProject(widgetId, id)
                        val app = applicationContext
                        widgetScope.launch { TaskListWidget.updateAll(app) }
                        finish()
                    }
                }
            }
        }
    }

    /** 押した場所（ウィジェットの左上）の下にメニューを置く。外を押すと閉じる */
    @Composable
    private fun Anchored(menu: @Composable () -> Unit) {
        val view = LocalView.current
        val source = intent.sourceBounds
        Layout(menu, Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { finish() } }) { measurables, constraints ->
            val margin = 8.dp.roundToPx()
            val placeable = measurables.firstOrNull()?.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                if (placeable == null) return@layout
                val window = IntArray(2).also(view::getLocationOnScreen)
                val maxX = (constraints.maxWidth - placeable.width - margin).coerceAtLeast(0)
                val maxY = (constraints.maxHeight - placeable.height - margin).coerceAtLeast(0)
                // 場所が分からないホームアプリでは、中央に出す
                val x = source?.let { it.left - window[0] + margin } ?: ((constraints.maxWidth - placeable.width) / 2)
                val y = source?.let { it.bottom - window[1] } ?: ((constraints.maxHeight - placeable.height) / 2)
                placeable.place(x.coerceIn(0, maxX), y.coerceIn(0, maxY))
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    /** 開いたまま別のウィジェットから呼ばれたら、そちらに出し直す */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }
}

@Composable
private fun Menu(projects: List<Project>, tasks: List<Task>, selected: String?, onPick: (String?) -> Unit) {
    val c = LocalMeowColors.current
    Surface(color = c.card, shape = RoundedCornerShape(14.dp), shadowElevation = 8.dp) {
        Column(
            Modifier.width(200.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                .pointerInput(Unit) { detectTapGestures {} }.padding(vertical = 6.dp),
        ) {
            (listOf<Project?>(null) + projects).forEach { project ->
                val on = project?.id == selected
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(project?.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (project?.name ?: "すべて") + if (on) " ✓" else "",
                        color = if (on) c.accent else c.text,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(tasks.inProject(project?.id).size.toString(), color = c.textSub, fontSize = 12.sp)
                }
            }
        }
    }
}
