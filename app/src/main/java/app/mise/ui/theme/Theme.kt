package app.mise.ui.theme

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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.mise.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Light, dark, or whatever the phone is set to. Stored by name. */
enum class ThemeMode(val label: String) {
    SYSTEM("Phone setting"),
    LIGHT("Light"),
    DARK("Dark"),
    ;

    companion object {
        fun fromStored(value: String?): ThemeMode = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

/** The app's colors in one theme. Screens read them through the names below (Ink, Card…). */
@Immutable
data class MisePalette(
    val dark: Boolean,
    val ground: Color,
    /** Cards, fields and other raised surfaces. White in the light theme. */
    val card: Color,
    val ink: Color,
    val inkMuted: Color,
    val line: Color,
    val chip: Color,
    val chipBorder: Color,
    /** Text and icons on an [ink] background (white in the light theme). */
    val onInk: Color,
    val herb: Color,
    val herbLight: Color,
    /** Green text on [herbLight]. */
    val herbInk: Color,
    val tomatoLight: Color,
    /** Red-brown text on [tomatoLight]. */
    val tomatoDark: Color,
    /** The "My notes" card. */
    val notes: Color,
    val notesBorder: Color,
    /** The Ninja Slushi card and its icon. */
    val ice: Color,
    val iceInk: Color,
    /** Star ratings. */
    val star: Color,
    /** Bottom sheets and dialogs: a touch warmer than [card]. */
    val sheet: Color,
    /** Frosted bars (tab bar, collapsed top bar): translucent [ground]. */
    val glass: Color,
    /** Hairline separators inside grouped lists. */
    val hairline: Color,
)

private val LightPalette = MisePalette(
    dark = false,
    ground = Color(0xFFF6F5F2),
    card = Color.White,
    ink = Color(0xFF1B1A18),
    inkMuted = Color(0xFF625F59),
    line = Color(0xFFE6E4E0),
    chip = Color(0xFFEBEAE6),
    chipBorder = Color(0xFFE3E1DC),
    onInk = Color.White,
    herb = Color(0xFF2F6A4C),
    herbLight = Color(0xFFE3EDE6),
    herbInk = Color(0xFF245A3F),
    tomatoLight = Color(0xFFF6E5DC),
    tomatoDark = Color(0xFF8A3313),
    notes = Color(0xFFFBF5E6),
    notesBorder = Color(0xFFF1E6C8),
    ice = Color(0xFFEAF4FB),
    iceInk = Color(0xFF2B6C99),
    star = Color(0xFFC08417),
    sheet = Color(0xFFFBFAF8),
    glass = Color(0xF5FBFAF7),
    hairline = Color(0x1C1B1A18),
)

private val DarkPalette = MisePalette(
    dark = true,
    ground = Color(0xFF0E0E0D),
    card = Color(0xFF191918),
    ink = Color(0xFFF3F2EE),
    inkMuted = Color(0xFFA9A69F),
    line = Color(0xFF292927),
    chip = Color(0xFF262624),
    chipBorder = Color(0xFF2E2E2B),
    onInk = Color(0xFF0E0E0D),
    herb = Color(0xFF3F8A66),
    herbLight = Color(0xFF1B2C22),
    herbInk = Color(0xFF93D3AF),
    tomatoLight = Color(0xFF33221A),
    tomatoDark = Color(0xFFF2AE8C),
    notes = Color(0xFF26231B),
    notesBorder = Color(0xFF3A3526),
    ice = Color(0xFF1A2832),
    iceInk = Color(0xFF8CC4EA),
    star = Color(0xFFE8B54E),
    sheet = Color(0xFF1A1A19),
    glass = Color(0xF21C1C1B),
    hairline = Color(0x1AF3F2EE),
)

val LocalMisePalette = staticCompositionLocalOf { LightPalette }

private val palette: MisePalette @Composable @ReadOnlyComposable get() = LocalMisePalette.current

val Ground: Color @Composable @ReadOnlyComposable get() = palette.ground
val Card: Color @Composable @ReadOnlyComposable get() = palette.card
val Ink: Color @Composable @ReadOnlyComposable get() = palette.ink
val InkMuted: Color @Composable @ReadOnlyComposable get() = palette.inkMuted
val Line: Color @Composable @ReadOnlyComposable get() = palette.line
val OnInk: Color @Composable @ReadOnlyComposable get() = palette.onInk

/** Unselected chips and the track of segmented controls. */
val Chip: Color @Composable @ReadOnlyComposable get() = palette.chip
val ChipBorder: Color @Composable @ReadOnlyComposable get() = palette.chipBorder

val Herb: Color @Composable @ReadOnlyComposable get() = palette.herb
val HerbLight: Color @Composable @ReadOnlyComposable get() = palette.herbLight
val HerbInk: Color @Composable @ReadOnlyComposable get() = palette.herbInk
val TomatoLight: Color @Composable @ReadOnlyComposable get() = palette.tomatoLight
val TomatoDark: Color @Composable @ReadOnlyComposable get() = palette.tomatoDark
val NotesYellow: Color @Composable @ReadOnlyComposable get() = palette.notes
val NotesBorder: Color @Composable @ReadOnlyComposable get() = palette.notesBorder
val Ice: Color @Composable @ReadOnlyComposable get() = palette.ice
val IceInk: Color @Composable @ReadOnlyComposable get() = palette.iceInk
val Star: Color @Composable @ReadOnlyComposable get() = palette.star
val SheetColor: Color @Composable @ReadOnlyComposable get() = palette.sheet
val Glass: Color @Composable @ReadOnlyComposable get() = palette.glass
val Hairline: Color @Composable @ReadOnlyComposable get() = palette.hairline

/** True while the dark theme is showing. */
val isDarkTheme: Boolean @Composable @ReadOnlyComposable get() = palette.dark

/** Keeper badges and banners: a dark green fill with white text, in both themes. */
val HerbDark = Color(0xFF1F4D37)
val Tomato = Color(0xFFAE431B)

/** "To try" badges and buttons: darker than [Tomato] so white text on it stays readable. */
val TomatoDeep = Color(0xFF9A3A16)

private fun colorsFor(p: MisePalette) = if (p.dark) {
    darkColorScheme(
        primary = p.herb,
        onPrimary = Color.White,
        primaryContainer = p.herbLight,
        onPrimaryContainer = p.herbInk,
        secondary = p.ink,
        onSecondary = p.onInk,
        secondaryContainer = p.herbLight,
        onSecondaryContainer = p.herbInk,
        tertiary = Tomato,
        onTertiary = Color.White,
        tertiaryContainer = p.tomatoLight,
        onTertiaryContainer = p.tomatoDark,
        background = p.ground,
        onBackground = p.ink,
        surface = p.ground,
        onSurface = p.ink,
        surfaceVariant = p.card,
        onSurfaceVariant = p.inkMuted,
        surfaceContainerLowest = p.card,
        surfaceContainerLow = p.card,
        surfaceContainer = p.card,
        surfaceContainerHigh = p.sheet,
        surfaceContainerHighest = Color(0xFF262624),
        outline = p.chipBorder,
        outlineVariant = p.line,
        error = Color(0xFFFF7B5E),
        inverseSurface = p.ink,
        inverseOnSurface = p.onInk,
    )
} else {
    lightColorScheme(
        primary = p.herb,
        onPrimary = Color.White,
        primaryContainer = p.herbLight,
        onPrimaryContainer = p.herbInk,
        secondary = p.ink,
        onSecondary = Color.White,
        // Selected chips and the bottom bar's highlight use the app's green, not the default lavender.
        secondaryContainer = p.herbLight,
        onSecondaryContainer = p.herbInk,
        tertiary = Tomato,
        tertiaryContainer = p.tomatoLight,
        onTertiaryContainer = p.tomatoDark,
        background = p.ground,
        onBackground = p.ink,
        surface = p.ground,
        onSurface = p.ink,
        surfaceVariant = Color.White,
        onSurfaceVariant = p.inkMuted,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color.White,
        surfaceContainer = Color.White,
        // Dialogs and bottom sheets.
        surfaceContainerHigh = p.sheet,
        surfaceContainerHighest = Color(0xFFEFEEEA),
        outline = p.chipBorder,
        outlineVariant = p.line,
        error = Color(0xFFC2321A),
    )
}

private val LightColors = colorsFor(LightPalette)
private val DarkColors = colorsFor(DarkPalette)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Manrope, bundled as one variable font; each weight picks its point on the weight axis. */
@OptIn(ExperimentalTextApi::class)
private fun manrope(weight: FontWeight) = Font(
    R.font.manrope,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Manrope = FontFamily(
    manrope(FontWeight.Light),
    manrope(FontWeight.Normal),
    manrope(FontWeight.Medium),
    manrope(FontWeight.SemiBold),
    manrope(FontWeight.Bold),
    manrope(FontWeight.ExtraBold),
)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double) = TextStyle(
    fontFamily = Manrope,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = tracking.sp,
)

// 3.0: Manrope throughout. Heavy, tightly tracked titles; calm, slightly tight body text.
private val AppTypography = Typography(
    displayLarge = style(52, 56, FontWeight.ExtraBold, -2.0),
    displayMedium = style(44, 48, FontWeight.ExtraBold, -1.6),
    displaySmall = style(38, 42, FontWeight.ExtraBold, -1.3),
    headlineLarge = style(34, 38, FontWeight.ExtraBold, -1.3),
    headlineMedium = style(28, 32, FontWeight.ExtraBold, -0.9),
    headlineSmall = style(24, 28, FontWeight.ExtraBold, -0.8),
    titleLarge = style(20, 26, FontWeight.ExtraBold, -0.5),
    titleMedium = style(17, 22, FontWeight.Bold, -0.35),
    titleSmall = style(15, 20, FontWeight.Bold, -0.25),
    bodyLarge = style(17, 24, FontWeight.Normal, -0.3),
    bodyMedium = style(15, 21, FontWeight.Normal, -0.2),
    bodySmall = style(13, 18, FontWeight.Medium, -0.05),
    labelLarge = style(15, 20, FontWeight.SemiBold, -0.2),
    labelMedium = style(13, 16, FontWeight.SemiBold, -0.05),
    labelSmall = style(12, 16, FontWeight.Bold, 0.0),
)

/** Small uppercase section label, e.g. "USE SOON". */
val SectionLabel = TextStyle(fontFamily = Manrope, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)

/** Whether [mode] means dark right now. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun MiseTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMisePalette provides if (dark) DarkPalette else LightPalette) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            shapes = AppShapes,
            typography = AppTypography,
            content = content,
        )
    }
}
