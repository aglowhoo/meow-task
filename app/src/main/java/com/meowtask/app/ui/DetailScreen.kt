package com.meowtask.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meowtask.app.data.Project
import com.meowtask.app.data.Status
import com.meowtask.app.data.Task
import com.meowtask.app.data.Temperature
import com.meowtask.app.data.TextEdit
import com.meowtask.app.data.adjustInput
import com.meowtask.app.data.dateLabel
import com.meowtask.app.data.differsOnlyInChecks
import com.meowtask.app.data.isItemSelected
import com.meowtask.app.data.mergeEdit
import com.meowtask.app.data.repeat
import com.meowtask.app.data.settleParents
import com.meowtask.app.data.shiftLevel
import com.meowtask.app.data.snapCursor
import com.meowtask.app.data.toggleCheck
import com.meowtask.app.data.toggleItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 詳細画面の出し入れ。閉じる動きの間も中身を残す */
@Composable
fun DetailHost(vm: MainViewModel, tasks: List<Task>) {
    // 完了画面からは、閉じたタスクも開く
    val closed by vm.closedTasks.collectAsStateWithLifecycle()
    val editing = tasks.firstOrNull { it.id == vm.editingId } ?: closed?.firstOrNull { it.id == vm.editingId }
    val last = remember { arrayOfNulls<Task>(1) }
    if (editing != null) last[0] = editing
    AnimatedVisibility(
        visible = editing != null,
        enter = slideInVertically { it / 8 } + fadeIn(),
        exit = slideOutVertically { it / 8 } + fadeOut(),
    ) {
        last[0]?.let { task -> DetailScreen(vm, task) }
    }
}

/**
 * タスクの詳細と編集。変えるたびに保存する。
 * 入力欄の文字はここで持ち、保存した値を読み直さない（カーソルが飛ばないように）
 */
