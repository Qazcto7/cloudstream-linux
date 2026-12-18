package com.lagradost.cloudstream4.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.MovieSearchResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.TvSeriesSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.WhiteButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.Collections

private sealed interface ProviderPane {
    data object Home : ProviderPane
    data class Results(val query: String, val results: List<SearchResponse>) : ProviderPane
    data class Detail(val response: LoadResponse) : ProviderPane
}

private fun MainAPI.providerKey(): String = "$name|${sourcePlugin ?: mainUrl}"

@Composable
fun ProvidersScreen(pluginManager: JvmPluginManager) {
    val pluginState by pluginManager.state.collectAsState()
    val providers = remember(pluginState) {
        APIHolder.apis.withLock { APIHolder.apis.toList() }
    }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var activePlayback by remember { mutableStateOf<PlaybackRequest?>(null) }
    LaunchedEffect(providers) {
        if (selectedKey == null || providers.none { it.providerKey() == selectedKey }) {
            selectedKey = providers.firstOrNull()?.providerKey()
        }
    }
    val selected = providers.firstOrNull { it.providerKey() == selectedKey }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Providers",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Browse and search providers loaded from your extensions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                ProviderListPanel(
                    providers = providers,
                    selectedKey = selectedKey,
                    failures = pluginState.failures,
                    onSelect = { selectedKey = it },
                    modifier = Modifier.width(290.dp).fillMaxHeight(),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    if (selected == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "No provider selected",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Install an extension from the Extensions tab to get started.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        key(selected.providerKey()) {
                            ProviderBrowser(
                                provider = selected,
                                onPlayLink = { link, title ->
                                    activePlayback = PlaybackRequest(link, title)
                                },
                            )
                        }
                    }
                }
            }
        }

        val playback = activePlayback
        if (playback != null) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    },
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                EmbeddedPlayerScreen(
                    request = playback,
                    onClose = { activePlayback = null },
                )
            }
        }
    }
}

