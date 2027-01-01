package com.meowtask.app.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowtask.app.data.Status
import com.meowtask.app.data.Temperature

/**
 * アイコンライブラリを入れずに済むよう、使う分だけ自前で持つ。
 * 検索・戻る・＋・×・右の矢印・削除・設定は Meow シリーズ共通の線の形（太さ 2）、ほかは Material アイコンの形
 */
object MeowIcons {
    private fun icon(name: String, path: String) = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black)).build()

    /** 24×24 の線のアイコン。端と角は丸 */
    private fun line(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
        )
        for (path in paths) {
            builder.addPath(
                pathData = addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0 ${-r * 2} 0"

    val Menu = icon("menu", "M3,6h18v2H3zM3,11h18v2H3zM3,16h18v2H3z")
    val Add = line("add", "M12 5v14M5 12h14")
    val Search = line("search", circle(11f, 11f, 6.5f), "M16 16l4 4")
    val Close = line("close", "M6 6l12 12M18 6L6 18")
    val Check = icon("check", "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Chevron = line("chevron", "M9 5l7 7-7 7")
    val Back = line("back", "M15 5l-7 7 7 7")
    val Delete = line("delete", "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")

    val More = icon(
        "more",
        "M12,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z" +
            "M12,16c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 2,-2 -0.9,-2 -2,-2z",
    )
    /** 通知 */
    val Bell = icon(
        "bell",
        "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5" +
            "s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z",
    )

    /** 繰り返し */
    val Repeat = icon("repeat", "M7,7h10v3l4,-4 -4,-4v3L5,5v6h2L7,7zM17,17L7,17v-3l-4,4 4,4v-3h12v-6h-2v4z")

    /** 完了したタスクを開く */
    val Done = icon(
        "done",
        "M22,5.18L10.59,16.6l-4.24,-4.24l1.41,-1.41l2.83,2.83l10,-10L22,5.18zM19.79,10.22C19.92,10.79 20,11.39 20,12" +
            "c0,4.42 -3.58,8 -8,8s-8,-3.58 -8,-8c0,-4.42 3.58,-8 8,-8c1.58,0 3.04,0.46 4.28,1.25l1.44,-1.44" +
            "C16.1,2.67 14.13,2 12,2C6.48,2 2,6.48 2,12c0,5.52 4.48,10 10,10s10,-4.48 10,-10c0,-1.19 -0.22,-2.33 -0.6,-3.39" +
            "L19.79,10.22z",
    )
    val Settings = line("settings", "M4 8h9M17 8h3M4 16h3M11 16h9", circle(15f, 8f, 2.2f), circle(9f, 16f, 2.2f))

    // チェックリストのツールバー
    val CheckBox = icon(
        "check_box",
        "M19,3H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2V5C21,3.9 20.1,3 19,3zM19,19H5V5h14V19z" +
            "M17.99,9l-1.41,-1.42 -6.59,6.59 -2.58,-2.57 -1.42,1.41 4,3.99z",
    )
    val Outdent = icon(
        "outdent",
        "M11,17h10v-2H11v2zM3,12l4,4V8l-4,4zM3,21h18v-2H3v2zM3,3v2h18V3H3zM11,9h10V7H11v2zM11,13h10v-2H11v2z",
    )
    val Indent = icon(
        "indent",
        "M3,21h18v-2H3v2zM3,8v8l4,-4 -4,-4zM11,17h10v-2H11v2zM3,3v2h18V3H3zM11,9h10V7H11v2zM11,13h10v-2H11v2z",
    )

    /** 「!」を count 本並べた、温度感の印 */
    private fun bars(count: Int): ImageVector {
        val width = count * 5 - 2 + 0.4f
        val path = (0 until count).joinToString("") { i ->
            val x = i * 5 + 0.2f
            "M$x,1.5a1.5,1.5 0,0 1,3 0v7a1.5,1.5 0,0 1,-3 0z" +
                "M${x - 0.2f},13.5a1.7,1.7 0,1 0,3.4 0a1.7,1.7 0,1 0,-3.4 0z"
        }
        return ImageVector.Builder(
            name = "priority$count", defaultWidth = width.dp, defaultHeight = 15.2.dp,
            viewportWidth = width, viewportHeight = 15.2f,
        ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black)).build()
    }

    private val Priority = listOf(bars(1), bars(2), bars(3))

    /** そのうちは印を出さない */
    fun priority(temperature: Temperature): ImageVector? = when (temperature) {
        Temperature.HIGH -> Priority[2]
        Temperature.MID -> Priority[1]
        Temperature.LOW -> Priority[0]
        Temperature.SOMEDAY -> null
    }

    /** 設定画面のいちばん下の猫。アプリのアイコン（ic_launcher_foreground.xml）の猫と同じ形で、右下のマークは付けない */
    fun cat(body: Color): ImageVector = ImageVector.Builder(
        name = "cat", defaultWidth = 34.dp, defaultHeight = 38.dp, viewportWidth = 56f, viewportHeight = 62f,
    ).addGroup(translationX = -26f, translationY = -22f)
        .addPath(
            pathData = addPathNodes(
                "M34,44L38,26L51,38ZM57,38L70,26L74,44ZM38,37H70A8,8 0,0 1,78 45V72A8,8 0,0 1,70 80H38A8,8 0,0 1,30 72V45A8,8 0,0 1,38 37Z",
            ),
            fill = SolidColor(body),
        )
        .addPath(
            pathData = addPathNodes(
                "M40.6,55a3.4,3.4 0,1 0,6.8 0a3.4,3.4 0,1 0,-6.8 0ZM60.6,55a3.4,3.4 0,1 0,6.8 0a3.4,3.4 0,1 0,-6.8 0Z",
            ),
            fill = SolidColor(Color.White),
        )
        .addPath(
            pathData = addPathNodes("M50,61q2,3.4 4,0q2,3.4 4,0"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
        )
        .addPath(
            // ヒゲは白の半透明（アイコンと同じ）
            pathData = addPathNodes("M33,59.5L40,60.5M33.5,64.5L40,63.5M75,59.5L68,60.5M74.5,64.5L68,63.5"),
            stroke = SolidColor(Color.White),
            strokeAlpha = 0.55f,
            strokeLineWidth = 1.4f,
            strokeLineCap = StrokeCap.Round,
        )
        .clearGroup()
        .build()
}

/** 状態の印（絵文字）。未着手は何も出さない */
@Composable
fun StatusMark(status: Status, modifier: Modifier = Modifier) {
    val mark = when (status) {
        Status.NOT_STARTED -> return
        Status.IN_PROGRESS -> "🚧"
        Status.ON_HOLD -> "⏸️"
    }
    Text(mark, fontSize = 13.sp, modifier = modifier.semantics { contentDescription = status.label })
}
