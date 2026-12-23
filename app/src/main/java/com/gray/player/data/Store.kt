package com.gray.player.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class SortBy { NAME, DATE, SIZE, LENGTH }
enum class Layout { LIST, GRID, BIG, TREE }

/** Watch progress of one video. */
data class Progress(val positionMs: Long, val durationMs: Long, val at: Long = 0) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val watched: Boolean get() = fraction >= WATCHED
    companion object { const val WATCHED = 0.95f }
}

/**
 * Small user state: favorites, hidden folders, watch progress and browse settings.
 * SharedPreferences is enough here and is read once at start, so the browser never waits on disk.
 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("store", Context.MODE_PRIVATE)
    private val positions = context.getSharedPreferences("positions", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(prefs.getStringSet("favorites", null).orEmpty().toSet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _hidden = MutableStateFlow(prefs.getStringSet("hidden", null).orEmpty().toSet())
    val hiddenFolders: StateFlow<Set<String>> = _hidden.asStateFlow()

    private val _progress = MutableStateFlow(
        positions.all.mapNotNull { (k, v) ->
            val parts = (v as? String)?.split('/') ?: return@mapNotNull null
            val pos = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val dur = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            k to Progress(pos, dur, parts.getOrNull(2)?.toLongOrNull() ?: 0)
        }.toMap().let { all ->
            val old = oldest(all, HISTORY)
            if (old.isNotEmpty()) positions.edit { old.forEach(::remove) }
            all - old
        },
    )
    val progress: StateFlow<Map<String, Progress>> = _progress.asStateFlow()

    private val _sort = MutableStateFlow(
        runCatching { SortBy.valueOf(prefs.getString("sort", null)!!) }.getOrDefault(SortBy.DATE),
    )
    val sort: StateFlow<SortBy> = _sort.asStateFlow()

    private val _descending = MutableStateFlow(prefs.getBoolean("desc", true))
    val descending: StateFlow<Boolean> = _descending.asStateFlow()

    private val _layout = MutableStateFlow(
        runCatching { Layout.valueOf(prefs.getString("layout", null)!!) }.getOrDefault(Layout.GRID),
    )
    val layout: StateFlow<Layout> = _layout.asStateFlow()

    private val _recent = MutableStateFlow(prefs.getString("recent", null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty())

    /** Keys of the most recently played videos, newest first. */
    val recent: StateFlow<List<String>> = _recent.asStateFlow()

    /** Decoders that failed on this phone; Auto and Media3 skip them from then on. */
    val badDecoders: Set<String> get() = prefs.getStringSet("bad_decoders", null).orEmpty()

    /** One broken file shouldn't ban a decoder for every video, so it takes three failures. */
    fun addBadDecoder(name: String) {
        val failures = prefs.getInt("fail:$name", 0) + 1
        prefs.edit {
            putInt("fail:$name", failures)
            if (failures >= 3) putStringSet("bad_decoders", badDecoders + name)
        }
    }

    /** Engine and decoder that worked, saved per file and per file type as "ENGINE:DECODER". */
    fun enginePick(key: String): String? = prefs.getString("pick:$key", null)

    fun saveEnginePick(key: String, value: String) = prefs.edit { putString("pick:$key", value) }

    /** Forgets what Auto learned: engine picks per file and type, and failed decoders. Manual picks stay. */
    fun clearLearned() = prefs.edit {
        prefs.all.keys.filter {
            it.startsWith("pick:auto:") || it.startsWith("pick:type:") || it.startsWith("pick:settled:") || it.startsWith("fail:") || it == "bad_decoders"
        }.forEach(::remove)
    }

    fun toggleFavorite(key: String) = toggle(_favorites, "favorites", key)
    fun setFavorite(keys: Collection<String>, favorite: Boolean) {
        _favorites.update { if (favorite) it + keys else it - keys.toSet() }
        prefs.edit { putStringSet("favorites", _favorites.value) }
    }

    fun toggleHidden(folderId: String) = toggle(_hidden, "hidden", folderId)

    fun setSort(sort: SortBy) {
        if (_sort.value == sort) {
            _descending.value = !_descending.value
        } else {
            _sort.value = sort
            _descending.value = sort != SortBy.NAME
        }
        prefs.edit { putString("sort", sort.name); putBoolean("desc", _descending.value) }
    }

    fun setLayout(layout: Layout) {
        _layout.value = layout
        prefs.edit { putString("layout", layout.name) }
    }

    /** [played]: enough of it was watched to count as continuing it, so it goes to the front of the recent ones. */
    fun savePosition(key: String, positionMs: Long, durationMs: Long, played: Boolean = true) {
        if (durationMs <= 0) return
        write(key, Progress(positionMs, durationMs, System.currentTimeMillis()))
        if (!played || _recent.value.firstOrNull() == key) return
        _recent.update { (listOf(key) + (it - key)).take(30) }
        prefs.edit { putString("recent", _recent.value.joinToString("\n")) }
    }

    private fun write(key: String, p: Progress) {
        _progress.update { it + (key to p) }
        positions.edit { putString(key, "${p.positionMs}/${p.durationMs}/${p.at}") }
    }

    /** Marks a video watched, or as new again; unlike playing it, this doesn't put it among the recent ones. */
    fun setWatched(key: String, watched: Boolean, durationMs: Long) {
        val end = durationMs.coerceAtLeast(1) // files outside MediaStore have no known length
        if (watched) return write(key, Progress(end, end, System.currentTimeMillis()))
        _progress.update { it - key }
        positions.edit { remove(key) }
    }

    /** Moves everything saved for a video to its new name or place. */
    fun rekey(moves: Map<String, String>) {
        val picks = prefs.all.keys.filter { it.startsWith("pick:") }.mapNotNull { k ->
            val (kind, key) = k.removePrefix("pick:").let { it.substringBefore(':') to it.substringAfter(':') }
            moves[key]?.let { k to "pick:$kind:$it" }
        }
        val moved = _progress.value.filterKeys { it in moves }
        _progress.update { all -> all - moved.keys + moved.map { (k, p) -> moves.getValue(k) to p } }
        _favorites.update { all -> all.map { moves[it] ?: it }.toSet() }
        _recent.update { all -> all.map { moves[it] ?: it }.distinct() }
        positions.edit { moved.forEach { (k, p) -> remove(k); putString(moves.getValue(k), "${p.positionMs}/${p.durationMs}/${p.at}") } }
        prefs.edit {
            putStringSet("favorites", _favorites.value)
            putString("recent", _recent.value.joinToString("\n"))
            picks.forEach { (from, to) -> putString(to, prefs.getString(from, null)); remove(from) }
        }
    }

    /** Older versions saved under Android's own ids; moves those over once the videos behind them are known. */
    fun adopt(videos: List<Video>) {
        val saved = _progress.value.keys + _favorites.value + _recent.value
        if (saved.none { it.startsWith("content://media/") }) return
        rekey(videos.filter { it.uri.toString() in saved }.associate { it.uri.toString() to it.key })
    }

    /** Where to resume, or 0 when the video is new or was watched to the end. */
    fun resumePosition(key: String): Long =
        _progress.value[key]?.takeUnless { it.watched }?.positionMs ?: 0L

    private fun toggle(flow: MutableStateFlow<Set<String>>, prefKey: String, value: String) {
        flow.update { if (value in it) it - value else it + value }
        prefs.edit { putStringSet(prefKey, flow.value) }
    }
}

/** Far more than anyone resumes, but a limit: all of it is read at every start. */
private const val HISTORY = 5_000

/** The keys to forget when more than [keep] are saved: those untouched for longest. */
internal fun oldest(all: Map<String, Progress>, keep: Int): Set<String> =
    if (all.size <= keep) emptySet() else all.entries.sortedBy { it.value.at }.take(all.size - keep).map { it.key }.toSet()
