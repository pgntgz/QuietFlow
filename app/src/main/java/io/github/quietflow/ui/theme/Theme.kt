package io.github.quietflow.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val OceanLight = lightColorScheme(
    primary = Color(0xFF006874),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF97F0FF),
    onPrimaryContainer = Color(0xFF001F24),
    secondary = Color(0xFF4A6267),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE7EC),
    onSecondaryContainer = Color(0xFF051F23),
    tertiary = Color(0xFF525E7D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDAE2FF),
    onTertiaryContainer = Color(0xFF0E1B37),
    background = Color(0xFFF5FAFB),
    onBackground = Color(0xFF171D1E),
    surface = Color(0xFFF5FAFB),
    onSurface = Color(0xFF171D1E),
    surfaceVariant = Color(0xFFDBE4E6),
    onSurfaceVariant = Color(0xFF3F484A),
    outline = Color(0xFF6F797A),
    outlineVariant = Color(0xFFBFC8CA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF5F6),
    surfaceContainer = Color(0xFFE9EFF0),
    surfaceContainerHigh = Color(0xFFE3E9EA),
    surfaceContainerHighest = Color(0xFFDDE4E5),
)

private val OceanDark = darkColorScheme(
    primary = Color(0xFF4FD8EB),
    onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF004F58),
    onPrimaryContainer = Color(0xFF97F0FF),
    secondary = Color(0xFFB1CBD0),
    onSecondary = Color(0xFF1C3438),
    secondaryContainer = Color(0xFF334B4F),
    onSecondaryContainer = Color(0xFFCDE7EC),
    tertiary = Color(0xFFBAC6EA),
    onTertiary = Color(0xFF24304D),
    tertiaryContainer = Color(0xFF3B4664),
    onTertiaryContainer = Color(0xFFDAE2FF),
    background = Color(0xFF0E1415),
    onBackground = Color(0xFFDEE3E5),
    surface = Color(0xFF0E1415),
    onSurface = Color(0xFFDEE3E5),
    surfaceVariant = Color(0xFF3F484A),
    onSurfaceVariant = Color(0xFFBFC8CA),
    outline = Color(0xFF899294),
    outlineVariant = Color(0xFF3F484A),
    surfaceContainerLowest = Color(0xFF090F10),
    surfaceContainerLow = Color(0xFF171D1E),
    surfaceContainer = Color(0xFF1B2122),
    surfaceContainerHigh = Color(0xFF252B2C),
    surfaceContainerHighest = Color(0xFF303637),
)

private val IndigoLight = lightColorScheme(
    primary = Color(0xFF395BA9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E2FF),
    onPrimaryContainer = Color(0xFF001945),
    secondary = Color(0xFF575E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBE2F9),
    onSecondaryContainer = Color(0xFF141B2C),
    tertiary = Color(0xFF725572),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFCD7FA),
    onTertiaryContainer = Color(0xFF2A132C),
    background = Color(0xFFFAF8FF),
    onBackground = Color(0xFF1A1B21),
    surface = Color(0xFFFAF8FF),
    onSurface = Color(0xFF1A1B21),
    surfaceVariant = Color(0xFFE1E2EC),
    onSurfaceVariant = Color(0xFF44474F),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F3FA),
    surfaceContainer = Color(0xFFEEEDF4),
    surfaceContainerHigh = Color(0xFFE8E7EF),
    surfaceContainerHighest = Color(0xFFE2E2E9),
)

private val IndigoDark = darkColorScheme(
    primary = Color(0xFFB0C6FF),
    onPrimary = Color(0xFF002D6E),
    primaryContainer = Color(0xFF1E4390),
    onPrimaryContainer = Color(0xFFD9E2FF),
    secondary = Color(0xFFBFC6DC),
    onSecondary = Color(0xFF293042),
    secondaryContainer = Color(0xFF404659),
    onSecondaryContainer = Color(0xFFDBE2F9),
    tertiary = Color(0xFFDFBCDD),
    onTertiary = Color(0xFF402842),
    tertiaryContainer = Color(0xFF593E59),
    onTertiaryContainer = Color(0xFFFCD7FA),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF121318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474F),
    surfaceContainerLowest = Color(0xFF0D0E13),
    surfaceContainerLow = Color(0xFF1A1B21),
    surfaceContainer = Color(0xFF1E1F25),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33343A),
)

