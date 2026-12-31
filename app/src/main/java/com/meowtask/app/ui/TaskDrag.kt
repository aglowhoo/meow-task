package com.meowtask.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowtask.app.data.Task
import com.meowtask.app.data.firstLaterDate
import java.time.LocalDate
import java.time.ZoneOffset

// 一覧の行を長押しして、ほかの区切りや下の「やめた」へ運ぶ（仕様書 4.6）

/** 落とす先 */
internal sealed interface DropTarget {
    data class Group(val key: String) : DropTarget

    /** 下の「やめた」 */
    data object Cancel : DropTarget
}

/** 持ち上げている行。指の位置は、一覧の枠の中の座標 */
internal class TaskDragState(val list: LazyListState, private val gap: Float) {
    var task by mutableStateOf<Task?>(null)
        private set
    var finger by mutableStateOf(Offset.Zero)
        private set

    /** 持ち上げた行の高さ */
    var rowHeight = 0
        private set
    private var start = Offset.Zero

    /** 持ち上げてから指を動かしたか。動かさずに離したら、何もしない */
    private var moved by mutableStateOf(false)

    /** 一覧の枠の高さ。これより下は「やめた」 */
    var height by mutableIntStateOf(0)

    /** 一覧の行の key から、区切りとタスクを引く */
    var groupOf by mutableStateOf(emptyMap<Any, String>())
    var rows: Map<Any, Task> = emptyMap()

    val target: DropTarget? by derivedStateOf {
        when {
            task == null || !moved || finger.y < 0 -> null
            finger.y >= height -> DropTarget.Cancel
            else -> itemAt(finger.y)?.let { groupOf[it.key] }?.let(DropTarget::Group)
        }
    }

    /** 指の下の行。行の間の隙間は、近いほうの行にする */
    private fun itemAt(y: Float) = list.layoutInfo.let { info ->
        val at = y + info.viewportStartOffset
        info.visibleItemsInfo.firstOrNull { at >= it.offset - gap / 2 && at < it.offset + it.size + gap / 2 }
    }

    /** 指の下のタスクを持ち上げる。タスクの行でなければ false */
    fun lift(at: Offset): Boolean {
        val item = itemAt(at.y) ?: return false
        task = rows[item.key] ?: return false
        rowHeight = item.size
        finger = at
        start = at
        moved = false
        return true
    }

    fun moveTo(at: Offset, slop: Float) {
        finger = at
        if (!moved && (at - start).getDistance() > slop) moved = true
    }

    fun clear() {
        task = null
    }

    /** 上下の端に寄せた深さ（-1〜1）。0 は送らない */
    fun edgeDepth(band: Float): Float = when {
        task == null || !moved || finger.y >= height -> 0f
        finger.y < band -> -((band - finger.y) / band).coerceAtMost(1f)
        finger.y > height - band -> (finger.y - (height - band)) / band
        else -> 0f
    }
}

/**
 * 行の長押しで持ち上げて、指で運ぶ。一覧の枠に付ける（行に付けると、自動で送ったときに行ごと消えて、ドラッグが切れる）。
 * 左の ○ の上からは持ち上げない
 */
internal fun Modifier.dragTasks(
    state: TaskDragState,
    onLift: () -> Unit,
    onDrop: (Task, DropTarget) -> Unit,
): Modifier = pointerInput(state) {
    val circle = (10 + 48).dp.toPx() // 一覧の左の余白と ○ の幅
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.position.x < circle) return@awaitEachGesture
        // 先にスクロールや横への動きになったら、null が返る
        val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
        if (!state.lift(held.position)) return@awaitEachGesture
        onLift()
        try {
            while (true) {
                // 子より先に受け取って使い切る。行が押されたことにしないし、一覧もスクロールしない
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                event.changes.forEach { it.consume() }
                if (change == null) break
                state.moveTo(change.position, slop)
                if (!change.pressed) {
                    val task = state.task
                    val target = state.target
                    if (task != null && target != null) onDrop(task, target)
                    break
                }
            }
        } finally {
            state.clear()
        }
    }
}

/** 持ち上げた行を一覧の上下の端に寄せているあいだ、自動で送る。端に近いほど速い */
@Composable
internal fun DragAutoScroll(state: TaskDragState) {
    val density = LocalDensity.current
    val lifted = state.task != null
    LaunchedEffect(state, lifted) {
        if (!lifted) return@LaunchedEffect
        val band = with(density) { 56.dp.toPx() }
        val fastest = with(density) { 700.dp.toPx() }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val depth = state.edgeDepth(band)
            if (depth != 0f) state.list.scrollBy(depth * fastest * (now - last) / 1_000_000_000f)
            last = now
        }
    }
}

/** 指の下の区切りを、見出しから最後の行まで囲んで光らせる */
internal fun Modifier.dropHighlight(state: TaskDragState, group: String?, color: Color): Modifier = drawBehind {
    if (group == null) return@drawBehind
    val info = state.list.layoutInfo
    val items = info.visibleItemsInfo.filter { state.groupOf[it.key] == group }
    if (items.isEmpty()) return@drawBehind
    val pad = 3.dp.toPx()
    val side = 5.dp.toPx()
    val top = items.first().offset - info.viewportStartOffset - pad
    val bottom = items.last().let { it.offset + it.size } - info.viewportStartOffset + pad
    val at = Offset(side, top)
    val area = Size(size.width - side * 2, bottom - top)
    val round = CornerRadius(14.dp.toPx())
    clipRect {
        drawRoundRect(color.copy(alpha = 0.1f), at, area, round)
        drawRoundRect(color, at, area, round, style = Stroke(2.dp.toPx()))
    }
}

/** ドラッグ中に、下のボタンの段と入れ替える落とし先。高さは同じにする */
@Composable
internal fun CancelDropBar(hovered: Boolean, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    val scale by animateFloatAsState(if (hovered) 1.03f else 1f, label = "cancelBar")
    val content = if (hovered) c.onAccent else c.textSub
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .height(48.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(if (hovered) c.accent else c.card)
            .drawBehind {
                if (hovered) return@drawBehind
                val line = 1.5.dp.toPx()
                drawRoundRect(
                    content,
                    topLeft = Offset(line / 2, line / 2),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius = CornerRadius(size.height / 2),
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                )
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MeowIcons.Close, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text("やめた", color = content, fontSize = 15.sp)
    }
}

/** 繰り返しのタスクを「やめた」にするときに、今回だけか、繰り返しもやめるかを選ぶ */
@Composable
internal fun StopRepeatDialog(title: String, onOnce: () -> Unit, onAll: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalMeowColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("繰り返しのタスクです") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("「$title」をやめます。")
                listOf("今回だけ" to onOnce, "繰り返しもやめる" to onAll).forEach { (label, onClick) ->
                    Box(Modifier.fillMaxWidth().clip(CircleShape).background(c.background).clickable(onClick = onClick).padding(13.dp)) {
                        Text(label, color = c.text, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** 「それ以降」に落としたときに、期限を選ぶ。それより近い日は選べない */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LaterDateDialog(today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val first = firstLaterDate(today)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = first.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcDate(utcTimeMillis) >= first
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onPick(utcDate(it)) } ?: onDismiss() }) { Text("決定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    ) {
        DatePicker(state)
    }
}
