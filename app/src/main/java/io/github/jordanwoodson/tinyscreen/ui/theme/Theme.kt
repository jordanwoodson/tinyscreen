package io.github.jordanwoodson.tinyscreen.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.AppTheme
import io.github.jordanwoodson.tinyscreen.settings.ThemeMode
import io.github.jordanwoodson.tinyscreen.settings.ThemeSchedule
import java.util.Calendar

/** Whether the resolved Tinyscreen theme is currently dark. */
val LocalIsDarkTheme = compositionLocalOf { true }

/** Semantic colours for native DGG chat lines and controls, tuned for light, dark and high-contrast themes. */
@Immutable
data class ChatPalette(
    val text: Color,
    val bright: Color,
    val username: Color,
    val time: Color,
    val continuation: Color,
    val link: Color,
    val green: Color,
    val hits: Color,
    val highlight: Color,
    val censored: Color,
    val historical: Color,
    val nsfw: Color,
    val nsfl: Color,
    val spoilers: Color,
    val broadcast: Color,
    val error: Color,
    val spotlight: Color,
    val pollWinner: Color,
    val xpost: Color,
    val rainbow: Brush,
)

@Immutable
data class BadgeColors(val bg: Color, val fg: Color, val border: Color)

@Immutable
data class BadgePalette(
    val danger: BadgeColors,
    val neutral: BadgeColors,
    val primary: BadgeColors,
)

val DarkChatPalette = ChatPalette(
    text = Color(0xFFB9B9B9),
    bright = Color(0xFFDEDEDE),
    username = Color(0xFFDCDCDC),
    time = Color(0xFF8C8C8C),
    continuation = Color(0xFF414141),
    link = Color(0xFF02C2FF),
    green = Color(0xFF6CA528),
    hits = Color(0xFFEF5350),
    highlight = Color(0xFF06263E),
    censored = Color(0xFF4A8ECC),
    historical = Color(0xFF999999),
    nsfw = Color(0xFFFF0000),
    nsfl = Color(0xFFFFF000),
    spoilers = Color(0xFFFF80CE),
    broadcast = Color(0xFFEDEA12),
    error = Color(0xFFFF8A80),
    spotlight = Color(0xFFFFC531),
    pollWinner = Color(0xFF4C7C42),
    xpost = Color(0xFFDEDEDE),
    rainbow = Brush.linearGradient(
        listOf(0, 45, 90, 135, 180, 225, 270, 315, 360).map { Color.hsl(it.toFloat(), 1f, 0.65f) },
    ),
)

val LightChatPalette = ChatPalette(
    text = Color(0xFF262A30),
    bright = Color(0xFF0E1116),
    username = Color(0xFF1A1E24),
    time = Color(0xFF626874),
    continuation = Color(0xFF9AA0AC),
    link = Color(0xFF006BC2),
    green = Color(0xFF356E0C),
    hits = Color(0xFFC62828),
    highlight = Color(0xFFD4EBFF),
    censored = Color(0xFF1A62A8),
    historical = Color(0xFF6C717B),
    nsfw = Color(0xFFC62828),
    nsfl = Color(0xFF996700),
    spoilers = Color(0xFFAD1457),
    broadcast = Color(0xFF8C6000),
    error = Color(0xFFBA1A1A),
    spotlight = Color(0xFFB57900),
    pollWinner = Color(0xFF7BC470),
    xpost = Color(0xFF4E5460),
    rainbow = Brush.linearGradient(
        listOf(0, 45, 90, 135, 180, 225, 270, 315, 360).map { Color.hsl(it.toFloat(), 0.85f, 0.36f) },
    ),
)

internal val HighContrastDarkChatPalette = DarkChatPalette.copy(
    text = Color(0xFFF0F0F0),
    bright = Color(0xFFFFFFFF),
    username = Color(0xFFFFFFFF),
    time = Color(0xFFB8BCC4),
    continuation = Color(0xFF8A8E96),
    link = Color(0xFF5EC9FF),
    green = Color(0xFF8CE03B),
    highlight = Color(0xFF0A395E),
    historical = Color(0xFFC2C6CE),
)

