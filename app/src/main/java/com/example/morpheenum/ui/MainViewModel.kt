package com.example.morpheenum.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.morpheenum.data.apps.InstalledAppsRepository
import com.example.morpheenum.data.catalog.CatalogRepository
import com.example.morpheenum.data.catalog.MatchedSource
import com.example.morpheenum.data.catalog.PatchSourceMatcher
import com.example.morpheenum.data.known.AddedSourcesStore
import com.example.morpheenum.data.known.MorpheSourcesReader
import com.example.morpheenum.data.known.SourceKeys
import com.example.morpheenum.data.queue.AddQueue
import com.example.morpheenum.data.queue.QueueItem
import com.example.morpheenum.data.queue.QueueStatus
import com.example.morpheenum.data.queue.QueueStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Phase { HOME, SCANNING, FETCHING, REVIEW, ADDING, DONE }

sealed interface UiError {
    data class CatalogFailed(val detail: String) : UiError
    data class LaunchFailed(val repo: String) : UiError
}

data class SourceRow(
    val source: MatchedSource,
    /** Labels of the installed apps this source patches. */
    val appLabels: List<String>,
    /** Morphe already has it (root read), or MorpheEnum opened it before. */
    val alreadyAdded: Boolean = false,
)

/** Where the "already added" information came from in the last scan. */
enum class KnownSource { MORPHE, HISTORY }

/** Why the root read of Morphe's sources didn't work; the scan then falls back to history. */
enum class RootProblem { NO_ROOT, PERMISSION_DENIED, NO_DATABASE, FAILED }