@Composable
private fun ProviderListPanel(
    providers: List<MainAPI>,
    selectedKey: String?,
    failures: List<PluginLoadFailure>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Loaded providers",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${providers.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        if (providers.isEmpty()) {
            Text(
                text = "No providers loaded. Install an extension and check the plugin errors below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(providers, key = { it.providerKey() }) { provider ->
                    ProviderRow(
                        provider = provider,
                        selected = provider.providerKey() == selectedKey,
                        onClick = { onSelect(provider.providerKey()) },
                    )
                }
            }
        }
        if (failures.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Plugin errors",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(4.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 160.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(failures, key = { it.sourceFile.toString() }) { failure ->
                    Column {
                        Text(
                            text = failure.sourceFile.fileName.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = failure.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderRow(
    provider: MainAPI,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = provider.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val secondary = if (selected) {
                Color.White.copy(alpha = 0.8f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            val types = provider.supportedTypes.joinToString("/") { it.name }
            Text(
                text = listOf(provider.lang, types).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProviderBrowser(
    provider: MainAPI,
    onPlayLink: (ExtractorLink, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val hasHome = remember(provider) {
        provider.hasMainPage && provider.mainPage.any { it.data.isNotBlank() }
    }
    var pane by remember { mutableStateOf<ProviderPane>(ProviderPane.Home) }
    val backStack = remember { mutableStateListOf<ProviderPane>() }
    var homeSections by remember { mutableStateOf<List<HomePageList>?>(null) }
    var loading by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }

    fun loadHome() {
        if (!hasHome) return
        val data = provider.mainPage.firstOrNull { it.data.isNotBlank() } ?: return
        val request = MainPageRequest(data.name, data.data, data.horizontalImages)
        scope.launch {
            loading = "Loading ${provider.name}…"
            error = null
            runCatching {
                withTimeoutMessage(90_000) { provider.getMainPage(1, request) }
            }.onSuccess { response ->
                loading = null
                if (response == null) {
                    error = "Provider returned an empty home page."
                } else {
                    homeSections = response.items
                }
            }.onFailure { t ->
                loading = null
                error = t.readableMessage()
            }
        }
    }

    LaunchedEffect(provider) {
        if (hasHome) loadHome()
    }

    fun runSearch(rawQuery: String) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return
        scope.launch {
            loading = "Searching ${provider.name}…"
            error = null
            runCatching {
                withTimeoutMessage(90_000) { provider.search(q, 1) }
            }.onSuccess { response ->
                loading = null
                backStack.clear()
                pane = ProviderPane.Results(q, response?.items ?: emptyList())
                if (response == null) error = "No response from provider."
            }.onFailure { t ->
                loading = null
                error = t.readableMessage()
            }
        }
    }

    fun openDetail(item: SearchResponse) {
        scope.launch {
            loading = "Loading ${item.name}…"
            error = null
            runCatching {
                withTimeoutMessage(90_000) { provider.load(item.url) }
            }.onSuccess { response ->
                loading = null
                if (response == null) {
                    error = "Provider returned no details."
                } else {
                    if (pane !is ProviderPane.Detail) backStack.add(pane)
                    pane = ProviderPane.Detail(response)
                }
            }.onFailure { t ->
                loading = null
                error = t.readableMessage()
            }
        }
    }

    fun goBack() {
        pane = backStack.removeLastOrNull() ?: ProviderPane.Home
        error = null
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${provider.mainUrl} · ${provider.lang}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (pane !is ProviderPane.Home) {
                BlackButton(text = "Back", onClick = { goBack() })
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BlackTextField(
                value = query,
                placeHolder = "Search ${provider.name}",
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.isNotBlank()) runSearch(query)
                }),
                onValueChange = { query = it },
            )
            WhiteButton(
                text = "Search",
                onClick = { if (query.isNotBlank()) runSearch(query) },
            )
        }
        Spacer(Modifier.height(10.dp))
        error?.let { message ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Dismiss",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { error = null }.padding(6.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val currentLoading = loading
            if (currentLoading != null) {
                LoadingPane(currentLoading)
            } else {
                when (val current = pane) {
                    ProviderPane.Home -> HomePane(
                        provider = provider,
                        hasHome = hasHome,
                        sections = homeSections,
                        onItemClick = ::openDetail,
                        onReloadHome = ::loadHome,
                    )

                    is ProviderPane.Results -> ResultsPane(
                        query = current.query,
                        results = current.results,
                        onItemClick = ::openDetail,
                    )

                    is ProviderPane.Detail -> key(current.response.apiName, current.response.url) {
                        DetailPane(
                            response = current.response,
                            provider = provider,
                            scope = scope,
                            onPlayLink = onPlayLink,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingPane(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HomePane(
    provider: MainAPI,
    hasHome: Boolean,
    sections: List<HomePageList>?,
    onItemClick: (SearchResponse) -> Unit,
    onReloadHome: () -> Unit,
) {
    if (sections == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (hasHome) "Home page not loaded" else "Search ${provider.name} to start watching",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Use the search bar above to find movies, series and live streams.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasHome) {
                    Spacer(Modifier.height(12.dp))
                    WhiteButton(text = "Load home", onClick = onReloadHome)
                }
            }
        }
    } else if (sections.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Home page is empty.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sections.forEach { section ->
                item {
                    Text(
                        text = section.name.ifBlank { "Latest" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                }
                items(section.list) { item ->
                    SearchResultCard(item = item, onClick = { onItemClick(item) })
                }
            }
        }
    }
}

@Composable
private fun ResultsPane(
    query: String,
    results: List<SearchResponse>,
    onItemClick: (SearchResponse) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = if (results.size == 1) "1 result for \"$query\"" else "${results.size} results for \"$query\"",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        if (results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No results.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results) { item ->
                    SearchResultCard(item = item, onClick = { onItemClick(item) })
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(item: SearchResponse, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    item.type?.let { add(it.name) }
                    (item as? MovieSearchResponse)?.year?.let { add(it.toString()) }
                    (item as? TvSeriesSearchResponse)?.let { series ->
                        series.year?.let { add(it.toString()) }
                        series.episodes?.let { add("$it episodes") }
                    }
                    item.quality?.let { add(it.name) }
                }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = "Details",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private data class PlayableEntry(val label: String, val data: String)

private fun LoadResponse.playableEntries(): List<PlayableEntry> = when (this) {
    is MovieLoadResponse -> listOf(PlayableEntry("Play movie", dataUrl))
    is LiveStreamLoadResponse -> listOf(PlayableEntry("Play live stream", dataUrl))
    is TvSeriesLoadResponse -> episodes.mapIndexed { index, episode ->
        PlayableEntry(episodeLabel(episode, index), episode.data)
    }

    is AnimeLoadResponse -> episodes.flatMap { (dub, list) ->
        val prefix = if (dub != DubStatus.None) "${dub.name} · " else ""
        list.mapIndexed { index, episode ->
            PlayableEntry(prefix + episodeLabel(episode, index), episode.data)
        }
    }

    else -> emptyList()
}

private fun episodeLabel(episode: Episode, index: Int): String = buildString {
    val season = episode.season
    val number = episode.episode
    if (season != null && number != null) {
        append("S${season}E$number")
    } else if (number != null) {
        append("Episode $number")
    } else {
        append("Episode ${index + 1}")
    }
    episode.name?.takeIf { it.isNotBlank() }?.let {
        append(" · ")
        append(it)
    }
}

@Composable
private fun DetailPane(
    response: LoadResponse,
    provider: MainAPI,
    scope: CoroutineScope,
    onPlayLink: (ExtractorLink, String) -> Unit,
) {
    var resolving by remember { mutableStateOf<String?>(null) }
    var activeLabel by remember { mutableStateOf<String?>(null) }
    var resolveError by remember { mutableStateOf<String?>(null) }
    var links by remember { mutableStateOf<List<ExtractorLink>>(emptyList()) }
    var subtitleCount by remember { mutableStateOf(0) }
    var playerMessage by remember { mutableStateOf<String?>(null) }
    val entries = remember(response) { response.playableEntries() }

    fun resolve(entry: PlayableEntry) {
        if (resolving != null) return
        scope.launch {
            resolving = entry.label
            activeLabel = entry.label
            resolveError = null
            links = emptyList()
            subtitleCount = 0
            playerMessage = null
            val collectedLinks = Collections.synchronizedList(mutableListOf<ExtractorLink>())
            val collectedSubtitles = Collections.synchronizedList(mutableListOf<Int>())
            val timeout = provider.loadLinksTimeoutMs ?: 120_000L
            val result = runCatching {
                withTimeoutMessage(timeout) {
                    provider.loadLinks(
                        entry.data,
                        false,
                        { _ -> collectedSubtitles.add(1) },
                        { link -> collectedLinks.add(link) },
                    )
                }
            }
            resolving = null
            links = collectedLinks.toList()
            subtitleCount = collectedSubtitles.size
            result.onSuccess { ok ->
                if (links.isEmpty()) {
                    resolveError = if (ok) "No playable links found." else "Provider did not return any links."
                }
            }.onFailure { t ->
                resolveError = t.readableMessage()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                    .padding(18.dp),
            ) {
                Text(
                    text = response.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                val meta = buildList {
                    add(response.type.name)
                    response.year?.let { add(it.toString()) }
                    response.duration?.let { add("$it min") }
                    response.tags?.takeIf { it.isNotEmpty() }?.let { add(it.joinToString(", ")) }
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                response.plot?.takeIf { it.isNotBlank() }?.let { plot ->
                    Spacer(Modifier.height(8.dp))
                    Text(text = plot, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            Text(
                text = if (entries.size == 1) "Watch" else "Episodes",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (entries.isEmpty()) {
            item {
                Text(
                    text = "This provider returned no playable entries for this item yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(entries.size) { index ->
            val entry = entries[index]
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onBackground,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = resolving == null) { resolve(entry) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (resolving == entry.label) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Resolving…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "Play",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        resolveError?.let { message ->
            item {
                Text(
                    text = "Link resolution failed: $message",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (links.isNotEmpty()) {
            item {
                Column {
                    Text(
                        text = "Links" + (activeLabel?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val extras = buildList {
                        if (subtitleCount > 0) add("$subtitleCount subtitles found")
                        if (ExternalPlayer.mpvPath == null && ExternalPlayer.vlcPath == null) {
                            add("Install mpv or VLC to play streams directly")
                        }
                    }.joinToString(" · ")
                    if (extras.isNotBlank()) {
                        Text(
                            text = extras,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        items(links) { link ->
            LinkCard(
                link = link,
                onPlayInApp = {
                    onPlayLink(
                        link,
                        listOfNotNull(response.name, activeLabel).joinToString(" · "),
                    )
                },
                onPlay = {
                    ExternalPlayer.play(link).onSuccess {
                        playerMessage = "Opened in ${if (ExternalPlayer.mpvPath != null) "mpv" else "VLC"}"
                    }.onFailure { t ->
                        playerMessage = "Could not start player: ${t.readableMessage()}"
                    }
                },
                onCopy = {
                    ExternalPlayer.copyToClipboard(link.url).onSuccess {
                        playerMessage = "URL copied to clipboard"
                    }.onFailure { t ->
                        playerMessage = "Clipboard error: ${t.readableMessage()}"
                    }
                },
                onOpen = {
                    ExternalPlayer.openInBrowser(link.url).onSuccess {
                        playerMessage = "Opened in browser"
                    }.onFailure { t ->
                        playerMessage = "Could not open browser: ${t.readableMessage()}"
                    }
                },
            )
        }
        playerMessage?.let { message ->
            item {
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun LinkCard(
    link: ExtractorLink,
    onPlayInApp: () -> Unit,
    onPlay: () -> Unit,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = link.name.ifBlank { link.source.ifBlank { "Stream" } },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                if (link.source.isNotBlank()) add(link.source)
                Qualities.getStringByInt(link.quality).takeIf { it.isNotBlank() }?.let { add(it) }
                add(link.type.name)
            }.joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = link.url,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (LibMpv.isAvailable) {
                    WhiteButton(text = "Play", onClick = onPlayInApp)
                } else if (ExternalPlayer.mpvPath != null) {
                    WhiteButton(text = "Play in mpv", onClick = onPlay)
                } else if (ExternalPlayer.vlcPath != null) {
                    WhiteButton(text = "Play in VLC", onClick = onPlay)
                }
                BlackButton(text = "Copy URL", onClick = onCopy)
                BlackButton(text = "Open", onClick = onOpen)
            }
        }
    }
}

private suspend fun <T> withTimeoutMessage(timeoutMs: Long, block: suspend () -> T): T =
    try {
        withTimeout(timeoutMs) { block() }
    } catch (_: TimeoutCancellationException) {
        throw RuntimeException("Timed out after ${timeoutMs / 1000}s")
    }
