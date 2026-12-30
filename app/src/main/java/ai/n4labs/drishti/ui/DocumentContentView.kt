package ai.n4labs.drishti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.n4labs.drishti.engine.DocumentView
import ai.n4labs.drishti.engine.DrishtiBinaryDecoder
import ai.n4labs.drishti.engine.StyledLine
import ai.n4labs.drishti.engine.ZipEntryItem
import ai.n4labs.drishti.ui.theme.DrishtiColors

@Composable
fun DocumentContentView(
    doc: DocumentView,
    wrapLines: Boolean,
    searchQuery: String,
    showAll: Boolean,
    onOpenZipEntry: (String) -> Unit,
    onLoadAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!doc.ok) {
        ErrorDocumentCard(
            kindLabel = doc.kindLabel,
            errorMessage = doc.errorMessage,
            modifier = modifier
        )
        return
    }

    if (doc.isZip && doc.zipEntries.isNotEmpty()) {
        ZipArchiveListView(
            kindLabel = doc.kindLabel,
            entries = doc.zipEntries,
            searchQuery = searchQuery,
            onOpenEntry = onOpenZipEntry,
            modifier = modifier
        )
        return
    }

    if (doc.lines.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(DrishtiColors.Bg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "(empty file)",
                color = DrishtiColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp
            )
        }
        return
    }

    val query = searchQuery.trim()
    val horizontalScroll = rememberScrollState()
    val isProseDoc = remember(doc.kindLabel) {
        doc.kindLabel in setOf("markdown", "docx", "odt", "rtf", "epub", "pdf", "pptx", "odp", "eml")
    }
    val gutterWidth = remember(doc.lines.size) {
        when {
            doc.lines.size >= 10_000 -> 48.dp
            doc.lines.size >= 1_000 -> 40.dp
            else -> 32.dp
        }
    }

    SelectionContainer {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .background(DrishtiColors.Bg),
            contentPadding = PaddingValues(vertical = 10.dp)
        ) {
            itemsIndexed(
                items = doc.lines,
                key = { index, _ -> index }
            ) { index, line ->
                val plain = line.plainText
                val isTableRule = (doc.isTable || isProseDoc) && isTableRuleLine(plain)
                val isTableHeader = (doc.isTable || isProseDoc) &&
                    index + 1 < doc.lines.size &&
                    isTableRuleLine(doc.lines[index + 1].plainText)
                val isBoxTableLine = isProseDoc && isBoxDrawingLine(plain)
                val isHeading = isHeadingLine(doc.kindLabel, plain)
                val isSectionDivider = isProseDoc && isSectionBanner(plain)
                val isMetaLine = isProseDoc && index < 8 && isMetadataLine(plain)

                if (isTableRule) {
                    HorizontalDivider(
                        color = DrishtiColors.Border,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                } else if (doc.isCode) {
                    // Clean aligned line-number gutter so wrapped lines align with text column 0.
                    val (lineNo, contentLine) = remember(line) {
                        DrishtiBinaryDecoder.extractLineNumberPrefix(line)
                    }
                    val annotated = remember(contentLine, query) {
                        buildStyledLineText(contentLine, query, isHeading = false, defaultColor = DrishtiColors.Text)
                    }
                    val rowMod = Modifier
                        .fillMaxWidth()
                        .let { m -> if (wrapLines) m else m.horizontalScroll(horizontalScroll) }
                        .padding(horizontal = 8.dp, vertical = 1.5.dp)

                    Row(
                        modifier = rowMod,
                        verticalAlignment = Alignment.Top
                    ) {
                        if (lineNo != null) {
                            Text(
                                text = lineNo,
                                color = DrishtiColors.Muted.copy(alpha = 0.72f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                lineHeight = 18.sp,
                                textAlign = TextAlign.End,
                                modifier = Modifier
                                    .width(gutterWidth)
                                    .background(DrishtiColors.Gutter, RoundedCornerShape(3.dp))
                                    .padding(end = 6.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = annotated,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            softWrap = wrapLines,
                            maxLines = if (wrapLines) Int.MAX_VALUE else 1,
                            modifier = if (wrapLines) Modifier.weight(1f) else Modifier
                        )
                    }
                } else {
                    // Prose documents (MD, DOCX, ODT, RTF, EPUB, PDF, PPTX, ODP) & structured data/tables.
                    val shouldWrapThisLine = wrapLines && !isBoxTableLine && !isTableHeader
                    val useMonospace = !isProseDoc || isBoxTableLine || isTableHeader || isMetaLine ||
                        isIndentedCodeLine(plain) || isSectionDivider
                    val rowBg = when {
                        isTableHeader -> DrishtiColors.Hover
                        isSectionDivider -> DrishtiColors.Surface
                        else -> Color.Transparent
                    }
                    val annotated = remember(line, query, isHeading, isMetaLine) {
                        buildStyledLineText(
                            line = line,
                            searchQuery = query,
                            isHeading = isHeading,
                            defaultColor = if (isMetaLine) DrishtiColors.Muted else DrishtiColors.Text
                        )
                    }

                    val rowMod = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .let { m ->
                            if (shouldWrapThisLine) m
                            else m.horizontalScroll(if (isBoxTableLine) rememberScrollState() else horizontalScroll)
                        }
                        .padding(
                            horizontal = if (isProseDoc) 16.dp else 12.dp,
                            vertical = when {
                                isHeading -> 5.dp
                                isSectionDivider -> 4.dp
                                isProseDoc -> 2.dp
                                else -> 1.5.dp
                            }
                        )

                    Row(
                        modifier = rowMod,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isHeading) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(20.dp)
                                    .background(DrishtiColors.Accent)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = annotated,
                            fontFamily = if (useMonospace) FontFamily.Monospace else FontFamily.SansSerif,
                            fontSize = when {
                                isHeading -> 16.sp
                                isMetaLine || isSectionDivider -> 12.sp
                                useMonospace -> 12.5.sp
                                else -> 14.5.sp
                            },
                            lineHeight = when {
                                isHeading -> 22.sp
                                useMonospace -> 18.sp
                                else -> 21.5.sp
                            },
                            softWrap = shouldWrapThisLine,
                            maxLines = if (shouldWrapThisLine) Int.MAX_VALUE else 1,
                            modifier = if (shouldWrapThisLine) Modifier.weight(1f) else Modifier
                        )
                    }
                }
            }

            if (doc.isTruncated && !showAll) {
                item(key = "load_all_footer") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Button(
                            onClick = onLoadAll,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DrishtiColors.Accent,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Load Full Document (--all)", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZipArchiveListView(
    kindLabel: String,
    entries: List<ZipEntryItem>,
    searchQuery: String,
    onOpenEntry: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val q = searchQuery.trim()
    val filtered = remember(entries, q) {
        if (q.isEmpty()) entries
        else entries.filter {
            it.path.contains(q, ignoreCase = true) || it.method.contains(q, ignoreCase = true)
        }
    }
    val isMailbox = kindLabel.equals("mbox", ignoreCase = true)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(DrishtiColors.Bg),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "zip_hint") {
            Text(
                text = if (isMailbox) {
                    "Tap any message to read (${filtered.size} messages)"
                } else {
                    "Tap any entry to inspect inside Drishti (${filtered.size} items)"
                },
                color = DrishtiColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        itemsIndexed(filtered, key = { index, item -> "$index:${item.path}" }) { _, entry ->
            val isFolderEntry = entry.badge == "DIR" || entry.path.endsWith("/")
            val isLinkEntry = entry.badge == "LNK"
            val canOpen = !isFolderEntry && !isLinkEntry
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DrishtiColors.Surface)
                    .border(1.dp, DrishtiColors.Border, RoundedCornerShape(8.dp))
                    .clickable(enabled = canOpen) { onOpenEntry(entry.path) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FormatBadge(
                    badge = if (isFolderEntry) "DIR" else entry.badge,
                    kind = if (isFolderEntry) "directory" else "",
                    isDir = isFolderEntry
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.path,
                        color = if (canOpen) DrishtiColors.Text else DrishtiColors.Muted,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${entry.method} · ${entry.sizeLabel}",
                        color = DrishtiColors.Muted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorDocumentCard(
    kindLabel: String,
    errorMessage: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DrishtiColors.Bg)
            .padding(20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(DrishtiColors.ErrorBg)
                .border(1.dp, DrishtiColors.ErrorBorder, RoundedCornerShape(10.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Could not render [$kindLabel]",
                color = DrishtiColors.Accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = errorMessage.ifBlank { "Malformed or unreadable file" },
                color = DrishtiColors.Text,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 19.sp
            )
        }
    }
}

private fun buildStyledLineText(
    line: StyledLine,
    searchQuery: String,
    isHeading: Boolean,
    defaultColor: Color
): AnnotatedString = buildAnnotatedString {
    for (sp in line.spans) {
        val start = length
        append(sp.text)
        val rawRgb = sp.rgb and 0x00FFFFFF
        val color = when {
            isHeading -> DrishtiColors.Text
            rawRgb == 0xD4D4D4 -> defaultColor
            else -> Color(0xFF000000.toInt() or rawRgb)
        }
        addStyle(
            style = SpanStyle(
                color = color,
                fontWeight = if (isHeading) FontWeight.Bold else FontWeight.Normal
            ),
            start = start,
            end = length
        )
    }
    if (searchQuery.isNotEmpty()) {
        val full = toString()
        var idx = full.indexOf(searchQuery, ignoreCase = true)
        while (idx >= 0) {
            addStyle(
                style = SpanStyle(
                    background = DrishtiColors.MatchHighlight,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                ),
                start = idx,
                end = idx + searchQuery.length
            )
            idx = full.indexOf(searchQuery, startIndex = idx + searchQuery.length, ignoreCase = true)
        }
    }
}

private fun isTableRuleLine(text: String): Boolean {
    if (text.isEmpty()) return false
    var dashes = 0
    for (ch in text) {
        if (ch == '-') dashes++
        else if (ch != ' ') return false
    }
    return dashes >= 3
}

private fun isBoxDrawingLine(text: String): Boolean {
    return text.contains('│') || text.contains('┼') || text.contains("───")
}

private fun isHeadingLine(kind: String, text: String): Boolean {
    val t = text.trim()
    if (t.startsWith("#")) return true
    return (kind == "markdown" || kind == "docx" || kind == "pdf" || kind == "odt") && t.startsWith("==")
}

private fun isSectionBanner(text: String): Boolean {
    val t = text.trim()
    return t.startsWith("--- ") && t.endsWith(" ---")
}

private fun isMetadataLine(text: String): Boolean {
    val t = text.trimStart()
    return t.startsWith("title: ") ||
        t.startsWith("author: ") ||
        t.startsWith("creator: ") ||
        t.startsWith("version: ") ||
        t.startsWith("pages: ") ||
        t.startsWith("words: ") ||
        t.startsWith("language: ") ||
        t.startsWith("publisher: ")
}

private fun isIndentedCodeLine(text: String): Boolean {
    return text.startsWith("  ") && !text.trimStart().startsWith("•") && !text.trimStart().startsWith("-")
}