internal val HighContrastLightChatPalette = LightChatPalette.copy(
    text = Color(0xFF000000),
    bright = Color(0xFF000000),
    username = Color(0xFF000000),
    time = Color(0xFF383C44),
    continuation = Color(0xFF5B606B),
    link = Color(0xFF004799),
    green = Color(0xFF1F5200),
    highlight = Color(0xFFC2E0FF),
    historical = Color(0xFF42464F),
)

val DarkBadgePalette = BadgePalette(
    danger = BadgeColors(Color(0xFF3B1219), Color(0xFFFF9592), Color(0xFF72232D)),
    neutral = BadgeColors(Color(0xFF212225), Color(0xFFAFB3BA), Color(0xFF363A3F)),
    primary = BadgeColors(Color(0xFF0D2847), Color(0xFF70B8FF), Color(0xFF104D87)),
)

val LightBadgePalette = BadgePalette(
    danger = BadgeColors(Color(0xFFFDE8E8), Color(0xFFB42318), Color(0xFFF3B3AE)),
    neutral = BadgeColors(Color(0xFFE7EBF1), Color(0xFF363C46), Color(0xFFC3C9D4)),
    primary = BadgeColors(Color(0xFFDCEEFF), Color(0xFF0A529E), Color(0xFF94C6F9)),
)

val LocalChatPalette = staticCompositionLocalOf { DarkChatPalette }
val LocalBadgePalette = staticCompositionLocalOf { DarkBadgePalette }

// destiny.gg's own palette: near-black surfaces with its blue accent
private val DggDark = darkColorScheme(
    primary = Color(0xFF4FA3FF),
    onPrimary = Color(0xFF00213F),
    primaryContainer = Color(0xFF1D3B5C),
    onPrimaryContainer = Color(0xFFD2E4FF),
    secondary = Color(0xFFFFC531),
    onSecondary = Color(0xFF3D2E00),
    secondaryContainer = Color(0xFF1D3B5C),
    onSecondaryContainer = Color(0xFFD2E4FF),
    tertiary = Color(0xFF53FC18),
    onTertiary = Color(0xFF0A2E00),
    background = Color(0xFF111111),
    onBackground = Color(0xFFE4E2E6),
    surface = Color(0xFF151618),
    onSurface = Color(0xFFE4E2E6),
    surfaceVariant = Color(0xFF2A2C31),
    onSurfaceVariant = Color(0xFFC4C6CF),
    surfaceContainerLowest = Color(0xFF0B0B0C),
    surfaceContainerLow = Color(0xFF17181A),
    surfaceContainer = Color(0xFF1B1C1F),
    surfaceContainerHigh = Color(0xFF232427),
    surfaceContainerHighest = Color(0xFF2D2E32),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF3A3C42),
    error = Color(0xFFFFB4AB),
)

private val DggLight = lightColorScheme(
    primary = Color(0xFF0B61B8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E6FF),
    onPrimaryContainer = Color(0xFF001C3B),
    secondary = Color(0xFF8C6200),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD3E6FF),
    onSecondaryContainer = Color(0xFF001C3B),
    tertiary = Color(0xFF1E7E14),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC8F7BC),
    onTertiaryContainer = Color(0xFF042100),
    background = Color(0xFFF5F6F8),
    onBackground = Color(0xFF181A1F),
    surface = Color(0xFFF5F6F8),
    onSurface = Color(0xFF181A1F),
    surfaceVariant = Color(0xFFE1E4EB),
    onSurfaceVariant = Color(0xFF484C56),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F2F6),
    surfaceContainer = Color(0xFFE9ECF2),
    surfaceContainerHigh = Color(0xFFE1E5ED),
    surfaceContainerHighest = Color(0xFFD7DCE6),
    outline = Color(0xFF727782),
    outlineVariant = Color(0xFFC7CCD6),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val NordDark = darkColorScheme(
    primary = Color(0xFF88C0D0),
    onPrimary = Color(0xFF132931),
    primaryContainer = Color(0xFF2D4B58),
    onPrimaryContainer = Color(0xFFD8F1F8),
    secondary = Color(0xFFEBCB8B),
    onSecondary = Color(0xFF3B2F12),
    secondaryContainer = Color(0xFF2D4B58),
    onSecondaryContainer = Color(0xFFD8F1F8),
    tertiary = Color(0xFFA3BE8C),
    onTertiary = Color(0xFF1C2E14),
    background = Color(0xFF1E222A),
    onBackground = Color(0xFFECEFF4),
    surface = Color(0xFF242933),
    onSurface = Color(0xFFECEFF4),
    surfaceVariant = Color(0xFF3B4252),
    onSurfaceVariant = Color(0xFFC8D0E0),
    surfaceContainerLowest = Color(0xFF191D24),
    surfaceContainerLow = Color(0xFF252A34),
    surfaceContainer = Color(0xFF2E3440),
    surfaceContainerHigh = Color(0xFF363D4C),
    surfaceContainerHighest = Color(0xFF434C5E),
    outline = Color(0xFF7B88A1),
    outlineVariant = Color(0xFF434C5E),
    error = Color(0xFFF28B94),
)

