package com.makd.afinity.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.makd.afinity.ui.components.LocalCardBadgePainters
import com.makd.afinity.ui.components.LocalCardRatingPainters
import com.makd.afinity.ui.components.LocalCardTextMeasurer
import com.makd.afinity.ui.components.rememberCardBadgePainters
import com.makd.afinity.ui.components.rememberCardRatingPainters
import com.makd.afinity.ui.components.rememberCardTextMeasurer
import com.makd.afinity.ui.utils.LocalFullEditingEnabled
import com.makd.afinity.ui.utils.LocalIsTelevision
import com.makd.afinity.ui.utils.LocalLinksEnabled
import com.makd.afinity.ui.utils.TvFocusTheme
import com.makd.afinity.ui.utils.isTelevision

private val DarkColorScheme =
    darkColorScheme(primary = Purple80, secondary = PurpleGrey80, tertiary = Pink80)

val LocalDarkColorScheme = staticCompositionLocalOf { DarkColorScheme }

@Composable
@ReadOnlyComposable
fun isDarkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

private val LightColorScheme =
    lightColorScheme(primary = Purple40, secondary = PurpleGrey40, tertiary = Pink40)

@Composable
fun AFinityTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current

    val colorScheme =
        when {
            dynamicColor ->
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    val darkScheme =
        when {
            darkTheme -> colorScheme
            dynamicColor -> dynamicDarkColorScheme(context)
            else -> DarkColorScheme
        }

    val isTelevision = remember(context) { context.isTelevision() }

    CompositionLocalProvider(
        LocalDarkColorScheme provides darkScheme,
        LocalIsTelevision provides isTelevision,
        LocalLinksEnabled provides !isTelevision,
        LocalFullEditingEnabled provides !isTelevision,
    ) {
        AfinityMaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AfinityMaterialTheme(
    colorScheme: ColorScheme,
    typography: Typography = MaterialTheme.typography,
    content: @Composable () -> Unit,
) {
    val motionScheme =
        if (LocalIsTelevision.current) MotionScheme.standard() else MotionScheme.expressive()
    MaterialTheme(
        colorScheme = colorScheme,
        motionScheme = motionScheme,
        typography = typography,
    ) {
        TvFocusTheme {
            val cardRatingPainters = rememberCardRatingPainters()
            val cardBadgePainters = rememberCardBadgePainters()
            val cardTextMeasurer = rememberCardTextMeasurer()
            CompositionLocalProvider(
                LocalCardRatingPainters provides cardRatingPainters,
                LocalCardBadgePainters provides cardBadgePainters,
                LocalCardTextMeasurer provides cardTextMeasurer,
                content = content,
            )
        }
    }
}
