package com.meowtask.app.ui

import android.content.Context
import com.meowtask.app.data.Temperature

// 保存してある表示の設定。アプリの画面のほかに、ウィジェットと追加のポップアップも読む

internal const val KEY_THEME = "theme"
internal const val KEY_PALETTE = "palette"
internal const val KEY_TEMPERATURE_NAME = "temperature_name_"

private fun Context.meowPrefs() = applicationContext.getSharedPreferences("meow_prefs", Context.MODE_PRIVATE)

internal fun Context.savedTheme(): ThemeMode {
    val name = meowPrefs().getString(KEY_THEME, null)
    return ThemeMode.entries.firstOrNull { it.name == name } ?: ThemeMode.SYSTEM
}

internal fun Context.savedPalette(): Palette {
    val name = meowPrefs().getString(KEY_PALETTE, null)
    return Palette.entries.firstOrNull { it.name == name } ?: Palette.MEOW
}

/** 設定で変えた温度感の名前。変えていないものは入れない */
internal fun Context.savedTemperatureNames(): Map<Temperature, String> {
    val prefs = meowPrefs()
    return Temperature.entries.mapNotNull { t -> prefs.getString(KEY_TEMPERATURE_NAME + t.name, null)?.let { t to it } }.toMap()
}
