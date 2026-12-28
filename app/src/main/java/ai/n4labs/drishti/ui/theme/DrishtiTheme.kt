package ai.n4labs.drishti.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DrishtiColors {
    val Bg = Color(0xFF0D1117)
    val Side = Color(0xFF161B22)
    val Surface = Color(0xFF1C2128)
    val Hover = Color(0xFF21262D)
    val Border = Color(0xFF262C36)
    val Gutter = Color(0xFF11161D)
    val Text = Color(0xFFE6EDF3)
    val Muted = Color(0xFF8B949E)
    val Accent = Color(0xFFE11D48)
    val ErrorBg = Color(0xFF2A1215)
    val ErrorBorder = Color(0xFF881337)
    val MatchHighlight = Color(0x66EAB308)

    fun badgeColor(kind: String, badge: String, isDir: Boolean = false): Color {
        if (isDir || kind == "directory" || badge == "DIR") return Color(0xFF9A6700)
        return when (badge.uppercase()) {
            "PY" -> Color(0xFF3572A5)
            "BL" -> Accent
            "KT" -> Color(0xFF7F52FF)
            "RS" -> Color(0xFFCE422B)
            "GO" -> Color(0xFF00ADD8)
            else -> when (kind.lowercase()) {
                "pdf", "pptx", "odp" -> Color(0xFFC43E1C)
                "xlsx", "ods", "csv", "tsv" -> Color(0xFF217346)
                "docx", "odt", "rtf", "markdown", "epub" -> Color(0xFF2B579A)
                "png", "jpeg", "gif", "webp" -> Color(0xFF6B3FA0)
                "zip" -> Color(0xFF6D6D6D)
                "json" -> Color(0xFFB58900)
                "yaml" -> Color(0xFFCB4B16)
                "toml" -> Color(0xFF9C4221)
                "xml" -> Color(0xFF0E7490)
                "audio" -> Color(0xFF0F766E)
                "video" -> Color(0xFF7C3AED)
                else -> Color(0xFF3D444D)
            }
        }
    }
}

private val StudioDarkScheme = darkColorScheme(
    primary = DrishtiColors.Accent,
    onPrimary = Color.White,
    secondary = Color(0xFF569CD6),
    onSecondary = Color.White,
    background = DrishtiColors.Bg,
    onBackground = DrishtiColors.Text,
    surface = DrishtiColors.Side,
    onSurface = DrishtiColors.Text,
    surfaceVariant = DrishtiColors.Surface,
    onSurfaceVariant = DrishtiColors.Muted,
    outline = DrishtiColors.Border,
    error = Color(0xFFF44747),
    onError = Color.White
)

@Composable
fun DrishtiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkScheme,
        content = content
    )
}
