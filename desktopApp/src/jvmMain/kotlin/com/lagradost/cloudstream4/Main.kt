package com.lagradost.cloudstream4

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.lagradost.cloudstream4.desktop.CloudStreamDesktopApp
import com.lagradost.cloudstream4.desktop.PlaybackCommand
import com.lagradost.cloudstream4.desktop.PlaybackShortcuts
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.app_name
import com.lagradost.cloudstream4.generated.resources.default_icon
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.awt.Dimension

fun main() = application {
    val windowState = rememberWindowState(
        placement = WindowPlacement.Floating,
        width = 1280.dp,
        height = 820.dp,
    )
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = stringResource(Res.string.app_name),
        icon = painterResource(Res.drawable.default_icon),
        onPreviewKeyEvent = { event ->
            if (event.type == KeyEventType.KeyDown && PlaybackShortcuts.isPlayerActive) {
                when {
                    event.key == Key.Spacebar -> {
                        PlaybackShortcuts.send(PlaybackCommand.TogglePause)
                        true
                    }

                    event.key == Key.Escape && PlaybackShortcuts.isFullscreen -> {
                        PlaybackShortcuts.send(PlaybackCommand.ExitFullscreen)
                        true
                    }

                    else -> false
                }
            } else {
                false
            }
        },
    ) {
        DisposableEffect(Unit) {
            window.minimumSize = Dimension(960, 640)
            onDispose {}
        }
        CloudStreamDesktopApp(windowState = windowState)
    }
}
