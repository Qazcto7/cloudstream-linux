package com.lagradost.cloudstream4.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.lagradost.cloudstream3.network.DesktopNetwork
import com.lagradost.cloudstream4.compose.LocalFocusOutlineDefault
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.default_icon
import com.lagradost.cloudstream4.generated.resources.ic_extensions
import com.lagradost.cloudstream4.generated.resources.ic_home
import com.lagradost.cloudstream4.generated.resources.ic_info
import com.lagradost.cloudstream4.generated.resources.ic_library
import com.lagradost.cloudstream4.generated.resources.ic_settings
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.theme.CloudStreamTheme
import com.lagradost.cloudstream4.theme.perfToColor
import com.lagradost.cloudstream4.theme.perfToMode
import com.lagradost.cloudstream4.viewmodels.ExtensionsAction
import com.lagradost.cloudstream4.viewmodels.ExtensionsViewModel2
import com.mihon.presentation.settings.collectAsState
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

private enum class DesktopDestination(val icon: DrawableResource) {
    Home(Res.drawable.ic_home),
    Library(Res.drawable.ic_library),
    Extensions(Res.drawable.ic_extensions),
    Settings(Res.drawable.ic_settings),
    About(Res.drawable.ic_info),
}

private fun DesktopDestination.label(strings: DesktopStrings): String = when (this) {
    DesktopDestination.Home -> strings.home
    DesktopDestination.Library -> strings.library
    DesktopDestination.Extensions -> strings.extensions
    DesktopDestination.Settings -> strings.settings
    DesktopDestination.About -> strings.about
}

@Composable
fun CloudStreamDesktopApp(windowState: WindowState? = null) {
    val settings = rememberAppSettings()
    val themePreference by settings.ui.theme.collectAsState()
    val primaryColorPreference by settings.ui.primaryColor.collectAsState()
    val localePreference by settings.general.locale.collectAsState()
    val language = remember(localePreference) { desktopLanguageFromCode(localePreference) }
    val strings = remember(language) { desktopStrings(language) }
    val themeMode = remember(themePreference) { perfToMode(themePreference) }
    val primaryColor = remember(primaryColorPreference) { perfToColor(primaryColorPreference) }

    val pluginManager = remember { JvmPluginManager() }
    val repositoryManager = remember { JvmRepositoryManager(settings) }
    val extensionsViewModel = remember {
        ExtensionsViewModel2(settings = settings, manager = repositoryManager)
    }
    val discordRpc = remember { DiscordRpcManager(settings) }

    val discordEnabled by settings.discord.enabled.collectAsState()
    val discordShowBrowsing by settings.discord.showBrowsing.collectAsState()
    val discordClientId by settings.discord.clientId.collectAsState()
    val desktopDns by settings.general.desktopDns.collectAsState()
    val enableNsfw by settings.provider.enableNsfwOnProviders.collectAsState()
    var nsfwInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(extensionsViewModel) {
        extensionsViewModel.onAction(ExtensionsAction.Init)
    }
    LaunchedEffect(enableNsfw) {
        if (nsfwInitialized) {
            extensionsViewModel.onAction(ExtensionsAction.Init)
        } else {
            nsfwInitialized = true
        }
    }
    LaunchedEffect(desktopDns) {
        DesktopNetwork.install(desktopDns)
    }
    LaunchedEffect(pluginManager) {
        DesktopNetwork.install(settings.general.desktopDns.get())
        pluginManager.loadAllInstalled()
    }
    LaunchedEffect(discordEnabled, discordShowBrowsing, discordClientId, localePreference) {
        discordRpc.onSettingsChanged()
    }
    DisposableEffect(discordRpc) {
        onDispose { discordRpc.shutdown() }
    }

    var playerFullscreen by remember { mutableStateOf(false) }
    var activePlayback by remember { mutableStateOf<PlaybackRequest?>(null) }
    var pendingOpenRequest by remember { mutableStateOf<LibraryOpenRequest?>(null) }
    var previousPlacement by remember { mutableStateOf(WindowPlacement.Floating) }
    LaunchedEffect(activePlayback?.link?.url) {
        if (activePlayback != null) {
            playerFullscreen = true
        }
    }
    LaunchedEffect(playerFullscreen) {
        val state = windowState ?: return@LaunchedEffect
        if (playerFullscreen) {
            if (state.placement != WindowPlacement.Fullscreen) {
                previousPlacement = state.placement
            }
            state.placement = WindowPlacement.Fullscreen
        } else if (state.placement == WindowPlacement.Fullscreen) {
            state.placement = if (previousPlacement == WindowPlacement.Fullscreen) {
                WindowPlacement.Floating
            } else {
                previousPlacement
            }
        }
    }
    LaunchedEffect(Unit) {
        PlaybackShortcuts.commands.collect { command ->
            if (command == PlaybackCommand.ExitFullscreen && activePlayback != null) {
                playerFullscreen = false
            }
        }
    }
    SideEffect {
        PlaybackShortcuts.isPlayerActive = activePlayback != null
        PlaybackShortcuts.isFullscreen = activePlayback != null && playerFullscreen
    }

    CloudStreamTheme(mode = themeMode, primaryColor = primaryColor) {
        CompositionLocalProvider(
            LocalFocusOutlineDefault provides false,
            LocalDesktopLanguage provides language,
            LocalDesktopStrings provides strings,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                var destination by remember { mutableStateOf(DesktopDestination.Home) }
                LaunchedEffect(destination, language) {
                    discordRpc.updateBrowsing(destination.label(strings))
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (destination) {
                            DesktopDestination.Home -> ProvidersScreen(
                                pluginManager = pluginManager,
                                onPlayRequest = { activePlayback = it },
                                openRequest = pendingOpenRequest,
                                onOpenRequestHandled = { pendingOpenRequest = null },
                            )
                            DesktopDestination.Library -> LibraryScreen(
                                onPlayRequest = { activePlayback = it },
                                onOpenItem = { providerName, pageUrl ->
                                    pendingOpenRequest = LibraryOpenRequest(
                                        providerName = providerName,
                                        pageUrl = pageUrl,
                                    )
                                    destination = DesktopDestination.Home
                                },
                            )
                            DesktopDestination.Extensions -> ExtensionsScreen(extensionsViewModel, pluginManager)
                            DesktopDestination.Settings -> SettingsScreen(settings)
                            DesktopDestination.About -> AboutScreen()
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
                                    onClose = {
                                        playerFullscreen = false
                                        activePlayback = null
                                    },
                                    fullscreen = playerFullscreen,
                                    onToggleFullscreen = { playerFullscreen = !playerFullscreen },
                                )
                            }
                        }
                    }
                    if (!playerFullscreen) {
                        MobileBottomBar(current = destination, onSelect = { destination = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileBottomBar(
    current: DesktopDestination,
    onSelect: (DesktopDestination) -> Unit,
) {
    val strings = LocalDesktopStrings.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DesktopDestination.entries.forEach { destination ->
                val selected = destination == current
                val label = destination.label(strings)
                val contentColor = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelect(destination) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Surface(
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        } else {
                            Color.Transparent
                        },
                        contentColor = contentColor,
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(
                            painter = painterResource(destination.icon),
                            contentDescription = label,
                            modifier = Modifier
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .size(22.dp),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = contentColor,
                    )
                }
            }
        }
    }
}
