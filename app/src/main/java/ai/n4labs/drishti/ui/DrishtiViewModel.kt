package ai.n4labs.drishti.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ai.n4labs.drishti.engine.DecodedImage
import ai.n4labs.drishti.engine.DocumentView
import ai.n4labs.drishti.engine.DrishtiNative
import ai.n4labs.drishti.engine.DrishtiRepository
import ai.n4labs.drishti.engine.FileSource
import ai.n4labs.drishti.engine.RecentItem
import ai.n4labs.drishti.engine.SidebarEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DrawerTab { FOLDER, SAMPLES, RECENTS }

data class DrishtiUiState(
    val engineVersion: String = "0.1.0-android",
    val isLoading: Boolean = false,
    val activeSource: FileSource? = null,
    val activeDocument: DocumentView? = null,
    val activeImage: DecodedImage? = null,
    val activeZipEntry: String? = null,
    val showAll: Boolean = false,
    val showNotes: Boolean = false,
    val wrapLines: Boolean = false,
    val xmlDepth: Int = 0,
    val searchOpen: Boolean = false,
    val searchQuery: String = "",
    val rssBytes: Long = 0L,
    val drawerTab: DrawerTab = DrawerTab.SAMPLES,
    val samples: List<SidebarEntry> = emptyList(),
    val recents: List<RecentItem> = emptyList(),
    val safFolderName: String? = null,
    val safEntries: List<SidebarEntry> = emptyList(),
    val safCanGoUp: Boolean = false,
    val statusBanner: String? = null
)

class DrishtiViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = DrishtiRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(DrishtiUiState())
    val uiState: StateFlow<DrishtiUiState> = _uiState.asStateFlow()

    // Cached bytes of the currently open file for instant (<1 ms) sheet/page/slide/zip switches.
    private var cachedSource: FileSource? = null
    private var cachedBytes: ByteArray? = null
    private val safStack = ArrayDeque<Pair<String, Uri>>()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            val ver = repo.engineVersion()
            val samples = repo.listBuiltInSamples()
            val recents = repo.loadRecents()
            val rss = repo.currentRssBytes()
            _uiState.update {
                it.copy(
                    engineVersion = ver,
                    samples = samples,
                    recents = recents,
                    rssBytes = rss
                )
            }
            // Open sample.xlsx by default if no external intent has already loaded a file.
            if (_uiState.value.activeSource == null) {
                val initial = samples.firstOrNull { it.name == "sample.xlsx" } ?: samples.firstOrNull()
                initial?.source?.let { openSource(it) }
            }
        }
    }

    fun selectDrawerTab(tab: DrawerTab) {
        _uiState.update { it.copy(drawerTab = tab) }
    }

    fun openUri(uri: Uri) {
        val source = repo.resolveUriSource(uri)
        openSource(source)
    }

    fun openSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, statusBanner = null) }
            runCatching { repo.listSafFolder(treeUri) }
                .onSuccess { (name, entries) ->
                    safStack.clear()
                    safStack.addLast(name to treeUri)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            drawerTab = DrawerTab.FOLDER,
                            safFolderName = name,
                            safEntries = entries,
                            safCanGoUp = false
                        )
                    }
                    // Auto-open the first file in the selected folder if nothing is open yet.
                    if (_uiState.value.activeSource == null) {
                        entries.firstOrNull { !it.isDirectory }?.source?.let { openSource(it) }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, statusBanner = "Could not open folder: ${err.message}")
                    }
                }
        }
    }

    fun enterSafSubfolder(name: String, folderUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            runCatching { repo.listSafFolder(folderUri) }
                .onSuccess { (_, entries) ->
                    safStack.addLast(name to folderUri)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            safFolderName = name,
                            safEntries = entries,
                            safCanGoUp = safStack.size > 1
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, statusBanner = err.message) }
                }
        }
    }

    fun navigateSafUp() {
        if (safStack.size <= 1) return
        safStack.removeLast()
        val (parentName, parentUri) = safStack.last()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            runCatching { repo.listSafFolder(parentUri) }
                .onSuccess { (_, entries) ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            safFolderName = parentName,
                            safEntries = entries,
                            safCanGoUp = safStack.size > 1
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, statusBanner = err.message) }
                }
        }
    }

    fun openSource(source: FileSource) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    activeSource = source,
                    activeZipEntry = null,
                    showAll = false,
                    xmlDepth = 0,
                    statusBanner = null
                )
            }
            val flags = currentFlags(showAll = false, showNotes = _uiState.value.showNotes, xmlDepth = 0)
            runCatching {
                repo.loadSource(source = source, partIndex = 0, maxLines = 2000, width = 80, flags = flags)
            }.onSuccess { loaded ->
                cachedSource = loaded.source
                cachedBytes = loaded.rawBytes
                val updatedRecents = if (source is FileSource.UriSource) {
                    repo.recordRecent(source, loaded.view.badge, loaded.view.kindLabel)
                } else {
                    _uiState.value.recents
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        activeSource = loaded.source,
                        activeDocument = loaded.view,
                        activeImage = loaded.image,
                        rssBytes = loaded.rssBytes,
                        recents = updatedRecents
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusBanner = "Failed to open ${source.displayName}: ${err.message}"
                    )
                }
            }
        }
    }

    fun selectPart(partIndex: Int) {
        rerenderCached(partIndex = partIndex)
    }

    fun openZipEntry(entryPath: String) {
        _uiState.update { it.copy(activeZipEntry = entryPath, showAll = false) }
        rerenderCached(partIndex = 0, entryPath = entryPath, showAll = false)
    }

    fun exitZipEntry() {
        _uiState.update { it.copy(activeZipEntry = null, showAll = false) }
        rerenderCached(partIndex = 0, entryPath = "", showAll = false)
    }

    fun toggleShowAll() {
        val next = !_uiState.value.showAll
        _uiState.update { it.copy(showAll = next) }
        rerenderCached(partIndex = _uiState.value.activeDocument?.activePart ?: 0, showAll = next)
    }

    fun toggleShowNotes() {
        val next = !_uiState.value.showNotes
        _uiState.update { it.copy(showNotes = next) }
        rerenderCached(partIndex = _uiState.value.activeDocument?.activePart ?: 0, showNotes = next)
    }

    fun toggleWrapLines() {
        _uiState.update { it.copy(wrapLines = !it.wrapLines) }
    }

    fun cycleXmlDepth() {
        val next = when (_uiState.value.xmlDepth) {
            0 -> 2
            2 -> 4
            else -> 0
        }
        _uiState.update { it.copy(xmlDepth = next) }
        rerenderCached(partIndex = 0, xmlDepth = next)
    }

    fun toggleSearch() {
        _uiState.update {
            if (it.searchOpen) it.copy(searchOpen = false, searchQuery = "")
            else it.copy(searchOpen = true)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun rerenderCached(
        partIndex: Int,
        entryPath: String = _uiState.value.activeZipEntry.orEmpty(),
        showAll: Boolean = _uiState.value.showAll,
        showNotes: Boolean = _uiState.value.showNotes,
        xmlDepth: Int = _uiState.value.xmlDepth
    ) {
        val src = cachedSource ?: return
        val bytes = cachedBytes ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val flags = currentFlags(showAll, showNotes, xmlDepth)
            runCatching {
                repo.renderLoadedBytes(
                    source = src,
                    rawBytes = bytes,
                    partIndex = partIndex,
                    maxLines = if (showAll) 0 else 2000,
                    width = 80,
                    flags = flags,
                    entryPath = entryPath
                )
            }.onSuccess { loaded ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        activeDocument = loaded.view,
                        activeImage = loaded.image,
                        rssBytes = loaded.rssBytes
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, statusBanner = err.message) }
            }
        }
    }

    private fun currentFlags(showAll: Boolean, showNotes: Boolean, xmlDepth: Int): Int {
        var f = 0
        if (showAll) f = f or DrishtiNative.FLAG_ALL
        if (showNotes) f = f or DrishtiNative.FLAG_NOTES
        if (xmlDepth > 0) f = f or DrishtiNative.depthFlag(xmlDepth)
        return f
    }
}
