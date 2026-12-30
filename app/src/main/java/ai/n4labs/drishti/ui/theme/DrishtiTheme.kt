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
            "JAVA" -> Color(0xFFB07219)
            "RS" -> Color(0xFFCE422B)
            "GO" -> Color(0xFF00ADD8)
            "JS" -> Color(0xFFB59F00)
            "TS" -> Color(0xFF3178C6)
            "HTML" -> Color(0xFFE34C26)
            "CSS" -> Color(0xFF563D7C)
            "SH" -> Color(0xFF388E3C)
            "SQL" -> Color(0xFF0F766E)
            "SQLI" -> Color(0xFF0F766E)
            "PARQ" -> Color(0xFF0284C7)
            "ARRW", "FTHR" -> Color(0xFF0369A1)
            "AVRO" -> Color(0xFF1D4ED8)
            "INI" -> Color(0xFF64748B)
            "WAV", "MP3", "FLAC", "OGG", "OPUS", "M4A", "AAC", "MKA", "WEBA", "AUD" -> Color(0xFF0D9488)
            "MP4", "MOV", "MKV", "WEBM", "AVI", "VID" -> Color(0xFF7C3AED)
            "ZIP", "TAR", "GZ", "ZST", "7Z", "RAR", "XZ", "BZ2" -> Color(0xFF6D6D6D)
            "PNG", "JPG", "GIF", "WEBP", "BMP", "TIFF", "ICO", "SVG", "AVIF", "HEIC" -> Color(0xFF7E22CE)
            "FONT" -> Color(0xFFB45309)
            "ELF" -> Color(0xFFBE123C)
            "ICS" -> Color(0xFF059669)
            "EML", "MBOX" -> Color(0xFF2563EB)
            "HEX", "BIN" -> Color(0xFF475569)
            "LNK" -> Color(0xFF4B5563)
            else -> when (kind.lowercase()) {
                "pdf", "pptx", "odp" -> Color(0xFFC43E1C)
                "xlsx", "ods", "csv", "tsv" -> Color(0xFF217346)
                "docx", "odt", "rtf", "markdown", "epub" -> Color(0xFF2B579A)
                "png", "jpeg", "gif", "webp", "bmp", "tiff", "ico", "svg", "avif", "heic" -> Color(0xFF7E22CE)
                "font" -> Color(0xFFB45309)
                "zip", "tar", "gzip", "zstd", "7z", "rar", "xz", "bz2" -> Color(0xFF6D6D6D)
                "json" -> Color(0xFFB58900)
                "yaml" -> Color(0xFFCB4B16)
                "toml" -> Color(0xFF9C4221)
                "xml" -> Color(0xFF0E7490)
                "ini" -> Color(0xFF64748B)
                "sqlite" -> Color(0xFF0F766E)
                "parquet", "arrow", "avro" -> Color(0xFF0284C7)
                "wav", "mp3", "flac", "ogg", "opus", "m4a", "aac", "audio" -> Color(0xFF0D9488)
                "mp4", "mov", "mkv", "webm", "avi", "video" -> Color(0xFF7C3AED)
                "elf" -> Color(0xFFBE123C)
                "ics" -> Color(0xFF059669)
                "eml", "mbox" -> Color(0xFF2563EB)
                "binary" -> Color(0xFF475569)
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
