package com.meowtask.app.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meowtask.app.data.DueGroup
import com.meowtask.app.data.NEW_CHECKLIST
import com.meowtask.app.data.Status
import com.meowtask.app.data.Task
import com.meowtask.app.data.Temperature
import com.meowtask.app.data.ViewMode
import com.meowtask.app.data.canDrop
import com.meowtask.app.data.dateLabel
import com.meowtask.app.data.dropDue
import com.meowtask.app.data.dropGroups
import com.meowtask.app.data.dueLabel
import com.meowtask.app.data.groupKeyOf
import com.meowtask.app.data.groupTasks
import com.meowtask.app.data.inProject
import com.meowtask.app.data.isNotStarted
import com.meowtask.app.data.matches
import com.meowtask.app.data.movedToDue
import com.meowtask.app.data.movedToTemperature
import com.meowtask.app.data.reminderLabel
import com.meowtask.app.data.repeat
import com.meowtask.app.data.repeatLabel
import com.meowtask.app.data.timeLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val BACKUP_DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
private val BACKUP_TIME = DateTimeFormatter.ofPattern("HH:mm")

/** 一覧の 1 行 */
private sealed interface Entry {
    val key: String

    data class Header(val group: String, val label: String, val count: Int, val open: Boolean) : Entry {
        override val key get() = "header:$group"
    }

    data class Item(val task: Task) : Entry {
        override val key get() = task.id
    }

    data class NotStarted(val count: Int) : Entry {
        override val key get() = "not_started"
    }
}

