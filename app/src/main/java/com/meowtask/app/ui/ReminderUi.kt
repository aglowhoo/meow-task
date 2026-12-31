package com.meowtask.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.meowtask.app.data.EVERY_DAY
import com.meowtask.app.data.Repeat
import com.meowtask.app.data.Task
import com.meowtask.app.data.WEEKDAY_ORDER
import com.meowtask.app.data.dateLabel
import com.meowtask.app.data.dayBit
import com.meowtask.app.data.dueLabel
import com.meowtask.app.data.nextRing
import com.meowtask.app.data.reminderLabel
import com.meowtask.app.data.repeat
import com.meowtask.app.data.repeatLabel
import com.meowtask.app.data.timeLabel
import com.meowtask.app.data.weekdayName
import com.meowtask.app.data.withRepeat
import com.meowtask.app.notify.Reminders
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

private val PRESET_TIMES = listOf(LocalTime.of(9, 0), LocalTime.of(12, 0), LocalTime.of(18, 0), LocalTime.of(21, 0))

/** 詳細画面の「通知」と「繰り返し」。1 行ずつで、押すと小さい画面が開く。onSet は通知が鳴るように変えたときに呼ぶ */
@Composable
internal fun ReminderRows(task: Task, today: LocalDate, onChange: (Task) -> Unit, onSet: () -> Unit) {
    val c = LocalMeowColors.current
    var notifying by rememberSaveable(task.id) { mutableStateOf(false) }
    var repeating by rememberSaveable(task.id) { mutableStateOf(false) }

    SettingRow(MeowIcons.Bell, "通知", reminderLabel(task, today)) { notifying = true }
    HorizontalDivider(color = c.background, modifier = Modifier.padding(vertical = 2.dp))
    SettingRow(MeowIcons.Repeat, "繰り返し", repeatLabel(task.repeat)) { repeating = true }

    if (notifying) {
        NotifyDialog(
            task, today,
            onDone = { new ->
                notifying = false
                onChange(new)
                if (new.remindAt != null || new.repeatTime != null) onSet()
            },
            onDismiss = { notifying = false },
        )
    }
    if (repeating) {
        RepeatDialog(
            task, today,
            onDone = { new ->
                repeating = false
                onChange(new)
                if (new.repeatTime != null) onSet()
            },
            onDismiss = { repeating = false },
        )
    }
}

@Composable
private fun SettingRow(icon: ImageVector, label: String, value: String?, onClick: () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.textSub, modifier = Modifier.size(15.dp))
        Text(label, color = c.textSub, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
        Text(
            value ?: "なし",
            color = if (value == null) c.textSub else c.text, fontSize = 14.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        Icon(MeowIcons.Chevron, contentDescription = null, tint = c.textSub, modifier = Modifier.size(20.dp))
    }
}

