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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.rotate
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
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.rememberAppSettings
import com.mihon.presentation.settings.collectAsState as collectPreferenceAsState
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.arrow_back
import com.lagradost.cloudstream4.generated.resources.arrow_downward
import com.lagradost.cloudstream4.generated.resources.default_icon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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

private enum class ProviderFilter {
    All,
    Nsfw,
    Movies,
    Series,
    Anime,
    Live,
}

private fun ProviderFilter.matches(api: MainAPI): Boolean = when (this) {
    ProviderFilter.All -> true
    ProviderFilter.Nsfw -> api.supportedTypes.contains(TvType.NSFW)
    ProviderFilter.Movies -> api.supportedTypes.contains(TvType.Movie)
    ProviderFilter.Series -> api.supportedTypes.contains(TvType.TvSeries) ||
        api.supportedTypes.contains(TvType.AsianDrama)
    ProviderFilter.Anime -> api.supportedTypes.any {
        it == TvType.Anime || it == TvType.AnimeMovie || it == TvType.OVA
    }
    ProviderFilter.Live -> api.supportedTypes.contains(TvType.Live)
}

private fun ProviderFilter.label(strings: DesktopStrings): String = when (this) {
    ProviderFilter.All -> strings.providerFilterAll
    ProviderFilter.Nsfw -> strings.providerFilterNsfw
    ProviderFilter.Movies -> strings.providerFilterMovies
    ProviderFilter.Series -> strings.providerFilterSeries
    ProviderFilter.Anime -> strings.providerFilterAnime
    ProviderFilter.Live -> strings.providerFilterLive
}

private fun MainAPI.providerKey(): String = "$name|${sourcePlugin ?: mainUrl}"

@Composable
fun ProvidersScreen(
    pluginManager: JvmPluginManager,
    onPlayRequest: (PlaybackRequest) -> Unit,
    openRequest: LibraryOpenRequest? = null,
    onOpenRequestHandled: () -> Unit = {},
) {
    val pluginState by pluginManager.state.collectAsState()
    val settings = rememberAppSettings()
    val enableNsfw by settings.provider.enableNsfwOnProviders.collectPreferenceAsState()
    val allProviders = remember(pluginState) {
        APIHolder.apis.withLock { APIHolder.apis.toList() }
    }
    val providers = remember(allProviders, enableNsfw) {
        if (enableNsfw) {
            allProviders
        } else {
            allProviders.filterNot { it.supportedTypes.contains(TvType.NSFW) }
        }
    }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var pendingOpenUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(providers) {
        if (selectedKey == null || providers.none { it.providerKey() == selectedKey }) {
            selectedKey = providers.firstOrNull()?.providerKey()
        }
    }
    LaunchedEffect(openRequest, providers) {
        val request = openRequest ?: return@LaunchedEffect
        val target = providers.firstOrNull { it.name == request.providerName }
        if (target != null) {
            selectedKey = target.providerKey()
            pendingOpenUrl = request.pageUrl
            onOpenRequestHandled()
        } else if (providers.isNotEmpty()) {
            onOpenRequestHandled()
        }
    }
    val selected = providers.firstOrNull { it.providerKey() == selectedKey }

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
                    onSelectProvider = {
                        pendingOpenUrl = null
                        selectedKey = it.providerKey()
                    },
                    onPlayRequest = onPlayRequest,
                    openPageUrl = pendingOpenUrl,
                    onOpenPageConsumed = { pendingOpenUrl = null },
                )
            }
        }
    }
}

