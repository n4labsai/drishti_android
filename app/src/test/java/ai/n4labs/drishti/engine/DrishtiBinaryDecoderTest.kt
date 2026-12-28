package ai.n4labs.drishti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class DrishtiBinaryDecoderTest {

    private fun buildTestEnvelope(
        status: Int = 0,
        flags: Int = 0,
        renderUs: Int = 420,
        activePart: Int = 1,
        imageW: Int = 0,
        imageH: Int = 0,
        channels: Int = 0,
        hasAlpha: Boolean = false,
        kind: String = "xlsx",
        badge: String = "XLS",
        subtitle: String = "2 sheets · 2 KiB",
        error: String = "",
        parts: List<String> = emptyList(),
        zips: List<ZipEntryItem> = emptyList(),
        lines: List<StyledLine> = emptyList()
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun u16(v: Int) {
            val b = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()
            out.write(b)
        }
        fun u32(v: Int) {
            val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
            out.write(b)
        }
        fun str(s: String) {
            val raw = s.toByteArray(StandardCharsets.UTF_8)
            u32(raw.size)
            out.write(raw)
        }
        out.write("DRSH".toByteArray(StandardCharsets.US_ASCII))
        u16(1)
        out.write(status)
        out.write(flags)
        u32(renderUs)
        u32(activePart)
        u32(imageW)
        u32(imageH)
        out.write(channels)
        out.write(if (hasAlpha) 1 else 0)
        str(kind)
        str(badge)
        str(subtitle)
        str(error)
        u32(parts.size)
        parts.forEach(::str)
        u32(zips.size)
        zips.forEach {
            str(it.path)
            str(it.method)
            str(it.sizeLabel)
            str(it.badge)
        }
        u32(lines.size)
        lines.forEach { line ->
            u16(line.spans.size)
            line.spans.forEach { sp ->
                u32(sp.rgb)
                str(sp.text)
            }
        }
        return out.toByteArray()
    }

    @Test
    fun decodesSpreadsheetWithPartsAndStyledSpans() {
        val raw = buildTestEnvelope(
            status = 0,
            flags = 4, // table
            renderUs = 1350,
            activePart = 1,
            kind = "xlsx",
            badge = "XLS",
            subtitle = "2 sheets · 2 KiB",
            parts = listOf("People", "Stats"),
            lines = listOf(
                StyledLine(listOf(StyledSpan(0x569CD6, "metric"), StyledSpan(0xD4D4D4, "  value"))),
                StyledLine(listOf(StyledSpan(0xD4D4D4, "rows    3")))
            )
        )
        val view = DrishtiBinaryDecoder.decodeEnvelope(raw)
        assertTrue(view.ok)
        assertTrue(view.isTable)
        assertFalse(view.isImage)
        assertEquals(1350L, view.renderMicros)
        assertEquals(1, view.activePart)
        assertEquals(listOf("People", "Stats"), view.parts)
        assertEquals(2, view.lines.size)
        assertEquals("metric  value", view.lines[0].plainText)
        assertEquals(0x569CD6, view.lines[0].spans[0].rgb)
    }

    @Test
    fun decodesZipEntriesAndUnicodePaths() {
        val raw = buildTestEnvelope(
            flags = 8, // zip
            kind = "zip",
            badge = "ZIP",
            subtitle = "2 entries · 1 KiB",
            zips = listOf(
                ZipEntryItem("hello.txt", "deflate", "31 B", "TXT"),
                ZipEntryItem("दृष्टि/note.md", "stored", "46 B", "MD")
            )
        )
        val view = DrishtiBinaryDecoder.decodeEnvelope(raw)
        assertTrue(view.ok)
        assertTrue(view.isZip)
        assertEquals(2, view.zipEntries.size)
        assertEquals("दृष्टि/note.md", view.zipEntries[1].path)
        assertEquals("MD", view.zipEntries[1].badge)
    }

    @Test
    fun decodesErrorEnvelopeCleanly() {
        val raw = buildTestEnvelope(
            status = 1,
            kind = "pdf",
            badge = "PDF",
            subtitle = "error",
            error = "drishti: broken.pdf: truncated PDF: missing %%EOF"
        )
        val view = DrishtiBinaryDecoder.decodeEnvelope(raw)
        assertFalse(view.ok)
        assertEquals("pdf", view.kindLabel)
        assertTrue(view.errorMessage.contains("missing %%EOF"))
    }

    @Test
    fun parsesDetectPairs() {
        assertEquals("audio" to "AUD", DrishtiBinaryDecoder.parseDetectResult("audio\nAUD"))
        assertEquals("text" to "PY", DrishtiBinaryDecoder.parseDetectResult("text\nPY"))
        assertEquals("binary" to "BIN", DrishtiBinaryDecoder.parseDetectResult(""))
    }

    @Test
    fun decodesRealBloodGeneratedEnvelopes() {
        fun loadRes(name: String): ByteArray {
            val stream = javaClass.classLoader!!.getResourceAsStream("blood_envelopes/$name")
                ?: error("Missing test resource blood_envelopes/$name")
            return stream.use { it.readBytes() }
        }

        val xlsx = DrishtiBinaryDecoder.decodeEnvelope(loadRes("sample.xlsx.drsh"))
        assertTrue(xlsx.ok)
        assertTrue(xlsx.isTable)
        assertEquals("xlsx", xlsx.kindLabel)
        assertEquals("XLS", xlsx.badge)
        assertEquals(listOf("People", "Stats"), xlsx.parts)
        assertEquals(1, xlsx.activePart)
        assertTrue(xlsx.lines.any { it.plainText.contains("metric") })

        val pdf = DrishtiBinaryDecoder.decodeEnvelope(loadRes("sample.pdf.drsh"))
        assertTrue(pdf.ok)
        assertEquals("pdf", pdf.kindLabel)
        assertEquals(listOf("Page 1", "Page 2"), pdf.parts)
        assertTrue(pdf.lines.any { it.plainText.contains("Drishti Wave 2 PDF") })

        val zip = DrishtiBinaryDecoder.decodeEnvelope(loadRes("sample.zip.drsh"))
        assertTrue(zip.ok)
        assertTrue(zip.isZip)
        assertEquals(3, zip.zipEntries.size)
        assertTrue(zip.zipEntries.any { it.path == "hello.txt" })

        val png = DrishtiBinaryDecoder.decodeEnvelope(loadRes("sample_art.png.drsh"))
        assertTrue(png.ok)
        assertTrue(png.isImage)
        assertEquals(640, png.imageWidth)
        assertEquals(400, png.imageHeight)
        assertEquals(4, png.imageChannels)
        assertTrue(png.imageHasAlpha)

        val rtfErr = DrishtiBinaryDecoder.decodeEnvelope(loadRes("truncated.rtf.drsh"))
        assertFalse(rtfErr.ok)
        assertEquals("rtf", rtfErr.kindLabel)
        assertTrue(rtfErr.errorMessage.contains("truncated"))
    }

    @Test
    fun selectsResponsiveWrapDefaultsByFormat() {
        val mdDoc = DrishtiBinaryDecoder.decodeEnvelope(buildTestEnvelope(kind = "markdown", badge = "MD"))
        val docxDoc = DrishtiBinaryDecoder.decodeEnvelope(buildTestEnvelope(kind = "docx", badge = "DOC"))
        val txtDoc = DrishtiBinaryDecoder.decodeEnvelope(buildTestEnvelope(kind = "text", badge = "TXT", flags = 2))
        val pyDoc = DrishtiBinaryDecoder.decodeEnvelope(buildTestEnvelope(kind = "text", badge = "PY", flags = 2))
        val htmlDoc = DrishtiBinaryDecoder.decodeEnvelope(buildTestEnvelope(kind = "text", badge = "HTML", flags = 2 or 64))
        val xlsxDoc = DrishtiBinaryDecoder.decodeEnvelope(buildTestEnvelope(kind = "xlsx", badge = "XLS", flags = 4))

        assertTrue(DrishtiBinaryDecoder.defaultWrapFor(mdDoc))
        assertTrue(DrishtiBinaryDecoder.defaultWrapFor(docxDoc))
        assertTrue(DrishtiBinaryDecoder.defaultWrapFor(txtDoc))
        assertTrue(DrishtiBinaryDecoder.defaultWrapFor(htmlDoc))
        assertTrue(htmlDoc.isHtml)
        assertFalse(DrishtiBinaryDecoder.defaultWrapFor(pyDoc))
        assertFalse(DrishtiBinaryDecoder.defaultWrapFor(xlsxDoc))
    }

    @Test
    fun injectsResponsiveViewportForHtmlWithoutViewportMeta() {
        val bare = "<html><head><title>Hi</title></head><body>Hello</body></html>"
        val injected = DrishtiBinaryDecoder.ensureResponsiveHtmlViewport(bare)
        assertTrue(injected.contains("name=\"viewport\""))
        assertTrue(injected.contains("<head>\n<meta name=\"viewport\""))

        val existing = "<html><head><meta name=\"viewport\" content=\"width=device-width\"></head><body>Hi</body></html>"
        assertEquals(existing, DrishtiBinaryDecoder.ensureResponsiveHtmlViewport(existing))
    }

    @Test
    fun extractsAlignedLineNumberPrefixFromCodeLines() {
        val line = StyledLine(listOf(StyledSpan(0xD4D4D4, "    12  "), StyledSpan(0x569CD6, "pub fn main()")))
        val (num, content) = DrishtiBinaryDecoder.extractLineNumberPrefix(line)
        assertEquals("12", num)
        assertEquals("pub fn main()", content.plainText)

        val prose = StyledLine(listOf(StyledSpan(0xD4D4D4, "Regular paragraph line")))
        val (noNum, unchanged) = DrishtiBinaryDecoder.extractLineNumberPrefix(prose)
        assertEquals(null, noNum)
        assertEquals("Regular paragraph line", unchanged.plainText)
    }
}
