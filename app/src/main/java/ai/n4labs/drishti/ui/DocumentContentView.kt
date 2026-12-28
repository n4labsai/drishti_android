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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.n4labs.drishti.engine.DocumentView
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

    SelectionContainer {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .background(DrishtiColors.Bg),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            itemsIndexed(
                items = doc.lines,
                key = { index, _ -> index }
            ) { index, line ->
                val plain = line.plainText
                val isTableRule = doc.isTable && isTableRuleLine(plain)
                val isTableHeader = doc.isTable &&
                    index + 1 < doc.lines.size &&
                    isTableRuleLine(doc.lines[index + 1].plainText)
                val isHeading = isHeadingLine(doc.kindLabel, plain)

                if (isTableRule) {
                    HorizontalDivider(
                        color = DrishtiColors.Border,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                } else {
                    val rowBg = when {
                        isTableHeader -> DrishtiColors.Hover
                        else -> Color.Transparent
                    }
                    val annotated = remember(line, query, isHeading) {
                        buildStyledLineText(line, query, isHeading)
                    }
                    val lineModifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .let { m ->
                            if (wrapLines) m else m.horizontalScroll(horizontalScroll)
                        }
                        .padding(horizontal = 12.dp, vertical = 1.5.dp)

                    Row(
                        modifier = lineModifier,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isHeading) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(18.dp)
                                    .background(DrishtiColors.Accent)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = annotated,
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isHeading) 14.sp else 12.5.sp,
                            lineHeight = if (isHeading) 20.sp else 18.sp,
                            softWrap = wrapLines,
                            maxLines = if (wrapLines) Int.MAX_VALUE else 1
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
    entries: List<ZipEntryItem>,
    searchQuery: String,
    onOpenEntry: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val q = searchQuery.trim()
    val filtered = remember(entries, q) {
        if (q.isEmpty()) entries
        else entries.filter { it.path.contains(q, ignoreCase = true) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(DrishtiColors.Bg),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "zip_hint") {
            Text(
                text = "Tap any entry to inspect inside Drishti (${filtered.size} items)",
                color = DrishtiColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        items(filtered, key = { it.path }) { entry ->
            val isFolderEntry = entry.path.endsWith("/")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DrishtiColors.Surface)
                    .border(1.dp, DrishtiColors.Border, RoundedCornerShape(8.dp))
                    .clickable(enabled = !isFolderEntry) { onOpenEntry(entry.path) }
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
                        color = DrishtiColors.Text,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${entry.method} · ${entry.sizeLabel}",
                        color = DrishtiColors.Muted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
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
    isHeading: Boolean
): AnnotatedString = buildAnnotatedString {
    for (sp in line.spans) {
        val start = length
        append(sp.text)
        val color = if (isHeading) DrishtiColors.Text else Color(0xFF000000.toInt() or (sp.rgb and 0x00FFFFFF))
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

private fun isHeadingLine(kind: String, text: String): Boolean {
    val t = text.trim()
    if (t.startsWith("#")) return true
    return (kind == "markdown" || kind == "docx" || kind == "pdf" || kind == "odt") && t.startsWith("==")
}
