package com.lagradost.cloudstream4.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.arrow_downward
import com.lagradost.cloudstream4.generated.resources.default_icon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.jetbrains.compose.resources.painterResource
import java.util.Collections

private sealed interface ProviderPane {
    data object Home : ProviderPane
    data class Results(val query: String, val results: List<SearchResponse>) : ProviderPane
    data class Detail(val response: LoadResponse, val autoPlay: Boolean = false) : ProviderPane
}

private fun MainAPI.providerKey(): String = "$name|${sourcePlugin ?: mainUrl}"

@Composable
fun ProvidersScreen(pluginManager: JvmPluginManager, discordRpc: DiscordRpcManager) {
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
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            if (selected == null) {
                EmptyProvidersPane(pluginState.failures)
            } else {
                key(selected.providerKey()) {
                    ProviderBrowser(
                        provider = selected,
                        providers = providers,
                        failures = pluginState.failures,
                        onSelectProvider = { selectedKey = it.providerKey() },
                        onPlayLink = { link, title, posterUrl, isLive ->
                            activePlayback = PlaybackRequest(link, title, posterUrl, isLive)
                        },
                    )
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
                    discordRpc = discordRpc,
                    onClose = { activePlayback = null },
                )
            }
        }
    }
}

@Composable
private fun EmptyProvidersPane(failures: List<PluginLoadFailure>) {
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(Res.drawable.default_icon),
                contentDescription = null,
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Henüz sağlayıcı yok",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Eklentiler sekmesinden bir repo ekleyip sağlayıcıları yükleyebilirsin.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (failures.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(
                    text = "Eklenti hataları",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.widthIn(max = 520.dp)) {
                    items(failures, key = { it.sourceFile.toString() }) { failure ->
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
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
}

@Composable
private fun ProviderBrowser(
    provider: MainAPI,
    providers: List<MainAPI>,
    failures: List<PluginLoadFailure>,
    onSelectProvider: (MainAPI) -> Unit,
    onPlayLink: (ExtractorLink, String, String?, Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val hasHome = remember(provider) {
        provider.hasMainPage && provider.mainPage.any { it.data.isNotBlank() }
    }
    var pane by remember { mutableStateOf<ProviderPane>(ProviderPane.Home) }
    val backStack = remember { mutableStateListOf<ProviderPane>() }
    var homeSections by remember { mutableStateOf<List<HomePageList>?>(null) }
    var heroItem by remember { mutableStateOf<SearchResponse?>(null) }
    var heroDetail by remember { mutableStateOf<LoadResponse?>(null) }
    var loading by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var providerMenuOpen by remember { mutableStateOf(false) }

    fun loadHome() {
        if (!hasHome) return
        val data = provider.mainPage.firstOrNull { it.data.isNotBlank() } ?: return
        val request = MainPageRequest(data.name, data.data, data.horizontalImages)
        scope.launch {
            loading = "Ana sayfa yükleniyor…"
            error = null
            runCatching {
                withTimeoutMessage(90_000) { provider.getMainPage(1, request) }
            }.onSuccess { response ->
                loading = null
                if (response == null) {
                    error = "Sağlayıcı ana sayfa döndürmedi."
                } else {
                    homeSections = response.items
                    val featured = response.items.firstOrNull { it.list.isNotEmpty() }?.list?.firstOrNull()
                    heroItem = featured
                    heroDetail = null
                    if (featured != null) {
                        scope.launch {
                            heroDetail = runCatching {
                                withTimeoutMessage(60_000) { provider.load(featured.url) }
                            }.getOrNull()
                        }
                    }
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
            loading = "Aranıyor…"
            error = null
            runCatching {
                withTimeoutMessage(90_000) { provider.search(q, 1) }
            }.onSuccess { response ->
                loading = null
                backStack.clear()
                pane = ProviderPane.Results(q, response?.items ?: emptyList())
                if (response == null) error = "Sağlayıcıdan yanıt gelmedi."
            }.onFailure { t ->
                loading = null
                error = t.readableMessage()
            }
        }
    }

    fun openDetail(item: SearchResponse, autoPlay: Boolean = false) {
        scope.launch {
            loading = "Yükleniyor: ${item.name}"
            error = null
            runCatching {
                withTimeoutMessage(90_000) { provider.load(item.url) }
            }.onSuccess { response ->
                loading = null
                if (response == null) {
                    error = "Detay bilgisi alınamadı."
                } else {
                    if (pane !is ProviderPane.Detail) backStack.add(pane)
                    pane = ProviderPane.Detail(response, autoPlay)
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

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { providerMenuOpen = true },
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(Res.drawable.default_icon),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        Image(
                            painter = painterResource(Res.drawable.arrow_downward),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = providerMenuOpen,
                    onDismissRequest = { providerMenuOpen = false },
                ) {
                    providers.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = item.name,
                                    fontWeight = if (item.providerKey() == provider.providerKey()) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                )
                            },
                            onClick = {
                                providerMenuOpen = false
                                if (item.providerKey() != provider.providerKey()) onSelectProvider(item)
                            },
                        )
                    }
                    if (failures.isNotEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${failures.size} eklenti hatası",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {},
                            enabled = false,
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            BlackTextField(
                value = query,
                placeHolder = "Film veya dizi ara...",
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.isNotBlank()) runSearch(query)
                }),
                onValueChange = { query = it },
            )
            Spacer(Modifier.width(8.dp))
            WhiteButton(
                text = "Ara",
                onClick = { if (query.isNotBlank()) runSearch(query) },
            )
        }

        if (pane !is ProviderPane.Home) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BlackButton(text = "Geri", onClick = { goBack() })
                if (pane is ProviderPane.Results) {
                    BlackButton(
                        text = "Ana Sayfa",
                        onClick = { backStack.clear(); pane = ProviderPane.Home; error = null },
                    )
                }
            }
        }

        error?.let { message ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Kapat",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { error = null }.padding(6.dp),
                    )
                }
            }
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
                        heroItem = heroItem,
                        heroDetail = heroDetail,
                        onItemClick = { openDetail(it) },
                        onPlayHero = { openDetail(it, autoPlay = true) },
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
                            autoPlay = current.autoPlay,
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
                modifier = Modifier.size(30.dp),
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
    heroItem: SearchResponse?,
    heroDetail: LoadResponse?,
    onItemClick: (SearchResponse) -> Unit,
    onPlayHero: (SearchResponse) -> Unit,
    onReloadHome: () -> Unit,
) {
    if (sections == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(Res.drawable.default_icon),
                    contentDescription = null,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (hasHome) "Ana sayfa yükleniyor…" else "İzlemek için ara",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Yukarıdaki arama çubuğuyla film, dizi ve canlı yayın bulabilirsin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasHome) {
                    Spacer(Modifier.height(14.dp))
                    WhiteButton(text = "Ana sayfayı yükle", onClick = onReloadHome)
                }
            }
        }
    } else if (sections.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Ana sayfa boş.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (heroItem != null) {
                item(key = "hero") {
                    HeroBanner(
                        item = heroItem,
                        detail = heroDetail,
                        onClick = { onItemClick(heroItem) },
                        onPlay = { onPlayHero(heroItem) },
                    )
                }
            }
            sections.forEach { section ->
                if (section.list.isNotEmpty()) {
                    item(key = "header-${section.name}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = section.name.ifBlank { "Latest" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item(key = "row-${section.name}") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(section.list) { item ->
                                PosterCard(
                                    item = item,
                                    onClick = { onItemClick(item) },
                                    modifier = Modifier.width(148.dp),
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
private fun HeroBanner(
    item: SearchResponse,
    detail: LoadResponse?,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    val backdrop = detail?.backgroundPosterUrl ?: detail?.posterUrl ?: item.posterUrl
    val headers = detail?.posterHeaders ?: item.posterHeaders
    val title = detail?.name ?: item.name
    val tags = detail?.tags?.takeIf { it.isNotEmpty() } ?: buildList {
        item.type?.let { add(it.name) }
        (item as? MovieSearchResponse)?.year?.let { add(it.toString()) }
        (item as? TvSeriesSearchResponse)?.year?.let { add(it.toString()) }
        item.quality?.let { add(it.name) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(380.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
    ) {
        NetworkImage(
            url = backdrop,
            headers = headers,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            contentDescription = title,
        )
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        Color(0x22000000),
                        Color(0x55000000),
                        Color(0xF2000000),
                    )
                )
            )
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tags.joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFE0E0E0),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WhiteButton(text = "Oynat", onClick = onPlay)
                BlackButton(text = "Bilgi", onClick = onClick)
            }
        }
    }
}

@Composable
private fun PosterCard(
    item: SearchResponse,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(14.dp)),
        ) {
            NetworkImage(
                url = item.posterUrl,
                headers = item.posterHeaders,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                contentDescription = item.name,
            )
            val badge = buildList {
                (item as? MovieSearchResponse)?.year?.let { add(it.toString()) }
                (item as? TvSeriesSearchResponse)?.let { series ->
                    series.year?.let { add(it.toString()) }
                    series.episodes?.let { add("$it Bölüm") }
                }
            }.joinToString(" • ")
            if (badge.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xCC000000))
                            )
                        )
                        .padding(8.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        item.type?.let { type ->
            Text(
                text = type.name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ResultsPane(
    query: String,
    results: List<SearchResponse>,
    onItemClick: (SearchResponse) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text(
            text = "\"$query\" için ${results.size} sonuç",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Sonuç bulunamadı.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 140.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                gridItems(results) { item ->
                    PosterCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private data class PlayableEntry(val label: String, val data: String)

private fun LoadResponse.playableEntries(): List<PlayableEntry> = when (this) {
    is MovieLoadResponse -> listOf(PlayableEntry("Filmi oynat", dataUrl))
    is LiveStreamLoadResponse -> listOf(PlayableEntry("Canlı yayını aç", dataUrl))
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
        append("Bölüm $number")
    } else {
        append("Bölüm ${index + 1}")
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
    autoPlay: Boolean,
    onPlayLink: (ExtractorLink, String, String?, Boolean) -> Unit,
) {
    var resolving by remember { mutableStateOf<String?>(null) }
    var activeLabel by remember { mutableStateOf<String?>(null) }
    var resolveError by remember { mutableStateOf<String?>(null) }
    var links by remember { mutableStateOf<List<ExtractorLink>>(emptyList()) }
    var subtitleCount by remember { mutableStateOf(0) }
    var playerMessage by remember { mutableStateOf<String?>(null) }
    var autoPlayed by remember { mutableStateOf(false) }
    val entries = remember(response) { response.playableEntries() }
    val posterUrl = response.posterUrl ?: response.backgroundPosterUrl
    val isLive = response is LiveStreamLoadResponse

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
                    resolveError = if (ok) "Oynatılabilir bağlantı bulunamadı." else "Sağlayıcı bağlantı döndürmedi."
                }
            }.onFailure { t ->
                resolveError = t.readableMessage()
            }
        }
    }

    LaunchedEffect(autoPlay, entries) {
        if (autoPlay && !autoPlayed && resolving == null && links.isEmpty() && entries.isNotEmpty()) {
            resolve(entries.first())
        }
    }

    LaunchedEffect(autoPlay, links) {
        if (autoPlay && !autoPlayed && links.isNotEmpty()) {
            autoPlayed = true
            onPlayLink(
                links.first(),
                listOfNotNull(response.name, activeLabel).joinToString(" · "),
                posterUrl,
                isLive,
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(300.dp)
                    .clip(RoundedCornerShape(24.dp)),
            ) {
                NetworkImage(
                    url = response.backgroundPosterUrl ?: response.posterUrl,
                    headers = response.posterHeaders,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    contentDescription = response.name,
                )
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0x33000000),
                                Color.Transparent,
                                Color(0xEE000000),
                            )
                        )
                    )
                )
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
                ) {
                    Text(
                        text = response.name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildList {
                        add(response.type.name)
                        response.year?.let { add(it.toString()) }
                        response.duration?.let { add("$it dk") }
                        response.tags?.takeIf { it.isNotEmpty() }?.let { add(it.joinToString(" • ")) }
                    }.joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFE0E0E0),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        response.plot?.takeIf { it.isNotBlank() }?.let { plot ->
            item {
                Text(
                    text = plot,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        item {
            Text(
                text = if (entries.size == 1) "İzle" else "Bölümler",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        if (entries.isEmpty()) {
            item {
                Text(
                    text = "Bu içerik için oynatılabilir bölüm bulunamadı.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        items(entries.size) { index ->
            val entry = entries[index]
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onBackground,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = resolving == null) { resolve(entry) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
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
                            text = "Çözülüyor…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "Oynat",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        resolveError?.let { message ->
            item {
                Text(
                    text = "Bağlantı çözülemedi: $message",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        if (links.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    Text(
                        text = "Bağlantılar" + (activeLabel?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    val extras = buildList {
                        if (subtitleCount > 0) add("$subtitleCount altyazı bulundu")
                        if (ExternalPlayer.mpvPath == null && ExternalPlayer.vlcPath == null) {
                            add("Doğrudan oynatmak için mpv veya VLC kur")
                        }
                    }.joinToString(" • ")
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
                        posterUrl,
                        isLive,
                    )
                },
                onPlay = {
                    ExternalPlayer.play(link).onSuccess {
                        playerMessage = "${if (ExternalPlayer.mpvPath != null) "mpv" else "VLC"} ile açıldı"
                    }.onFailure { t ->
                        playerMessage = "Oynatıcı başlatılamadı: ${t.readableMessage()}"
                    }
                },
                onCopy = {
                    ExternalPlayer.copyToClipboard(link.url).onSuccess {
                        playerMessage = "Bağlantı kopyalandı"
                    }.onFailure { t ->
                        playerMessage = "Panoya kopyalanamadı: ${t.readableMessage()}"
                    }
                },
                onOpen = {
                    ExternalPlayer.openInBrowser(link.url).onSuccess {
                        playerMessage = "Tarayıcıda açıldı"
                    }.onFailure { t ->
                        playerMessage = "Tarayıcı açılamadı: ${t.readableMessage()}"
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        playerMessage?.let { message ->
            item {
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun LinkCard(
    link: ExtractorLink,
    onPlayInApp: () -> Unit,
    onPlay: () -> Unit,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth(),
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
            }.joinToString(" • ")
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
                    WhiteButton(text = "Oynat", onClick = onPlayInApp)
                } else if (ExternalPlayer.mpvPath != null) {
                    WhiteButton(text = "mpv ile Oynat", onClick = onPlay)
                } else if (ExternalPlayer.vlcPath != null) {
                    WhiteButton(text = "VLC ile Oynat", onClick = onPlay)
                }
                BlackButton(text = "Kopyala", onClick = onCopy)
                BlackButton(text = "Aç", onClick = onOpen)
            }
        }
    }
}

private suspend fun <T> withTimeoutMessage(timeoutMs: Long, block: suspend () -> T): T =
    try {
        withTimeout(timeoutMs) { block() }
    } catch (_: TimeoutCancellationException) {
        throw RuntimeException("Zaman aşımı (${timeoutMs / 1000} sn)")
    }
