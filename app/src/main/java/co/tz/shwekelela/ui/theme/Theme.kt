package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class DharuraExtendedColors(
    val canvasDeep: Color,
    val canvasRadial: Color,
    val iconEspresso: Color,
    val armedCrimson: Color,
    val armedGlow: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val subtleBorder: Color
)

val LocalDharuraColors = staticCompositionLocalOf {
    DharuraExtendedColors(
        canvasDeep = EspressoCanvas,
        canvasRadial = EspressoRadialWarm,
        iconEspresso = EspressoIconBrown,
        armedCrimson = ArmedVermilion,
        armedGlow = ArmedVermilionGlow,
        success = CarrierSage,
        successContainer = CarrierSageContainer,
        warning = DryRunAmber,
        warningContainer = DryRunAmberContainer,
        danger = FailureCrimson,
        dangerContainer = FailureCrimsonContainer,
        subtleBorder = WarmSandSubtle
    )
}

private val DharuraDarkColorScheme = darkColorScheme(
    primary = SignalCoral,
    onPrimary = WarmIvory,
    primaryContainer = SignalCoralSoft,
    onPrimaryContainer = WarmIvory,
    secondary = DryRunAmber,
    onSecondary = EspressoCanvas,
    secondaryContainer = CocoaContainer,
    onSecondaryContainer = WarmIvory,
    tertiary = CarrierSage,
    onTertiary = EspressoCanvas,
    tertiaryContainer = CarrierSageContainer,
    onTertiaryContainer = WarmIvory,
    background = EspressoCanvas,
    onBackground = WarmIvory,
    surface = MochaSurface,
    onSurface = WarmIvory,
    surfaceVariant = CocoaContainer,
    onSurfaceVariant = WarmSandText,
    surfaceContainerLowest = EspressoCanvas,
    surfaceContainerLow = MochaSurface,
    surfaceContainer = CocoaContainer,
    surfaceContainerHigh = CocoaElevated,
    outline = WarmSandOutline,
    outlineVariant = WarmSandSubtle,
    error = FailureCrimson,
    onError = EspressoCanvas,
    errorContainer = FailureCrimsonContainer,
    onErrorContainer = WarmIvory
)

private val DharuraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DharuraTheme(
    content: @Composable () -> Unit
) {
    val extended = DharuraExtendedColors(
        canvasDeep = EspressoCanvas,
        canvasRadial = EspressoRadialWarm,
        iconEspresso = EspressoIconBrown,
        armedCrimson = ArmedVermilion,
        armedGlow = ArmedVermilionGlow,
        success = CarrierSage,
        successContainer = CarrierSageContainer,
        warning = DryRunAmber,
        warningContainer = DryRunAmberContainer,
        danger = FailureCrimson,
        dangerContainer = FailureCrimsonContainer,
        subtleBorder = WarmSandSubtle
    )

    CompositionLocalProvider(LocalDharuraColors provides extended) {
        MaterialTheme(
            colorScheme = DharuraDarkColorScheme,
            typography = DharuraTypography,
            shapes = DharuraShapes,
            content = content
        )
    }
}