@Composable
fun MeowApp(vm: MainViewModel) {
    val c = LocalMeowColors.current
    val loaded by vm.tasks.collectAsStateWithLifecycle()
    val tasks = loaded.orEmpty()
    var adding by rememberSaveable { mutableStateOf(false) }
    val loadedProjects by vm.projects.collectAsStateWithLifecycle()
    val projects = loadedProjects.orEmpty()
    // 消したあとなど、一覧にない id は「すべて」と同じ
    val selected = projects.firstOrNull { it.id == vm.projectId }
    val drawer = rememberSideDrawerState()

    // バックアップの書き出し・読み込み（保存先は Android の画面で選ぶ）
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let(vm::exportBackup) }
    // 保存先によっては JSON の型が付かないので、どのファイルも選べるようにして中身で判定する
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(vm::openBackup) }

    LifecycleResumeEffect(Unit) {
        vm.refreshToday()
        onPauseOrDispose {}
    }

    val query = vm.query
    val today = vm.today
    val scoped = remember(tasks, selected?.id) { tasks.inProject(selected?.id) }
    // 検索は、選んでいるプロジェクトに関係なく全部から探し、開始前のタスクも出す
    val visible = remember(tasks, scoped, query, today, vm.showNotStarted) {
        when {
            query != null -> tasks.filter { query.isBlank() || it.matches(query.trim()) }
            vm.showNotStarted -> scoped
            else -> scoped.filterNot { it.isNotStarted(today) }
        }
    }
    val notStartedCount = remember(scoped, today) { scoped.count { it.isNotStarted(today) } }
    // 「すべて」と検索では、行にプロジェクト名を出す
    val projectNames = if (selected != null && query == null) emptyMap() else projects.associate { it.id to it.name }
    // 長押しで持ち上げている行。切り替えたら、いちばん上から見せる
    val list = key(selected?.id) { rememberLazyListState() }
    val gap = with(LocalDensity.current) { 8.dp.toPx() }
    val drag = remember(list, gap) { TaskDragState(list, gap) }
    val lifted = drag.task
    val entries = buildList {
        // ドラッグ中は落とし先になるので、タスクのない区切りも出す
        val groups = if (lifted != null) {
            dropGroups(visible, vm.mode, today, vm::nameOf)
        } else {
            groupTasks(visible, vm.mode, today, vm::nameOf)
        }
        for (group in groups) {
            // 検索中は、折りたたんだ見出しの中も見せる
            val open = query != null || group.key !in vm.collapsed
            add(Entry.Header(group.key, group.label, group.tasks.size, open))
            if (open) group.tasks.forEach { add(Entry.Item(it)) }
        }
        if (query == null && notStartedCount > 0) add(Entry.NotStarted(notStartedCount))
    }

    // 行の key から、区切りとタスクを引けるようにする
    var headerGroup = ""
    val groupOfKey = HashMap<Any, String>()
    val rows = HashMap<Any, Task>()
    entries.forEach { entry ->
        when (entry) {
            is Entry.Header -> {
                headerGroup = entry.group
                groupOfKey[entry.key] = headerGroup
            }
            is Entry.Item -> {
                groupOfKey[entry.key] = headerGroup
                rows[entry.key] = entry.task
            }
            is Entry.NotStarted -> {}
        }
    }
    SideEffect {
        drag.groupOf = groupOfKey
        drag.rows = rows
        // 持ち上げている間に通知などから完了や削除をされたら、取りやめる
        if (drag.task?.let { it.id !in rows } == true) drag.clear()
    }
    // いちばん上を見ているときは、上に区切りが増えても（ドラッグ中や、移したあと）画面の外に隠れないようにする
    val shownFirst = remember(list) { arrayOfNulls<Any>(1) }
    SideEffect {
        val first = entries.firstOrNull()?.key
        if (shownFirst[0] != first) {
            shownFirst[0] = first
            if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) list.requestScrollToItem(0)
        }
    }
    LaunchedEffect(vm.mode) { drag.clear() }
    DragAutoScroll(drag)

    val view = LocalView.current
    val target = drag.target
    LaunchedEffect(target) {
        if (target != null) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    // 指の下の区切り。落とせない区切りは光らせない
    val hovered = (target as? DropTarget.Group)?.key?.takeIf {
        lifted != null && (vm.mode == ViewMode.PRIORITY || canDrop(lifted, DueGroup.valueOf(it)))
    }
    // 繰り返しを「やめた」に落としたときと、「それ以降」に落としたときは、選んでもらってから
    var stopping by remember { mutableStateOf<Task?>(null) }
    var picking by remember { mutableStateOf<Task?>(null) }
    fun moveDue(task: Task, due: LocalDate?) {
        val message = if (due == null) "期限をなしにしました" else "期限を ${dateLabel(due, today)} にしました"
        vm.move(task, task.movedToDue(due, Instant.now()), message)
    }
    fun moveToGroup(task: Task, group: String) {
        if (group == groupKeyOf(task, vm.mode, today)) return
        if (vm.mode == ViewMode.PRIORITY) {
            val temperature = Temperature.valueOf(group)
            vm.move(task, task.movedToTemperature(temperature, Instant.now()), "「${vm.nameOf(temperature)}」に移動しました")
            return
        }
        val dueGroup = DueGroup.valueOf(group)
        if (!canDrop(task, dueGroup)) return
        if (dueGroup == DueGroup.LATER) picking = task else moveDue(task, dropDue(dueGroup, today))
    }
    fun stop(task: Task) {
        if (task.repeat.isOn) stopping = task else vm.cancel(task)
    }
    // 読み上げの操作メニューからも、移動と「やめた」ができるようにする
    fun moveActions(task: Task): List<CustomAccessibilityAction> {
        val own = groupKeyOf(task, vm.mode, today)
        val destinations = if (vm.mode == ViewMode.PRIORITY) {
            Temperature.entries.map { it.name to vm.nameOf(it) }
        } else {
            DueGroup.entries.filter { canDrop(task, it) }.map { it.name to it.label }
        }
        return destinations.filter { it.first != own }.map { (group, label) ->
            CustomAccessibilityAction("「$label」に移動") { moveToGroup(task, group); true }
        } + CustomAccessibilityAction("やめた") { stop(task); true }
    }
    // 見出しの右に出す、落としたときの結果（期限順だけ）
    fun headerNote(group: String): String? {
        if (lifted == null || vm.mode != ViewMode.DUE || group == groupKeyOf(lifted, vm.mode, today)) return null
        val dueGroup = DueGroup.valueOf(group)
        return when {
            !canDrop(lifted, dueGroup) -> "落とせません"
            group != hovered -> null
            dueGroup == DueGroup.LATER -> "→ 日付を選ぶ"
            else -> dropDue(dueGroup, today)?.let { "→ ${dateLabel(it, today)}" } ?: "→ 期限なし"
        }
    }

    // 期限順の行で「!」が縦にそろうように、期限の欄は、出ている中でいちばん長い日付の幅にする
    val measurer = rememberTextMeasurer()
    val dueStyle = LocalTextStyle.current.merge(TextStyle(fontSize = 12.sp))
    val density = LocalDensity.current
    val dueWidth = remember(visible, today, dueStyle, density) {
        val widest = visible.mapNotNull { it.dueDate }.maxOfOrNull {
            measurer.measure(dueLabel(it, today), dueStyle, maxLines = 1).size.width
        }
        with(density) { widest?.toDp()?.plus(1.dp) ?: 0.dp }
    }

    BackHandler(enabled = query != null) { vm.query = null }
    val shared = vm.shared
    val checkPermission = rememberPermissionCheck()
    val closeAdd = {
        adding = false
        vm.shared = null
    }
    // 共有が来たら、打ちかけの追加の欄は、受け取った内容に入れ替える
    LaunchedEffect(shared) {
        if (shared != null) {
            adding = false
            drawer.close()
        }
    }
    BackHandler(enabled = adding || shared != null) { closeAdd() }

    BackHandler(enabled = drawer.isOpen) { drawer.close() }
    BackHandler(enabled = lifted != null) { drag.clear() }

    // メニューは左端から右へ引いたときだけ開く。上に別の画面があるときや入力中は開かない
    val swipeable by rememberUpdatedState(
        query == null && !adding && shared == null && drag.task == null &&
            !vm.showClosed && !vm.showSettings && vm.editingId == null,
    )
    val edge = rememberEdgeSwipeWidth()

    Box(Modifier.fillMaxSize().background(c.background)) {
        SideDrawer(
            state = drawer,
            drawerWidth = 300.dp,
            drawerContent = {
                ProjectDrawer(vm, projects, tasks) { id ->
                    vm.selectProject(id)
                    drawer.close()
                }
            },
        ) {
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .edgeSwipeDrawer(edge, drawer, blocked = { !swipeable })
                // 横に払った動きはここで受け取る。受け取らないと、指を離した所のタスクやボタンが押される
                .draggable(rememberDraggableState {}, Orientation.Horizontal)
                .statusBarsPadding().navigationBarsPadding().imePadding(),
        ) {
        // 横向きでキーボードを出すと高さが足りないので、追加の間は上の2つを隠して入力欄を残す
        val cramped = (adding || shared != null) && maxHeight < 320.dp
        Column(Modifier.fillMaxSize()) {
            if (!cramped) {
                if (query == null) {
                    TopBar(
                        project = selected?.name,
                        onSearch = { closeAdd(); vm.query = "" },
                        onClosed = { closeAdd(); vm.showClosed = true },
                        onSettings = { closeAdd(); vm.showSettings = true },
                    )
                } else {
                    SearchBar(query, onQuery = { vm.query = it }, onClose = { vm.query = null })
                }
                ModeSwitch(vm.mode, vm::changeMode)
            }
            // 持ち上げた行が下の段より手前に出るように、zIndex を上げる
            Box(
                Modifier.weight(1f).fillMaxWidth().zIndex(1f)
                    .onSizeChanged { drag.height = it.height }
                    .then(
                        if (query == null && !adding && shared == null) {
                            Modifier.dragTasks(
                                drag,
                                onLift = {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    vm.undo = null
                                },
                                onDrop = { task, to ->
                                    when (to) {
                                        is DropTarget.Group -> moveToGroup(task, to.key)
                                        DropTarget.Cancel -> stop(task)
                                    }
                                },
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (loaded != null && loadedProjects != null && visible.isEmpty() && (query != null || notStartedCount == 0)) {
                    EmptyState(searching = query != null)
                } else key(selected?.id) {
                    LazyColumn(
                        state = list,
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 72.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize().dropHighlight(drag, hovered, c.accent),
                    ) {
                        items(entries, key = { it.key }) { entry ->
                            val modifier = Modifier.animateItem()
                            when (entry) {
                                is Entry.Header -> GroupHeader(
                                    entry,
                                    onClick = { vm.toggleGroup(entry.group) },
                                    modifier,
                                    note = headerNote(entry.group),
                                )
                                is Entry.Item -> TaskCard(
                                    task = entry.task,
                                    today = today,
                                    onOpen = { closeAdd(); vm.editingId = entry.task.id },
                                    onComplete = { vm.complete(entry.task) },
                                    // 優先順では見出しに「!」が出るので、行には期限順のときだけ出す
                                    showPriority = vm.mode == ViewMode.DUE,
                                    dueWidth = dueWidth,
                                    projectName = projectNames[entry.task.projectId],
                                    reminderAsText = vm.reminderAsText,
                                    modifier = modifier
                                        .alpha(if (entry.task.id == lifted?.id) 0.35f else 1f)
                                        .semantics { customActions = moveActions(entry.task) },
                                )
                                is Entry.NotStarted -> NotStartedToggle(
                                    count = entry.count,
                                    shown = vm.showNotStarted,
                                    onClick = { vm.showNotStarted = !vm.showNotStarted },
                                    modifier,
                                )
                            }
                        }
                    }
                }
                // 持ち上げた行は、指に合わせて動かす。落とし先の見出しと日付が隠れないように、指より上に出す
                lifted?.let { task ->
                    TaskCard(
                        task = task,
                        today = today,
                        onOpen = {},
                        onComplete = {},
                        showPriority = vm.mode == ViewMode.DUE,
                        dueWidth = dueWidth,
                        projectName = projectNames[task.projectId],
                        reminderAsText = vm.reminderAsText,
                        modifier = Modifier
                            .offset { IntOffset(0, (drag.finger.y - drag.rowHeight - 12.dp.toPx()).roundToInt()) }
                            .padding(horizontal = 24.dp)
                            .graphicsLayer {
                                rotationZ = -2f
                                shadowElevation = 8.dp.toPx()
                                shape = RoundedCornerShape(14.dp)
                            },
                    )
                }
                UndoPill(vm.undo, onUndo = vm::undoLast, onTimeout = { vm.undo = null }, Modifier.align(Alignment.BottomCenter))
            }
            if (query == null) {
                if (adding || shared != null) {
                    // 中身のない共有では、打ちかけの文字を残す
                    key(shared?.takeUnless { it.isEmpty }) {
                        AddPanel(
                            state = rememberAddState(shared?.title.orEmpty()),
                            projects = projects,
                            // 起動直後でまだ読み込んでいないときは、覚えていた id を信じる
                            baseProjectId = if (loadedProjects == null) vm.projectId else selected?.id,
                            temperatureName = vm::nameOf,
                            onAdd = { task, keepOpen ->
                                if (shared != null) vm.addShared(task) else vm.add(task)
                                if (!keepOpen) closeAdd()
                                if (task.remindAt != null || task.repeatTime != null) checkPermission()
                            },
                            onClose = closeAdd,
                            onCreateProject = vm::createProject,
                            // 共有は 1 件を足して詳細を開くので、続けて入力はしない
                            canContinue = shared == null,
                            note = shared?.note ?: NEW_CHECKLIST,
                        )
                    }
                } else if (lifted != null) {
                    CancelDropBar(hovered = target == DropTarget.Cancel)
                } else {
                    // メニューは左下に置く（左上だとアプリ名が隠れる）
                    Row(
                        Modifier.padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { drawer.open() }) {
                            Icon(MeowIcons.Menu, contentDescription = "プロジェクト", tint = c.text)
                        }
                        Spacer(Modifier.width(4.dp))
                        AddButton(onClick = { adding = true }, Modifier.weight(1f))
                    }
                }
            }
        }
        }
        }

        SlideScreen(vm.showClosed) { ClosedScreen(vm) }
        SlideScreen(vm.showSettings) {
            SettingsScreen(
                vm,
                onExport = { exportLauncher.launch("MeowTaskBackup_${LocalDate.now().format(BACKUP_DATE)}.json") },
                onImport = { importLauncher.launch(arrayOf("*/*")) },
            )
        }

        DetailHost(vm, tasks)

        MessagePill(
            vm.message,
            onTimeout = { vm.message = null },
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
        )
    }

    stopping?.let { task ->
        StopRepeatDialog(
            task.title,
            onOnce = { stopping = null; vm.cancel(task) },
            onAll = { stopping = null; vm.stopRepeat(task) },
            onDismiss = { stopping = null },
        )
    }
    picking?.let { task ->
        LaterDateDialog(today, onPick = { picking = null; moveDue(task, it) }, onDismiss = { picking = null })
    }

    vm.pendingImport?.let { ImportDialog(it, today, onConfirm = vm::restore, onDismiss = { vm.pendingImport = null }) }
}

/** 一覧の上に、右から出し入れする画面 */
@Composable
private fun SlideScreen(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally { it } + fadeIn(),
        exit = slideOutHorizontally { it } + fadeOut(),
    ) { content() }
}

