package com.lagradost.cloudstream4.desktop

import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.utils.ExtractorLink
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File

/** Launches resolved streams in an external player (mpv preferred, VLC fallback). */
object ExternalPlayer {
    val mpvPath: String? by lazy { findExecutable("mpv") }
    val vlcPath: String? by lazy { findExecutable("vlc") }

    fun findExecutable(name: String): String? {
        val path = System.getenv("PATH") ?: return null
        return path.split(File.pathSeparatorChar)
            .asSequence()
            .filter { it.isNotBlank() }
            .map { File(it, name) }
            .firstOrNull { it.isFile && it.canExecute() }
            ?.absolutePath
    }

    fun play(link: ExtractorLink): Result<Unit> = runCatching {
        val headers = link.getAllHeaders().toMutableMap()
        if (headers.keys.none { it.equals("user-agent", ignoreCase = true) }) {
            headers["User-Agent"] = USER_AGENT
        }

        val mpv = mpvPath
        if (mpv != null) {
            val args = mutableListOf(mpv, "--no-terminal", "--force-window=yes")
            if (headers.isNotEmpty()) {
                val headerValue = headers.entries.joinToString(",") { (key, value) ->
                    "$key: ${value.replace(",", " ")}"
                }
                args.add("--http-header-fields=$headerValue")
            }
            args.add(link.url)
            ProcessBuilder(args)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            return@runCatching
        }

        val vlc = vlcPath ?: throw IllegalStateException("Neither mpv nor VLC is installed")
        val args = mutableListOf(vlc)
        headers.entries.firstOrNull { it.key.equals("user-agent", ignoreCase = true) }?.value?.let {
            args.add("--http-user-agent=$it")
        }
        val referer = headers.entries.firstOrNull { it.key.equals("referer", ignoreCase = true) }?.value
            ?: link.referer
        if (referer.isNotBlank()) {
            args.add("--http-referrer=$referer")
        }
        args.add(link.url)
        ProcessBuilder(args)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
    }

    fun copyToClipboard(text: String): Result<Unit> = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }

    fun openInBrowser(url: String): Result<Unit> = runCatching {
        val xdgOpen = findExecutable("xdg-open")
            ?: throw IllegalStateException("xdg-open is not installed")
        ProcessBuilder(xdgOpen, url)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
    }
}
