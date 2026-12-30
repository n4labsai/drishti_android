package ai.n4labs.drishti.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.n4labs.drishti.R
import ai.n4labs.drishti.engine.formatBytes
import ai.n4labs.drishti.engine.formatMicros
import ai.n4labs.drishti.ui.theme.DrishtiColors
import kotlinx.coroutines.launch

@Composable
fun DrishtiApp(
    viewModel: DrishtiViewModel,
    onPickFile: () -> Unit,
    onPickFolder: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var menuExpanded by remember { mutableStateOf(false) }

    // Intercept Android system Back button so viewing an artifact navigates back smoothly
    // instead of abruptly exiting the app:
    //   Search -> ZIP entry -> Previous document -> SAF parent folder -> Open file drawer -> Exit
    val interceptBack = state.searchOpen ||
        state.activeZipEntry != null ||
        state.canNavigateBackDoc ||
        (drawerState.isOpen && state.safCanGoUp) ||
        (!drawerState.isOpen && state.activeDocument != null)

    BackHandler(enabled = interceptBack) {
        when {
            state.searchOpen -> viewModel.toggleSearch()
            state.activeZipEntry != null -> viewModel.exitZipEntry()
            state.canNavigateBackDoc -> viewModel.navigateBackDocument()
            drawerState.isOpen && state.safCanGoUp -> viewModel.navigateSafUp()
            !drawerState.isOpen && state.activeDocument != null -> scope.launch { drawerState.open() }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            SidebarDrawer(
                state = state,
                onSelectTab = viewModel::selectDrawerTab,
                onOpenFilePicker = {
                    scope.launch { drawerState.close() }
                    onPickFile()
                },
                onOpenFolderPicker = {
                    scope.launch { drawerState.close() }
                    onPickFolder()
                },
                onOpenSource = { source ->
                    scope.launch { drawerState.close() }
                    viewModel.openSource(source)
                },
                onOpenRecent = { recent ->
                    scope.launch { drawerState.close() }
                    viewModel.openUri(Uri.parse(recent.uriString))
                },
                onEnterFolder = viewModel::enterSafSubfolder,
                onNavigateUp = viewModel::navigateSafUp
            )
        }
    ) {
        Scaffold(
            containerColor = DrishtiColors.Bg,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DrishtiColors.Side)
                        .statusBarsPadding()
                ) {
                    // Primary Top Toolbar (never overlaps part pills)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Open sidebar",
                                tint = DrishtiColors.Text
                            )
                        }

                        if (state.canNavigateBackDoc && state.activeZipEntry == null) {
                            IconButton(
                                onClick = { viewModel.navigateBackDocument() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Previous document",
                                    tint = DrishtiColors.Muted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        val title = state.activeZipEntry?.substringAfterLast('/')
                            ?: state.activeSource?.displayName
                            ?: "Drishti"

                        Text(
                            text = title,
                            color = DrishtiColors.Text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        state.activeDocument?.let { doc ->
                            Spacer(Modifier.width(6.dp))
                            FormatBadge(badge = doc.badge, kind = doc.kindLabel)
                        }

                        IconButton(onClick = viewModel::toggleSearch) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search in document",
                                tint = if (state.searchOpen) DrishtiColors.Accent else DrishtiColors.Muted
                            )
                        }

                        IconButton(onClick = onPickFile) {
                            Icon(
                                painter = painterResource(R.drawable.ic_folder),
                                contentDescription = "Open file",
                                tint = DrishtiColors.Muted
                            )
                        }

                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Viewer options",
                                    tint = DrishtiColors.Muted
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = DrishtiColors.Surface
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.effectiveWrapLines) "Disable Line Wrap" else "Enable Line Wrap",
                                            color = DrishtiColors.Text
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.ic_wrap), null, tint = DrishtiColors.Muted)
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.toggleWrapLines()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.showAll) "Use Line/Page Cap" else "Show Full File (--all)",
                                            color = DrishtiColors.Text
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.toggleShowAll()
                                    }
                                )
                                if (state.activeDocument?.hasNotesCapable == true) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (state.showNotes) "Hide Speaker Notes" else "Show Speaker Notes (--notes)",
                                                color = DrishtiColors.Text
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.toggleShowNotes()
                                        }
                                    )
                                }
                                if (state.activeDocument?.kindLabel == "xml") {
                                    DropdownMenuItem(
                                        text = {
                                            val label = if (state.xmlDepth == 0) "Collapse XML (--depth 2)"
                                            else "XML Depth: ${state.xmlDepth} (cycle)"
                                            Text(label, color = DrishtiColors.Text)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.cycleXmlDepth()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Open Folder (SAF)", color = DrishtiColors.Text) },
                                    onClick = {
                                        menuExpanded = false
                                        onPickFolder()
                                    }
                                )
                            }
                        }
                    }

                    // Search Bar
                    if (state.searchOpen) {
                        val matchCount = remember(state.activeDocument, state.searchQuery) {
                            val q = state.searchQuery.trim()
                            val doc = state.activeDocument
                            if (q.isEmpty() || doc == null) 0
                            else doc.lines.count { it.plainText.contains(q, ignoreCase = true) }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DrishtiColors.Surface)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = state.searchQuery,
                                onValueChange = viewModel::updateSearchQuery,
                                singleLine = true,
                                cursorBrush = SolidColor(DrishtiColors.Accent),
                                textStyle = TextStyle(
                                    color = DrishtiColors.Text,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                decorationBox = { inner ->
                                    if (state.searchQuery.isEmpty()) {
                                        Text("Find in file…", color = DrishtiColors.Muted, fontSize = 13.sp)
                                    }
                                    inner()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (state.searchQuery.isNotBlank()) {
                                Text(
                                    text = "$matchCount lines",
                                    color = DrishtiColors.Muted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close search",
                                tint = DrishtiColors.Muted,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable(onClick = viewModel::toggleSearch)
                            )
                        }
                    }

                    // Zip Breadcrumb Strip
                    if (state.activeZipEntry != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DrishtiColors.Surface)
                                .clickable(onClick = viewModel::exitZipEntry)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to archive",
                                tint = DrishtiColors.Accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${state.activeSource?.displayName ?: "archive"}  /  ${state.activeZipEntry}",
                                color = DrishtiColors.Text,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // HTML Mode Pill Strip (Page | Source | Split)
                    if (state.activeDocument?.isHtml == true && state.activeDocument?.ok == true) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DrishtiColors.Side)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HtmlModePill(
                                label = "Page",
                                selected = state.htmlViewMode == HtmlViewMode.PAGE,
                                onClick = { viewModel.setHtmlViewMode(HtmlViewMode.PAGE) }
                            )
                            HtmlModePill(
                                label = "Source",
                                selected = state.htmlViewMode == HtmlViewMode.SOURCE,
                                onClick = { viewModel.setHtmlViewMode(HtmlViewMode.SOURCE) }
                            )
                            HtmlModePill(
                                label = "Split",
                                selected = state.htmlViewMode == HtmlViewMode.SPLIT,
                                onClick = { viewModel.setHtmlViewMode(HtmlViewMode.SPLIT) }
                            )
                        }
                    }

                    // Visual Mode Pill Strip (Preview | Details) for hybrid formats (BMP, TIFF, ICO, WebP, SVG, AVIF, HEIC, Font)
                    val activeDoc = state.activeDocument
                    val hasHybridVisual = activeDoc != null &&
                        activeDoc.ok &&
                        activeDoc.isImage &&
                        state.activeImage != null &&
                        activeDoc.lines.isNotEmpty()
                    if (hasHybridVisual) {
                        val isFont = activeDoc?.kindLabel == "font"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DrishtiColors.Side)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HtmlModePill(
                                label = if (isFont) "Specimen" else "Preview",
                                selected = state.visualViewMode == VisualViewMode.PREVIEW,
                                onClick = { viewModel.setVisualViewMode(VisualViewMode.PREVIEW) }
                            )
                            HtmlModePill(
                                label = if (isFont) "Metadata" else "Details",
                                selected = state.visualViewMode == VisualViewMode.DETAILS,
                                onClick = { viewModel.setVisualViewMode(VisualViewMode.DETAILS) }
                            )
                        }
                    }

                    // Multi-part Pill Strip (Sheets, Pages, Slides, Chapters, SQLite Tables)
                    val parts = state.activeDocument?.parts.orEmpty()
                    if (parts.size > 1) {
                        val activePart = state.activeDocument?.activePart ?: 0
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DrishtiColors.Side)
                                .padding(vertical = 6.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(parts) { index, label ->
                                val selected = index == activePart && !state.showAll
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) DrishtiColors.Accent else DrishtiColors.Hover)
                                        .clickable { viewModel.selectPart(index) }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else DrishtiColors.Text,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (state.isLoading) {
                        LinearProgressIndicator(
                            color = DrishtiColors.Accent,
                            trackColor = DrishtiColors.Border,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                        )
                    } else {
                        HorizontalDivider(color = DrishtiColors.Border)
                    }
                }
            },
            bottomBar = {
                TelemetryHudBar(state = state)
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Compute accurate monospace column count for the current screen width/orientation.
                val computedCols = remember(maxWidth) {
                    (((maxWidth.value - 32f) / 7.8f).toInt()).coerceIn(32, 140)
                }
                LaunchedEffect(computedCols) {
                    viewModel.updateViewportCols(computedCols)
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    state.statusBanner?.let { banner ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DrishtiColors.ErrorBg)
                                .border(1.dp, DrishtiColors.ErrorBorder)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = banner,
                                color = DrishtiColors.Text,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = DrishtiColors.Muted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable(onClick = viewModel::dismissBanner)
                            )
                        }
                    }

                    val doc = state.activeDocument
                    val img = state.activeImage
                    val html = state.activeHtmlContent
                    val media = state.activeMedia
                    when {
                        doc != null && doc.isImage && doc.ok && img != null &&
                            (doc.lines.isEmpty() || state.visualViewMode == VisualViewMode.PREVIEW) -> {
                            ImageViewerPane(
                                decoded = img,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        doc != null && doc.isMedia && doc.ok -> {
                            if (media != null) {
                                MediaPlayerPane(media = media)
                            }
                            DocumentContentView(
                                doc = doc,
                                wrapLines = state.effectiveWrapLines,
                                searchQuery = state.searchQuery,
                                showAll = state.showAll,
                                onOpenZipEntry = viewModel::openZipEntry,
                                onLoadAll = viewModel::toggleShowAll,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        doc != null && doc.isHtml && doc.ok && html != null -> {
                            when (state.htmlViewMode) {
                                HtmlViewMode.PAGE -> {
                                    HtmlViewerPane(
                                        rawHtml = html,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                HtmlViewMode.SOURCE -> {
                                    DocumentContentView(
                                        doc = doc,
                                        wrapLines = state.effectiveWrapLines,
                                        searchQuery = state.searchQuery,
                                        showAll = state.showAll,
                                        onOpenZipEntry = viewModel::openZipEntry,
                                        onLoadAll = viewModel::toggleShowAll,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                HtmlViewMode.SPLIT -> {
                                    HtmlViewerPane(
                                        rawHtml = html,
                                        modifier = Modifier.weight(0.48f)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(DrishtiColors.Side)
                                            .border(0.5.dp, DrishtiColors.Border)
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(DrishtiColors.Accent)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "HTML SOURCE (Blood Highlighter)",
                                            color = DrishtiColors.Muted,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    DocumentContentView(
                                        doc = doc,
                                        wrapLines = state.effectiveWrapLines,
                                        searchQuery = state.searchQuery,
                                        showAll = state.showAll,
                                        onOpenZipEntry = viewModel::openZipEntry,
                                        onLoadAll = viewModel::toggleShowAll,
                                        modifier = Modifier.weight(0.52f)
                                    )
                                }
                            }
                        }
                        doc != null -> {
                            DocumentContentView(
                                doc = doc,
                                wrapLines = state.effectiveWrapLines,
                                searchQuery = state.searchQuery,
                                showAll = state.showAll,
                                onOpenZipEntry = viewModel::openZipEntry,
                                onLoadAll = viewModel::toggleShowAll,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        else -> {
                            EmptyLandingPane(
                                onPickFile = onPickFile,
                                onPickFolder = onPickFolder,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HtmlModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) DrishtiColors.Accent else DrishtiColors.Hover)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else DrishtiColors.Text,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun TelemetryHudBar(state: DrishtiUiState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DrishtiColors.Side)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = DrishtiColors.Border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                val kind = state.activeDocument?.kindLabel ?: "ready"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(DrishtiColors.Accent)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = kind,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = state.activeDocument?.subtitle ?: "See any file, instantly",
                    color = DrishtiColors.Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            val renderText = state.activeDocument?.let { formatMicros(it.renderMicros) } ?: "0.0 ms"
            val rssText = if (state.rssBytes > 0) formatBytes(state.rssBytes) else "—"
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(DrishtiColors.Surface)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "$renderText · $rssText RSS",
                    color = DrishtiColors.Text,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyLandingPane(
    onPickFile: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DrishtiColors.Bg)
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Drishti",
            color = DrishtiColors.Text,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Universal read-only file viewer powered by Blood",
            color = DrishtiColors.Muted,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onPickFile,
                colors = ButtonDefaults.buttonColors(containerColor = DrishtiColors.Accent)
            ) {
                Icon(painterResource(R.drawable.ic_file), null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open File")
            }
            Button(
                onClick = onPickFolder,
                colors = ButtonDefaults.buttonColors(containerColor = DrishtiColors.Hover)
            ) {
                Icon(painterResource(R.drawable.ic_folder), null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Folder")
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Or open the sidebar to try built-in samples",
            color = DrishtiColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.clickable(onClick = onOpenDrawer)
        )
    }
}
