# CloudStream Linux Desktop

This branch adapts CloudStream to run as a native Linux desktop application using
the shared Compose Multiplatform UI (`:shared`) and the JVM target of `:library`.

## Current status

Working:

- Compose Desktop application shell (`:desktopApp`) with a Linux-first sidebar layout
- Disk-backed settings store (`~/.config/cloudstream/settings.properties`)
- Live theme and primary color switching (all shared CloudStream themes/colors)
- Extensions screen backed by the shared `ExtensionsViewModel2` state machine
- Repository management: add, reload, remove, per-repository plugin lists
- Built-in prebuilt repositories: `Qazcto7/cloudstream-repo` and
  `Kraptor'un CloudStream Reposu | @kraptor123` (`Qazcto7/cs-kraptor`) are
  available in Extensions out of the box
- **DNS over HTTPS**: selectable in Settings → Network (Cloudflare by default)
  to bypass ISP DNS blocks; legacy Kraptor/aytzey domain-list URLs are rewritten
  to `Qazcto7/cs-kraptor`'s maintained domain list
- Plugin state persists under `~/.local/share/cloudstream/shared_prefs` via a
  disk-backed Android `SharedPreferences` implementation
- Plugin downloads with progress, SHA-256/SHA-512/MD5 checksum verification and
  atomic file replacement
- **JVM plugin runtime**: `.cs3` packages (`manifest.json` + `classes*.dex`) are
  translated from DEX to JVM jars with dex2jar (cached by content hash under
  `~/.cache/cloudstream/plugin-jars`) and loaded with a parent-first
  `URLClassLoader`; providers register into the shared `APIHolder`
- **Mobile-style UI**: bottom navigation bar, provider switcher pill, hero banner
  with backdrop/poster, horizontal poster rows, search results poster grid and
  poster/backdrop detail pages; images are loaded asynchronously and cached under
  `~/.cache/cloudstream/images`
- **Turkish & English UI**: switch language from Settings → Appearance → Language
  (also applies to Discord Rich Presence status text); provider content titles
  and category names are translated to the selected UI language via a cached
  Google Translate web request
- **Fullscreen playback**: starting a video expands the player edge-to-edge and
  switches the application window to fullscreen together with the video; pressing
  Esc or the Exit fullscreen button exits fullscreen for both the player and the
  application window (the player stays open in a normal window). Space toggles pause/resume
- **NSFW / +18 support**: enabling Settings → Extensions & providers → Show NSFW
  providers includes 18+ plugins/providers (for example the `Cs-GizliKeyif` repo)
- **Correct video colors**: libmpv frames are rendered with RGB0 (RGBX) ordering
  matching Skia's `RGB_888X` format
- **Library**: new Library tab with watch history, favorites and downloads.
  History records playback title/provider/episode/progress and reopens the
  provider detail page; favorites can be toggled from any detail page;
  resolved links can be downloaded from the stream picker (direct HTTP or
  ffmpeg for HLS) with inline progress/cancel in the stream picker and
  progress/cancel/delete/local playback from the Downloads tab. Data lives under
  `~/.local/share/cloudstream/library.json` and `~/.local/share/cloudstream/downloads/`.
- **Discord Rich Presence**: optional RPC activity over Discord's Unix IPC socket
  ("Browsing …" while navigating, movie/episode title, pause state, progress and
  poster while playing); configure/toggle in Settings → Discord (default app ID
  `1534799947826991266`, can be replaced with a custom Discord Application ID)
- Providers screen: pick a loaded provider, load its home page, search, open
  details, pick episodes/movies, resolve links and play them
- **Embedded player**: links play inside the app window through libmpv's software
  render API (JNA bindings, `vo=libmpv`, headers/referer forwarded) with play/pause
  icon, seek slider, volume and replay; overlay controls auto-hide after 3 seconds
  while playing and reappear on mouse movement, with a Fullscreen/Exit fullscreen
  button; embedded mpv/VLC/browser/copy-URL fallback remains