data class UiState(
    val phase: Phase = Phase.HOME,
    val includeSystem: Boolean = false,
    val autoContinue: Boolean = false,
    /** Read Morphe's own source list with root to find already-added sources. */
    val useRoot: Boolean = false,
    /** Number of sources in MorpheEnum's own added history. */
    val historyCount: Int = 0,
    val installedCount: Int = 0,
    val knownSource: KnownSource = KnownSource.HISTORY,
    val rootProblem: RootProblem? = null,
    /** Review screen: also list sources that are already added. */
    val showAlreadyAdded: Boolean = false,
    val sources: List<SourceRow> = emptyList(),
    /** Selected sources, keyed by deepLink. */
    val selected: Set<String> = emptySet(),
    val staleCatalog: Boolean = false,
    val queue: AddQueue? = null,
    /** A link was opened and we are waiting for the user to come back from Morphe. */
    val awaitingReturn: Boolean = false,
    val error: UiError? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val appsRepository = InstalledAppsRepository(application.packageManager)
    private val catalogRepository = CatalogRepository(application.cacheDir)
    private val queueStore = QueueStore(application.filesDir)
    private val addedStore = AddedSourcesStore(application.filesDir)
    private val morpheReader = MorpheSourcesReader(application.cacheDir)

    private val _state = MutableStateFlow(
        UiState(
            includeSystem = prefs.getBoolean(KEY_INCLUDE_SYSTEM, false),
            autoContinue = prefs.getBoolean(KEY_AUTO_CONTINUE, false),
            useRoot = prefs.getBoolean(KEY_USE_ROOT, false),
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _launchRequests = Channel<String>(Channel.BUFFERED)
    /** Deep links the activity should open with ACTION_VIEW. */
    val launchRequests = _launchRequests.receiveAsFlow()

    /** Set once the activity was stopped after a launch, so the next resume means "came back". */
    private var leftForLaunch = false
    private var scanJob: Job? = null

    init {
        refreshHistoryCount()
        viewModelScope.launch {
            val saved = queueStore.load() ?: return@launch
            if (saved.isFinished) {
                queueStore.clear()
            } else if (_state.value.phase == Phase.HOME) {
                _state.update { it.copy(phase = Phase.ADDING, queue = saved) }
            }
        }
    }

    // region Settings

    fun setIncludeSystem(value: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_SYSTEM, value).apply()
        _state.update { it.copy(includeSystem = value) }
    }

    fun setAutoContinue(value: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CONTINUE, value).apply()
        _state.update { it.copy(autoContinue = value) }
    }

    fun setUseRoot(value: Boolean) {
        prefs.edit().putBoolean(KEY_USE_ROOT, value).apply()
        _state.update { it.copy(useRoot = value) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            addedStore.clear()
            refreshHistoryCount()
        }
    }

    private fun refreshHistoryCount() {
        viewModelScope.launch {
            val count = addedStore.load().size
            _state.update { it.copy(historyCount = count) }
        }
    }

    // endregion

    // region Scan & lookup

    fun scan() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            _state.update { it.copy(phase = Phase.SCANNING, error = null, installedCount = 0) }
            val apps = appsRepository.load(_state.value.includeSystem)
            val labels = apps.associate { it.packageName to it.label }
            _state.update { it.copy(phase = Phase.FETCHING, installedCount = apps.size) }

            val result = try {
                catalogRepository.fetch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(phase = Phase.HOME, error = UiError.CatalogFailed(e.message ?: e.javaClass.simpleName))
                }
                return@launch
            }

            val known = knownKeys()
            val rows = PatchSourceMatcher.match(result.catalog, labels.keys).map { source ->
                SourceRow(
                    source = source,
                    appLabels = source.matchedPackages.map { labels[it] ?: it },
                    alreadyAdded = SourceKeys.fromDeepLink(source.deepLink) in known.keys,
                )
            }
            _state.update {
                it.copy(
                    phase = Phase.REVIEW,
                    sources = rows,
                    selected = rows.filterNot { row -> row.alreadyAdded }
                        .mapTo(LinkedHashSet()) { row -> row.source.deepLink },
                    staleCatalog = result.fromStaleCache,
                    knownSource = known.source,
                    rootProblem = known.rootProblem,
                    showAlreadyAdded = false,
                )
            }
        }
    }

    private data class Known(val keys: Set<String>, val source: KnownSource, val rootProblem: RootProblem?)

    /**
     * Keys of sources already added. With root and a readable Morphe database, Morphe's own list is
     * authoritative; otherwise MorpheEnum's history of sources it opened.
     */
    private suspend fun knownKeys(): Known {
        if (_state.value.useRoot) {
            val problem = when (val read = morpheReader.read()) {
                is MorpheSourcesReader.Result.Success -> return Known(read.keys, KnownSource.MORPHE, null)
                MorpheSourcesReader.Result.RootUnavailable -> RootProblem.NO_ROOT
                MorpheSourcesReader.Result.PermissionDenied -> RootProblem.PERMISSION_DENIED
                MorpheSourcesReader.Result.NoDatabase -> RootProblem.NO_DATABASE
                is MorpheSourcesReader.Result.Failed -> RootProblem.FAILED
            }
            return Known(addedStore.keys(), KnownSource.HISTORY, problem)
        }
        return Known(addedStore.keys(), KnownSource.HISTORY, null)
    }

    fun setShowAlreadyAdded(value: Boolean) = _state.update { it.copy(showAlreadyAdded = value) }

    fun toggle(deepLink: String) = _state.update {
        it.copy(selected = if (deepLink in it.selected) it.selected - deepLink else it.selected + deepLink)
    }

    /** Selects every source currently listed (already-added ones only when they are shown). */
    fun selectAll() = _state.update { s ->
        s.copy(selected = s.sources.filter { s.showAlreadyAdded || !it.alreadyAdded }
            .mapTo(LinkedHashSet()) { it.source.deepLink })
    }

    fun selectNone() = _state.update { it.copy(selected = emptySet()) }

    fun backToHome() = _state.update { it.copy(phase = Phase.HOME, error = null) }

    // endregion

    // region Add queue

    fun startAdding() {
        val s = _state.value
        val items = s.sources
            .filter { it.source.deepLink in s.selected && (s.showAlreadyAdded || !it.alreadyAdded) }
            .map { QueueItem(it.source.bundle.repo, it.source.bundle.source, it.source.deepLink) }
        if (items.isEmpty()) return
        val queue = AddQueue(items)
        _state.update { it.copy(phase = Phase.ADDING, queue = queue, awaitingReturn = false, error = null) }
        persist(queue)
    }

    /** Opens the next pending source in Morphe. */
    fun addNext() {
        val queue = _state.value.queue ?: return
        val index = queue.nextIndex
        if (index == -1) return finishIfDone()
        _state.update { it.copy(error = null) }
        _launchRequests.trySend(queue.items[index].deepLink)
    }

    fun skipNext() {
        val queue = _state.value.queue ?: return
        val index = queue.nextIndex
        if (index == -1) return
        updateQueue(queue.withStatus(index, QueueStatus.SKIPPED))
        finishIfDone()
    }

    fun stopQueue() {
        viewModelScope.launch { queueStore.clear() }
        leftForLaunch = false
        _state.update {
            it.copy(
                phase = if (it.sources.isEmpty()) Phase.HOME else Phase.REVIEW,
                queue = null,
                awaitingReturn = false,
            )
        }
    }

    fun finish() {
        viewModelScope.launch { queueStore.clear() }
        _state.update { it.copy(phase = Phase.HOME, queue = null, awaitingReturn = false) }
    }

    /** The activity started the link for [deepLink]. */
    fun onLaunched(deepLink: String) {
        val queue = _state.value.queue ?: return
        val index = queue.items.indexOfFirst { it.deepLink == deepLink && it.status == QueueStatus.PENDING }
        if (index == -1) return
        leftForLaunch = false
        updateQueue(queue.withStatus(index, QueueStatus.OPENED))
        viewModelScope.launch {
            addedStore.add(deepLink)
            refreshHistoryCount()
        }
        _state.update { it.copy(awaitingReturn = true) }
    }

    fun onLaunchFailed(deepLink: String) {
        val repo = _state.value.queue?.items?.firstOrNull { it.deepLink == deepLink }?.repo ?: deepLink
        _state.update { it.copy(awaitingReturn = false, error = UiError.LaunchFailed(repo)) }
    }

    fun onHostStopped() {
        if (_state.value.awaitingReturn) leftForLaunch = true
    }

    fun onHostResumed() {
        val s = _state.value
        if (!s.awaitingReturn || !leftForLaunch) return
        leftForLaunch = false
        _state.update { it.copy(awaitingReturn = false) }
        if (s.queue?.isFinished == true) finishIfDone()
        else if (s.autoContinue) addNext()
    }

    /** Lets the user carry on manually if the "came back" signal never arrived. */
    fun continueWithoutReturn() {
        leftForLaunch = false
        _state.update { it.copy(awaitingReturn = false) }
        finishIfDone()
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun finishIfDone() {
        val queue = _state.value.queue ?: return
        if (queue.isFinished && !_state.value.awaitingReturn) {
            _state.update { it.copy(phase = Phase.DONE) }
            viewModelScope.launch { queueStore.clear() }
        }
    }

    private fun updateQueue(queue: AddQueue) {
        _state.update { it.copy(queue = queue) }
        persist(queue)
    }

    private fun persist(queue: AddQueue) {
        viewModelScope.launch { queueStore.save(queue) }
    }

    // endregion

    private companion object {
        const val KEY_INCLUDE_SYSTEM = "include_system"
        const val KEY_AUTO_CONTINUE = "auto_continue"
        const val KEY_USE_ROOT = "use_root"
    }
}
