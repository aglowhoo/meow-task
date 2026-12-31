package com.meowtask.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowtask.app.data.TextEdit
import com.meowtask.app.data.findCheckItems

private const val FONT_SIZE = 16

/** 行の高さ（sp）。箱を指で押せる高さにする */
private const val LINE_HEIGHT = 40

fun TextFieldValue.toEdit() = TextEdit(text, selection.start, selection.end)

fun TextEdit.toValue() = TextFieldValue(text, TextRange(start, end))

/** 内側の部品が出す「ここが見えるように動かして」を止める。外側（cursorView）から出すものは止めない */
private data object IgnoreBringIntoView : ModifierNodeElement<IgnoreBringIntoViewNode>() {
    override fun create() = IgnoreBringIntoViewNode()
    override fun update(node: IgnoreBringIntoViewNode) = Unit
}

private class IgnoreBringIntoViewNode : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) = Unit
}

/**
 * チェックリストの入力欄。「- [ ] 」の行はチェックボックスに見せて、押したら onToggle を呼ぶ。
 * 左右の余白（side）も欄の一部にして、箱の少し左を押しても切り替わるようにする。
 * カーソルの追いかけ方と、タップの受け方は Meow Note の編集画面と同じ
 */
@Composable
fun MemoField(
    value: TextFieldValue,
    side: Dp,
    onValueChange: (TextFieldValue) -> Unit,
    onToggle: (row: Int) -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    val c = LocalMeowColors.current
    val density = LocalDensity.current
    val fontPx = with(density) { FONT_SIZE.sp.toPx() }
    val items = remember(value.text) { findCheckItems(value.text) }
    val toggle by rememberUpdatedState(onToggle)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    // 打つ・カーソルを動かす・キーボードの高さが変わるたびに、カーソルの行が見える位置まで動かす
    var focused by remember { mutableStateOf(false) }
    val cursorView = remember { BringIntoViewRequester() }
    val imeBottom = WindowInsets.ime.getBottom(density)
    var lastImeBottom by remember { mutableIntStateOf(0) }
    // チェックを切り替えた直後は、ここからカーソルが変わるまで追いかけない
    var checkTapped by remember { mutableStateOf(false) }
    var justChecked by remember { mutableStateOf<TextFieldValue?>(null) }
    LaunchedEffect(layout, value.selection, imeBottom, focused) {
        if (checkTapped) {
            checkTapped = false
            justChecked = value
        }
        // キーボードが閉じていくときは動かさない
        val imeShrinking = imeBottom < lastImeBottom
        lastImeBottom = imeBottom
        if (imeShrinking) return@LaunchedEffect
        val l = layout ?: return@LaunchedEffect
        if (!focused || value == justChecked) return@LaunchedEffect
        val cursor = l.getCursorRect(value.selection.end.coerceIn(0, l.layoutInput.text.length))
        // キーボードにぴったり付かないよう、下に 1 行ぶんの余白を残す
        cursorView.bringIntoView(Rect(cursor.left, cursor.top, cursor.right, cursor.bottom + cursor.height))
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = TextStyle(
            color = c.text,
            fontSize = FONT_SIZE.sp,
            lineHeight = LINE_HEIGHT.sp,
            // 最初と最後の行も同じ高さにする（項目が 1 つのときも押しやすいように）
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            fontFamily = GenInterface,
        ),
        cursorBrush = SolidColor(c.accent),
        visualTransformation = if (items.isEmpty()) VisualTransformation.None else CheckHighlight(items, c.textSub),
        onTextLayout = { layout = it },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            // チェックボックスを軽くタップしたときだけ横取りする。長押しやドラッグは入力欄にそのまま渡す
            .pointerInput(items, fontPx) {
                if (items.isEmpty()) return@pointerInput
                val textOrigin = Offset(side.toPx(), 0f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val l = layout ?: return@awaitEachGesture
                    val item = checkItemAt(l, down.position - textOrigin, items, fontPx) ?: return@awaitEachGesture
                    val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation(PointerEventPass.Initial)
                    } ?: return@awaitEachGesture
                    if ((up.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                    up.consume()
                    checkTapped = true
                    toggle(item.row)
                }
            }
            .padding(horizontal = side)
            .onFocusChanged {
                focused = it.isFocused
                onFocus(it.isFocused)
            }
            .bringIntoViewRequester(cursorView)
            .then(IgnoreBringIntoView)
            .drawBehind { layout?.let { drawCheckBoxes(it, items, fontPx, c) } },
    )
}