- **Android compatibility layer**: stubs for `android.content.Context`,
  `SharedPreferences`, `Resources`, `android.util.Log`, `Base64`, `android.net.Uri`,
  `android.text.Html/TextUtils`, `Build`, `Environment`, `Looper`/`Handler`,
  `Toast`, `CookieManager`, Android widgets/views/dialogs, `CommonActivity`,
  `CloudStreamApp`/`DataStore`/`Event`, `DdosGuardKiller`, `FuzzySearch` and the
  Android `Plugin` base class, so extensions that extend `Plugin` or touch common
  Android helpers load on the JVM; DEX translation falls back to computed stack
  map frames when a plugin needs them, and `WebViewResolver` has an HTTP fallback
  for simple redirect/iframe cases
- XDG-aware paths (config / data / cache)
- `.deb` packaging (`packageDeb`) and app image (`createDistributable`)

Not implemented yet:

- Full Android framework emulation (WebView JavaScript challenges such as
  Cloudflare, bundled extension resources/`getString`, Android UI classes) —
  unsupported calls fail at runtime and are reported under "Plugin errors" when
  they happen during load; Cloudflare-protected providers may still refuse
  playback without a WebView
- Downloading/offline media and sync providers
- Android-style shortcode resolution (`!name`, `cutt.ly`) for repository URLs

## Build and run

Requirements: JDK 17+ (JDK 21 recommended) and an X11 or Wayland session.
For the embedded player install `mpv` (which provides `libmpv.so`); without
`libmpv` the app falls back to launching an external `mpv` or `vlc` window.
`xdg-open` is used for opening links in the browser and `ffmpeg` is only needed
for the optional local video integration test.

```bash
./gradlew :desktopApp:run
```

Run the tests:

```bash
./gradlew :shared:jvmTest
```

Create a runnable app image:

```bash
./gradlew :desktopApp:createDistributable
# output: desktopApp/build/compose/binaries/main/app/CloudStream/
```

Install it for the current user (app menu entry, icon and `cloudstream` CLI symlink):

```bash
scripts/install-desktop.sh
```

This copies the app image to `~/.local/opt/cloudstream`, installs
`~/.local/share/applications/cloudstream.desktop` and the hicolor icon, links
`~/.local/bin/cloudstream`, and refreshes the desktop database/KDE menu cache.
Pass `--skip-build` to reuse the existing app image or `--uninstall` to remove
everything again.

Create a Debian package (requires `dpkg-deb` and `fakeroot`):

```bash
./gradlew :desktopApp:packageDeb
# output: desktopApp/build/compose/binaries/main/deb/
```

The `Linux Desktop Build` GitHub Actions workflow runs the JVM tests and builds
the `.deb` on every push to the `linux` branch.

## Where data lives

| Purpose | Path |
| --- | --- |
| Preferences | `$XDG_CONFIG_HOME/cloudstream/settings.properties` (`~/.config/cloudstream/settings.properties`) |
| Repositories | `$XDG_CONFIG_HOME/cloudstream/repositories.json` |
| Plugins | `$XDG_DATA_HOME/cloudstream/extensions/` (`~/.local/share/cloudstream/extensions/`) |
| Cache | `$XDG_CACHE_HOME/cloudstream/` |

Override the preferences file with `-Dcloudstream.preferences.file=/path/to/file`.

## Code layout

- `shared/src/jvmMain/kotlin/com/mihon/common/preference/FilePreferenceStore.kt`
  — atomic, reactive, file-backed `PreferenceStore` for JVM targets
- `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/theme/ThemePreference.kt`
  — shared theme/color preference mapping used by Android and desktop
- `desktopApp/src/jvmMain/kotlin/com/lagradost/cloudstream4/Main.kt` — window entry point
- `desktopApp/src/jvmMain/kotlin/com/lagradost/cloudstream4/desktop/` — app shell,
  settings, about, extensions and providers screens, `JvmRepositoryManager`,
  `JvmPluginManager` (DEX → JVM plugin loader), `LibMpv`/`MpvController` +
  `EmbeddedPlayerScreen` and `ExternalPlayer` for the desktop target
- `desktopApp/src/jvmMain/kotlin/android/` — desktop stubs for common Android
  framework APIs used by extensions
- `desktopApp/src/jvmMain/kotlin/com/lagradost/cloudstream3/plugins/Plugin.kt` —
  desktop counterpart of the Android `Plugin` base class
- `scripts/install-desktop.sh` — per-user app image + `.desktop` menu integration
  (supports `--skip-build` and `--uninstall`)
