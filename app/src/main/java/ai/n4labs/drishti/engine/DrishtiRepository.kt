package ai.n4labs.drishti.engine

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer

data class LoadedDocument(
    val source: FileSource,
    val rawBytes: ByteArray,
    val view: DocumentView,
    val image: DecodedImage?,
    val htmlContent: String? = null,
    val rssBytes: Long
)

class DrishtiRepository(private val context: Context) {

    companion object {
        private const val MAX_LOAD_BYTES = 64 * 1024 * 1024
        private const val LARGE_TEXT_PREVIEW_BYTES = 512 * 1024
        private const val PREFIX_SNIFF_BYTES = 512
        private const val MAX_IMAGE_DIM = 2048
        private const val PREFS_NAME = "drishti_recents"
        private const val KEY_RECENTS = "items_v1"
        private const val MAX_RECENTS = 20
    }

    suspend fun engineVersion(): String = withContext(Dispatchers.Default) {
        runCatching { DrishtiNative.version() }.getOrDefault("0.1.0-android")
    }

    suspend fun currentRssBytes(): Long = withContext(Dispatchers.Default) {
        runCatching { DrishtiNative.processRssBytes() }.getOrDefault(0L)
    }

    suspend fun listBuiltInSamples(): List<SidebarEntry> = withContext(Dispatchers.IO) {
        val names = runCatching { context.assets.list("samples")?.sorted().orEmpty() }
            .getOrDefault(emptyList())
        names.map { name ->
            val assetPath = "samples/$name"
            val prefix = readAssetPrefix(assetPath, PREFIX_SNIFF_BYTES)
            val size = runCatching {
                context.assets.open(assetPath).use { it.available().toLong() }
            }.getOrDefault(-1L)
            val (kind, badge) = DrishtiBinaryDecoder.parseDetectResult(
                DrishtiNative.detectBytes(name, prefix)
            )
            SidebarEntry(
                source = FileSource.AssetSource(assetPath, name),
                name = name,
                isDirectory = false,
                badge = badge,
                kind = kind,
                sizeLabel = if (size >= 0) formatBytes(size) else ""
            )
        }
    }

    suspend fun listSafFolder(treeUri: Uri): Pair<String, List<SidebarEntry>> = withContext(Dispatchers.IO) {
        val doc = DocumentFile.fromTreeUri(context, treeUri)
            ?: return@withContext ("Folder" to emptyList())
        val folderName = doc.name ?: "Folder"
        val children = doc.listFiles().sortedWith(
            compareBy<DocumentFile>({ !it.isDirectory }, { (it.name ?: "").lowercase() })
        )
        val entries = children.mapNotNull { child ->
            val name = child.name ?: return@mapNotNull null
            if (child.isDirectory) {
                SidebarEntry(
                    source = null,
                    name = name,
                    isDirectory = true,
                    badge = "DIR",
                    kind = "directory",
                    sizeLabel = "",
                    folderUri = child.uri
                )
            } else {
                val prefix = readUriPrefix(child.uri, PREFIX_SNIFF_BYTES)
                val (kind, badge) = DrishtiBinaryDecoder.parseDetectResult(
                    DrishtiNative.detectBytes(name, prefix)
                )
                val size = child.length()
                SidebarEntry(
                    source = FileSource.UriSource(child.uri, name, size),
                    name = name,
                    isDirectory = false,
                    badge = badge,
                    kind = kind,
                    sizeLabel = formatBytes(size)
                )
            }
        }
        folderName to entries
    }

    fun resolveUriSource(uri: Uri): FileSource.UriSource {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "document"
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return FileSource.UriSource(uri, displayName, size)
    }

    suspend fun loadSource(
        source: FileSource,
        partIndex: Int = 0,
        maxLines: Int = 2000,
        width: Int = 80,
        flags: Int = 0,
        entryPath: String = ""
    ): LoadedDocument = withContext(Dispatchers.IO) {
        val raw = readSourceBytes(source)
        renderLoadedBytes(source, raw, partIndex, maxLines, width, flags, entryPath)
    }

