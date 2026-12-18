package com.lagradost.cloudstream4.desktop

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class PlaybackCommand {
    TogglePause,
    ExitFullscreen,
}

/** Global keyboard shortcut bridge between the window and the embedded player. */
object PlaybackShortcuts {
    private val _commands = MutableSharedFlow<PlaybackCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<PlaybackCommand> = _commands.asSharedFlow()

    @Volatile
    var isPlayerActive: Boolean = false

    @Volatile
    var isFullscreen: Boolean = false

    fun send(command: PlaybackCommand) {
        _commands.tryEmit(command)
    }
}
