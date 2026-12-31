package com.meowtask.app.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// 名前は DB にそのまま保存するので、変えるときは前の名前も読めるようにする。並び順は温度感の高い順

/** 温度感。label は元の名前で、設定で変えられる */
enum class Temperature(val label: String) {
    HIGH("優先度高"),
    MID("優先度中"),
    LOW("優先度低"),
    SOMEDAY("そのうち"),
    ;

    companion object {
        /** 保存してある名前から戻す。前の5段階は、近いものに置き換える */
        fun of(name: String) = entries.firstOrNull { it.name == name } ?: when (name) {
            "TODAY" -> HIGH
            "SOON" -> MID
            "IF_POSSIBLE" -> LOW
            else -> SOMEDAY
        }
    }
}

/** 温度感の名前の長さの上限（文字数） */
const val TEMPERATURE_NAME_MAX = 10

/** 入力した温度感の名前を整える。空なら元の名前を使う */
fun cleanTemperatureName(name: String): String = cleanName(name, TEMPERATURE_NAME_MAX)

/** 改行と前後の空白を除いて、max 文字で切る（絵文字は 1 文字と数える） */
internal fun cleanName(name: String, max: Int): String {
    val text = name.replace("\n", "").trim()
    val count = minOf(text.codePointCount(0, text.length), max)
    return text.substring(0, text.offsetByCodePoints(0, count)).trim()
}

enum class Status(val label: String) {
    NOT_STARTED("未着手"),
    IN_PROGRESS("作業中"),
    ON_HOLD("保留"),
    ;

    /** いますぐは手を付けられないので、一覧で弱く見せる */
    val waiting get() = this == ON_HOLD

    companion object {
        /** 保存してある名前から戻す。前にあった状態は、待ちのものは保留、ほかは未着手にする */
        fun of(name: String) = entries.firstOrNull { it.name == name }
            ?: if (name.startsWith("WAITING_")) ON_HOLD else NOT_STARTED
    }
}

/** 閉じ方。「やめた」は完了と分ける */
enum class CloseKind { DONE, CANCELLED }

@Entity(tableName = "task")
data class Task(
    @PrimaryKey val id: String,
    val title: String,
    /** チェックリストの欄の中身。項目の記法を含むただのテキスト */
    val note: String = "",
    /** 前はチェックした項目を下へ移していて、その元の並びを入れていた。いまは使わない（列を消すには DB の移行が要る） */
    val checkOrder: String? = null,
    val temperature: Temperature = Temperature.SOMEDAY,
    val status: Status = Status.NOT_STARTED,
    val startDate: LocalDate? = null,
    val dueDate: LocalDate? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** 完了・中止の日時。null なら未完了 */
    val closedAt: Instant? = null,
    val closeKind: CloseKind? = null,
    val sortOrder: Long,
    /** 一度だけの通知の日時。鳴ったら消す。繰り返しがあるときは使わない */
    val remindAt: LocalDateTime? = null,
    /** 同じ繰り返しの回をまとめる id */
    val seriesId: String? = null,
    /** 曜日の組み合わせ（月=1〜日=64）。0 は曜日の繰り返しなし */
    val repeatDays: Int = 0,
    /** 繰り返しの通知の時刻。null は通知なし */
    val repeatTime: LocalTime? = null,
    /** 入っているプロジェクトの id。null はどれにも入っていない */
    val projectId: String? = null,
    /** 毎月の繰り返しの日（1〜31）。0 は毎月の繰り返しなし */
    @ColumnInfo(defaultValue = "0") val repeatMonthDay: Int = 0,
)