@Composable
private fun EmptyProvidersPane(failures: List<PluginLoadFailure>) {
    val strings = LocalDesktopStrings.current
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(Res.drawable.default_icon),
                contentDescription = null,
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = strings.noProvidersTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = strings.noProvidersSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (failures.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(
                    text = strings.pluginErrorsTitle,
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
    onPlayRequest: (PlaybackRequest) -> Unit,
    openPageUrl: String? = null,
    onOpenPageConsumed: () -> Unit = {},
) {
    val strings = LocalDesktopStrings.current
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
    var providerFilter by remember { mutableStateOf(ProviderFilter.All) }
    var skipNextHomeLoad by remember(provider) { mutableStateOf(false) }
    val filteredProviders = remember(providers, providerFilter) {
        providers.filter { providerFilter.matches(it) }
    }
    val hasNsfwProviders = remember(providers) {
        providers.any { it.supportedTypes.contains(TvType.NSFW) }
    }

    fun loadHome() {
        if (!hasHome) return
        val requests = provider.mainPage
            .filter { it.data.isNotBlank() }
            .map { MainPageRequest(it.name, it.data, it.horizontalImages) }
        if (requests.isEmpty()) return
        scope.launch {
            loading = strings.loadingHome
            error = null
            val timeout = maxOf(90_000L, 20_000L * requests.size)
            runCatching {
                withTimeoutMessage(timeout, strings) {
                    val sections = mutableListOf<HomePageList>()
                    if (provider.sequentialMainPage) {
                        requests.forEachIndexed { index, request ->
                            if (index > 0 && provider.sequentialMainPageDelay > 0) {
                                delay(provider.sequentialMainPageDelay)
                            }
                            runCatching {
                                provider.getMainPage(1, request)?.items.orEmpty()
                            }.getOrNull()?.let { fetched ->
                                sections.addAll(
                                    fetched.map { list ->
                                        if (list.name.isBlank() && request.name.isNotBlank()) {
                                            list.copy(name = request.name)
                                        } else {
                                            list
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        coroutineScope {
                            requests.map { request ->
                                async {
                                    runCatching {
                                        provider.getMainPage(1, request)?.items.orEmpty()
                                    }.getOrDefault(emptyList()).map { list ->
                                        if (list.name.isBlank() && request.name.isNotBlank()) {
                                            list.copy(name = request.name)
                                        } else {
                                            list
                                        }
                                    }
                                }
                            }.awaitAll().forEach { sections.addAll(it) }
                        }
                    }
                    sections.filter { it.list.isNotEmpty() }
                }
            }.onSuccess { sections ->
                loading = null
                if (sections.isEmpty()) {
                    error = strings.providerReturnedNoHome
                } else {
                    homeSections = sections
                    val featured = sections.firstOrNull { it.list.isNotEmpty() }?.list?.firstOrNull()
                    heroItem = featured
                    heroDetail = null
                    if (featured != null) {
                        scope.launch {
                            heroDetail = runCatching {
                                withTimeoutMessage(60_000, strings) { provider.load(featured.url) }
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

    LaunchedEffect(provider, openPageUrl) {
        val url = openPageUrl
        if (url != null) {
            skipNextHomeLoad = true
            loading = strings.loading
            error = null
            runCatching {
                withTimeoutMessage(90_000, strings) { provider.load(url) }
            }.onSuccess { response ->
                loading = null
                if (response == null) {
                    error = strings.detailsUnavailable
                } else {
                    backStack.clear()
                    pane = ProviderPane.Detail(response)
                }
            }.onFailure { t ->
                loading = null
                error = t.readableMessage()
            }
            onOpenPageConsumed()
        } else if (hasHome && !skipNextHomeLoad && homeSections == null) {
            loadHome()
        }
    }

    fun runSearch(rawQuery: String) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return
        scope.launch {
            loading = strings.searching
            error = null
            runCatching {
                withTimeoutMessage(90_000, strings) { provider.search(q, 1) }
            }.onSuccess { response ->
                loading = null
                backStack.clear()
                pane = ProviderPane.Results(q, response?.items ?: emptyList())
                if (response == null) error = strings.noProviderResponse
            }.onFailure { t ->
                loading = null
                error = t.readableMessage()
            }
        }
    }

    fun openDetail(item: SearchResponse, autoPlay: Boolean = false) {
        scope.launch {
            loading = strings.loadingItem(item.name)
            error = null
            runCatching {
                withTimeoutMessage(90_000, strings) { provider.load(item.url) }
            }.onSuccess { response ->
                loading = null
                if (response == null) {
                    error = strings.detailsUnavailable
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
        if (pane is ProviderPane.Home && homeSections == null && hasHome) {
            skipNextHomeLoad = false
            loadHome()
        }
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
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ProviderFilterChip(
                                text = ProviderFilter.All.label(strings),
                                selected = providerFilter == ProviderFilter.All,
                                onClick = { providerFilter = ProviderFilter.All },
                            )
                            if (hasNsfwProviders) {
                                ProviderFilterChip(
                                    text = ProviderFilter.Nsfw.label(strings),
                                    selected = providerFilter == ProviderFilter.Nsfw,
                                    onClick = { providerFilter = ProviderFilter.Nsfw },
                                )
                            }
                            ProviderFilterChip(
                                text = ProviderFilter.Movies.label(strings),
                                selected = providerFilter == ProviderFilter.Movies,
                                onClick = { providerFilter = ProviderFilter.Movies },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ProviderFilterChip(
                                text = ProviderFilter.Series.label(strings),
                                selected = providerFilter == ProviderFilter.Series,
                                onClick = { providerFilter = ProviderFilter.Series },
                            )
                            ProviderFilterChip(
                                text = ProviderFilter.Anime.label(strings),
                                selected = providerFilter == ProviderFilter.Anime,
                                onClick = { providerFilter = ProviderFilter.Anime },
                            )
                            ProviderFilterChip(
                                text = ProviderFilter.Live.label(strings),
                                selected = providerFilter == ProviderFilter.Live,
                                onClick = { providerFilter = ProviderFilter.Live },
                            )
                        }
                    }
                    filteredProviders.forEach { item ->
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
                    if (filteredProviders.isEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = strings.noMatchingProviders,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            onClick = {},
                            enabled = false,
                        )
                    }
                    if (failures.isNotEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = strings.pluginErrorCount(failures.size),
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
                placeHolder = strings.searchPlaceholder,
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
                text = strings.search,
                onClick = { if (query.isNotBlank()) runSearch(query) },
            )
        }

        if (pane !is ProviderPane.Home) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BlackButton(text = strings.back, onClick = { goBack() })
                if (pane is ProviderPane.Results) {
                    BlackButton(
                        text = strings.home,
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
                        text = strings.dismiss,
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
                            onPlayRequest = onPlayRequest,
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
    val strings = LocalDesktopStrings.current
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
                    text = if (hasHome) strings.loadingHome else strings.searchToWatch,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.searchHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasHome) {
                    Spacer(Modifier.height(14.dp))
                    WhiteButton(text = strings.loadHomeButton, onClick = onReloadHome)
                }
            }
        }
    } else if (sections.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = strings.homeEmpty,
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
                        val rawTitle = section.name.ifBlank { strings.latest }
                        val sectionTitle = rememberTranslatedContent(rawTitle) ?: rawTitle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item(key = "row-${section.name}") {
                        PosterRow(
                            items = section.list,
                            onItemClick = onItemClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterRow(
    items: List<SearchResponse>,
    onItemClick: (SearchResponse) -> Unit,
) {
    val strings = LocalDesktopStrings.current
    val rowState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Box(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items) { item ->
                PosterCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    modifier = Modifier.width(148.dp),
                )
            }
        }
        if (rowState.canScrollBackward) {
            RowScrollButton(
                contentDescription = strings.rowsScrollLeft,
                rotateIcon = false,
                onClick = {
                    scope.launch {
                        val step = (rowState.layoutInfo.viewportSize.width * 0.8f).coerceAtLeast(300f)
                        rowState.animateScrollBy(-step)
                    }
                },
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp),
            )
        }
        if (rowState.canScrollForward) {
            RowScrollButton(
                contentDescription = strings.rowsScrollRight,
                rotateIcon = true,
                onClick = {
                    scope.launch {
                        val step = (rowState.layoutInfo.viewportSize.width * 0.8f).coerceAtLeast(300f)
                        rowState.animateScrollBy(step)
                    }
                },
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
            )
        }
    }
}

@Composable
private fun RowScrollButton(
    contentDescription: String,
    rotateIcon: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color.Black.copy(alpha = 0.65f),
        contentColor = Color.White,
        shape = CircleShape,
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(Res.drawable.arrow_back),
                contentDescription = contentDescription,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(if (rotateIcon) 180f else 0f),
            )
        }
    }
}

@Composable
private fun ProviderFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun HeroBanner(
    item: SearchResponse,
    detail: LoadResponse?,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    val strings = LocalDesktopStrings.current
    val backdrop = detail?.backgroundPosterUrl ?: detail?.posterUrl ?: item.posterUrl
    val headers = detail?.posterHeaders ?: item.posterHeaders
    val rawTitle = detail?.name ?: item.name
    val title = rememberTranslatedContent(rawTitle) ?: rawTitle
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
                WhiteButton(text = strings.play, onClick = onPlay)
                BlackButton(text = strings.info, onClick = onClick)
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
    val strings = LocalDesktopStrings.current
    val displayName = rememberTranslatedContent(item.name) ?: item.name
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
                contentDescription = displayName,
            )
            val badge = buildList {
                (item as? MovieSearchResponse)?.year?.let { add(it.toString()) }
                (item as? TvSeriesSearchResponse)?.let { series ->
                    series.year?.let { add(it.toString()) }
                    series.episodes?.let { add(strings.episodeCountBadge(it)) }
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
            text = displayName,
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
    val strings = LocalDesktopStrings.current
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text(
            text = strings.resultsFor(query, results.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = strings.noResults,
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

private fun LoadResponse.playableEntries(strings: DesktopStrings): List<PlayableEntry> = when (this) {
    is MovieLoadResponse -> listOf(PlayableEntry(strings.playMovie, dataUrl))
    is LiveStreamLoadResponse -> listOf(PlayableEntry(strings.openLiveStream, dataUrl))
    is TvSeriesLoadResponse -> episodes.mapIndexed { index, episode ->
        PlayableEntry(episodeLabel(strings, episode, index), episode.data)
    }

    is AnimeLoadResponse -> episodes.flatMap { (dub, list) ->
        val prefix = if (dub != DubStatus.None) "${dub.name} · " else ""
        list.mapIndexed { index, episode ->
            PlayableEntry(prefix + episodeLabel(strings, episode, index), episode.data)
        }
    }

    else -> emptyList()
}

private fun episodeLabel(strings: DesktopStrings, episode: Episode, index: Int): String = buildString {
    val season = episode.season
    val number = episode.episode
    if (season != null && number != null) {
        append("S${season}E$number")
    } else if (number != null) {
        append(strings.episodeNumber(number))
    } else {
        append(strings.episodeNumber(index + 1))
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
    onPlayRequest: (PlaybackRequest) -> Unit,
) {
    val strings = LocalDesktopStrings.current
    val downloads by DownloadManager.state.collectAsState()
    var activeDownloadId by remember { mutableStateOf<String?>(null) }
    var resolving by remember { mutableStateOf<String?>(null) }
    var activeLabel by remember { mutableStateOf<String?>(null) }
    var resolveError by remember { mutableStateOf<String?>(null) }
    var links by remember { mutableStateOf<List<ExtractorLink>>(emptyList()) }
    var subtitleCount by remember { mutableStateOf(0) }
    var playerMessage by remember { mutableStateOf<String?>(null) }
    var autoPlayed by remember { mutableStateOf(false) }
    val entries = remember(response, strings.language) { response.playableEntries(strings) }
    val posterUrl = response.posterUrl ?: response.backgroundPosterUrl
    val isLive = response is LiveStreamLoadResponse
    val libraryState by LibraryStore.state.collectAsState()
    val favoriteId = LibraryStore.favoriteId(provider.name, response.url)
    val isFavorite = libraryState.favorites.any { it.id == favoriteId }
    val displayTitle = rememberTranslatedContent(response.name) ?: response.name
    val displayActiveLabel = rememberTranslatedContent(activeLabel) ?: activeLabel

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
                withTimeoutMessage(timeout, strings) {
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
                    resolveError = if (ok) strings.noPlayableLink else strings.providerReturnedNoLink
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
            onPlayRequest(
                PlaybackRequest(
                    link = links.first(),
                    title = listOfNotNull(displayTitle, displayActiveLabel).joinToString(" · "),
                    posterUrl = posterUrl,
                    isLive = isLive,
                    providerName = provider.name,
                    pageUrl = response.url,
                    posterHeaders = response.posterHeaders.orEmpty(),
                    episodeLabel = activeLabel,
                )
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                            text = displayTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildList {
                            add(response.type.name)
                            response.year?.let { add(it.toString()) }
                            response.duration?.let { add(strings.durationMinutes(it)) }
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
            item(key = "favorite-action") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val onToggleFavorite: () -> Unit = {
                        LibraryStore.toggleFavorite(
                            providerName = provider.name,
                            pageUrl = response.url,
                            title = displayTitle,
                            posterUrl = posterUrl,
                            posterHeaders = response.posterHeaders.orEmpty(),
                        )
                        Unit
                    }
                    if (isFavorite) {
                        BlackButton(text = strings.removeFromFavorites, onClick = onToggleFavorite)
                    } else {
                        WhiteButton(text = strings.addToFavorites, onClick = onToggleFavorite)
                    }
                }
            }
            item {
                Text(
                    text = if (entries.size == 1) strings.watch else strings.episodesHeading,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            if (entries.isEmpty()) {
                item {
                    Text(
                        text = strings.noPlayableEpisodes,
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
                                text = strings.resolving,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = strings.play,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        if (links.isNotEmpty() || resolveError != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onBackground,
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.linksHeading + (displayActiveLabel?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (links.isNotEmpty()) {
                                val extras = buildList {
                                    if (subtitleCount > 0) add(strings.subtitlesFound(subtitleCount))
                                    if (ExternalPlayer.mpvPath == null && ExternalPlayer.vlcPath == null) {
                                        add(strings.installMpvVlcHint)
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
                        Spacer(Modifier.width(8.dp))
                        BlackButton(
                            text = strings.close,
                            onClick = {
                                activeLabel = null
                                activeDownloadId = null
                                links = emptyList()
                                resolveError = null
                                subtitleCount = 0
                                playerMessage = null
                            },
                        )
                    }
                    val activeDownload = activeDownloadId?.let { id ->
                        downloads.firstOrNull { it.id == id }
                    }
                    activeDownload?.let { entry ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    when (entry.status) {
                                        DownloadStatus.Downloading, DownloadStatus.Queued -> {
                                            BlackButton(
                                                text = strings.cancel,
                                                onClick = { DownloadManager.cancelDownload(entry.id) },
                                            )
                                        }
                                        else -> Unit
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                val statusText = when (entry.status) {
                                    DownloadStatus.Queued -> strings.downloadStatusQueued
                                    DownloadStatus.Downloading -> {
                                        val total = entry.totalBytes
                                        if (total != null && total > 0L) {
                                            val fraction = (entry.downloadedBytes.toFloat() / total.toFloat())
                                                .coerceIn(0f, 1f)
                                            "${strings.downloadStatusDownloading} ${(fraction * 100).toInt()}% · " +
                                                "${formatDownloadSize(entry.downloadedBytes)} / ${formatDownloadSize(total)}"
                                        } else {
                                            "${strings.downloadStatusDownloading} ${formatDownloadSize(entry.downloadedBytes)}"
                                        }
                                    }
                                    DownloadStatus.Completed -> strings.downloadStatusCompleted
                                    DownloadStatus.Failed -> strings.downloadStatusFailed
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when (entry.status) {
                                        DownloadStatus.Failed -> MaterialTheme.colorScheme.error
                                        DownloadStatus.Completed -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                val total = entry.totalBytes
                                if (entry.status == DownloadStatus.Downloading || entry.status == DownloadStatus.Queued) {
                                    Spacer(Modifier.height(6.dp))
                                    if (total != null && total > 0L) {
                                        val fraction = (entry.downloadedBytes.toFloat() / total.toFloat())
                                            .coerceIn(0f, 1f)
                                        LinearProgressIndicator(
                                            progress = { fraction },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surface,
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth(),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surface,
                                        )
                                    }
                                }
                                if (entry.status == DownloadStatus.Failed && entry.error != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = strings.downloadError(entry.error),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                    resolveError?.let { message ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = strings.resolveFailed(message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (links.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(links) { link ->
                                LinkCard(
                                    link = link,
                                    onPlayInApp = {
                                        onPlayRequest(
                                            PlaybackRequest(
                                                link = link,
                                                title = listOfNotNull(displayTitle, displayActiveLabel).joinToString(" · "),
                                                posterUrl = posterUrl,
                                                isLive = isLive,
                                                providerName = provider.name,
                                                pageUrl = response.url,
                                                posterHeaders = response.posterHeaders.orEmpty(),
                                                episodeLabel = activeLabel,
                                            )
                                        )
                                    },
                                    onPlay = {
                                        ExternalPlayer.play(link).onSuccess {
                                            playerMessage = strings.openedWith(if (ExternalPlayer.mpvPath != null) "mpv" else "VLC")
                                        }.onFailure { t ->
                                            playerMessage = strings.playerLaunchFailed(t.readableMessage())
                                        }
                                    },
                                    onCopy = {
                                        ExternalPlayer.copyToClipboard(link.url).onSuccess {
                                            playerMessage = strings.linkCopied
                                        }.onFailure { t ->
                                            playerMessage = strings.clipboardFailed(t.readableMessage())
                                        }
                                    },
                                    onOpen = {
                                        ExternalPlayer.openInBrowser(link.url).onSuccess {
                                            playerMessage = strings.openedInBrowser
                                        }.onFailure { t ->
                                            playerMessage = strings.browserOpenFailed(t.readableMessage())
                                        }
                                    },
                                    onDownload = {
                                        val downloadId = DownloadManager.startDownload(
                                            title = listOfNotNull(displayTitle, displayActiveLabel).joinToString(" · "),
                                            providerName = provider.name,
                                            posterUrl = posterUrl,
                                            link = link,
                                        )
                                        activeDownloadId = downloadId
                                        playerMessage = null
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    playerMessage?.let { message ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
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
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalDesktopStrings.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = link.name.ifBlank { link.source.ifBlank { strings.streamFallback } },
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
                    WhiteButton(text = strings.play, onClick = onPlayInApp)
                } else if (ExternalPlayer.mpvPath != null) {
                    WhiteButton(text = strings.playWithMpv, onClick = onPlay)
                } else if (ExternalPlayer.vlcPath != null) {
                    WhiteButton(text = strings.playWithVlc, onClick = onPlay)
                }
                val canDownload = link.type == ExtractorLinkType.VIDEO ||
                    link.type == ExtractorLinkType.M3U8 ||
                    link.url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
                if (canDownload) {
                    BlackButton(text = strings.download, onClick = onDownload)
                }
                BlackButton(text = strings.copy, onClick = onCopy)
                BlackButton(text = strings.open, onClick = onOpen)
            }
        }
    }
}

private suspend fun <T> withTimeoutMessage(
    timeoutMs: Long,
    strings: DesktopStrings,
    block: suspend () -> T,
): T = try {
    withTimeout(timeoutMs) { block() }
} catch (_: TimeoutCancellationException) {
    throw RuntimeException(strings.timeoutMessage(timeoutMs / 1000))
}

private fun formatDownloadSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