    suspend fun renderLoadedBytes(
        source: FileSource,
        rawBytes: ByteArray,
        partIndex: Int = 0,
        maxLines: Int = 2000,
        width: Int = 80,
        flags: Int = 0,
        entryPath: String = ""
    ): LoadedDocument = withContext(Dispatchers.Default) {
        val envelope = DrishtiNative.inspectDocument(
            name = source.displayName,
            data = rawBytes,
            partIndex = partIndex,
            maxLines = maxLines,
            width = width,
            flags = flags,
            entryPath = entryPath
        )
        val view = if (envelope != null) {
            DrishtiBinaryDecoder.decodeEnvelope(envelope)
        } else {
            DocumentView(
                ok = false,
                isImage = false,
                isCode = false,
                isTable = false,
                isZip = false,
                isTruncated = false,
                hasNotesCapable = false,
                renderMicros = 0L,
                activePart = 0,
                imageWidth = 0,
                imageHeight = 0,
                imageChannels = 0,
                imageHasAlpha = false,
                kindLabel = "error",
                badge = "ERR",
                subtitle = "error",
                errorMessage = "Blood engine returned no envelope for ${source.displayName}",
                parts = emptyList(),
                zipEntries = emptyList(),
                lines = emptyList()
            )
        }

        var decodedImage: DecodedImage? = null
        if (view.ok && view.isImage) {
            val expectedBytes = computeExpectedRgbaBytes(view.imageWidth, view.imageHeight, MAX_IMAGE_DIM)
            val meta = IntArray(5)
            val rgba = DrishtiNative.decodeImage(
                name = source.displayName,
                data = rawBytes,
                entryPath = entryPath,
                maxDim = MAX_IMAGE_DIM,
                expectedBytes = expectedBytes,
                outMeta = meta
            )
            if (rgba != null && meta[0] > 0 && meta[1] > 0 && rgba.size >= meta[0] * meta[1] * 4) {
                val bmp = Bitmap.createBitmap(meta[0], meta[1], Bitmap.Config.ARGB_8888)
                bmp.copyPixelsFromBuffer(ByteBuffer.wrap(rgba, 0, meta[0] * meta[1] * 4))
                decodedImage = DecodedImage(
                    bitmap = bmp,
                    width = meta[0],
                    height = meta[1],
                    origWidth = meta[2],
                    origHeight = meta[3]
                )
            }
        }

        var htmlContent: String? = null
        if (view.ok && view.isHtml) {
            val htmlBytes = if (entryPath.isEmpty()) {
                rawBytes
            } else {
                DrishtiNative.extractZipEntry(source.displayName, rawBytes, entryPath)
            }
            if (htmlBytes != null) {
                htmlContent = String(htmlBytes, Charsets.UTF_8)
            }
        }

        val rss = DrishtiNative.processRssBytes()
        LoadedDocument(source, rawBytes, view, decodedImage, htmlContent, rss)
    }

    fun loadRecents(): List<RecentItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECENTS, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val cols = line.split('\t')
            if (cols.size < 4) null else RecentItem(cols[0], cols[1], cols[2], cols[3])
        }
    }

    fun recordRecent(source: FileSource.UriSource, badge: String, kind: String): List<RecentItem> {
        val current = loadRecents().filterNot { it.uriString == source.uri.toString() }
        val updated = (listOf(RecentItem(source.uri.toString(), source.displayName, badge, kind)) + current)
            .take(MAX_RECENTS)
        val encoded = updated.joinToString("\n") {
            "${it.uriString}\t${it.name.replace('\t', ' ')}\t${it.badge}\t${it.kind}"
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENTS, encoded)
            .apply()
        return updated
    }

    private fun readSourceBytes(source: FileSource): ByteArray {
        return when (source) {
            is FileSource.AssetSource -> {
                context.assets.open(source.assetPath).use { readCapped(it, MAX_LOAD_BYTES) }
            }
            is FileSource.UriSource -> {
                // Sniff prefix first so huge text logs or unsupported media (>64 MiB) never OOM.
                val prefix = readUriPrefix(source.uri, PREFIX_SNIFF_BYTES)
                val (kind, _) = DrishtiBinaryDecoder.parseDetectResult(
                    DrishtiNative.detectBytes(source.displayName, prefix)
                )
                val limit = if (source.sizeBytes > MAX_LOAD_BYTES && kind == "text") {
                    LARGE_TEXT_PREVIEW_BYTES
                } else if (source.sizeBytes > MAX_LOAD_BYTES && (kind == "audio" || kind == "video" || kind == "binary")) {
                    PREFIX_SNIFF_BYTES
                } else {
                    MAX_LOAD_BYTES
                }
                context.contentResolver.openInputStream(source.uri)?.use { stream ->
                    readCapped(stream, limit)
                } ?: ByteArray(0)
            }
        }
    }

    private fun readAssetPrefix(assetPath: String, maxBytes: Int): ByteArray = runCatching {
        context.assets.open(assetPath).use { readCapped(it, maxBytes) }
    }.getOrDefault(ByteArray(0))

    private fun readUriPrefix(uri: Uri, maxBytes: Int): ByteArray = runCatching {
        context.contentResolver.openInputStream(uri)?.use { readCapped(it, maxBytes) } ?: ByteArray(0)
    }.getOrDefault(ByteArray(0))

    private fun readCapped(stream: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(limit, 65536))
        val buf = ByteArray(16384)
        var total = 0
        while (total < limit) {
            val want = minOf(buf.size, limit - total)
            val n = stream.read(buf, 0, want)
            if (n <= 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    private fun computeExpectedRgbaBytes(w: Int, h: Int, maxDim: Int): Int {
        if (w <= 0 || h <= 0) return 0
        var dw = w.toLong()
        var dh = h.toLong()
        if (maxDim > 0 && (dw > maxDim || dh > maxDim)) {
            if (dw >= dh) {
                dw = maxDim.toLong()
                dh = maxOf(1L, h.toLong() * maxDim / w)
            } else {
                dh = maxDim.toLong()
                dw = maxOf(1L, w.toLong() * maxDim / h)
            }
        }
        val bytes = dw * dh * 4L
        return if (bytes in 1L..Int.MAX_VALUE.toLong()) bytes.toInt() else 0
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0) return ""
    if (bytes < 1024) return "$bytes B"
    if (bytes < 1024 * 1024) return "${bytes / 1024} KiB"
    val whole = bytes / (1024 * 1024)
    val tenths = ((bytes % (1024 * 1024)) * 10) / (1024 * 1024)
    return "$whole.$tenths MiB"
}

fun formatMicros(us: Long): String {
    val tenths = us / 100
    val whole = tenths / 10
    val frac = tenths % 10
    return "$whole.$frac ms"
}