@Composable
private fun DetailScreen(vm: MainViewModel, opened: Task) {
    val c = LocalMeowColors.current
    val focus = LocalFocusManager.current
    val today = vm.today
    var draft by remember(opened.id) { mutableStateOf(opened) }
    /** タイトルは必須なので、消して空にしている間は前の値を保存する */
    var savedTitle by remember(opened.id) { mutableStateOf(opened.title) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    // カーソルは、はじめから項目の記号の後ろに置く（記号の手前に文字が入らないように）
    var memo by remember(opened.id) { mutableStateOf(snapCursor(TextEdit(opened.note, 0)).toValue()) }
    var memoFocused by remember { mutableStateOf(false) }
    val loadedProjects by vm.projects.collectAsStateWithLifecycle()
    val projects = loadedProjects.orEmpty()

    // 開いている間に通知などから変わった項目を、画面にも取り込む。画面で直した項目はそのまま
    var seen by remember(opened.id) { mutableStateOf(opened) }
    LaunchedEffect(opened) {
        if (opened.id == draft.id && opened != seen) {
            draft = mergeEdit(seen, draft, opened)
            seen = opened
        }
    }
    val checkPermission = rememberPermissionCheck()

    fun change(new: Task) {
        // チェックの切り替えだけでは更新日時を変えない
        val checkOnly = differsOnlyInChecks(draft.note, new.note) && new.copy(note = draft.note) == draft
        val before = draft.copy(title = savedTitle)
        draft = if (checkOnly) new else new.copy(updatedAt = Instant.now())
        if (new.title.isNotBlank()) savedTitle = new.title.trim()
        vm.save(before, draft.copy(title = savedTitle))
    }

    fun setMemo(value: TextFieldValue) {
        memo = value
        if (value.text != draft.note) change(draft.copy(note = value.text))
    }

    fun apply(edit: TextEdit) = setMemo(edit.toValue())

    /** 打ったとき。日本語の変換中は親を動かさず、確定してから子に合わせる */
    fun typeMemo(new: TextFieldValue) {
        val typed = new.toEdit()
        var result = adjustInput(memo.toEdit(), typed)
        if (new.composition == null) result = settleParents(result)
        setMemo(
            when {
                result == typed -> new
                result.text == typed.text -> new.copy(selection = TextRange(result.start, result.end))
                else -> result.toValue()
            },
        )
    }

    /** 打ちかけを確定する。空の行にカーソルがあって待っていた分も、ここで合わせる */
    fun settle() {
        focus.clearFocus()
        apply(settleParents(memo.toEdit(), waitOnBlankLine = false))
    }

    fun close() {
        settle()
        vm.editingId = null
    }

    /** やめる、未完了に戻す */
    fun moveTo(action: (Task) -> Unit) {
        settle()
        action(draft.copy(title = savedTitle))
        vm.editingId = null
    }
    BackHandler { close() }
    // 共有を受け取ったら、書きかけを確定して一覧へ戻る。焦点は追加の欄が取るので、ここでは外さない
    LaunchedEffect(vm.shared) {
        if (vm.shared != null) {
            apply(settleParents(memo.toEdit(), waitOnBlankLine = false))
            vm.editingId = null
        }
    }

    Column(
        Modifier.fillMaxSize().background(c.background)
            // 下の一覧にタップが抜けないようにする
            .clickable(interactionSource = null, indication = null) { focus.clearFocus() }
            .statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { close() }) {
                Icon(MeowIcons.Back, contentDescription = "戻る", tint = c.text)
            }
            Spacer(Modifier.weight(1f))
            if (draft.closedAt == null) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(MeowIcons.More, contentDescription = "メニュー", tint = c.text)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("やめた") },
                            onClick = {
                                menuOpen = false
                                // 繰り返しは、今回だけか、繰り返しもやめるかを選んでから
                                if (draft.repeat.isOn) confirmStop = true else moveTo(vm::cancel)
                            },
                        )
                        DropdownMenuItem(text = { Text("削除") }, onClick = { menuOpen = false; confirmDelete = true })
                    }
                }
            } else {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(MeowIcons.Delete, contentDescription = "削除", tint = c.text)
                }
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (draft.closedAt != null) {
                Box(
                    Modifier.fillMaxWidth().clip(CircleShape).background(c.accent)
                        .clickable { moveTo(vm::reopen) }.padding(13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("未完了に戻す", color = c.onAccent, fontSize = 15.sp)
                }
            }

            Card {
                Field(draft.title, "タイトル", fontSize = 18) { change(draft.copy(title = it.replace("\n", ""))) }
            }

            ProjectPicker(
                projects,
                draft.projectId,
                onPick = { change(draft.copy(projectId = it)) },
                onCreate = { name -> vm.projectFor(name)?.let { change(draft.copy(projectId = it)) } },
            )

            Card("温度感") {
                Chips {
                    // そのうちから高いほうへ並べる
                    Temperature.entries.asReversed().forEach { t ->
                        val selected = draft.temperature == t
                        Chip(
                            vm.nameOf(t),
                            selected = selected,
                            // 4 つが 1 行に並ぶように、左右を少し詰める
                            side = 9.dp,
                            leading = MeowIcons.priority(t)?.let { icon -> { PriorityBadge(icon, t, selected) } },
                        ) { change(draft.copy(temperature = t)) }
                    }
                }
            }

            Card("状態") {
                Chips {
                    Status.entries.forEach { s ->
                        val selected = draft.status == s
                        Chip(
                            s.label,
                            selected = selected,
                            leading = if (s == Status.NOT_STARTED) null else {
                                { StatusMark(s) }
                            },
                        ) { change(draft.copy(status = s)) }
                    }
                }
            }

            Card("開始日") {
                DateChips(
                    value = draft.startDate,
                    today = today,
                    presets = listOf("明日" to 1L, "明後日" to 2L),
                    latest = draft.dueDate,
                ) { change(draft.copy(startDate = it)) }
            }

            Card("期限") {
                DateChips(
                    value = draft.dueDate,
                    today = today,
                    presets = listOf("今日" to 0L, "明日" to 1L),
                    latest = null,
                    // 繰り返しは期限の日を基準にするので、なしにはできない
                    clearable = !draft.repeat.isOn,
                ) { due ->
                    // 開始日は期限より後にできないので、追い越したら開始日を外す
                    val start = draft.startDate?.takeUnless { due != null && it > due }
                    change(draft.copy(dueDate = due, startDate = start))
                }
            }

            Card {
                ReminderRows(draft, today, onChange = { change(it) }, onSet = checkPermission)
            }

            Card("チェックリスト", side = 0.dp) {
                MemoField(
                    value = memo,
                    side = CARD_PADDING,
                    onValueChange = { typeMemo(it) },
                    onToggle = { row -> apply(toggleCheck(memo.toEdit(), row)) },
                    onFocus = { memoFocused = it },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        if (memoFocused && WindowInsets.ime.getBottom(LocalDensity.current) > 0) {
            val edit = memo.toEdit()
            val outdented = remember(edit) { shiftLevel(edit, -1) }
            val indented = remember(edit) { shiftLevel(edit, 1) }
            Box(Modifier.background(c.card)) {
                ChecklistToolbar(
                    isItem = remember(edit) { isItemSelected(edit) },
                    onToggle = { apply(settleParents(toggleItem(memo.toEdit()))) },
                    onOutdent = outdented?.let { { apply(settleParents(it)) } },
                    onIndent = indented?.let { { apply(settleParents(it)) } },
                )
            }
        }
    }

    if (confirmStop) {
        StopRepeatDialog(
            draft.title,
            onOnce = { confirmStop = false; moveTo(vm::cancel) },
            onAll = { confirmStop = false; moveTo(vm::stopRepeat) },
            onDismiss = { confirmStop = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("削除") },
            text = { Text("このタスクを削除しますか？") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(draft.id) }) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("キャンセル") } },
        )
    }
}

