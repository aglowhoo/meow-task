package com.meowtask.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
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
                ChoiceRow("テーマ", ThemeMode.entries.map { it.label }, vm.theme.ordinal) { vm.changeTheme(ThemeMode.entries[it]) }
                Divider()
                ChoiceRow("配色", Palette.entries.map { it.label }, vm.palette.ordinal) { vm.changePalette(Palette.entries[it]) }
                Divider()
                ChoiceRow("開いたときの表示", listOf("すべて", "前回のプロジェクト"), if (vm.startWithLastProject) 1 else 0) {
                    vm.changeStartWithLast(it == 1)
                }
                Divider()
                ChoiceRow("一覧の通知と繰り返し", listOf("印だけ", "文字で出す"), if (vm.reminderAsText) 1 else 0) {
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
            Section("そのほか") {
                ActionRow("ライセンス", "フォントやライブラリのライセンスを表示します") { showLicenses = true }
            }
            Section("バックアップ") {
                ActionRow("バックアップを書き出し", "すべてのタスクを、バックアップ用のファイルにまとめて保存します", onExport)
                Divider()
                ActionRow("バックアップを読み込み", "保存しておいたバックアップからタスクを元に戻します（今のタスクは置き換わります）", onImport)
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
    RowBase(Modifier.clickable(onClick = onClick)) {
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
    val checkPermission = rememberPermissionCheck()
    // 端末の設定で許可して戻ってきたら、知らせを消す
    var canNotify by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        canNotify = Reminders(context).canNotify()
        onPauseOrDispose {}
    }

    SwitchRow("朝のまとめ通知", morning.enabled) {
        vm.changeMorning(morning.copy(enabled = it))
        if (it) checkPermission()
    }
    if (morning.enabled) {
        Divider()
        ActionRow("時刻", timeLabel(morning.time)) { pickingTime = true }
        Divider()
        ChoiceRow("入れるもの", MorningContent.entries.map { it.label }, morning.content.ordinal) {
            vm.changeMorning(morning.copy(content = MorningContent.entries[it]))
        }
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

/** 設定の 1 行。押したときの動きは modifier で渡す */
@Composable
private fun RowBase(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).then(modifier).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun TitleSummary(title: String, summary: String?, modifier: Modifier = Modifier) {
    val c = LocalMeowColors.current
    Column(modifier) {
        Text(title, color = c.text, fontSize = 15.sp)
        if (summary != null) {
            Spacer(Modifier.height(2.dp))
            Text(summary, color = c.textSub, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalMeowColors.current
    RowBase(Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange)) {
        TitleSummary(title, null, Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.onAccent,
                checkedTrackColor = c.accent,
                uncheckedThumbColor = c.textSub,
                uncheckedTrackColor = c.background,
                uncheckedBorderColor = c.textSub,
            ),
        )
    }
}

/** 今の値を名前の下に出し、押すと選ぶ画面が出る行 */
@Composable
private fun ChoiceRow(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalMeowColors.current
    var open by rememberSaveable { mutableStateOf(false) }
    ActionRow(title, options.getOrNull(selected)) { open = true }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column(Modifier.selectableGroup()) {
                    options.forEachIndexed { i, label ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .selectable(selected = i == selected, role = Role.RadioButton) { onSelect(i); open = false }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = i == selected,
                                onClick = { onSelect(i); open = false },
                                modifier = Modifier.clearAndSetSemantics {},
                                colors = RadioButtonDefaults.colors(selectedColor = c.accent, unselectedColor = c.textSub),
                            )
                            Text(label, color = c.text, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun ActionRow(title: String, summary: String?, onClick: () -> Unit) {
    val c = LocalMeowColors.current
    RowBase(Modifier.clickable(onClick = onClick)) {
        TitleSummary(title, summary, Modifier.weight(1f))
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
