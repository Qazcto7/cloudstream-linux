package com.lagradost.cloudstream4.desktop

import java.nio.file.Path

/** XDG-aware paths for the Linux desktop app. */
object DesktopPaths {
    private fun xdgDir(envVariable: String, fallbackRelative: String): Path {
        val base = System.getenv(envVariable)?.takeIf { it.isNotBlank() }
            ?: (System.getProperty("user.home") + "/" + fallbackRelative)
        return Path.of(base, "cloudstream")
    }

    val configDir: Path get() = xdgDir("XDG_CONFIG_HOME", ".config")
    val dataDir: Path get() = xdgDir("XDG_DATA_HOME", ".local/share")
    val cacheDir: Path get() = xdgDir("XDG_CACHE_HOME", ".cache")

    val repositoriesFile: Path get() = configDir.resolve("repositories.json")
    val pluginsDir: Path get() = dataDir.resolve("extensions")
    val libraryFile: Path get() = dataDir.resolve("library.json")
    val downloadsDir: Path get() = dataDir.resolve("downloads")
    val downloadsFile: Path get() = downloadsDir.resolve("downloads.json")
}