@Composable
private fun ImportDialog(pending: PendingImport, today: LocalDate, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val exported = pending.backup.exportedAt.atZone(ZoneId.systemDefault())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("バックアップから復元") },
        text = {
            Text(
                "「${pending.fileName}」から復元します。\n" +
                    "書き出し：${dateLabel(exported.toLocalDate(), today)} ${exported.format(BACKUP_TIME)}・${pending.backup.tasks.size} 件\n" +
                    "今のタスク（${pending.currentCount} 件）はすべて置き換えられ、元に戻せません。",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("復元") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** 書き出しや読み込みの結果を、少しの間出す */
@Composable
private fun MessagePill(message: String?, onTimeout: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    LaunchedEffect(message) {
        if (message != null) {
            delay(3000)
            onTimeout()
        }
    }
    // 消える動きの間も文字を残す
    val last = remember { arrayOf("") }
    if (message != null) last[0] = message
    AnimatedVisibility(visible = message != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Text(
            last[0],
            color = c.background,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp).clip(CircleShape).background(c.text.copy(alpha = 0.9f))
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun TopBar(project: String?, onSearch: () -> Unit, onClosed: () -> Unit, onSettings: () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            project ?: "MEOW TASK",
            color = c.text,
            fontSize = 15.sp,
            letterSpacing = if (project == null) 3.sp else 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onSearch) {
            Icon(MeowIcons.Search, contentDescription = "検索", tint = c.text)
        }
        IconButton(onClick = onClosed) {
            Icon(MeowIcons.Done, contentDescription = "完了したタスク", tint = c.text)
        }
        IconButton(onClick = onSettings) {
            Icon(MeowIcons.Settings, contentDescription = "設定", tint = c.text)
        }
    }
}

/** 検索中の上部バー。入力するとすぐ一覧が絞り込まれる */
@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val c = LocalMeowColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(MeowIcons.Back, contentDescription = "検索を閉じる", tint = c.text)
        }
        Box(
            Modifier.weight(1f).height(42.dp).clip(CircleShape).background(c.card).padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) Text("タスクを検索", color = c.textSub, fontSize = 15.sp)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 15.sp, fontFamily = GenInterface),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQuery("") }) {
                Icon(MeowIcons.Close, contentDescription = "検索語を消す", tint = c.textSub)
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
private fun ModeSwitch(mode: ViewMode, onChange: (ViewMode) -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.padding(start = 14.dp, bottom = 4.dp).clip(CircleShape).background(c.card).padding(3.dp),
    ) {
        ViewMode.entries.forEach { m ->
            val selected = m == mode
            Text(
                m.label,
                color = if (selected) c.onAccent else c.textSub,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) c.accent else c.card)
                    .clickable { onChange(m) }
                    .padding(horizontal = 18.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun GroupHeader(header: Entry.Header, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null) {
    val c = LocalMeowColors.current
    val refused = note == "落とせません"
    val turn by animateFloatAsState(if (header.open) 90f else 0f, label = "chevron")
    Row(
        modifier.alpha(if (refused) 0.45f else 1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(start = 6.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val urgent = header.group == DueGroup.OVERDUE.name
        Temperature.entries.firstOrNull { it.name == header.group }?.let { temperature ->
            // そのうちも欄を空けて、見出しの名前の頭をそろえる
            PriorityMark(temperature)
            Spacer(Modifier.width(6.dp))
        }
        Text(header.label, color = if (urgent) c.accent else c.textSub, fontSize = 13.sp)
        Spacer(Modifier.width(8.dp))
        Text(header.count.toString(), color = c.textSub, fontSize = 13.sp)
        Icon(
            MeowIcons.Chevron,
            contentDescription = if (header.open) "閉じる" else "開く",
            tint = c.textSub,
            modifier = Modifier.padding(start = 2.dp).size(18.dp).rotate(turn),
        )
        if (note != null) {
            Spacer(Modifier.weight(1f))
            Text(note, color = c.accent, fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
        }
    }
}

/** 一覧の行の、通知と繰り返しの印 */
@Composable
private fun RowMark(icon: ImageVector, description: String) {
    Spacer(Modifier.width(6.dp))
    Icon(icon, contentDescription = description, tint = LocalMeowColors.current.textSub, modifier = Modifier.size(13.dp))
}

/** 一覧のタイトルの下に出す、通知の時刻と繰り返し */
@Composable
private fun ReminderText(task: Task, today: LocalDate) {
    val c = LocalMeowColors.current
    val repeat = repeatLabel(task.repeat)
    val text = if (repeat != null) {
        listOfNotNull(repeat, task.repeatTime?.let(::timeLabel)).joinToString(" ")
    } else {
        reminderLabel(task, today) ?: return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (repeat != null) MeowIcons.Repeat else MeowIcons.Bell,
            contentDescription = if (repeat != null) "繰り返し" else "通知",
            tint = c.accent, modifier = Modifier.padding(end = 3.dp).size(11.dp),
        )
        Text(text, color = c.accent, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TaskCard(
    task: Task,
    today: LocalDate,
    onOpen: () -> Unit,
    onComplete: () -> Unit,
    showPriority: Boolean,
    dueWidth: Dp,
    projectName: String?,
    reminderAsText: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = LocalMeowColors.current
    val weak = task.status.waiting || task.isNotStarted(today)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.cardOf(task.temperature))
            .clickable(onClick = onOpen)
            .heightIn(min = 54.dp)
            .padding(end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 丸を押すと完了。押しやすいように、周りの余白も受ける
        Box(
            Modifier.size(48.dp, 54.dp).clickable(onClick = onComplete).semantics { contentDescription = "完了にする" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(22.dp).border(1.6.dp, c.accent.copy(alpha = if (weak) 0.45f else 1f), CircleShape))
        }
        // 弱く見せるのは印とタイトルだけ。開始日や期限は読めるようにしておく
        val faded = Modifier.alpha(if (weak) 0.55f else 1f)
        if (task.status != Status.NOT_STARTED) {
            StatusMark(task.status, modifier = faded)
            Spacer(Modifier.width(6.dp))
        }
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(
                task.title, color = c.text, fontSize = 15.sp, lineHeight = 22.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = faded,
            )
            val start = task.startDate?.takeIf { task.isNotStarted(today) }?.let { "開始 ${dateLabel(it, today)}" }
            // 開始日が切れないように、名前を後ろにする
            val sub = listOfNotNull(start, projectName).joinToString(" ・ ")
            if (sub.isNotEmpty()) {
                Text(sub, color = c.textSub, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (reminderAsText) ReminderText(task, today)
        }
        if (!reminderAsText) {
            if (task.repeat.isOn) RowMark(MeowIcons.Repeat, "繰り返し")
            if (task.remindAt != null || task.repeatTime != null) RowMark(MeowIcons.Bell, "通知")
        }
        // 「!」は期限のすぐ左。本数や日付の長さが違っても縦にそろうように、両方の欄の幅を決める
        if (showPriority) {
            Spacer(Modifier.width(8.dp))
            PriorityMark(task.temperature)
        }
        val due = task.dueDate
        // 期限順では、期限のない行も欄を空けておく
        if (due != null || (showPriority && dueWidth > 0.dp)) {
            Spacer(Modifier.width(8.dp))
            Text(
                due?.let { dueLabel(it, today) }.orEmpty(),
                color = if (due != null && due < today) c.warning else c.textSub,
                fontSize = 12.sp,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = if (showPriority) Modifier.width(dueWidth) else Modifier,
            )
        }
    }
}

/** 温度感の「!」。本数が違ってもそろって見えるように、決まった幅の中央に置く。そのうちは空けるだけ */
@Composable
internal fun PriorityMark(temperature: Temperature) {
    val c = LocalMeowColors.current
    Box(Modifier.width(14.dp), contentAlignment = Alignment.Center) {
        MeowIcons.priority(temperature)?.let { Icon(it, contentDescription = null, tint = c.priority(temperature)!!) }
    }
}

@Composable
private fun NotStartedToggle(count: Int, shown: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    Box(modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
        Text(
            if (shown) "開始前のタスクを隠す" else "開始前のタスクを表示（${count}件）",
            color = c.textSub,
            fontSize = 13.sp,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun EmptyState(searching: Boolean) {
    val c = LocalMeowColors.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (searching) "一致するタスクがみつかりません" else "タスクはありません", color = c.text, fontSize = 17.sp)
        if (!searching) {
            Spacer(Modifier.height(8.dp))
            Text("下のボタンから追加できます", color = c.textSub, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/** 完了、やめた、未完了に戻した直後に出る「元に戻す」 */
@Composable
internal fun UndoPill(undo: Undo?, onUndo: () -> Unit, onTimeout: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(4000)
            onTimeout()
        }
    }
    // 消える動きの間も文字を残す
    val last = remember { arrayOf("") }
    if (undo != null) last[0] = undo.message
    AnimatedVisibility(visible = undo != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier.padding(bottom = 8.dp)) {
        Row(
            Modifier.clip(CircleShape).background(c.text.copy(alpha = 0.9f)).padding(start = 18.dp).animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(last[0], color = c.background, fontSize = 13.sp)
            Text(
                "元に戻す",
                color = c.background,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 8.dp).clip(CircleShape).background(c.accent)
                    .clickable(onClick = onUndo).padding(horizontal = 16.dp, vertical = 11.dp),
            )
        }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    Row(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(c.accent)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MeowIcons.Add, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text("タスクを入力する₍^. .^₎∫", color = c.onAccent, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
