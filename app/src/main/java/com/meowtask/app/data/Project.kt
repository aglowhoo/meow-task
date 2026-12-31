package com.meowtask.app.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/** プロジェクト（大きな分類）。並びは sortOrder の順（追加した順） */
@Entity(tableName = "project")
data class Project(@PrimaryKey val id: String, val name: String, val sortOrder: Long)

/** プロジェクトの名前の長さの上限（文字数） */
const val PROJECT_NAME_MAX = 20

fun cleanProjectName(name: String): String = cleanName(name, PROJECT_NAME_MAX)

/** そのプロジェクトのタスク。id が null なら全部 */
fun List<Task>.inProject(id: String?): List<Task> = if (id == null) this else filter { it.projectId == id }
