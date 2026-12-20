package com.ayer.starradio.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ayer.starradio.data.ThemeSkin

/** 星音电台自定义调色板（在 MaterialTheme 之外提供 Liquid Glass 所需的渐变、玻璃色等）。 */
data class StarRadioPalette(
    val skin: ThemeSkin,
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundMid: Color,
    val backgroundBottom: Color,
    val accent: Color,
    val accentSecondary: Color,
    /** 点缀色（斯蕾缇娅皮肤为深红蔷薇 #D92B4B） */
    val highlight: Color,
    val onBackground: Color,
    val onBackgroundMuted: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val cardScrim: Color,
) {
    val backgroundBrush: Brush get() = Brush.verticalGradient(listOf(backgroundTop, backgroundMid, backgroundBottom))
    val accentBrush: Brush get() = Brush.linearGradient(listOf(accent, accentSecondary))
}

/** 常态：星音蓝白 */
val DefaultDarkPalette = StarRadioPalette(
    skin = ThemeSkin.DEFAULT, isDark = true,
    backgroundTop = Color(0xFF0A1A33), backgroundMid = Color(0xFF0F2A52), backgroundBottom = Color(0xFF07111F),
    accent = Color(0xFF5AA9FF), accentSecondary = Color(0xFF9FD0FF),
    highlight = Color(0xFFF3D38A),
    onBackground = Color(0xFFF4F8FF), onBackgroundMuted = Color(0xFFA9BCD8),
    glassFill = Color(0x26FFFFFF), glassFillStrong = Color(0x3DFFFFFF),
    glassBorderTop = Color(0x8CFFFFFF), glassBorderBottom = Color(0x1FFFFFFF),
    cardScrim = Color(0x66000000),
)

val DefaultLightPalette = DefaultDarkPalette.copy(
    isDark = false,
    backgroundTop = Color(0xFFEAF3FF), backgroundMid = Color(0xFFF6FAFF), backgroundBottom = Color(0xFFDCEBFF),
    accent = Color(0xFF1F6FE5), accentSecondary = Color(0xFF5AA9FF),
    highlight = Color(0xFFC9A24D),
    onBackground = Color(0xFF0B1B33), onBackgroundMuted = Color(0xFF4F6484),
    glassFill = Color(0x8CFFFFFF), glassFillStrong = Color(0xB3FFFFFF),
    glassBorderTop = Color(0xFFFFFFFF), glassBorderBottom = Color(0x66B9D4F5),
    cardScrim = Color(0x33000000),
)

/** 斯蕾缇娅主题皮肤：#B0A8F1 → #8A72D0 → #4C327F，深红蔷薇 #D92B4B 点缀 */
val SletiaPalette = StarRadioPalette(
    skin = ThemeSkin.SLETIA, isDark = true,
    backgroundTop = Color(0xFFB0A8F1), backgroundMid = Color(0xFF8A72D0), backgroundBottom = Color(0xFF4C327F),
    accent = Color(0xFFF1ECFF), accentSecondary = Color(0xFFD9CCFF),
    highlight = Color(0xFFD92B4B),
    onBackground = Color(0xFFFFFFFF), onBackgroundMuted = Color(0xFFE3DBFA),
    glassFill = Color(0x33FFFFFF), glassFillStrong = Color(0x52FFFFFF),
    glassBorderTop = Color(0xB3FFFFFF), glassBorderBottom = Color(0x33FFFFFF),
    cardScrim = Color(0x59241340),
)

val LocalStarPalette = staticCompositionLocalOf { DefaultDarkPalette }

object StarTheme {
    val palette: StarRadioPalette
        @Composable get() = LocalStarPalette.current
}

@Composable
fun StarRadioTheme(
    skin: ThemeSkin,
    darkTheme: Boolean = isSystemInDarkTheme(),
    forceDarkSystemBars: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = when (skin) {
        ThemeSkin.SLETIA -> SletiaPalette
        ThemeSkin.DEFAULT -> if (darkTheme) DefaultDarkPalette else DefaultLightPalette
    }
    val scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent, secondary = palette.accentSecondary, tertiary = palette.highlight,
            background = palette.backgroundMid, surface = palette.backgroundMid,
            onPrimary = if (skin == ThemeSkin.SLETIA) Color(0xFF4C327F) else Color(0xFF061326),
            onBackground = palette.onBackground, onSurface = palette.onBackground,
        )
    } else {
        lightColorScheme(
            primary = palette.accent, secondary = palette.accentSecondary, tertiary = palette.highlight,
            background = palette.backgroundMid, surface = Color.White,
            onPrimary = Color.White,
            onBackground = palette.onBackground, onSurface = palette.onBackground,
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        val useLightBarIcons = forceDarkSystemBars || palette.isDark
        // 仅在目标状态真正翻转时才写入系统栏外观，避免动画过程中重复触发窗口更新
        val lastApplied = remember { booleanArrayOf(false) }
        val appliedOnce = remember { booleanArrayOf(false) }
        SideEffect {
            if (appliedOnce[0] && lastApplied[0] == useLightBarIcons) return@SideEffect
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !useLightBarIcons
                isAppearanceLightNavigationBars = !useLightBarIcons
            }
            lastApplied[0] = useLightBarIcons
            appliedOnce[0] = true
        }
    }
    CompositionLocalProvider(LocalStarPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
