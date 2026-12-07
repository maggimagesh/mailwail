package app.mailwail.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import app.mailwail.R

object MW {
    val Sky = Color(0xFF00B5EF)       // fills, with navy text on top
    val SkyText = Color(0xFF00739A)   // sky blue dark enough for text on white
    val SkyFocus = Color(0xFF0093C4)
    val Navy = Color(0xFF00233A)
    val Yellow = Color(0xFFFFC93C)
    val OnYellow = Color(0xFF3D2E00)
    val Background = Color(0xFFF7FBFF)
    val SkyTint = Color(0xFFE3F4FC)
    val Danger = Color(0xFFB3261E)
    val Good = Color(0xFF1B6E3A)
    val Bungee = FontFamily(Font(R.font.bungee_regular))
}

private val Light = lightColorScheme(
    primary = MW.SkyText,
    onPrimary = Color.White,
    primaryContainer = MW.Sky,
    onPrimaryContainer = MW.Navy,
    secondary = MW.SkyText,
    onSecondary = Color.White,
    secondaryContainer = MW.SkyTint,
    onSecondaryContainer = MW.Navy,
    tertiary = Color(0xFF7A5900),
    onTertiary = Color.White,
    tertiaryContainer = MW.Yellow,
    onTertiaryContainer = MW.OnYellow,
    background = MW.Background,
    onBackground = Color(0xFF0E1A22),
    surface = Color.White,
    onSurface = Color(0xFF0E1A22),
    surfaceVariant = MW.SkyTint,
    onSurfaceVariant = Color(0xFF3E4C55),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF0F7FB),
    outline = Color(0xFF8A9AA4),
    outlineVariant = Color(0xFFD3E3EC),
    error = MW.Danger,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7CD3FF),
    onPrimary = MW.Navy,
    primaryContainer = MW.Sky,
    onPrimaryContainer = MW.Navy,
    secondary = Color(0xFF7CD3FF),
    onSecondary = MW.Navy,
    secondaryContainer = Color(0xFF1C3442),
    onSecondaryContainer = Color(0xFFD6F0FF),
    tertiary = MW.Yellow,
    onTertiary = MW.OnYellow,
    tertiaryContainer = MW.Yellow,
    onTertiaryContainer = MW.OnYellow,
    background = Color(0xFF0E1A22),
    onBackground = Color(0xFFE3EEF4),
    surface = Color(0xFF152530),
    onSurface = Color(0xFFE3EEF4),
    surfaceVariant = Color(0xFF1C3442),
    onSurfaceVariant = Color(0xFFB7C9D3),
    surfaceContainer = Color(0xFF152530),
    surfaceContainerHigh = Color(0xFF1C3442),
    outline = Color(0xFF6F8591),
    outlineVariant = Color(0xFF2B4352),
)

@Composable
fun MailWailTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
