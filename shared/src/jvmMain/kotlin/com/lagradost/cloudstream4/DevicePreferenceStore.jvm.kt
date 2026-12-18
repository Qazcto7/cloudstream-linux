package com.lagradost.cloudstream4

import androidx.compose.runtime.Composable
import com.mihon.common.preference.FilePreferenceStore
import com.mihon.common.preference.InMemoryPreferenceStore

/** Shared, disk-backed settings for the desktop/JVM app. */
internal val settings: AppSettings by lazy { AppSettings(preferences = FilePreferenceStore()) }

@Composable
actual fun rememberAppSettings(): AppSettings = settings

/** In-memory settings for tests, previews and throwaway tooling. */
fun inMemoryAppSettings(): AppSettings =
    AppSettings(preferences = InMemoryPreferenceStore())
