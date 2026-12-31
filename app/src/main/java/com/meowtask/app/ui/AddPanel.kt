package com.meowtask.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowtask.app.data.DateCandidate
import com.meowtask.app.data.DateKind
import com.meowtask.app.data.NEW_CHECKLIST
import com.meowtask.app.data.Project
import com.meowtask.app.data.Task
import com.meowtask.app.data.Temperature
import com.meowtask.app.data.dateLabel
import com.meowtask.app.data.dueLabel
import com.meowtask.app.data.readInput
import com.meowtask.app.data.repeatLabel
import com.meowtask.app.data.timeLabel
import com.meowtask.app.data.toTask
import com.meowtask.app.data.toggleCandidate
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** 追加の欄に打っている中身 */
internal class AddState(field: TextFieldValue) {
    var field by mutableStateOf(field)

    /** 選んだ温度感。null は選んでいない（そのうち） */
    var temperature by mutableStateOf<Temperature?>(null)

    /** 押した日付の候補 */
    var chosen by mutableStateOf(emptySet<String>())

    /** ✓ を長押しした。閉じるまで、追加しても開いたままにする */
    var continuous by mutableStateOf(false)

    /** 続けて追加するときに残す、直前に入れたプロジェクト */
    var keptProject by mutableStateOf<String?>(null)

    companion object {
        val Saver: Saver<AddState, Any> = listSaver(
            save = {
                listOf(
                    it.field.text, it.field.selection.start, it.temperature?.name.orEmpty(),
                    ArrayList(it.chosen), it.continuous, it.keptProject.orEmpty(),
                )
            },
            restore = { saved ->
                AddState(TextFieldValue(saved[0] as String, TextRange(saved[1] as Int))).apply {
                    temperature = Temperature.entries.firstOrNull { it.name == saved[2] }
                    chosen = (saved[3] as List<*>).map { it as String }.toSet()
                    continuous = saved[4] as Boolean
                    keptProject = (saved[5] as String).ifEmpty { null }
                }
            },
        )
    }
}

/** initial は、はじめに入れておく文字（共有のタイトル案や、ポップアップの打ちかけ）。末尾から直せるようにする */
@Composable
internal fun rememberAddState(initial: String): AddState = rememberSaveable(saver = AddState.Saver) {
    AddState(TextFieldValue(initial, TextRange(initial.length)))
}

