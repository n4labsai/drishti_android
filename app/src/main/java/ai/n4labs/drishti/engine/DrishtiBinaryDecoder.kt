package ai.n4labs.drishti.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

object DrishtiBinaryDecoder {
    private const val DOC_FLAG_IMAGE = 1
    private const val DOC_FLAG_CODE = 2
    private const val DOC_FLAG_TABLE = 4
    private const val DOC_FLAG_ZIP = 8
    private const val DOC_FLAG_TRUNCATED = 16
    private const val DOC_FLAG_HAS_NOTES = 32

    fun parseDetectResult(raw: String): Pair<String, String> {
        val parts = raw.split('\n')
        val kind = parts.getOrNull(0)?.trim().orEmpty().ifEmpty { "binary" }
        val badge = parts.getOrNull(1)?.trim().orEmpty().ifEmpty { "BIN" }
        return kind to badge
    }

    fun decodeEnvelope(bytes: ByteArray): DocumentView {
        require(bytes.size >= 26) { "Envelope too short (${bytes.size} bytes)" }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val m0 = buf.get().toInt().toChar()
        val m1 = buf.get().toInt().toChar()
        val m2 = buf.get().toInt().toChar()
        val m3 = buf.get().toInt().toChar()
        require(m0 == 'D' && m1 == 'R' && m2 == 'S' && m3 == 'H') {
            "Invalid DRSH magic"
        }

        val version = buf.short.toInt() and 0xFFFF
        require(version == 1) { "Unsupported DRSH version: $version" }

        val status = buf.get().toInt() and 0xFF
        val docFlags = buf.get().toInt() and 0xFF
        val renderUs = buf.int.toLong() and 0xFFFFFFFFL
        val activePart = buf.int
        val imageW = buf.int
        val imageH = buf.int
        val imageChannels = buf.get().toInt() and 0xFF
        val imageHasAlpha = (buf.get().toInt() and 0xFF) != 0

        val kindLabel = readLpString(buf)
        val badge = readLpString(buf)
        val subtitle = readLpString(buf)
        val errorMsg = readLpString(buf)

        val partCount = buf.int.coerceAtLeast(0)
        val parts = ArrayList<String>(partCount.coerceAtMost(4096))
        repeat(partCount) {
            parts.add(readLpString(buf))
        }

        val zipCount = buf.int.coerceAtLeast(0)
        val zipEntries = ArrayList<ZipEntryItem>(zipCount.coerceAtMost(8192))
        repeat(zipCount) {
            val path = readLpString(buf)
            val method = readLpString(buf)
            val sizeStr = readLpString(buf)
            val entryBadge = readLpString(buf)
            zipEntries.add(ZipEntryItem(path, method, sizeStr, entryBadge))
        }

        val lineCount = buf.int.coerceAtLeast(0)
        val lines = ArrayList<StyledLine>(lineCount.coerceAtMost(65536))
        repeat(lineCount) {
            val spanCount = buf.short.toInt() and 0xFFFF
            val spans = ArrayList<StyledSpan>(spanCount)
            repeat(spanCount) {
                val rgb = buf.int and 0x00FFFFFF
                val text = readLpString(buf)
                spans.add(StyledSpan(rgb, text))
            }
            lines.add(StyledLine(spans))
        }

        return DocumentView(
            ok = status == 0,
            isImage = (docFlags and DOC_FLAG_IMAGE) != 0,
            isCode = (docFlags and DOC_FLAG_CODE) != 0,
            isTable = (docFlags and DOC_FLAG_TABLE) != 0,
            isZip = (docFlags and DOC_FLAG_ZIP) != 0,
            isTruncated = (docFlags and DOC_FLAG_TRUNCATED) != 0,
            hasNotesCapable = (docFlags and DOC_FLAG_HAS_NOTES) != 0,
            renderMicros = renderUs,
            activePart = activePart,
            imageWidth = imageW,
            imageHeight = imageH,
            imageChannels = imageChannels,
            imageHasAlpha = imageHasAlpha,
            kindLabel = kindLabel,
            badge = badge,
            subtitle = subtitle,
            errorMessage = errorMsg,
            parts = parts,
            zipEntries = zipEntries,
            lines = lines
        )
    }

    private fun readLpString(buf: ByteBuffer): String {
        val len = buf.int
        require(len >= 0 && len <= buf.remaining()) {
            "Malformed length-prefixed string (len=$len, rem=${buf.remaining()})"
        }
        if (len == 0) return ""
        val raw = ByteArray(len)
        buf.get(raw)
        return String(raw, StandardCharsets.UTF_8)
    }
}