private val NordLight = lightColorScheme(
    primary = Color(0xFF2D647A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCBE7F2),
    onPrimaryContainer = Color(0xFF0E2A35),
    secondary = Color(0xFF7E5E1C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCBE7F2),
    onSecondaryContainer = Color(0xFF0E2A35),
    tertiary = Color(0xFF446934),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F4F8),
    onBackground = Color(0xFF222731),
    surface = Color(0xFFF2F4F8),
    onSurface = Color(0xFF222731),
    surfaceVariant = Color(0xFFDCE2EC),
    onSurfaceVariant = Color(0xFF4C566A),
    surfaceContainerLowest = Color(0xFFFAFBFD),
    surfaceContainerLow = Color(0xFFECEFF4),
    surfaceContainer = Color(0xFFE5E9F0),
    surfaceContainerHigh = Color(0xFFDCE1EB),
    surfaceContainerHighest = Color(0xFFD1D8E5),
    outline = Color(0xFF6F7B91),
    outlineVariant = Color(0xFFC4CDDC),
    error = Color(0xFFB43844),
    onError = Color(0xFFFFFFFF),
)

private val WarmDark = darkColorScheme(
    primary = Color(0xFFF2B44B),
    onPrimary = Color(0xFF382400),
    primaryContainer = Color(0xFF573B0A),
    onPrimaryContainer = Color(0xFFFFDFAA),
    secondary = Color(0xFFD8A27A),
    onSecondary = Color(0xFF3B2210),
    secondaryContainer = Color(0xFF573B0A),
    onSecondaryContainer = Color(0xFFFFDFAA),
    tertiary = Color(0xFF9BC76A),
    onTertiary = Color(0xFF1D300A),
    background = Color(0xFF161310),
    onBackground = Color(0xFFEDE5DB),
    surface = Color(0xFF1B1714),
    onSurface = Color(0xFFEDE5DB),
    surfaceVariant = Color(0xFF332C26),
    onSurfaceVariant = Color(0xFFCFC4B7),
    surfaceContainerLowest = Color(0xFF110E0C),
    surfaceContainerLow = Color(0xFF1E1A16),
    surfaceContainer = Color(0xFF241F1B),
    surfaceContainerHigh = Color(0xFF2D2722),
    surfaceContainerHighest = Color(0xFF38312B),
    outline = Color(0xFF9A8F82),
    outlineVariant = Color(0xFF463D35),
    error = Color(0xFFF5988E),
)

private val WarmLight = lightColorScheme(
    primary = Color(0xFF9A5500),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCBA),
    onPrimaryContainer = Color(0xFF331900),
    secondary = Color(0xFF7B4E2D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDCBA),
    onSecondaryContainer = Color(0xFF331900),
    tertiary = Color(0xFF446822),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF5EE),
    onBackground = Color(0xFF231C16),
    surface = Color(0xFFFAF5EE),
    onSurface = Color(0xFF231C16),
    surfaceVariant = Color(0xFFEAE0D4),
    onSurfaceVariant = Color(0xFF564B41),
    surfaceContainerLowest = Color(0xFFFFFDF9),
    surfaceContainerLow = Color(0xFFF5EFE6),
    surfaceContainer = Color(0xFFEFE7DC),
    surfaceContainerHigh = Color(0xFFE8DED1),
    surfaceContainerHighest = Color(0xFFDFD3C3),
    outline = Color(0xFF817467),
    outlineVariant = Color(0xFFD2C6B7),
    error = Color(0xFFB4271F),
    onError = Color(0xFFFFFFFF),
)

