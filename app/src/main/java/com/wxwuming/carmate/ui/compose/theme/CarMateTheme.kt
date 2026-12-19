/** CarMate 简约轻盈（Airy Minimalist）Compose 视觉令牌与 Material 3 主题。 */
package com.wxwuming.carmate.ui.compose.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 语义色板：与 `values/colors_ui.xml`、`values-night/colors_ui.xml` 保持同源，满足 WCAG AA (>= 4.5:1)。 */
@Immutable
data class CarMatePalette(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val field: Color,
    val border: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentFill: Color,
    val accentText: Color,
    val onAccent: Color,
    val accentTint: Color,
    val ok: Color,
    val okText: Color,
    val okTint: Color,
    val warn: Color,
    val warnText: Color,
    val warnTint: Color,
    val error: Color,
    val errorText: Color,
    val errorTint: Color,
    val heroGlowTop: Color,
    val heroGlowBottom: Color,
)

private val LightCarMatePalette =
    CarMatePalette(
        isDark = false,
        bg = Color(0xFFF6F8FA),
        card = Color(0xFFFFFFFF),
        field = Color(0xFFEDF1F5),
        border = Color(0xFFE3E9EF),
        text = Color(0xFF161B22),
        textSecondary = Color(0xFF525C68),
        textMuted = Color(0xFF8C96A3),
        accent = Color(0xFF0E7C90),
        accentFill = Color(0xFF0B6E7F),
        accentText = Color(0xFF095D6C),
        onAccent = Color(0xFFFFFFFF),
        accentTint = Color(0x140E7C90),
        ok = Color(0xFF168A62),
        okText = Color(0xFF0E6B4B),
        okTint = Color(0x14168A62),
        warn = Color(0xFFB8750D),
        warnText = Color(0xFF855100),
        warnTint = Color(0x14B8750D),
        error = Color(0xFFC93B3B),
        errorText = Color(0xFFA82828),
        errorTint = Color(0x14C93B3B),
        heroGlowTop = Color(0xFFFFFFFF),
        heroGlowBottom = Color(0xFFF1F6F9),
    )

private val DarkCarMatePalette =
    CarMatePalette(
        isDark = true,
        bg = Color(0xFF0E1116),
        card = Color(0xFF151921),
        field = Color(0xFF1D232E),
        border = Color(0xFF262D3A),
        text = Color(0xFFEDF1F5),
        textSecondary = Color(0xFF96A0AD),
        textMuted = Color(0xFF5E6775),
        accent = Color(0xFF38B2C6),
        accentFill = Color(0xFF0F7A8C),
        accentText = Color(0xFF59CAE0),
        onAccent = Color(0xFFFFFFFF),
        accentTint = Color(0x1F38B2C6),
        ok = Color(0xFF34C78A),
        okText = Color(0xFF5CE0A8),
        okTint = Color(0x1F34C78A),
        warn = Color(0xFFEBB043),
        warnText = Color(0xFFFFCB6B),
        warnTint = Color(0x1FEBB043),
        error = Color(0xFFEB6565),
        errorText = Color(0xFFFF8A8A),
        errorTint = Color(0x1FEB6565),
        heroGlowTop = Color(0xFF171D27),
        heroGlowBottom = Color(0xFF12161E),
    )

val LocalCarMatePalette = staticCompositionLocalOf { LightCarMatePalette }

/** 便捷访问当前语义色板。 */
object CarMateColors {
    val current: CarMatePalette
        @Composable get() = LocalCarMatePalette.current
}

private val CarMateTypography =
    Typography(
        displaySmall =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.4).sp,
            ),
        headlineSmall =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                letterSpacing = (-0.2).sp,
            ),
        titleLarge =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                lineHeight = 24.sp,
            ),
        titleMedium =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 21.sp,
            ),
        titleSmall =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
        bodyLarge =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 15.sp,
                lineHeight = 22.sp,
            ),
        bodyMedium =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
            ),
        bodySmall =
            TextStyle(
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            ),
        labelLarge =
            TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 18.sp,
            ),
        labelMedium =
            TextStyle(
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
        labelSmall =
            TextStyle(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            ),
    )

private val CarMateShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

/** CarMate 统一主题容器：自动随系统昼夜切换云白/雾夜两套轻盈色板。 */
@Composable
fun CarMateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkCarMatePalette else LightCarMatePalette
    val colorScheme =
        if (darkTheme) {
            darkColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                primaryContainer = palette.accentTint,
                onPrimaryContainer = palette.accentText,
                secondary = palette.ok,
                onSecondary = palette.onAccent,
                background = palette.bg,
                onBackground = palette.text,
                surface = palette.card,
                onSurface = palette.text,
                surfaceVariant = palette.field,
                onSurfaceVariant = palette.textSecondary,
                outline = palette.border,
                outlineVariant = palette.border,
                error = palette.error,
                onError = palette.onAccent,
                errorContainer = palette.errorTint,
                onErrorContainer = palette.errorText,
            )
        } else {
            lightColorScheme(
                primary = palette.accentFill,
                onPrimary = palette.onAccent,
                primaryContainer = palette.accentTint,
                onPrimaryContainer = palette.accentText,
                secondary = palette.ok,
                onSecondary = palette.onAccent,
                background = palette.bg,
                onBackground = palette.text,
                surface = palette.card,
                onSurface = palette.text,
                surfaceVariant = palette.field,
                onSurfaceVariant = palette.textSecondary,
                outline = palette.border,
                outlineVariant = palette.border,
                error = palette.error,
                onError = palette.onAccent,
                errorContainer = palette.errorTint,
                onErrorContainer = palette.errorText,
            )
        }

    CompositionLocalProvider(LocalCarMatePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CarMateTypography,
            shapes = CarMateShapes,
            content = content,
        )
    }
}
