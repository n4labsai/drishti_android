package ai.n4labs.drishti.engine

import android.graphics.Bitmap
import android.net.Uri

sealed interface FileSource {
    val displayName: String

    data class UriSource(
        val uri: Uri,
        override val displayName: String,
        val sizeBytes: Long = -1L
    ) : FileSource

    data class AssetSource(
        val assetPath: String,
        override val displayName: String
    ) : FileSource
}

data class StyledSpan(
    val rgb: Int,
    val text: String
)

data class StyledLine(
    val spans: List<StyledSpan>
) {
    val plainText: String by lazy {
        buildString {
            for (sp in spans) append(sp.text)
        }
    }
}

data class ZipEntryItem(
    val path: String,
    val method: String,
    val sizeLabel: String,
    val badge: String
)

data class DocumentView(
    val ok: Boolean,
    val isImage: Boolean,
    val isCode: Boolean,
    val isTable: Boolean,
    val isZip: Boolean,
    val isTruncated: Boolean,
    val hasNotesCapable: Boolean,
    val isHtml: Boolean = false,
    val isMedia: Boolean = false,
    val renderMicros: Long,
    val activePart: Int,
    val imageWidth: Int,
    val imageHeight: Int,
    val imageChannels: Int,
    val imageHasAlpha: Boolean,
    val kindLabel: String,
    val badge: String,
    val subtitle: String,
    val errorMessage: String,
    val parts: List<String>,
    val zipEntries: List<ZipEntryItem>,
    val lines: List<StyledLine>
)

data class DecodedImage(
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
    val origWidth: Int,
    val origHeight: Int,
    val decoderLabel: String = "Blood"
)

data class MediaPreview(
    val playbackUri: Uri? = null,
    val playbackFilePath: String? = null,
    val isVideo: Boolean = false,
    val durationMs: Long = 0L,
    val coverArt: Bitmap? = null,
    val storyboard: List<Bitmap> = emptyList()
)

data class SidebarEntry(
    val source: FileSource?,
    val name: String,
    val isDirectory: Boolean,
    val badge: String,
    val kind: String,
    val sizeLabel: String,
    val folderUri: Uri? = null
)

data class RecentItem(
    val uriString: String,
    val name: String,
    val badge: String,
    val kind: String
)
