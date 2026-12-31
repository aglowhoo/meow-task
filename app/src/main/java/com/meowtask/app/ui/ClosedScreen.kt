package com.meowtask.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meowtask.app.data.CloseKind
import com.meowtask.app.data.ClosedDay
import com.meowtask.app.data.Task
import com.meowtask.app.data.dateLabel
import com.meowtask.app.data.groupClosed
import java.time.LocalDate
import java.time.ZoneId

/** 完了と「やめた」を、閉じた日ごとに出す画面 */
@Composable
fun ClosedScreen(vm: MainViewModel) {
    val c = LocalMeowColors.current
    val closed by vm.closedTasks.collectAsStateWithLifecycle()
    val hide = vm.hideCancelled
    val days = remember(closed, hide) { groupClosed(closed.orEmpty(), hide, ZoneId.systemDefault()) }
    BackHandler { vm.showClosed = false }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            // 下の一覧にタップが抜けないようにする
            .clickable(interactionSource = null, indication = null) {}
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ScreenHeader("完了") { vm.showClosed = false }
        HideCancelledSwitch(hide, vm::changeHideCancelled)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (closed != null && days.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("完了したタスクはありません", color = c.text, fontSize = 17.sp)
                }
            } else {
                ClosedList(vm, days)
            }
            UndoPill(vm.undo, onUndo = vm::undoLast, onTimeout = { vm.undo = null }, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun HideCancelledSwitch(hide: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalMeowColors.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
        Row(
            Modifier.clip(CircleShape).toggleable(value = hide, role = Role.Switch, onValueChange = onChange)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("やめた物を非表示", color = c.textSub, fontSize = 13.sp)
            Spacer(Modifier.width(10.dp))
            Switch(
                checked = hide,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = c.onAccent,
                    checkedTrackColor = c.accent,
                    uncheckedThumbColor = c.textSub,
                    uncheckedTrackColor = c.background,
                    uncheckedBorderColor = c.textSub,
                ),
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun ClosedList(vm: MainViewModel, days: List<ClosedDay>) {
    val c = LocalMeowColors.current
    LazyColumn(
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 72.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        days.forEach { day ->
            item(key = "day:${day.date}") {
                Text(
                    dayLabel(day.date, vm.today), color = c.textSub, fontSize = 13.sp,
                    modifier = Modifier.animateItem().padding(start = 6.dp, top = 8.dp),
                )
            }
            items(day.tasks, key = { it.id }) { task ->
                ClosedCard(
                    task,
                    onOpen = { vm.editingId = task.id },
                    onReopen = { vm.reopen(task) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

private fun dayLabel(date: LocalDate, today: LocalDate) = when (date) {
    today -> "今日"
    today.minusDays(1) -> "昨日"
    else -> dateLabel(date, today)
}

@Composable
private fun ClosedCard(task: Task, onOpen: () -> Unit, onReopen: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    val cancelled = task.closeKind == CloseKind.CANCELLED
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.card)
            .clickable(onClick = onOpen)
            .heightIn(min = 54.dp)
            .padding(end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 印を押すと未完了に戻る。完了するときと同じ場所
        Box(
            Modifier.size(48.dp, 54.dp).clickable(onClick = onReopen).semantics { contentDescription = "未完了に戻す" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(22.dp).background(if (cancelled) c.textSub else c.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (cancelled) MeowIcons.Close else MeowIcons.Check,
                    contentDescription = null,
                    tint = if (cancelled) c.card else c.onAccent,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Text(
            task.title,
            color = c.textSub,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (cancelled) null else TextDecoration.LineThrough,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
        )
        if (cancelled) {
            Spacer(Modifier.width(8.dp))
            Text(
                "やめた", color = c.textSub, fontSize = 11.sp,
                modifier = Modifier.border(1.dp, c.textSub, CircleShape).padding(horizontal = 8.dp, vertical = 1.dp),
            )
        }
    }
}
