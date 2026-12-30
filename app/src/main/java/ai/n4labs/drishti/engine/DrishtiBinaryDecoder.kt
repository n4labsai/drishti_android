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
    private const val DOC_FLAG_HTML = 64
    private const val DOC_FLAG_MEDIA = 128

    fun parseDetectResult(raw: String): Pair<String, String> {
        val parts = raw.split('\n')
        val kind = parts.getOrNull(0)?.trim().orEmpty().ifEmpty { "binary" }
        val badge = parts.getOrNull(1)?.trim().orEmpty().ifEmpty { "HEX" }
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
            isHtml = (docFlags and DOC_FLAG_HTML) != 0 || badge.equals("HTML", ignoreCase = true),
            isMedia = (docFlags and DOC_FLAG_MEDIA) != 0,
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

    /**
     * Responsive default wrapping: prose documents, emails, calendars, config, plain text,
     * and HTML source wrap to fit the phone screen automatically; tables, columnar datasets,
     * hex dumps, and structured code keep horizontal scroll unless the user toggles Wrap on.
     */
    fun defaultWrapFor(doc: DocumentView): Boolean {
        return when (doc.kindLabel.lowercase()) {
            "markdown", "docx", "odt", "rtf", "epub", "pdf", "pptx", "odp", "eml", "ics", "ini" -> true
            "text" -> doc.badge.equals("TXT", ignoreCase = true) || doc.isHtml
            else -> false
        }
    }

    /**
     * Inject a mobile viewport meta tag if an HTML page does not declare one,
     * so desktop HTML files fit cleanly on narrow phone screens.
     */
    fun ensureResponsiveHtmlViewport(html: String): String {
        val lower = html.lowercase()
        if (lower.contains("name=\"viewport\"") || lower.contains("name='viewport'")) {
            return html
        }
        val meta = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"
        val headIdx = lower.indexOf("<head")
        if (headIdx >= 0) {
            val closeBracket = html.indexOf('>', startIndex = headIdx)
            if (closeBracket >= 0) {
                return html.substring(0, closeBracket + 1) + "\n" + meta + html.substring(closeBracket + 1)
            }
        }
        return "$meta\n$html"
    }

    /**
     * Split Blood's 8-character `"%6d  "` line-number prefix out of span 0 so the Android UI
     * can render a compact fixed gutter and keep wrapped continuation lines aligned with column 0.
     */
    fun extractLineNumberPrefix(line: StyledLine): Pair<String?, StyledLine> {
        if (line.spans.isEmpty()) return null to line
        val first = line.spans[0]
        val text = first.text
        if (text.length < 8) return null to line
        // Expect 0..5 leading spaces, 1..6 ASCII digits, and 2 trailing spaces at indices 6..7.
        if (text[6] != ' ' || text[7] != ' ') return null to line
        var i = 0
        while (i < 6 && text[i] == ' ') i++
        if (i == 6) return null to line
        val digitStart = i
        while (i < 6 && text[i] in '0'..'9') i++
        if (i != 6) return null to line
        val lineNo = text.substring(digitStart, 6)
        val remainder = text.substring(8)
        val newSpans = ArrayList<StyledSpan>(line.spans.size)
        if (remainder.isNotEmpty()) {
            newSpans.add(StyledSpan(first.rgb, remainder))
        }
        for (idx in 1 until line.spans.size) {
            newSpans.add(line.spans[idx])
        }
        return lineNo to StyledLine(newSpans)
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