/** 通知の日時。繰り返しがあるタスクは、日付が繰り返しで決まるので時刻だけを選ぶ */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotifyDialog(task: Task, today: LocalDate, onDone: (Task) -> Unit, onDismiss: () -> Unit) {
    val c = LocalMeowColors.current
    val repeats = task.repeat.isOn
    // 初めは、次のちょうどの時刻
    val first = remember { task.remindAt ?: LocalDateTime.now().withMinute(0).withSecond(0).withNano(0).plusHours(1) }
    var date by rememberSaveable { mutableStateOf(first.toLocalDate()) }
    var time by rememberSaveable { mutableStateOf(task.repeatTime ?: first.toLocalTime()) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var checked by remember { mutableIntStateOf(0) }
    val past = remember(date, time, checked) { !repeats && date.atTime(time) <= LocalDateTime.now() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("通知") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (repeats) {
                    Label("毎回この時刻に通知します")
                } else {
                    Label("日付")
                    val presets = buildList {
                        add("今日" to today)
                        add("明日" to today.plusDays(1))
                        task.dueDate?.takeIf { it > today.plusDays(1) }?.let { add("期限の日" to it) }
                    }
                    val custom = presets.none { it.second == date }
                    Chips {
                        presets.forEach { (label, day) -> Chip(label, selected = date == day) { date = day } }
                        Chip(if (custom) dateLabel(date, today) else "日付指定", selected = custom) { pickingDate = true }
                    }
                    Spacer(Modifier.height(12.dp))
                    Label("時刻")
                }
                Chips {
                    PRESET_TIMES.forEach { t -> Chip(timeLabel(t), selected = time == t) { time = t } }
                    val custom = time !in PRESET_TIMES
                    Chip(if (custom) timeLabel(time) else "時刻指定", selected = custom) { pickingTime = true }
                }
                Spacer(Modifier.height(12.dp))
                val note = when {
                    past -> "過去の日時は設定できません"
                    !repeats -> "${dueLabel(date, today)} ${timeLabel(time)} に通知します"
                    else -> task.copy(repeatTime = time).nextRing(LocalDateTime.now())
                        ?.let { "次回：${dateLabel(it.toLocalDate(), today)} ${timeLabel(time)}" }.orEmpty()
                }
                Text(note, color = if (past) c.warning else c.textSub, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !past,
                onClick = {
                    // 開いている間に時刻が過ぎることがあるので、もう一度確かめる
                    when {
                        repeats -> onDone(task.copy(repeatTime = time))
                        date.atTime(time) > LocalDateTime.now() -> onDone(task.copy(remindAt = date.atTime(time)))
                        // 過ぎていたら、組み直して「過去の日時は設定できません」を出す
                        else -> checked++
                    }
                },
            ) { Text("決定") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDone(task.copy(remindAt = null, repeatTime = null)) }) { Text("通知なし") }
                TextButton(onClick = onDismiss) { Text("キャンセル") }
            }
        },
    )

    if (pickingDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = remember(today) {
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcDate(utcTimeMillis) >= today
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = utcDate(it) }
                    pickingDate = false
                }) { Text("決定") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("キャンセル") } },
        ) {
            DatePicker(state)
        }
    }
    if (pickingTime) {
        TimeDialog(time, onDone = { time = it; pickingTime = false }, onDismiss = { pickingTime = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(initial: LocalTime, onDone: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state)
            }
        },
        confirmButton = { TextButton(onClick = { onDone(LocalTime.of(state.hour, state.minute)) }) { Text("決定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

private enum class RepeatKind(val label: String) { NONE("なし"), DAILY("毎日"), WEEKLY("毎週"), MONTHLY("毎月") }

@Composable
private fun RepeatDialog(task: Task, today: LocalDate, onDone: (Task) -> Unit, onDismiss: () -> Unit) {
    val c = LocalMeowColors.current
    val anchor = task.dueDate?.takeIf { it >= today } ?: today
    var kind by rememberSaveable {
        mutableStateOf(
            when {
                task.repeatMonthDay != 0 -> RepeatKind.MONTHLY
                task.repeatDays == EVERY_DAY -> RepeatKind.DAILY
                task.repeatDays != 0 -> RepeatKind.WEEKLY
                else -> RepeatKind.NONE
            },
        )
    }
    var days by rememberSaveable {
        mutableIntStateOf(task.repeatDays.takeIf { it != 0 && it != EVERY_DAY } ?: dayBit(anchor))
    }
    var monthDay by rememberSaveable { mutableIntStateOf(task.repeatMonthDay.takeIf { it != 0 } ?: anchor.dayOfMonth) }
    val repeat = when (kind) {
        RepeatKind.NONE -> Repeat()
        RepeatKind.DAILY -> Repeat(days = EVERY_DAY)
        RepeatKind.WEEKLY -> Repeat(days = days)
        RepeatKind.MONTHLY -> Repeat(monthDay = monthDay)
    }
    val valid = kind != RepeatKind.WEEKLY || days != 0
    val seriesId = remember { UUID.randomUUID().toString() }
    val result = if (valid) task.withRepeat(repeat, LocalDateTime.now(), seriesId) else task

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("繰り返し") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Segments(RepeatKind.entries.map { it.label }, kind.ordinal) { kind = RepeatKind.entries[it] }
                if (kind == RepeatKind.WEEKLY) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        WEEKDAY_ORDER.forEach { i ->
                            val on = days and (1 shl i) != 0
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).padding(2.dp).clip(CircleShape)
                                    .background(if (on) c.accent else c.background)
                                    .toggleable(value = on, role = Role.Checkbox) { days = days xor (1 shl i) },
                                contentAlignment = Alignment.Center,
                            ) { Text(weekdayName(i), color = if (on) c.onAccent else c.text, fontSize = 13.sp) }
                        }
                    }
                }
                if (kind == RepeatKind.MONTHLY) {
                    Spacer(Modifier.height(12.dp))
                    (1..31).chunked(7).forEach { week ->
                        Row(Modifier.fillMaxWidth()) {
                            week.forEach { day ->
                                val on = day == monthDay
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f).padding(1.dp).clip(CircleShape)
                                        .background(if (on) c.accent else Color.Transparent)
                                        .selectable(selected = on, role = Role.RadioButton) { monthDay = day },
                                    contentAlignment = Alignment.Center,
                                ) { Text("$day", color = if (on) c.onAccent else c.text, fontSize = 13.sp) }
                            }
                            repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                if (kind != RepeatKind.NONE && valid) {
                    Spacer(Modifier.height(12.dp))
                    val ring = result.nextRing(LocalDateTime.now())
                    val next = ring?.let { "${dateLabel(it.toLocalDate(), today)} ${timeLabel(it.toLocalTime())}" }
                        ?: result.dueDate?.let { dateLabel(it, today) }.orEmpty()
                    Text("次回：$next", color = c.textSub, fontSize = 12.sp)
                    if (kind == RepeatKind.MONTHLY && monthDay > 28) {
                        Text("${monthDay}日がない月は、月の末日になります", color = c.textSub, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onDone(result) }) { Text("決定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** 並んだ中から 1 つ選ぶ */
@Composable
internal fun Segments(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalMeowColors.current
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(c.background).padding(3.dp).selectableGroup()) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                // 長い言葉の欄を広くする
                Modifier.weight(label.length + 3f).clip(CircleShape).background(if (on) c.accent else c.background)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(i) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) c.onAccent else c.textSub, fontSize = 12.5.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = LocalMeowColors.current.textSub, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
}

private enum class Missing { NOTIFY, EXACT }

/** 通知を設定して保存したあとに呼ぶ。足りない許可があれば、求めるか知らせる。保存は取り消さない */
@Composable
internal fun rememberPermissionCheck(onClosed: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val reminders = remember(context) { Reminders(context) }
    var missing by rememberSaveable { mutableStateOf<Missing?>(null) }
    fun lack() = when {
        !reminders.canNotify() -> Missing.NOTIFY
        !reminders.canScheduleExactly() -> Missing.EXACT
        else -> null
    }
    // 知らせるものがなければ、すぐに onClosed を呼ぶ
    fun show(what: Missing?) {
        missing = what
        if (what == null) onClosed()
    }
    fun close() {
        missing = null
        onClosed()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { show(lack()) }

    missing?.let { what ->
        AlertDialog(
            onDismissRequest = ::close,
            title = { Text("保存しました") },
            text = {
                Text(
                    if (what == Missing.NOTIFY) {
                        "通知が許可されていないので、このままでは鳴りません。"
                    } else {
                        "時間どおりに知らせるには、端末の設定で「アラームとリマインダー」を許可してください。許可がないと、少し遅れることがあります。"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val intent = if (what == Missing.NOTIFY) {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    } else {
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
                    }
                    runCatching { context.startActivity(intent) }
                    close()
                }) { Text("設定を開く") }
            },
            dismissButton = { TextButton(onClick = ::close) { Text("閉じる") } },
        )
    }

    return {
        if (!reminders.canNotify() && Build.VERSION.SDK_INT >= 33) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            show(lack())
        }
    }
}