/** プロジェクトの付け替え。数が増えても高さが変わらないように、1 行にして押して選ぶ。いちばん下の欄で、新しく作れる */
@Composable
private fun ProjectPicker(projects: List<Project>, id: String?, onPick: (String?) -> Unit, onCreate: (String) -> Unit) {
    val c = LocalMeowColors.current
    val focus = LocalFocusManager.current
    var open by remember { mutableStateOf(false) }
    Card {
        Box {
            Row(
                Modifier.fillMaxWidth().clickable { focus.clearFocus(); open = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("プロジェクト", color = c.textSub, fontSize = 12.sp)
                Text(
                    projects.firstOrNull { it.id == id }?.name ?: "なし",
                    color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                Icon(MeowIcons.Chevron, contentDescription = null, tint = c.textSub, modifier = Modifier.size(20.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("なし") }, onClick = { open = false; onPick(null) })
                projects.forEach { p ->
                    DropdownMenuItem(text = { Text(p.name) }, onClick = { open = false; onPick(p.id) })
                }
                // 閉じると、打ちかけの文字は消える
                var name by remember { mutableStateOf("") }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.replace("\n", "") },
                    singleLine = true,
                    textStyle = TextStyle(color = c.text, fontSize = 14.sp, fontFamily = GenInterface),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { open = false; onCreate(name) }),
                    modifier = Modifier.width(220.dp).padding(horizontal = 12.dp),
                    decorationBox = { field ->
                        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                            if (name.isEmpty()) Text("＋ 新しいプロジェクト", color = c.textSub, fontSize = 14.sp)
                            field()
                        }
                    },
                )
            }
        }
    }
}

private val CARD_PADDING = 14.dp

/** カードの上下の余白。チェックリストが多く見えるように、左右より小さくする */
private val CARD_PADDING_VERTICAL = 10.dp

/** side は左右の余白。中身が自分で余白を持つときは 0 にする */
@Composable
private fun Card(label: String? = null, side: Dp = CARD_PADDING, content: @Composable () -> Unit) {
    val c = LocalMeowColors.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card)
            .padding(horizontal = side, vertical = CARD_PADDING_VERTICAL),
    ) {
        if (label != null) {
            Text(
                label, color = c.textSub, fontSize = 12.sp,
                modifier = Modifier.padding(start = CARD_PADDING - side, bottom = 4.dp),
            )
        }
        content()
    }
}

@Composable
private fun Field(value: String, hint: String, fontSize: Int, onChange: (String) -> Unit) {
    val c = LocalMeowColors.current
    Box(Modifier.fillMaxWidth()) {
        if (value.isEmpty()) Text(hint, color = c.textSub, fontSize = fontSize.sp)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = TextStyle(color = c.text, fontSize = fontSize.sp, lineHeight = (fontSize * 1.55f).sp, fontFamily = GenInterface),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        content()
    }
}

@Composable
internal fun Chip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    side: Dp = 12.dp,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val c = LocalMeowColors.current
    Row(
        Modifier
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .background(if (selected) c.accent else c.background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = side, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        leading?.invoke()
        Text(label, color = if (selected) c.onAccent else c.text, fontSize = 13.sp)
    }
}

/** チップの中の「!」。選んだチップでは、色が地に沈まないように下に丸を敷く。選んでも幅が変わらないように、幅は決めておく */
@Composable
private fun PriorityBadge(icon: ImageVector, temperature: Temperature, selected: Boolean) {
    val c = LocalMeowColors.current
    Box(
        Modifier.width(18.dp).clip(CircleShape).background(if (selected) c.card else Color.Transparent).padding(vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = c.priority(temperature)!!)
    }
}

/** 日付の選び方：よく使う日、日付指定、なし。latest より後の日は選べない */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateChips(
    value: LocalDate?,
    today: LocalDate,
    presets: List<Pair<String, Long>>,
    latest: LocalDate?,
    clearable: Boolean = true,
    onChange: (LocalDate?) -> Unit,
) {
    val focus = LocalFocusManager.current
    var picking by remember { mutableStateOf(false) }
    val pick = { date: LocalDate? ->
        focus.clearFocus()
        onChange(date)
    }
    val custom = value != null && presets.none { today.plusDays(it.second) == value }
    Chips {
        presets.forEach { (label, days) ->
            val date = today.plusDays(days)
            Chip(label, selected = value == date, enabled = latest == null || date <= latest) { pick(date) }
        }
        Chip(if (custom) dateLabel(value!!, today) else "日付指定", selected = custom) {
            focus.clearFocus()
            picking = true
        }
        Chip("なし", selected = value == null, enabled = clearable) { pick(null) }
    }

    if (picking) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (value ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = remember(latest) {
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = latest == null || utcDate(utcTimeMillis) <= latest
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(utcDate(it)) }
                    picking = false
                }) { Text("決定") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("キャンセル") } },
        ) {
            DatePicker(state)
        }
    }
}

/** 日付選びの部品は、日付を UTC の 0 時の時刻で受け渡しする */
internal fun utcDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