private val RoseDark = darkColorScheme(
    primary = Color(0xFFF28FB1),
    onPrimary = Color(0xFF471226),
    primaryContainer = Color(0xFF66243D),
    onPrimaryContainer = Color(0xFFFFD9E4),
    secondary = Color(0xFFE8C07D),
    onSecondary = Color(0xFF3B2805),
    secondaryContainer = Color(0xFF66243D),
    onSecondaryContainer = Color(0xFFFFD9E4),
    tertiary = Color(0xFF93D2BE),
    onTertiary = Color(0xFF0B3328),
    background = Color(0xFF161115),
    onBackground = Color(0xFFEFE2E7),
    surface = Color(0xFF1B151A),
    onSurface = Color(0xFFEFE2E7),
    surfaceVariant = Color(0xFF342931),
    onSurfaceVariant = Color(0xFFD1BFC8),
    surfaceContainerLowest = Color(0xFF110C10),
    surfaceContainerLow = Color(0xFF1F181D),
    surfaceContainer = Color(0xFF261E24),
    surfaceContainerHigh = Color(0xFF30262D),
    surfaceContainerHighest = Color(0xFF3B3038),
    outline = Color(0xFF9A8892),
    outlineVariant = Color(0xFF493B44),
    error = Color(0xFFFFB4AB),
)

private val RoseLight = lightColorScheme(
    primary = Color(0xFF9E2D5A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E5),
    onPrimaryContainer = Color(0xFF3E051E),
    secondary = Color(0xFF7A541C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD9E5),
    onSecondaryContainer = Color(0xFF3E051E),
    tertiary = Color(0xFF276A58),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFBF4F7),
    onBackground = Color(0xFF23181D),
    surface = Color(0xFFFBF4F7),
    onSurface = Color(0xFF23181D),
    surfaceVariant = Color(0xFFEEDEE5),
    onSurfaceVariant = Color(0xFF58464F),
    surfaceContainerLowest = Color(0xFFFFFCFD),
    surfaceContainerLow = Color(0xFFF7EDF2),
    surfaceContainer = Color(0xFFF1E5EB),
    surfaceContainerHigh = Color(0xFFE9DBE2),
    surfaceContainerHighest = Color(0xFFE0D0D8),
    outline = Color(0xFF84707A),
    outlineVariant = Color(0xFFD5C1CB),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

private val EmeraldDark = darkColorScheme(
    primary = Color(0xFF4CD98B),
    onPrimary = Color(0xFF00391D),
    primaryContainer = Color(0xFF0E522E),
    onPrimaryContainer = Color(0xFFB9F8D2),
    secondary = Color(0xFFE8C45A),
    onSecondary = Color(0xFF392B00),
    secondaryContainer = Color(0xFF0E522E),
    onSecondaryContainer = Color(0xFFB9F8D2),
    tertiary = Color(0xFF68C6E8),
    onTertiary = Color(0xFF003142),
    background = Color(0xFF0F1512),
    onBackground = Color(0xFFE1EAE5),
    surface = Color(0xFF141B17),
    onSurface = Color(0xFFE1EAE5),
    surfaceVariant = Color(0xFF28332D),
    onSurfaceVariant = Color(0xFFBBC9C1),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF161E1A),
    surfaceContainer = Color(0xFF1C2520),
    surfaceContainerHigh = Color(0xFF242F29),
    surfaceContainerHighest = Color(0xFF2E3B34),
    outline = Color(0xFF83948B),
    outlineVariant = Color(0xFF3A4941),
    error = Color(0xFFFFB4AB),
)

private val EmeraldLight = lightColorScheme(
    primary = Color(0xFF0E6E3E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB9F2D0),
    onPrimaryContainer = Color(0xFF002110),
    secondary = Color(0xFF7B5C06),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB9F2D0),
    onSecondaryContainer = Color(0xFF002110),
    tertiary = Color(0xFF156280),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF3F8F5),
    onBackground = Color(0xFF16201A),
    surface = Color(0xFFF3F8F5),
    onSurface = Color(0xFF16201A),
    surfaceVariant = Color(0xFFDCE7E0),
    onSurfaceVariant = Color(0xFF44534A),
    surfaceContainerLowest = Color(0xFFFCFDFC),
    surfaceContainerLow = Color(0xFFECF3EE),
    surfaceContainer = Color(0xFFE4EDE7),
    surfaceContainerHigh = Color(0xFFDBE6DF),
    surfaceContainerHighest = Color(0xFFD0DDD5),
    outline = Color(0xFF6D7E74),
    outlineVariant = Color(0xFFC0CEC5),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
)

