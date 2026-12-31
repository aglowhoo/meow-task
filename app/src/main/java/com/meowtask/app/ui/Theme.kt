package com.meowtask.app.ui

import android.app.UiModeManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.meowtask.app.R
import com.meowtask.app.data.Temperature

/** 設定の「テーマ」。night は、このアプリだけの夜モードの指定（AUTO は端末に合わせる） */
enum class ThemeMode(val label: String, val night: Int) {
    SYSTEM("端末に合わせる", UiModeManager.MODE_NIGHT_AUTO),
    LIGHT("ライト", UiModeManager.MODE_NIGHT_NO),
    DARK("ダーク", UiModeManager.MODE_NIGHT_YES),
}

/** 設定の「配色」 */
enum class Palette(val label: String) { MEOW("ネコミミ"), WALLPAPER("壁紙に合わせる") }

/** 配色は Meow Note と同じ。warning は期限切れの色。low、mid、high は温度感の色で、tint はその色を行に敷く濃さ */
@Immutable
data class MeowColors(
    val background: Color,
    val card: Color,
    val text: Color,
    val textSub: Color,
    val accent: Color,
    val onAccent: Color,
    val warning: Color,
    val low: Color,
    val mid: Color,
    val high: Color,
    val tint: Float,
) {
    /** 温度感の「!」の色。そのうちには色がない */
    fun priority(temperature: Temperature): Color? = when (temperature) {
        Temperature.HIGH -> high
        Temperature.MID -> mid
        Temperature.LOW -> low
        Temperature.SOMEDAY -> null
    }

    /** 一覧の行の地の色。温度感の色を薄く重ねる */
    fun cardOf(temperature: Temperature): Color =
        priority(temperature)?.copy(alpha = tint)?.compositeOver(card) ?: card
}

internal val LightMeow = MeowColors(
    background = Color(0xFFF6F3EF),
    card = Color(0xFFFFFFFF),
    text = Color(0xFF2B2F36),
    textSub = Color(0xFF9A9EA8),
    accent = Color(0xFFD9577A),
    onAccent = Color(0xFFFFFFFF),
    warning = Color(0xFFD9481F),
    low = Color(0xFF2F7DE1),
    mid = Color(0xFFD99A00),
    high = Color(0xFFE03B3B),
    tint = 0.11f,
)

internal val DarkMeow = MeowColors(
    background = Color(0xFF1C1F24),
    card = Color(0xFF2A2E35),
    text = Color(0xFFE4E6EA),
    textSub = Color(0xFF8A909C),
    accent = Color(0xFFF08AA3),
    onAccent = Color(0xFF2A1820),
    warning = Color(0xFFFF8A5C),
    low = Color(0xFF6FB1FF),
    mid = Color(0xFFFFD24D),
    high = Color(0xFFFF6B6B),
    tint = 0.12f,
)

/** 配色「壁紙に合わせる」。色は res/values/colors.xml の dyn_* から読む。期限切れの色は変えない */
@Composable
private fun wallpaperMeow(dark: Boolean): MeowColors = if (dark) {
    MeowColors(
        background = colorResource(R.color.dyn_dark_background),
        card = colorResource(R.color.dyn_dark_card),
        text = colorResource(R.color.dyn_dark_text),
        textSub = colorResource(R.color.dyn_dark_text_sub),
        accent = colorResource(R.color.dyn_dark_accent),
        onAccent = colorResource(R.color.dyn_dark_on_accent),
        warning = DarkMeow.warning,
        low = DarkMeow.low,
        mid = DarkMeow.mid,
        high = DarkMeow.high,
        tint = DarkMeow.tint,
    )
} else {
    MeowColors(
        background = colorResource(R.color.dyn_light_background),
        card = colorResource(R.color.dyn_light_card),
        text = colorResource(R.color.dyn_light_text),
        textSub = colorResource(R.color.dyn_light_text_sub),
        accent = colorResource(R.color.dyn_light_accent),
        onAccent = colorResource(R.color.dyn_light_on_accent),
        warning = LightMeow.warning,
        low = LightMeow.low,
        mid = LightMeow.mid,
        high = LightMeow.high,
        tint = LightMeow.tint,
    )
}

val LocalMeowColors = staticCompositionLocalOf { LightMeow }

val GenInterface = FontFamily(Font(R.font.gen_interface_jp_light, FontWeight.Light))

@Composable
fun MeowTheme(dark: Boolean, palette: Palette, content: @Composable () -> Unit) {
    val meow = when {
        palette == Palette.WALLPAPER -> wallpaperMeow(dark)
        dark -> DarkMeow
        else -> LightMeow
    }
    // メニューやダイアログが Material の既定色（薄紫）にならないよう、面の色をすべてカードの色にそろえる
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = meow.accent, onPrimary = meow.onAccent,
        background = meow.background, onBackground = meow.text,
        surface = meow.card, onSurface = meow.text, onSurfaceVariant = meow.textSub,
        surfaceVariant = meow.card,
        surfaceContainerLowest = meow.card, surfaceContainerLow = meow.card, surfaceContainer = meow.card,
        surfaceContainerHigh = meow.card, surfaceContainerHighest = meow.card,
        surfaceTint = meow.card,
    )
    val baseType = Typography()
    fun TextStyle.g() = copy(fontFamily = GenInterface)
    val typography = Typography(
        displayLarge = baseType.displayLarge.g(), displayMedium = baseType.displayMedium.g(), displaySmall = baseType.displaySmall.g(),
        headlineLarge = baseType.headlineLarge.g(), headlineMedium = baseType.headlineMedium.g(), headlineSmall = baseType.headlineSmall.g(),
        titleLarge = baseType.titleLarge.g(), titleMedium = baseType.titleMedium.g(), titleSmall = baseType.titleSmall.g(),
        bodyLarge = baseType.bodyLarge.g(), bodyMedium = baseType.bodyMedium.g(), bodySmall = baseType.bodySmall.g(),
        labelLarge = baseType.labelLarge.g(), labelMedium = baseType.labelMedium.g(), labelSmall = baseType.labelSmall.g(),
    )
    CompositionLocalProvider(LocalMeowColors provides meow) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