/**
 * 追加の欄。アプリの中の追加欄と、ウィジェットから開くポップアップで使う（仕様書 7.2〜7.4）。
 * onPickProject があるとポップアップの並び（上にプロジェクトと ✕）になる。
 * onAdd の keepOpen は、続けて入力するので閉じないこと
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun AddPanel(
    state: AddState,
    projects: List<Project>,
    baseProjectId: String?,
    temperatureName: (Temperature) -> String,
    onAdd: (task: Task, keepOpen: Boolean) -> Unit,
    onClose: () -> Unit,
    onCreateProject: (String) -> Unit,
    modifier: Modifier = Modifier,
    onPickProject: ((String?) -> Unit)? = null,
    canContinue: Boolean = true,
    note: String = NEW_CHECKLIST,
    onTextChange: (String) -> Unit = {},
) {
    val c = LocalMeowColors.current
    val now = LocalDateTime.now()
    val today = now.toLocalDate()
    fun readNow(text: String, at: LocalDateTime = now) =
        readInput(text, state.chosen, projects, at.toLocalDate(), at.toLocalTime())

    val read = readNow(state.field.text)
    val baseId = state.keptProject ?: baseProjectId
    val project = read.tag.match ?: projects.firstOrNull { it.id == baseId }

    fun change(value: TextFieldValue) {
        val changed = value.text != state.field.text
        state.field = value
        if (!changed) return
        // 打ち直して消えた候補は、押していないことにする
        state.chosen = state.chosen intersect readNow(value.text).candidates.map { it.key }.toSet()
        onTextChange(value.text)
    }

    fun setText(text: String) = change(TextFieldValue(text, TextRange(text.length)))

    fun submit(longPress: Boolean) {
        if (longPress && canContinue) state.continuous = true
        val at = LocalDateTime.now()
        val task = readNow(state.field.text, at).toTask(
            id = UUID.randomUUID().toString(), projectId = baseId, temperature = state.temperature ?: Temperature.SOMEDAY,
            now = at, newSeriesId = UUID.randomUUID().toString(), note = note,
        ) ?: return
        // 続けて入れるときは、プロジェクトは残し、温度感と日付は戻す
        state.keptProject = task.projectId
        state.temperature = null
        setText("")
        onAdd(task, state.continuous)
    }

    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // ほかのアプリの上に開くポップアップは、窓が前に出てからでないとキーボードが出ない
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        if (focused) {
            focus.requestFocus()
            keyboard?.show()
        }
    }

    val field: @Composable (Modifier) -> Unit = { fieldModifier ->
        Box(
            fieldModifier.height(48.dp).clip(CircleShape).background(c.card).padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (state.field.text.isEmpty()) Text("タスクの名前", color = c.textSub, fontSize = 15.sp)
            BasicTextField(
                value = state.field,
                onValueChange = ::change,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 15.sp, fontFamily = GenInterface),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit(longPress = false) }),
                visualTransformation = Highlight(read.highlights, SpanStyle(color = c.accent)),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
    }
    val ok: @Composable () -> Unit = {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(c.accent)
                .combinedClickable(onClick = { submit(longPress = false) }, onLongClick = { submit(longPress = true) })
                .semantics { contentDescription = "追加" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(MeowIcons.Check, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(22.dp))
        }
    }

    Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (onPickProject != null) {
            Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ProjectPicker(projects, project) { id ->
                    // 「#」で指定していたら、外してから切り替える
                    read.tag.matchSpan?.let { span -> setText(state.field.text.removeRange(span).trim()) }
                    state.keptProject = null
                    onPickProject(id)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(MeowIcons.Close, contentDescription = "追加をやめる", tint = c.textSub)
                }
            }
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                field(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                ok()
            }
        } else {
            // アプリの中では、「#」で入り先が変わるときだけ、どこに入るかを出す
            if (project != null && project.id != baseProjectId) {
                ProjectChip(project.name, Modifier.padding(start = 52.dp, bottom = 6.dp))
            }
            Row(Modifier.padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(MeowIcons.Close, contentDescription = "追加をやめる", tint = c.textSub)
                }
                field(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                ok()
            }
        }

        // 高さが足りないとき（横向き）は、入力欄を残して、下を送れるようにする
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            val tag = read.tag
            val typing = tag.typing
            val tagChips = typing != null && (tag.suggestions.isNotEmpty() || tag.newName != null)
            if (tagChips || read.candidates.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (typing != null) {
                        // 打ちかけの「#」以降を、選んだ名前に置き換える
                        fun complete(name: String) = setText(state.field.text.substring(0, typing.first + 1) + name)
                        tag.suggestions.forEach { p -> SmallChip(p.name) { complete(p.name) } }
                        tag.newName?.let { name ->
                            SmallChip("＋「$name」を作る") {
                                onCreateProject(name)
                                complete(name)
                            }
                        }
                    }
                    val repeating = read.chosen.any { it.kind == DateKind.REPEAT }
                    read.candidates.forEach { candidate ->
                        SmallChip(
                            text = candidateLabel(candidate, today, repeating),
                            selected = candidate.key in state.chosen,
                            icon = when (candidate.kind) {
                                DateKind.REMIND -> MeowIcons.Bell
                                DateKind.REPEAT -> MeowIcons.Repeat
                                else -> null
                            },
                        ) { state.chosen = toggleCandidate(state.chosen, candidate, read.candidates) }
                    }
                }
            }

            Row(
                Modifier.padding(top = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(Temperature.LOW, Temperature.MID, Temperature.HIGH).forEach { temperature ->
                    val selected = state.temperature == temperature
                    val color = c.priority(temperature)!!
                    Row(
                        Modifier.widthIn(min = 40.dp).height(32.dp).clip(CircleShape)
                            .background(if (selected) color.copy(alpha = 0.28f).compositeOver(c.card) else c.card)
                            .clickable { state.temperature = temperature.takeUnless { selected } }
                            .semantics { contentDescription = temperatureName(temperature) }
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PriorityMark(temperature)
                        if (selected) {
                            Spacer(Modifier.width(6.dp))
                            Text(temperatureName(temperature), color = c.text, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (read.chosen.isNotEmpty() || tag.match != null) {
                val task = read.toTask("", null, Temperature.SOMEDAY, now, "")
                val later = task?.startDate?.takeIf { it > today }?.let { " ・ ${dateLabel(it, today)} から表示" }.orEmpty()
                Text(
                    "タイトル：${read.title}$later",
                    color = c.textSub, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
        }
    }
}

private fun candidateLabel(candidate: DateCandidate, today: LocalDate, repeating: Boolean): String = when (candidate.kind) {
    // 繰り返しを選んでいるときは、時刻だけを使う
    DateKind.REMIND -> candidate.time!!.let {
        if (repeating) "毎回 ${timeLabel(it)}" else "${dueLabel(candidate.date!!, today)} ${timeLabel(it)}"
    }
    DateKind.REPEAT -> repeatLabel(candidate.repeat!!)!!
    DateKind.START -> "開始 ${dueLabel(candidate.start!!, today)}"
    DateKind.DUE -> "期限 ${dueLabel(candidate.due!!, today)}"
    DateKind.BOTH -> "開始 ${dueLabel(candidate.start!!, today)} ・ 期限 ${dueLabel(candidate.due!!, today)}"
}

/** 読み取れた言葉と「#」に色を付ける */
private data class Highlight(val spans: List<IntRange>, val style: SpanStyle) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val builder = AnnotatedString.Builder(text)
        spans.forEach { if (it.first >= 0 && it.last < text.length) builder.addStyle(style, it.first, it.last + 1) }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
private fun SmallChip(text: String, selected: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    val c = LocalMeowColors.current
    val color = if (selected) c.onAccent else c.text
    Row(
        Modifier.clip(CircleShape)
            .background(if (selected) c.accent else c.background)
            .border(1.dp, if (selected) c.accent else c.textSub.copy(alpha = 0.55f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(end = 4.dp).size(13.dp))
        }
        Text(text, color = color, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ProjectChip(name: String, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    Text(
        name,
        color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(CircleShape).background(c.card).padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

/** ポップアップの左上の、入る先のプロジェクト。「すべて」はどれにも入れない */
@Composable
private fun ProjectPicker(projects: List<Project>, selected: Project?, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ProjectChip("${selected?.name ?: "すべて"} ▾", Modifier.clip(CircleShape).clickable { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (listOf<Project?>(null) + projects).forEach { p ->
                DropdownMenuItem(
                    text = { Text(p?.name ?: "すべて", color = LocalMeowColors.current.let { if (p?.id == selected?.id) it.accent else it.text }) },
                    onClick = {
                        open = false
                        onPick(p?.id)
                    },
                )
            }
        }
    }
}
