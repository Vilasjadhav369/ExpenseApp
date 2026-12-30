package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class LedgerSemanticColors(
    val owesMe: Color,
    val iOwe: Color,
    val budgetWarning: Color,
    val hairlineBorder: Color,
    val frostedBarSurface: Color,
    val subtleSeparator: Color,
    val isDark: Boolean = false,
    val heroStart: Color = HeroEmeraldStart,
    val heroEnd: Color = HeroEmeraldEnd,
    val heroGlow: Color = HeroEmeraldGlow,
    val heroText: Color = HeroTextPrimary,
    val heroTextMuted: Color = HeroTextMuted,
    val heroGlassSurface: Color = HeroGlassSurface,
    val heroGlassBorder: Color = HeroGlassBorder,
    val heroPositive: Color = HeroPositiveMint,
    val heroNegative: Color = HeroNegativeCoral,
    val heroChipGold: Color = HeroChipGold
)

val LocalLedgerColors = staticCompositionLocalOf {
    LedgerSemanticColors(
        owesMe = LedgerPositiveLight,
        iOwe = LedgerNegativeLight,
        budgetWarning = BudgetWarningLight,
        hairlineBorder = HairlineBorderLight,
        frostedBarSurface = FrostedBarLight,
        subtleSeparator = SubtleSeparatorLight,
        isDark = false
    )
}

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = OnEmeraldPrimaryLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = OnSlateSecondaryLight,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = OnSlateSecondaryContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = OnAmberTertiaryLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = OnAmberContainerLight,
    background = PaperBackgroundLight,
    onBackground = InkOnBackgroundLight,
    surface = SurfaceCardLight,
    onSurface = InkOnBackgroundLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = MutedInkLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceCardLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    outline = HairlineBorderLight,
    outlineVariant = HairlineBorderLight,
    error = CrimsonErrorLight,
    onError = OnCrimsonErrorLight,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = OnCrimsonContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = OnEmeraldPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = OnSlateSecondaryDark,
    secondaryContainer = SlateContainerDark,
    onSecondaryContainer = OnSlateSecondaryContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = OnAmberTertiaryDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OnAmberContainerDark,
    background = PaperBackgroundDark,
    onBackground = InkOnBackgroundDark,
    surface = SurfaceCardDark,
    onSurface = InkOnBackgroundDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = MutedInkDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceCardDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    outline = HairlineBorderDark,
    outlineVariant = HairlineBorderDark,
    error = CrimsonErrorDark,
    onError = OnCrimsonErrorDark,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = OnCrimsonContainerDark
)

// Unified 4dp grid corner system: 20dp cards, 24dp hero/sheet
val RupeeLedgerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

@Composable
fun RupeeLedgerTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic && darkTheme -> dynamicDarkColorScheme(context).copy(
            background = PaperBackgroundDark,
            surface = SurfaceCardDark
        )
        useDynamic -> dynamicLightColorScheme(context)
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val semanticColors = if (darkTheme) {
        LedgerSemanticColors(
            owesMe = LedgerPositiveDark,
            iOwe = LedgerNegativeDark,
            budgetWarning = BudgetWarningDark,
            hairlineBorder = HairlineBorderDark,
            frostedBarSurface = FrostedBarDark,
            subtleSeparator = SubtleSeparatorDark,
            isDark = true
        )
    } else {
        LedgerSemanticColors(
            owesMe = LedgerPositiveLight,
            iOwe = LedgerNegativeLight,
            budgetWarning = BudgetWarningLight,
            hairlineBorder = HairlineBorderLight,
            frostedBarSurface = FrostedBarLight,
            subtleSeparator = SubtleSeparatorLight,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalLedgerColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RupeeLedgerTypography,
            shapes = RupeeLedgerShapes,
            content = content
        )
    }
}