private val ForestLight = lightColorScheme(
    primary = Color(0xFF2E6B47),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB1F2C5),
    onPrimaryContainer = Color(0xFF00210F),
    secondary = Color(0xFF4F6354),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD2E8D5),
    onSecondaryContainer = Color(0xFF0D1F14),
    tertiary = Color(0xFF3A656E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBDEAF5),
    onTertiaryContainer = Color(0xFF001F25),
    background = Color(0xFFF6FBF4),
    onBackground = Color(0xFF181D19),
    surface = Color(0xFFF6FBF4),
    onSurface = Color(0xFF181D19),
    surfaceVariant = Color(0xFFDCE5DB),
    onSurfaceVariant = Color(0xFF414942),
    outline = Color(0xFF717971),
    outlineVariant = Color(0xFFC0C9C0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5EE),
    surfaceContainer = Color(0xFFEBEFE9),
    surfaceContainerHigh = Color(0xFFE5EAE3),
    surfaceContainerHighest = Color(0xFFDFE4DD),
)

private val ForestDark = darkColorScheme(
    primary = Color(0xFF96D5AA),
    onPrimary = Color(0xFF00391E),
    primaryContainer = Color(0xFF125230),
    onPrimaryContainer = Color(0xFFB1F2C5),
    secondary = Color(0xFFB6CCB9),
    onSecondary = Color(0xFF223527),
    secondaryContainer = Color(0xFF384B3D),
    onSecondaryContainer = Color(0xFFD2E8D5),
    tertiary = Color(0xFFA2CED9),
    onTertiary = Color(0xFF01363F),
    tertiaryContainer = Color(0xFF214D56),
    onTertiaryContainer = Color(0xFFBDEAF5),
    background = Color(0xFF101511),
    onBackground = Color(0xFFDFE4DD),
    surface = Color(0xFF101511),
    onSurface = Color(0xFFDFE4DD),
    surfaceVariant = Color(0xFF414942),
    onSurfaceVariant = Color(0xFFC0C9C0),
    outline = Color(0xFF8A938B),
    outlineVariant = Color(0xFF414942),
    surfaceContainerLowest = Color(0xFF0B0F0C),
    surfaceContainerLow = Color(0xFF181D19),
    surfaceContainer = Color(0xFF1C211D),
    surfaceContainerHigh = Color(0xFF262B27),
    surfaceContainerHighest = Color(0xFF313631),
)

private val ClayLight = lightColorScheme(
    primary = Color(0xFF8C4A27),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBC9),
    onPrimaryContainer = Color(0xFF331100),
    secondary = Color(0xFF765848),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBC9),
    onSecondaryContainer = Color(0xFF2B160A),
    tertiary = Color(0xFF656031),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFECE5AA),
    onTertiaryContainer = Color(0xFF1F1C00),
    background = Color(0xFFFFF8F6),
    onBackground = Color(0xFF221A16),
    surface = Color(0xFFFFF8F6),
    onSurface = Color(0xFF221A16),
    surfaceVariant = Color(0xFFF4DED4),
    onSurfaceVariant = Color(0xFF52443D),
    outline = Color(0xFF85746B),
    outlineVariant = Color(0xFFD7C2B8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1EB),
    surfaceContainer = Color(0xFFFBEBE4),
    surfaceContainerHigh = Color(0xFFF5E5DE),
    surfaceContainerHighest = Color(0xFFEFDFD8),
)

private val ClayDark = darkColorScheme(
    primary = Color(0xFFFFB690),
    onPrimary = Color(0xFF522300),
    primaryContainer = Color(0xFF6F3412),
    onPrimaryContainer = Color(0xFFFFDBC9),
    secondary = Color(0xFFE6BEAA),
    onSecondary = Color(0xFF432B1D),
    secondaryContainer = Color(0xFF5C4132),
    onSecondaryContainer = Color(0xFFFFDBC9),
    tertiary = Color(0xFFCFC990),
    onTertiary = Color(0xFF353107),
    tertiaryContainer = Color(0xFF4C481C),
    onTertiaryContainer = Color(0xFFECE5AA),
    background = Color(0xFF1A120E),
    onBackground = Color(0xFFEFDFD8),
    surface = Color(0xFF1A120E),
    onSurface = Color(0xFFEFDFD8),
    surfaceVariant = Color(0xFF52443D),
    onSurfaceVariant = Color(0xFFD7C2B8),
    outline = Color(0xFF9F8D84),
    outlineVariant = Color(0xFF52443D),
    surfaceContainerLowest = Color(0xFF140D09),
    surfaceContainerLow = Color(0xFF221A16),
    surfaceContainer = Color(0xFF271E1A),
    surfaceContainerHigh = Color(0xFF322823),
    surfaceContainerHighest = Color(0xFF3D332E),
)