private val HighContrastDark = darkColorScheme(
    primary = Color(0xFF6EC0FF),
    onPrimary = Color(0xFF001428),
    primaryContainer = Color(0xFF0E3C66),
    onPrimaryContainer = Color(0xFFE8F4FF),
    secondary = Color(0xFFFFD447),
    onSecondary = Color(0xFF241900),
    secondaryContainer = Color(0xFF0E3C66),
    onSecondaryContainer = Color(0xFFE8F4FF),
    tertiary = Color(0xFF6BFF3B),
    onTertiary = Color(0xFF002200),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF222429),
    onSurfaceVariant = Color(0xFFE0E3EB),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0C0D10),
    surfaceContainer = Color(0xFF14161A),
    surfaceContainerHigh = Color(0xFF1E2126),
    surfaceContainerHighest = Color(0xFF2B2F36),
    outline = Color(0xFFB5BAC4),
    outlineVariant = Color(0xFF6E737D),
    error = Color(0xFFFF8F85),
)

private val HighContrastLight = lightColorScheme(
    primary = Color(0xFF004799),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC8E0FF),
    onPrimaryContainer = Color(0xFF00142D),
    secondary = Color(0xFF6E4700),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC8E0FF),
    onSecondaryContainer = Color(0xFF00142D),
    tertiary = Color(0xFF0E5E06),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFE3E6EC),
    onSurfaceVariant = Color(0xFF22252C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F5F8),
    surfaceContainer = Color(0xFFE9ECF1),
    surfaceContainerHigh = Color(0xFFDEE2E9),
    surfaceContainerHighest = Color(0xFFD0D5DF),
    outline = Color(0xFF474B54),
    outlineVariant = Color(0xFF838996),
    error = Color(0xFF9C0000),
    onError = Color(0xFFFFFFFF),
)

/** Preview swatch colours for the Settings theme picker. */
@Immutable
data class ThemeSwatch(
    val background: Color,
    val surface: Color,
    val primary: Color,
    val secondary: Color,
)

fun colorSchemeFor(
    theme: AppTheme,
    darkTheme: Boolean,
    pureBlack: Boolean,
    context: Context,
): ColorScheme {
    val base = when (theme) {
        AppTheme.Dynamic -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            if (darkTheme) DggDark else DggLight
        }
        AppTheme.Dgg -> if (darkTheme) DggDark else DggLight
        AppTheme.Nord -> if (darkTheme) NordDark else NordLight
        AppTheme.Warm -> if (darkTheme) WarmDark else WarmLight
        AppTheme.Rose -> if (darkTheme) RoseDark else RoseLight
        AppTheme.Emerald -> if (darkTheme) EmeraldDark else EmeraldLight
        AppTheme.HighContrast -> if (darkTheme) HighContrastDark else HighContrastLight
    }
    return if (darkTheme && pureBlack) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF080808),
            surfaceContainer = Color(0xFF0E0E0E),
            surfaceContainerHigh = Color(0xFF161616),
            surfaceContainerHighest = Color(0xFF1F1F1F),
        )
    } else {
        base
    }
}

fun themeSwatchFor(theme: AppTheme, darkTheme: Boolean, pureBlack: Boolean, context: Context): ThemeSwatch {
    val scheme = colorSchemeFor(theme, darkTheme, pureBlack, context)
    return ThemeSwatch(
        background = scheme.surfaceContainerLowest,
        surface = scheme.surfaceContainerHigh,
        primary = scheme.primary,
        secondary = scheme.secondary,
    )
}

/**
 * Darkens overly luminous flair/tag colours on light backgrounds so usernames stay legible without
 * changing their hue. Dark mode returns [color] untouched.
 */
fun ensureChatColorContrast(color: Color, darkTheme: Boolean): Color {
    if (darkTheme || color.luminance() <= 0.34f) return color
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    val h = when {
        d == 0f -> 0f
        max == r -> ((g - b) / d + (if (g < b) 6f else 0f)) * 60f
        max == g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    val l = (max + min) / 2f
    val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
    val targetL = (l * 0.52f).coerceIn(0.24f, 0.36f)
    return Color.hsl(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), targetL, color.alpha)
}

