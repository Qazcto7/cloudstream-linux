package com.lagradost.cloudstream4.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

@Serializable
data class HistoryEntry(
    val id: String,
    val title: String,
    val pageUrl: String,
    val providerName: String,
    val posterUrl: String? = null,
    val posterHeaders: Map<String, String> = emptyMap(),
    val episodeLabel: String? = null,
    val positionSec: Long = 0,
    val durationSec: Long = 0,
    val updatedAt: Long = 0,
)

@Serializable
data class FavoriteEntry(
    val id: String,
    val title: String,
    val pageUrl: String,
    val providerName: String,
    val posterUrl: String? = null,
    val posterHeaders: Map<String, String> = emptyMap(),
    val addedAt: Long = 0,
)

@Serializable
data class LibraryState(
    val history: List<HistoryEntry> = emptyList(),
    val favorites: List<FavoriteEntry> = emptyList(),
)

/** Disk-backed watch history and favorites shared by the desktop screens. */
object LibraryStore {
    private const val MAX_HISTORY = 200
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val lock = Any()
    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    init {
        load()
    }

    fun favoriteId(providerName: String, pageUrl: String): String =
        "$providerName|$pageUrl"

    fun historyId(providerName: String, pageUrl: String, episodeLabel: String?): String =
        "$providerName|$pageUrl|${episodeLabel.orEmpty()}"

    fun isFavorite(providerName: String, pageUrl: String): Boolean {
        val id = favoriteId(providerName, pageUrl)
        return _state.value.favorites.any { it.id == id }
    }

    fun toggleFavorite(
        providerName: String,
        pageUrl: String,
        title: String,
        posterUrl: String?,
        posterHeaders: Map<String, String>,
    ): Boolean {
        val id = favoriteId(providerName, pageUrl)
        var nowFavorite = false
        synchronized(lock) {
            val current = _state.value
            val existing = current.favorites.any { it.id == id }
            val next = if (existing) {
                current.copy(favorites = current.favorites.filterNot { it.id == id })
            } else {
                nowFavorite = true
                val entry = FavoriteEntry(
                    id = id,
                    title = title,
                    pageUrl = pageUrl,
                    providerName = providerName,
                    posterUrl = posterUrl,
                    posterHeaders = posterHeaders,
                    addedAt = System.currentTimeMillis(),
                )
                current.copy(favorites = listOf(entry) + current.favorites)
            }
            _state.value = next
            persistLocked(next)
        }
        return nowFavorite
    }

    fun removeFavorite(id: String) {
        synchronized(lock) {
            val current = _state.value
            val next = current.copy(favorites = current.favorites.filterNot { it.id == id })
            _state.value = next
            persistLocked(next)
        }
    }

    fun recordPlayback(
        request: PlaybackRequest,
        positionSec: Long,
        durationSec: Long,
    ) {
        val providerName = request.providerName ?: return
        val pageUrl = request.pageUrl ?: return
        val id = historyId(providerName, pageUrl, request.episodeLabel)
        val now = System.currentTimeMillis()
        val entry = HistoryEntry(
            id = id,
            title = request.title,
            pageUrl = pageUrl,
            providerName = providerName,
            posterUrl = request.posterUrl,
            posterHeaders = request.posterHeaders,
            episodeLabel = request.episodeLabel,
            positionSec = positionSec.coerceAtLeast(0L),
            durationSec = durationSec.coerceAtLeast(0L),
            updatedAt = now,
        )
        synchronized(lock) {
            val current = _state.value
            val nextHistory = (listOf(entry) + current.history.filterNot { it.id == id })
                .sortedByDescending { it.updatedAt }
                .take(MAX_HISTORY)
            val next = current.copy(history = nextHistory)
            _state.value = next
            persistLocked(next)
        }
    }

    fun removeHistory(id: String) {
        synchronized(lock) {
            val current = _state.value
            val next = current.copy(history = current.history.filterNot { it.id == id })
            _state.value = next
            persistLocked(next)
        }
    }

    fun clearHistory() {
        synchronized(lock) {
            val current = _state.value
            val next = current.copy(history = emptyList())
            _state.value = next
            persistLocked(next)
        }
    }

    private fun load() {
        val file = DesktopPaths.libraryFile
        if (!Files.isRegularFile(file)) return
        runCatching {
            val decoded = json.decodeFromString<LibraryState>(Files.readString(file))
            synchronized(lock) {
                _state.value = decoded.copy(
                    favorites = decoded.favorites.distinctBy { it.id },
                    history = decoded.history.distinctBy { it.id }.sortedByDescending { it.updatedAt },
                )
            }
        }.onFailure {
            System.err.println("CloudStream: unable to read library from $file: ${it.message}")
        }
    }

    private fun persistLocked(data: LibraryState) {
        val file = DesktopPaths.libraryFile
        runCatching {
            val target = file.toAbsolutePath()
            val parent = target.parent ?: return@runCatching
            Files.createDirectories(parent)
            val temp = Files.createTempFile(parent, "library-", ".json.tmp")
            try {
                Files.writeString(temp, json.encodeToString(data))
                try {
                    Files.move(
                        temp,
                        target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (t: Throwable) {
                Files.deleteIfExists(temp)
                throw t
            }
        }.onFailure {
            System.err.println("CloudStream: unable to save library to $file: ${it.message}")
        }
    }
}
