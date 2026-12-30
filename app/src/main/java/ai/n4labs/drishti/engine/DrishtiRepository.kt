package ai.n4labs.drishti.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

data class LoadedDocument(
    val source: FileSource,
    val rawBytes: ByteArray,
    val view: DocumentView,
    val image: DecodedImage?,
    val htmlContent: String? = null,
    val mediaPreview: MediaPreview? = null,
    val rssBytes: Long
)

class DrishtiRepository(private val context: Context) {

    companion object {
        private const val MAX_LOAD_BYTES = 64 * 1024 * 1024
        private const val LARGE_TEXT_PREVIEW_BYTES = 512 * 1024
        private const val LARGE_MEDIA_HEADER_BYTES = 2 * 1024 * 1024
        private const val PREFIX_SNIFF_BYTES = 512
        private const val MAX_IMAGE_DIM = 2048
        private const val STORYBOARD_FRAMES = 4
        private const val STORYBOARD_W = 320
        private const val STORYBOARD_H = 180
        private const val PREFS_NAME = "drishti_recents"
        private const val KEY_RECENTS = "items_v1"
        private const val MAX_RECENTS = 20

        private val VIDEO_KINDS = setOf("mp4", "mov", "mkv", "webm", "avi", "video")
        private val AUDIO_KINDS = setOf("wav", "mp3", "flac", "ogg", "opus", "m4a", "aac", "audio")
    }

    suspend fun engineVersion(): String = withContext(Dispatchers.Default) {
        runCatching { DrishtiNative.version() }.getOrDefault("0.2.0-android")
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
                    origHeight = meta[3],
                    decoderLabel = "Blood"
                )
            } else {
                // Native Android ImageDecoder fallback (API 28+) for AVIF, HEIC, animated WebP,
                // or JPEG-compressed TIFFs — no ffmpeg needed.
                val payloadBytes = if (entryPath.isEmpty()) {
                    rawBytes
                } else {
                    DrishtiNative.extractZipEntry(source.displayName, rawBytes, entryPath)
                }
                if (payloadBytes != null && payloadBytes.isNotEmpty()) {
                    decodedImage = decodeWithAndroidImageDecoder(payloadBytes)
                }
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

        var mediaPreview: MediaPreview? = null
        if (view.ok && view.isMedia) {
            mediaPreview = withContext(Dispatchers.IO) {
                extractMediaPreview(source, rawBytes, view.kindLabel, entryPath)
            }
        }

        val rss = DrishtiNative.processRssBytes()
        LoadedDocument(source, rawBytes, view, decodedImage, htmlContent, mediaPreview, rss)
    }

    private fun decodeWithAndroidImageDecoder(bytes: ByteArray): DecodedImage? = runCatching {
        var origW = 0
        var origH = 0
        val src = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        val bmp = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            origW = info.size.width
            origH = info.size.height
            if (origW > MAX_IMAGE_DIM || origH > MAX_IMAGE_DIM) {
                val scale = MAX_IMAGE_DIM.toFloat() / max(origW, origH).toFloat()
                val dstW = (origW * scale).roundToInt().coerceAtLeast(1)
                val dstH = (origH * scale).roundToInt().coerceAtLeast(1)
                decoder.setTargetSize(dstW, dstH)
            }
        }
        DecodedImage(
            bitmap = bmp,
            width = bmp.width,
            height = bmp.height,
            origWidth = if (origW > 0) origW else bmp.width,
            origHeight = if (origH > 0) origH else bmp.height,
            decoderLabel = "Android ImageDecoder"
        )
    }.getOrNull()

    private fun extractMediaPreview(
        source: FileSource,
        rawBytes: ByteArray,
        kindLabel: String,
        entryPath: String
    ): MediaPreview {
        val isVideo = kindLabel.lowercase() in VIDEO_KINDS
        var playbackUri: Uri? = null
        var playbackFilePath: String? = null

        if (entryPath.isEmpty() && source is FileSource.UriSource) {
            playbackUri = source.uri
        } else {
            val mediaBytes = if (entryPath.isEmpty()) {
                rawBytes
            } else {
                DrishtiNative.extractZipEntry(source.displayName, rawBytes, entryPath)
            }
            if (mediaBytes != null && mediaBytes.isNotEmpty()) {
                val safeExt = kindLabel.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty { "bin" }
                val cacheFile = File(context.cacheDir, "drishti_media_preview.$safeExt")
                runCatching {
                    cacheFile.writeBytes(mediaBytes)
                    playbackFilePath = cacheFile.absolutePath
                }
            }
        }

        var durationMs = 0L
        var coverArt: Bitmap? = null
        val storyboard = ArrayList<Bitmap>(STORYBOARD_FRAMES)

        val retriever = MediaMetadataRetriever()
        try {
            if (playbackUri != null) {
                retriever.setDataSource(context, playbackUri)
            } else if (playbackFilePath != null) {
                retriever.setDataSource(playbackFilePath)
            } else {
                return MediaPreview(isVideo = isVideo)
            }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L

            if (!isVideo) {
                val pic = retriever.embeddedPicture
                if (pic != null && pic.isNotEmpty()) {
                    coverArt = decodeScaledBytes(pic, 256)
                }
            } else {
                val durationUs = durationMs * 1000L
                val timestampsUs = if (durationUs > 500_000L) {
                    (0 until STORYBOARD_FRAMES).map { i ->
                        ((i + 0.5) / STORYBOARD_FRAMES * durationUs).toLong()
                    }
                } else {
                    listOf(0L)
                }
                for (ts in timestampsUs) {
                    val frame = runCatching {
                        retriever.getScaledFrameAtTime(
                            ts,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            STORYBOARD_W,
                            STORYBOARD_H
                        )
                    }.getOrNull()
                    if (frame != null) {
                        storyboard.add(frame)
                    }
                }
            }
        } catch (_: Throwable) {
            // Synthetic or unsupported codecs still render Blood metadata cleanly.
        } finally {
            runCatching { retriever.release() }
        }

        return MediaPreview(
            playbackUri = playbackUri,
            playbackFilePath = playbackFilePath,
            isVideo = isVideo,
            durationMs = durationMs,
            coverArt = coverArt,
            storyboard = storyboard
        )
    }

    private fun decodeScaledBytes(bytes: ByteArray, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return@runCatching null
        var sample = 1
        while (w / sample > maxDim || h / sample > maxDim) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
        })
    }.getOrNull()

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
                // Sniff prefix first so huge logs or multi-hundred-MiB media never OOM.
                val prefix = readUriPrefix(source.uri, PREFIX_SNIFF_BYTES)
                val (kind, _) = DrishtiBinaryDecoder.parseDetectResult(
                    DrishtiNative.detectBytes(source.displayName, prefix)
                )
                val lowerKind = kind.lowercase()
                val limit = when {
                    source.sizeBytes > MAX_LOAD_BYTES && lowerKind == "text" -> LARGE_TEXT_PREVIEW_BYTES
                    source.sizeBytes > MAX_LOAD_BYTES &&
                        (lowerKind in AUDIO_KINDS || lowerKind in VIDEO_KINDS || lowerKind == "binary") -> LARGE_MEDIA_HEADER_BYTES
                    else -> MAX_LOAD_BYTES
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
