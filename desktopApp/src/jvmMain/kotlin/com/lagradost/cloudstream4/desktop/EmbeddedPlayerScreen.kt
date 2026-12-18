package com.lagradost.cloudstream4.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.ic_play_arrow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import kotlin.math.max

data class PlaybackRequest(
    val link: ExtractorLink,
    val title: String,
    val posterUrl: String? = null,
    val isLive: Boolean = false,
    val providerName: String? = null,
    val pageUrl: String? = null,
    val posterHeaders: Map<String, String> = emptyMap(),
    val episodeLabel: String? = null,
)

@Composable
fun EmbeddedPlayerScreen(
    request: PlaybackRequest,
    discordRpc: DiscordRpcManager,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    fullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
) {
    val strings = LocalDesktopStrings.current
    var controller by remember { mutableStateOf<MpvController?>(null) }
    var controllerError by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    var paused by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(0.0) }
    var duration by remember { mutableStateOf(0.0) }
    var volume by remember { mutableStateOf(100.0) }
    var seeking by remember { mutableStateOf(false) }
    var seekPosition by remember { mutableStateOf(0.0) }
    var externalMessage by remember { mutableStateOf<String?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableStateOf(0) }
    val latestPosition by rememberUpdatedState(position)
    val latestDuration by rememberUpdatedState(duration)

    DisposableEffect(request.link.url) {
        playbackError = null
        controllerError = null
        runCatching {
            MpvController(
                link = request.link,
                onFrame = { frame = it },
                onError = { playbackError = it },
                onEnded = { ended = true },
            )
        }.onSuccess { created ->
            controller = created
        }.onFailure { error ->
            controller = null
            controllerError = error.readableMessage()
        }
        onDispose {
            if (request.pageUrl != null) {
                LibraryStore.recordPlayback(request, latestPosition.toLong(), latestDuration.toLong())
            }
            controller?.release()
            controller = null
            discordRpc.stopPlaying()
        }
    }

    LaunchedEffect(controller) {
        val active = controller ?: return@LaunchedEffect
        if (request.pageUrl != null) {
            LibraryStore.recordPlayback(request, 0, 0)
        }
        var lastHistorySave = System.currentTimeMillis()
        discordRpc.updatePlaying(
            title = request.title,
            positionSec = 0,
            durationSec = 0,
            paused = false,
            posterUrl = request.posterUrl,
            live = request.isLive,
        )
        while (true) {
            val snapshot = withContext(Dispatchers.IO) {
                runCatching { active.snapshot() }.getOrNull()
            }
            if (snapshot != null) {
                position = snapshot.position
                duration = snapshot.duration
                paused = snapshot.paused
                ended = snapshot.eof
                if (!seeking && snapshot.volume.isFinite()) {
                    volume = snapshot.volume
                }
                if (request.pageUrl != null && System.currentTimeMillis() - lastHistorySave >= 2_000L) {
                    LibraryStore.recordPlayback(
                        request,
                        snapshot.position.toLong(),
                        snapshot.duration.toLong(),
                    )
                    lastHistorySave = System.currentTimeMillis()
                }
                discordRpc.updatePlaying(
                    title = request.title,
                    positionSec = snapshot.position.toLong(),
                    durationSec = snapshot.duration.toLong(),
                    paused = snapshot.paused || snapshot.eof,
                    posterUrl = request.posterUrl,
                    live = request.isLive,
                )
            }
            delay(250)
        }
    }

    LaunchedEffect(controller) {
        PlaybackShortcuts.commands.collect { command ->
            when (command) {
                PlaybackCommand.TogglePause -> {
                    val active = controller ?: return@collect
                    controlsVisible = true
                    interactionTick++
                    if (ended) {
                        ended = false
                        paused = false
                        active.replay()
                    } else {
                        val next = !paused
                        paused = next
                        active.setPaused(next)
                    }
                }

                PlaybackCommand.ExitFullscreen -> {
                    controlsVisible = true
                    interactionTick++
                }
            }
        }
    }

    LaunchedEffect(controller, frame != null) {
        if (controller != null && frame == null) {
            delay(30_000)
            if (frame == null && controllerError == null && playbackError == null) {
                playbackError = strings.openingStreamTimeout
            }
        }
    }

    val errorMessage = controllerError ?: playbackError

    LaunchedEffect(paused, ended, errorMessage) {
        if (paused || ended || errorMessage != null) {
            controlsVisible = true
        }
    }

    LaunchedEffect(controlsVisible, paused, ended, seeking, errorMessage, interactionTick) {
        if (controlsVisible && errorMessage == null && !paused && !ended && !seeking) {
            delay(3_000)
            controlsVisible = false
        }
    }

    val sliderMax = max(1.0, duration).toFloat()
    val sliderValue = if (seeking) seekPosition.toFloat() else position.toFloat().coerceIn(0f, sliderMax)
    val showTopChrome = controlsVisible || errorMessage != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(if (fullscreen) 0.dp else 20.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Move ||
                            event.type == PointerEventType.Enter ||
                            event.type == PointerEventType.Press ||
                            event.type == PointerEventType.Scroll
                        ) {
                            controlsVisible = true
                            interactionTick++
                        }
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(if (fullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            when {
                errorMessage != null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text(
                        text = strings.playbackFailed,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFF8A80),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ExternalPlayer.mpvPath != null || ExternalPlayer.vlcPath != null) {
                            WhiteButton(
                                text = if (ExternalPlayer.mpvPath != null) strings.openInMpv else strings.openInVlc,
                                onClick = {
                                    ExternalPlayer.play(request.link)
                                        .onSuccess { externalMessage = strings.openedExternalPlayer }
                                        .onFailure { t -> externalMessage = strings.externalPlayerFailed(t.readableMessage()) }
                                },
                            )
                        }
                        BlackButton(
                            text = strings.copyUrl,
                            onClick = {
                                ExternalPlayer.copyToClipboard(request.link.url)
                                    .onSuccess { externalMessage = strings.urlCopied }
                                    .onFailure { t -> externalMessage = strings.clipboardError(t.readableMessage()) }
                            },
                        )
                    }
                    externalMessage?.let { message ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFB0B0B0),
                        )
                    }
                }

                frame != null -> Image(
                    bitmap = frame!!,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )

                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = strings.openingStream,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                }
            }

            AnimatedVisibility(
                visible = showTopChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                            )
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.nowPlaying,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFD0D0D0),
                        )
                        Text(
                            text = request.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BlackButton(
                        text = if (fullscreen) strings.exitFullscreen else strings.fullscreen,
                        onClick = onToggleFullscreen,
                    )
                    Spacer(Modifier.width(8.dp))
                    BlackButton(text = strings.close, onClick = onClose)
                }
            }

            AnimatedVisibility(
                visible = controlsVisible && errorMessage == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val active = controller
                    val showPauseIcon = !paused && !ended
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable {
                                controlsVisible = true
                                interactionTick++
                                if (ended) {
                                    ended = false
                                    paused = false
                                    active?.replay()
                                } else {
                                    val next = !paused
                                    paused = next
                                    active?.setPaused(next)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (showPauseIcon) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .width(5.dp)
                                        .height(18.dp)
                                        .background(Color.Black, RoundedCornerShape(2.dp))
                                )
                                Box(
                                    modifier = Modifier
                                        .width(5.dp)
                                        .height(18.dp)
                                        .background(Color.Black, RoundedCornerShape(2.dp))
                                )
                            }
                        } else {
                            Icon(
                                painter = painterResource(Res.drawable.ic_play_arrow),
                                contentDescription = if (ended) strings.replay else strings.play,
                                tint = Color.Black,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Text(
                        text = formatPlaybackTime(position),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE0E0E0),
                    )
                    Slider(
                        value = sliderValue.coerceIn(0f, sliderMax),
                        onValueChange = { value ->
                            seeking = true
                            seekPosition = value.toDouble()
                            controlsVisible = true
                            interactionTick++
                        },
                        onValueChangeFinished = {
                            seeking = false
                            active?.seekTo(seekPosition)
                        },
                        valueRange = 0f..sliderMax,
                        enabled = duration > 0.0,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatPlaybackTime(duration),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE0E0E0),
                    )
                    Text(
                        text = strings.volume,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE0E0E0),
                    )
                    Slider(
                        value = volume.toFloat().coerceIn(0f, 100f),
                        onValueChange = { value ->
                            volume = value.toDouble()
                            active?.setVolume(value.toInt())
                            controlsVisible = true
                            interactionTick++
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier.width(120.dp),
                    )
                }
            }
        }
    }
}

internal fun formatPlaybackTime(seconds: Double): String {
    val total = seconds.coerceAtLeast(0.0).toLong()
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val secs = total % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, secs)
    } else {
        "%02d:%02d".format(minutes, secs)
    }
}
