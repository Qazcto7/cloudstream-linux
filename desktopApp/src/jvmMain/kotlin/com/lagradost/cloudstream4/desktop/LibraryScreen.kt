@file:Suppress("DEPRECATION_ERROR")

package com.lagradost.cloudstream4.desktop

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import java.nio.file.Files
import java.nio.file.Path

data class LibraryOpenRequest(
    val token: Long = System.nanoTime(),
    val providerName: String,
    val pageUrl: String,
)

private enum class LibraryTab {
    History,
    Favorites,
    Downloads,
}

@Composable
fun LibraryScreen(
    onPlayRequest: (PlaybackRequest) -> Unit,
    onOpenItem: (providerName: String, pageUrl: String) -> Unit,
) {
    val strings = LocalDesktopStrings.current
    val libraryState by LibraryStore.state.collectAsState()
    val downloads by DownloadManager.state.collectAsState()
    var tab by remember { mutableStateOf(LibraryTab.History) }

    Column(modifier = Modifier.fillMaxSize().padding(28.dp)) {
        Text(
            text = strings.libraryTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = strings.librarySubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LibraryTabButton(
                text = "${strings.tabHistory} (${libraryState.history.size})",
                selected = tab == LibraryTab.History,
                onClick = { tab = LibraryTab.History },
            )
            LibraryTabButton(
                text = "${strings.tabFavorites} (${libraryState.favorites.size})",
                selected = tab == LibraryTab.Favorites,
                onClick = { tab = LibraryTab.Favorites },
            )
            LibraryTabButton(
                text = "${strings.tabDownloads} (${downloads.size})",
                selected = tab == LibraryTab.Downloads,
                onClick = { tab = LibraryTab.Downloads },
            )
            Spacer(Modifier.weight(1f))
            if (tab == LibraryTab.History && libraryState.history.isNotEmpty()) {
                BlackButton(
                    text = strings.clearHistory,
                    onClick = { LibraryStore.clearHistory() },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        when (tab) {
            LibraryTab.History -> HistoryTab(
                entries = libraryState.history,
                onOpen = onOpenItem,
            )

            LibraryTab.Favorites -> FavoritesTab(
                entries = libraryState.favorites,
                onOpen = onOpenItem,
            )

            LibraryTab.Downloads -> DownloadsTab(
                entries = downloads,
                onPlayRequest = onPlayRequest,
            )
        }
    }
}

@Composable
private fun LibraryTabButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    if (selected) {
        WhiteButton(text = text, onClick = onClick)
    } else {
        BlackButton(text = text, onClick = onClick)
    }
}

@Composable
private fun HistoryTab(
    entries: List<HistoryEntry>,
    onOpen: (providerName: String, pageUrl: String) -> Unit,
) {
    val strings = LocalDesktopStrings.current
    if (entries.isEmpty()) {
        EmptyLibraryMessage(strings.noHistory)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(entries, key = { it.id }) { entry ->
            MediaCard(
                title = entry.title,
                providerName = entry.providerName,
                posterUrl = entry.posterUrl,
                posterHeaders = entry.posterHeaders,
                subtitle = if (entry.durationSec > 0L || entry.positionSec > 0L) {
                    strings.historyProgress(
                        formatPlaybackTime(entry.positionSec.toDouble()),
                        formatPlaybackTime(entry.durationSec.toDouble()),
                    )
                } else {
                    null
                },
                onOpen = { onOpen(entry.providerName, entry.pageUrl) },
                onRemove = { LibraryStore.removeHistory(entry.id) },
            )
        }
    }
}

@Composable
private fun FavoritesTab(
    entries: List<FavoriteEntry>,
    onOpen: (providerName: String, pageUrl: String) -> Unit,
) {
    val strings = LocalDesktopStrings.current
    if (entries.isEmpty()) {
        EmptyLibraryMessage(strings.noFavorites)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(entries, key = { it.id }) { entry ->
            MediaCard(
                title = entry.title,
                providerName = entry.providerName,
                posterUrl = entry.posterUrl,
                posterHeaders = entry.posterHeaders,
                subtitle = null,
                onOpen = { onOpen(entry.providerName, entry.pageUrl) },
                onRemove = { LibraryStore.removeFavorite(entry.id) },
            )
        }
    }
}

@Composable
private fun MediaCard(
    title: String,
    providerName: String,
    posterUrl: String?,
    posterHeaders: Map<String, String>,
    subtitle: String?,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val strings = LocalDesktopStrings.current
    val displayTitle = rememberTranslatedContent(title) ?: title
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NetworkImage(
                url = posterUrl,
                headers = posterHeaders,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(66.dp)
                    .height(99.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = providerName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WhiteButton(text = strings.open, onClick = onOpen)
                BlackButton(text = strings.remove, onClick = onRemove)
            }
        }
    }
}

@Composable
private fun DownloadsTab(
    entries: List<DownloadEntry>,
    onPlayRequest: (PlaybackRequest) -> Unit,
) {
    val strings = LocalDesktopStrings.current
    if (entries.isEmpty()) {
        EmptyLibraryMessage(strings.noDownloads)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(entries, key = { it.id }) { entry ->
            DownloadCard(entry = entry, onPlayRequest = onPlayRequest)
        }
    }
}

@Composable
private fun DownloadCard(
    entry: DownloadEntry,
    onPlayRequest: (PlaybackRequest) -> Unit,
) {
    val strings = LocalDesktopStrings.current
    val displayTitle = rememberTranslatedContent(entry.title) ?: entry.title
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NetworkImage(
                url = entry.posterUrl,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(66.dp)
                    .height(99.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val status = when (entry.status) {
                    DownloadStatus.Queued -> strings.downloadStatusQueued
                    DownloadStatus.Downloading -> strings.downloadStatusDownloading
                    DownloadStatus.Completed -> strings.downloadStatusCompleted
                    DownloadStatus.Failed -> strings.downloadStatusFailed
                }
                Text(
                    text = if (entry.providerName.isNotBlank()) {
                        "${entry.providerName} · $status"
                    } else {
                        status
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = when (entry.status) {
                        DownloadStatus.Failed -> MaterialTheme.colorScheme.error
                        DownloadStatus.Completed -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when (entry.status) {
                    DownloadStatus.Downloading, DownloadStatus.Queued -> {
                        Spacer(Modifier.height(8.dp))
                        val total = entry.totalBytes
                        if (total != null && total > 0L) {
                            val fraction = (entry.downloadedBytes.toFloat() / total.toFloat())
                                .coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${(fraction * 100).toInt()}% · ${formatDownloadBytes(entry.downloadedBytes)} / ${formatDownloadBytes(total)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surface,
                            )
                            if (entry.downloadedBytes > 0L) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = formatDownloadBytes(entry.downloadedBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    DownloadStatus.Failed -> entry.error?.let { error ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.downloadError(error),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    DownloadStatus.Completed -> Unit
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (entry.status == DownloadStatus.Completed) {
                    WhiteButton(
                        text = strings.play,
                        onClick = {
                            val path = entry.filePath?.let { runCatching { Path.of(it) }.getOrNull() }
                            if (path != null && Files.isRegularFile(path)) {
                                val link = ExtractorLink(
                                    source = "Download",
                                    name = entry.title,
                                    url = path.toUri().toString(),
                                    type = ExtractorLinkType.VIDEO,
                                )
                                onPlayRequest(
                                    PlaybackRequest(
                                        link = link,
                                        title = entry.title,
                                        posterUrl = entry.posterUrl,
                                        providerName = null,
                                        pageUrl = null,
                                    )
                                )
                            }
                        },
                    )
                } else if (entry.status == DownloadStatus.Downloading || entry.status == DownloadStatus.Queued) {
                    BlackButton(
                        text = strings.cancel,
                        onClick = { DownloadManager.cancelDownload(entry.id) },
                    )
                }
                BlackButton(
                    text = strings.deleteDownload,
                    onClick = { DownloadManager.deleteDownload(entry.id) },
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryMessage(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatDownloadBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