private val MonoLight = lightColorScheme(
    primary = Color(0xFF525860),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9DFE8),
    onPrimaryContainer = Color(0xFF14191F),
    secondary = Color(0xFF5B5E64),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0E2E9),
    onSecondaryContainer = Color(0xFF181B20),
    tertiary = Color(0xFF6A5C6C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF3DFF4),
    onTertiaryContainer = Color(0xFF241927),
    background = Color(0xFFF9F9FB),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFF9F9FB),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFE1E2E6),
    onSurfaceVariant = Color(0xFF44474B),
    outline = Color(0xFF74777C),
    outlineVariant = Color(0xFFC5C6CA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F3F6),
    surfaceContainer = Color(0xFFEDEDF0),
    surfaceContainerHigh = Color(0xFFE7E8EB),
    surfaceContainerHighest = Color(0xFFE2E2E5),
)

private val MonoDark = darkColorScheme(
    primary = Color(0xFFBFC6D0),
    onPrimary = Color(0xFF252B32),
    primaryContainer = Color(0xFF3B4148),
    onPrimaryContainer = Color(0xFFD9DFE8),
    secondary = Color(0xFFC4C6CC),
    onSecondary = Color(0xFF2D3035),
    secondaryContainer = Color(0xFF43464C),
    onSecondaryContainer = Color(0xFFE0E2E9),
    tertiary = Color(0xFFD6C3D8),
    onTertiary = Color(0xFF3A2E3D),
    tertiaryContainer = Color(0xFF514454),
    onTertiaryContainer = Color(0xFFF3DFF4),
    background = Color(0xFF121315),
    onBackground = Color(0xFFE2E2E5),
    surface = Color(0xFF121315),
    onSurface = Color(0xFFE2E2E5),
    surfaceVariant = Color(0xFF44474B),
    onSurfaceVariant = Color(0xFFC5C6CA),
    outline = Color(0xFF8F9196),
    outlineVariant = Color(0xFF44474B),
    surfaceContainerLowest = Color(0xFF0D0E10),
    surfaceContainerLow = Color(0xFF1A1C1E),
    surfaceContainer = Color(0xFF1E2022),
    surfaceContainerHigh = Color(0xFF282A2D),
    surfaceContainerHighest = Color(0xFF333538),
)

private fun seedColorScheme(seed: ColorSeed, dark: Boolean): ColorScheme = when (seed) {
    ColorSeed.OCEAN -> if (dark) OceanDark else OceanLight
    ColorSeed.INDIGO -> if (dark) IndigoDark else IndigoLight
    ColorSeed.FOREST -> if (dark) ForestDark else ForestLight
    ColorSeed.CLAY -> if (dark) ClayDark else ClayLight
    ColorSeed.MONO -> if (dark) MonoDark else MonoLight
}

@Composable
fun isEffectiveDarkTheme(appearance: AppearancePreferences): Boolean = when (appearance.themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun QuietFlowTheme(
    appearance: AppearancePreferences = AppearancePreferences(),
    content: @Composable () -> Unit,
) {
    val darkTheme = isEffectiveDarkTheme(appearance)
    val context = LocalContext.current
    val baseScheme = when {
        appearance.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> seedColorScheme(appearance.colorSeed, darkTheme)
    }

    val colorScheme = if (darkTheme && appearance.pureBlackDark) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0E0E10),
            surfaceContainer = Color(0xFF151518),
            surfaceContainerHigh = Color(0xFF1E1E22),
            surfaceContainerHighest = Color(0xFF28282D),
        )
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content,
    )
}
