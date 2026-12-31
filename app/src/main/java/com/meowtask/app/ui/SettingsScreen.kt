package com.meowtask.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.meowtask.app.data.MorningContent
import com.meowtask.app.data.TEMPERATURE_NAME_MAX
import com.meowtask.app.data.Temperature
import com.meowtask.app.data.timeLabel
import com.meowtask.app.notify.Reminders

/** アプリ設定。テーマと配色、バックアップ、ライセンス */
@Composable
fun SettingsScreen(vm: MainViewModel, onExport: () -> Unit, onImport: () -> Unit) {
    val c = LocalMeowColors.current
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Temperature?>(null) }
    BackHandler { vm.showSettings = false }
    if (showLicenses) {
        LicensesScreen(onClose = { showLicenses = false })
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            // 下の一覧にタップが抜けないようにする
            .clickable(interactionSource = null, indication = null) {}
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ScreenHeader("アプリ設定") { vm.showSettings = false }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Section("表示") {
                PickRow("テーマ", ThemeMode.entries.map { it.label }, vm.theme.ordinal) { vm.changeTheme(ThemeMode.entries[it]) }
                Divider()
                PickRow("配色", Palette.entries.map { it.label }, vm.palette.ordinal) { vm.changePalette(Palette.entries[it]) }
                Divider()
                PickRow("開いたときの表示", listOf("すべて", "前回のプロジェクト"), if (vm.startWithLastProject) 1 else 0) {
                    vm.changeStartWithLast(it == 1)
                }
                Divider()
                PickRow("一覧の通知と繰り返し", listOf("印だけ", "文字で出す"), if (vm.reminderAsText) 1 else 0) {
                    vm.changeReminderAsText(it == 1)
                }
            }
            Section("温度感の名前") {
                // 詳細画面と同じく、そのうちから高いほうへ並べる
                Temperature.entries.asReversed().forEachIndexed { i, t ->
                    if (i > 0) Divider()
                    NameRow(t, vm.nameOf(t)) { editing = t }
                }
            }
            Section("通知") { MorningRows(vm) }
            Section("バックアップ") {
                ActionRow("バックアップを書き出し", "すべてのタスクを、バックアップ用のファイルにまとめて保存します", onExport)
                Divider()
                ActionRow("バックアップを読み込み", "保存しておいたバックアップからタスクを元に戻します（今のタスクは置き換わります）", onImport)
            }
            Section("そのほか") {
                ActionRow("ライセンス", "フォントやライブラリのライセンスを表示します") { showLicenses = true }
            }
            Footer()
        }
    }
    editing?.let { t ->
        NameDialog(
            temperature = t,
            name = vm.nameOf(t),
            onDone = { vm.changeTemperatureName(t, it); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun NameRow(temperature: Temperature, name: String, onClick: () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PriorityMark(temperature)
        Text(name, color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Icon(MeowIcons.Chevron, contentDescription = null, tint = c.textSub, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun NameDialog(temperature: Temperature, name: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var field by rememberSaveable(temperature, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(name, TextRange(name.length)))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("温度感の名前") },
        text = {
            Column {
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    singleLine = true,
                    placeholder = { Text(temperature.label) },
                    supportingText = { Text("${TEMPERATURE_NAME_MAX}文字まで") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onDone(field.text) }),
                )
                TextButton(onClick = { onDone("") }) { Text("元の名前に戻す") }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(field.text) }) { Text("決定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** 朝のまとめ通知の設定 */
@Composable
private fun MorningRows(vm: MainViewModel) {
    val c = LocalMeowColors.current
    val context = LocalContext.current
    val morning = vm.morning
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var pickingContent by rememberSaveable { mutableStateOf(false) }
    val checkPermission = rememberPermissionCheck()
    // 端末の設定で許可して戻ってきたら、知らせを消す
    var canNotify by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        canNotify = Reminders(context).canNotify()
        onPauseOrDispose {}
    }

    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(value = morning.enabled, role = Role.Switch) {
                vm.changeMorning(morning.copy(enabled = it))
                if (it) checkPermission()
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("朝のまとめ通知", color = c.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = morning.enabled, onCheckedChange = null)
    }
    if (morning.enabled) {
        Divider()
        ValueRow("時刻", timeLabel(morning.time)) { pickingTime = true }
        Divider()
        ValueRow("入れるもの", morning.content.label) { pickingContent = true }
        if (!canNotify) {
            Divider()
            Text(
                "通知が許可されていないので、鳴りません", color = c.warning, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().clickable { checkPermission() }.padding(16.dp),
            )
        }
    }

    if (pickingTime) {
        TimeDialog(
            morning.time,
            onDone = { vm.changeMorning(morning.copy(time = it)); pickingTime = false },
            onDismiss = { pickingTime = false },
        )
    }
    if (pickingContent) {
        AlertDialog(
            onDismissRequest = { pickingContent = false },
            title = { Text("入れるもの") },
            text = {
                Column(Modifier.selectableGroup()) {
                    MorningContent.entries.forEach { content ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected = content == morning.content, role = Role.RadioButton) {
                                    vm.changeMorning(morning.copy(content = content))
                                    pickingContent = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = content == morning.content, onClick = null)
                            Text(content.label, color = c.text, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingContent = false }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun ValueRow(title: String, value: String, onClick: () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, color = c.text, fontSize = 15.sp)
        Text(value, color = c.textSub, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Icon(MeowIcons.Chevron, contentDescription = null, tint = c.textSub, modifier = Modifier.size(20.dp))
    }
}

/** 左に戻るボタンのある、画面の見出し */
@Composable
internal fun ScreenHeader(title: String, onBack: () -> Unit) {
    val c = LocalMeowColors.current
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(MeowIcons.Back, contentDescription = "戻る", tint = c.text)
        }
        Text(title, color = c.text, fontSize = 18.sp, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    val c = LocalMeowColors.current
    Text(title, color = c.accent, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card)) {
        content()
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(
        color = LocalMeowColors.current.background,
        thickness = 1.dp,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

/** 並んだ中から 1 回押して選ぶ */
@Composable
private fun PickRow(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalMeowColors.current
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(title, color = c.text, fontSize = 15.sp, modifier = Modifier.padding(start = 2.dp, bottom = 8.dp))
        Segments(options, selected, onSelect)
    }
}

@Composable
private fun ActionRow(title: String, summary: String, onClick: () -> Unit) {
    val c = LocalMeowColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 15.sp)
            Spacer(Modifier.height(2.dp))
            Text(summary, color = c.textSub, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Icon(MeowIcons.Chevron, contentDescription = null, tint = c.textSub, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Footer() {
    val c = LocalMeowColors.current
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(remember(c.accent) { MeowIcons.cat(c.accent) }, contentDescription = null)
        Spacer(Modifier.height(6.dp))
        Text("MEOW TASK", color = c.textSub, fontSize = 12.sp, letterSpacing = 3.sp)
        Text("ver $version", color = c.textSub, fontSize = 11.sp)
    }
}