/** WCAG contrast ratio between two opaque colours, from 1 (none) to 21. */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/**
 * [color] as an accent (a border or a dot) that stands out from [background] by at least [minContrast]:
 * moved toward black on a light background or white on a dark one, keeping its hue, only as far as needed.
 */
fun accentOn(color: Color, background: Color, minContrast: Float = 3f): Color {
    if (contrastRatio(color, background) >= minContrast) return color
    val toward = if (background.luminance() > 0.18f) Color.Black else Color.White
    var t = 0f
    var out = color
    while (t < 1f && contrastRatio(out, background) < minContrast) {
        t += 0.05f
        out = androidx.compose.ui.graphics.lerp(color, toward, t.coerceAtMost(1f))
    }
    return out
}

/**
 * Resolves [themeMode] to whether dark mode is active right now, automatically waking up when a
 * [ThemeMode.Scheduled] boundary crosses.
 */
@Composable
fun rememberResolvedDarkTheme(
    themeMode: ThemeMode,
    darkStartMinutes: Int = ThemeSchedule.DEFAULT_DARK_START,
    darkEndMinutes: Int = ThemeSchedule.DEFAULT_DARK_END,
): Boolean {
    val systemDark = isSystemInDarkTheme()
    if (themeMode != ThemeMode.Scheduled) {
        return when (themeMode) {
            ThemeMode.Dark -> true
            ThemeMode.Light -> false
            ThemeMode.System -> systemDark
            ThemeMode.Scheduled -> true
        }
    }
    var scheduledDark by remember(darkStartMinutes, darkEndMinutes) {
        mutableStateOf(isDarkNowInSchedule(darkStartMinutes, darkEndMinutes))
    }
    val context = LocalContext.current
    LifecycleResumeEffect(context, darkStartMinutes, darkEndMinutes) {
        fun refresh() { scheduledDark = isDarkNowInSchedule(darkStartMinutes, darkEndMinutes) }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    return scheduledDark
}

private fun isDarkNowInSchedule(startMinutes: Int, endMinutes: Int): Boolean {
    val cal = Calendar.getInstance()
    val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    return ThemeSchedule.isDarkAt(nowMinutes, startMinutes, endMinutes)
}

@Composable
fun TinyscreenTheme(
    settings: AppSettings,
    darkThemeOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    TinyscreenTheme(
        theme = settings.theme,
        themeMode = settings.themeMode,
        pureBlack = settings.pureBlack,
        darkStartMinutes = settings.darkStartMinutes,
        darkEndMinutes = settings.darkEndMinutes,
        darkThemeOverride = darkThemeOverride,
        content = content,
    )
}

@Composable
fun TinyscreenTheme(
    theme: AppTheme = AppTheme.Dynamic,
    themeMode: ThemeMode = ThemeMode.Dark,
    pureBlack: Boolean = false,
    darkStartMinutes: Int = ThemeSchedule.DEFAULT_DARK_START,
    darkEndMinutes: Int = ThemeSchedule.DEFAULT_DARK_END,
    darkThemeOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val darkTheme = darkThemeOverride ?: rememberResolvedDarkTheme(themeMode, darkStartMinutes, darkEndMinutes)
    val context = LocalContext.current
    val scheme = colorSchemeFor(theme, darkTheme, pureBlack, context)
    val chatPalette = when {
        theme == AppTheme.HighContrast && darkTheme -> HighContrastDarkChatPalette
        theme == AppTheme.HighContrast -> HighContrastLightChatPalette
        darkTheme -> DarkChatPalette
        else -> LightChatPalette
    }
    val badgePalette = if (darkTheme) {
        DarkBadgePalette
    } else {
        BadgePalette(
            danger = LightBadgePalette.danger,
            neutral = BadgeColors(scheme.surfaceContainerHigh, scheme.onSurfaceVariant, scheme.outlineVariant),
            primary = BadgeColors(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary.copy(alpha = 0.35f)),
        )
    }
    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalChatPalette provides chatPalette,
        LocalBadgePalette provides badgePalette,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
