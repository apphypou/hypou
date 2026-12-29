package app.hypou.nativepreview

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

// Production currently pins dark mode, independent of device preference.
private val turquoise = Color(0xFF0FE6DF)
private val colors = darkColorScheme(
    primary = turquoise, onPrimary = Color(0xFF141414),
    primaryContainer = Color(0xFF123A39), onPrimaryContainer = turquoise,
    secondary = Color(0xFFD4DBDB), onSecondary = Color(0xFF192121),
    secondaryContainer = Color(0xFF2E2E2E), onSecondaryContainer = Color.White,
    tertiary = Color(0xFFF3449B), onTertiary = Color(0xFF1C1118),
    background = Color(0xFF1C1C1C), onBackground = Color.White,
    surface = Color(0xFF262626), onSurface = Color.White,
    surfaceVariant = Color(0xFF2E2E2E), onSurfaceVariant = Color(0xFFCBCBCB),
    surfaceContainer = Color(0xFF262626), surfaceContainerHigh = Color(0xFF2E2E2E),
    outline = Color(0xFF868686), outlineVariant = Color(0xFF484848),
    error = Color(0xFFFF7373), onError = Color(0xFF250000)
)
private val jakarta = FontFamily(Font(R.font.plus_jakarta_sans))
private val base = Typography()
private val type = with(base) {
    Typography(
        displayLarge = displayLarge.copy(fontFamily = jakarta), displayMedium = displayMedium.copy(fontFamily = jakarta),
        displaySmall = displaySmall.copy(fontFamily = jakarta), headlineLarge = headlineLarge.copy(fontFamily = jakarta),
        headlineMedium = headlineMedium.copy(fontFamily = jakarta, fontSize = 28.sp), headlineSmall = headlineSmall.copy(fontFamily = jakarta),
        titleLarge = titleLarge.copy(fontFamily = jakarta), titleMedium = titleMedium.copy(fontFamily = jakarta),
        titleSmall = titleSmall.copy(fontFamily = jakarta), bodyLarge = bodyLarge.copy(fontFamily = jakarta),
        bodyMedium = bodyMedium.copy(fontFamily = jakarta), bodySmall = bodySmall.copy(fontFamily = jakarta),
        labelLarge = labelLarge.copy(fontFamily = jakarta), labelMedium = labelMedium.copy(fontFamily = jakarta),
        labelSmall = labelSmall.copy(fontFamily = jakarta)
    )
}

@Composable internal fun HypouTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = type) {
        Surface(Modifier.fillMaxSize(), color = colors.background, content = content)
    }
}
