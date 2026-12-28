package ai.n4labs.drishti.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import ai.n4labs.drishti.R
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.n4labs.drishti.engine.FileSource
import ai.n4labs.drishti.engine.RecentItem
import ai.n4labs.drishti.engine.SidebarEntry
import ai.n4labs.drishti.ui.theme.DrishtiColors

@Composable
fun SidebarDrawer(
    state: DrishtiUiState,
    onSelectTab: (DrawerTab) -> Unit,
    onOpenFilePicker: () -> Unit,
    onOpenFolderPicker: () -> Unit,
    onOpenSource: (FileSource) -> Unit,
    onOpenRecent: (RecentItem) -> Unit,
    onEnterFolder: (String, Uri) -> Unit,
    onNavigateUp: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = DrishtiColors.Side,
        drawerContentColor = DrishtiColors.Text,
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(DrishtiColors.Accent)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Drishti",
                        color = DrishtiColors.Text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Blood ${state.engineVersion}",
                    color = DrishtiColors.Muted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Quick SAF Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DrawerActionButton(
                    label = "Open File",
                    iconRes = R.drawable.ic_file,
                    onClick = onOpenFilePicker,
                    modifier = Modifier.weight(1f)
                )
                DrawerActionButton(
                    label = "Open Folder",
                    iconRes = R.drawable.ic_folder,
                    onClick = onOpenFolderPicker,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Section Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DrawerTabPill(
                    label = "Folder",
                    selected = state.drawerTab == DrawerTab.FOLDER,
                    onClick = { onSelectTab(DrawerTab.FOLDER) },
                    modifier = Modifier.weight(1f)
                )
                DrawerTabPill(
                    label = "Samples",
                    selected = state.drawerTab == DrawerTab.SAMPLES,
                    onClick = { onSelectTab(DrawerTab.SAMPLES) },
                    modifier = Modifier.weight(1f)
                )
                DrawerTabPill(
                    label = "Recents",
                    selected = state.drawerTab == DrawerTab.RECENTS,
                    onClick = { onSelectTab(DrawerTab.RECENTS) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = DrishtiColors.Border)

            when (state.drawerTab) {
                DrawerTab.FOLDER -> {
                    if (state.safFolderName == null) {
                        EmptyDrawerHint(
                            title = "No folder mounted",
                            subtitle = "Tap Open Folder to browse any device directory via Storage Access Framework."
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DrishtiColors.Surface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.safCanGoUp) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Parent folder",
                                    tint = DrishtiColors.Accent,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable { onNavigateUp() }
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = state.safFolderName,
                                color = DrishtiColors.Text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            items(state.safEntries, key = { "${it.isDirectory}:${it.name}" }) { entry ->
                                val active = entry.source != null && entry.source == state.activeSource
                                SidebarEntryRow(
                                    entry = entry,
                                    active = active,
                                    onClick = {
                                        if (entry.isDirectory && entry.folderUri != null) {
                                            onEnterFolder(entry.name, entry.folderUri)
                                        } else if (entry.source != null) {
                                            onOpenSource(entry.source)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                DrawerTab.SAMPLES -> {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(state.samples, key = { it.name }) { entry ->
                            val active = entry.source != null && entry.source == state.activeSource
                            SidebarEntryRow(
                                entry = entry,
                                active = active,
                                onClick = { entry.source?.let(onOpenSource) }
                            )
                        }
                    }
                }

                DrawerTab.RECENTS -> {
                    if (state.recents.isEmpty()) {
                        EmptyDrawerHint(
                            title = "No recent files yet",
                            subtitle = "Files opened via Open File, Open Folder, or Open With Drishti appear here."
                        )
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            items(state.recents, key = { it.uriString }) { recent ->
                                val active = (state.activeSource as? FileSource.UriSource)?.uri?.toString() == recent.uriString
                                SidebarEntryRow(
                                    entry = SidebarEntry(
                                        source = null,
                                        name = recent.name,
                                        isDirectory = false,
                                        badge = recent.badge,
                                        kind = recent.kind,
                                        sizeLabel = ""
                                    ),
                                    active = active,
                                    onClick = { onOpenRecent(recent) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerActionButton(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(DrishtiColors.Surface)
            .border(1.dp, DrishtiColors.Border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = DrishtiColors.Accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = DrishtiColors.Text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun DrawerTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) DrishtiColors.Accent else DrishtiColors.Hover)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else DrishtiColors.Muted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun SidebarEntryRow(
    entry: SidebarEntry,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (active) DrishtiColors.Surface else Color.Transparent)
            .clickable(onClick = onClick)
            .height(42.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(if (active) DrishtiColors.Accent else Color.Transparent)
        )
        Spacer(Modifier.width(10.dp))
        FormatBadge(
            badge = entry.badge,
            kind = entry.kind,
            isDir = entry.isDirectory
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = entry.name,
            color = if (active) Color.White else DrishtiColors.Text,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (entry.sizeLabel.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = entry.sizeLabel,
                color = DrishtiColors.Muted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(end = 12.dp)
            )
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
fun FormatBadge(
    badge: String,
    kind: String,
    isDir: Boolean = false
) {
    val bg = DrishtiColors.badgeColor(kind = kind, badge = badge, isDir = isDir)
    Box(
        modifier = Modifier
            .width(44.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = badge.take(4),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun EmptyDrawerHint(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = DrishtiColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = DrishtiColors.Muted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}
