package com.meowtask.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meowtask.app.data.PROJECT_NAME_MAX
import com.meowtask.app.data.Project
import com.meowtask.app.data.Task
import com.meowtask.app.data.cleanProjectName

/** サイドメニューの中身。プロジェクトを選ぶ、足す、名前を変える、消す。tasks は未完了の全部 */
@Composable
fun ProjectDrawer(
    vm: MainViewModel,
    projects: List<Project>,
    tasks: List<Task>,
    onSelect: (String?) -> Unit,
) {
    val c = LocalMeowColors.current
    val closed by vm.closedTasks.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = projects.firstOrNull { it.id == vm.projectId }?.id
    val counts = remember(tasks) { tasks.groupingBy { it.projectId }.eachCount() }

    ModalDrawerSheet(Modifier.width(300.dp), drawerContainerColor = c.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                "MEOW TASK", color = c.textSub, fontSize = 13.sp, letterSpacing = 3.sp,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp),
            )
            ProjectRow("すべて", tasks.size, selected == null) { onSelect(null) }
            Rule()
            projects.forEach { p ->
                ProjectRow(
                    p.name, counts[p.id] ?: 0, p.id == selected,
                    onRename = { renaming = p.id },
                    onDelete = { deleting = p.id },
                ) { onSelect(p.id) }
            }
            if (projects.isNotEmpty()) Rule()
            NavigationDrawerItem(
                label = { Text("プロジェクトを追加", fontSize = 14.sp) },
                icon = { Icon(MeowIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp)) },
                selected = false,
                onClick = { creating = true },
                colors = drawerColors(),
            )
        }
    }

    if (creating) {
        ProjectNameDialog("プロジェクトを追加", "", onDone = {
            creating = false
            vm.addProject(it)
            onSelect(vm.projectId)
        }, onDismiss = { creating = false })
    }
    projects.firstOrNull { it.id == renaming }?.let { p ->
        ProjectNameDialog("名前を変更", p.name, onDone = {
            renaming = null
            vm.renameProject(p, it)
        }, onDismiss = { renaming = null })
    }
    projects.firstOrNull { it.id == deleting }?.let { p ->
        val count = tasks.count { it.projectId == p.id } + closed.orEmpty().count { it.projectId == p.id }
        DeleteProjectDialog(p.name, count, onDelete = { withTasks ->
            deleting = null
            vm.deleteProject(p.id, withTasks)
        }, onDismiss = { deleting = null })
    }
}

@Composable
private fun drawerColors(): androidx.compose.material3.NavigationDrawerItemColors {
    val c = LocalMeowColors.current
    return NavigationDrawerItemDefaults.colors(
        selectedContainerColor = c.accent.copy(alpha = 0.18f).compositeOver(c.card),
        unselectedContainerColor = Color.Transparent,
        selectedTextColor = c.text,
        unselectedTextColor = c.text,
        selectedIconColor = c.text,
        unselectedIconColor = c.text,
        selectedBadgeColor = c.textSub,
        unselectedBadgeColor = c.textSub,
    )
}

/** 1 行。右に件数と「⋮」。「⋮」のない行も同じ幅を空けて、件数を縦にそろえる */
@Composable
private fun ProjectRow(
    name: String,
    count: Int,
    selected: Boolean,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val c = LocalMeowColors.current
    var menuOpen by remember { mutableStateOf(false) }
    NavigationDrawerItem(
        label = { Text(name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        selected = selected,
        onClick = onClick,
        colors = drawerColors(),
        badge = {
            // 部品の右の余白が広いので、「⋮」を端へ寄せる
            Row(Modifier.offset(x = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(count.toString(), fontSize = 12.sp)
                if (onRename == null || onDelete == null) {
                    Spacer(Modifier.width(48.dp))
                } else {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(MeowIcons.More, contentDescription = "$name のメニュー", tint = c.textSub)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("名前を変更") }, onClick = { menuOpen = false; onRename() })
                            DropdownMenuItem(text = { Text("削除") }, onClick = { menuOpen = false; onDelete() })
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun Rule() {
    HorizontalDivider(color = LocalMeowColors.current.background, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
}

@Composable
private fun ProjectNameDialog(title: String, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    val focus = remember { FocusRequester() }
    val valid = cleanProjectName(field.text).isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                placeholder = { Text("プロジェクトの名前") },
                supportingText = { Text("${PROJECT_NAME_MAX}文字まで") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) onDone(field.text) }),
                modifier = Modifier.focusRequester(focus),
            )
            // 窓の中に置いてから焦点を当てる
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = { TextButton(onClick = { onDone(field.text) }, enabled = valid) { Text("決定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** 中にタスクがあれば、残すか一緒に消すかを、そのつど選ぶ */
@Composable
private fun DeleteProjectDialog(name: String, count: Int, onDelete: (withTasks: Boolean) -> Unit, onDismiss: () -> Unit) {
    val c = LocalMeowColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("削除") },
        text = {
            Text(
                "「${name}」を削除しますか？" +
                    if (count == 0) "" else "\n中のタスク（${count}件、完了したものを含む）はどうしますか？",
            )
        },
        confirmButton = {
            if (count == 0) {
                TextButton(onClick = { onDelete(false) }) { Text("削除") }
            } else {
                Row {
                    TextButton(onClick = { onDelete(false) }) { Text("タスクは残す") }
                    TextButton(onClick = { onDelete(true) }) { Text("タスクも削除", color = c.warning) }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}
