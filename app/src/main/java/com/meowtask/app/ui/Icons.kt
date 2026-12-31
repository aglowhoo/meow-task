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

/** アイコンライブラリを入れずに済むよう、使う分だけ自前で持つ（Material アイコンの形） */
object MeowIcons {
    private fun icon(name: String, path: String) = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black)).build()

    val Menu = icon("menu", "M3,6h18v2H3zM3,11h18v2H3zM3,16h18v2H3z")
    val Add = icon("add", "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    val Search = icon(
        "search",
        "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16" +
            "c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5" +
            "S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z",
    )
    val Close = icon(
        "close",
        "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z",
    )
    val Check = icon("check", "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Chevron = icon("chevron", "M10,6L8.59,7.41 13.17,12l-4.58,4.59L10,18l6,-6z")
    val Back = icon("back", "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z")
    val Delete = icon(
        "delete",
        "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z",
    )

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
    val Settings = icon(
        "settings",
        "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58" +
            "c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96" +
            "c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84" +
            "c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33" +
            "c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58" +
            "C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32" +
            "c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54" +
            "c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54" +
            "c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32" +
            "c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6" +
            "s3.6,1.62 3.6,3.6S13.98,15.6 12,15.6z",
    )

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

    /** アプリの猫（口は「v」）。アイコンと同じ形 */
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
            pathData = addPathNodes("M50,60.5L54,64.5L58,60.5"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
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
