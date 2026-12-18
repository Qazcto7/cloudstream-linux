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
- Plugin downloads with progress, SHA-256/SHA-512/MD5 checksum verification and
  atomic file replacement
- XDG-aware paths (config / data / cache)
- `.deb` packaging (`packageDeb`) and app image (`createDistributable`)

Not implemented yet:

- Executing `.cs3` plugins on the JVM (requires a desktop plugin loader/runtime)
- Video playback and provider browsing in the desktop UI
- Android-style shortcode resolution (`!name`, `cutt.ly`) for repository URLs

Repositories and plugin files are managed, but downloaded plugins are not loaded
into a provider list yet. The About screen and `LINUX.md` state this explicitly.

## Build and run

Requirements: JDK 17+ (JDK 21 recommended) and an X11 or Wayland session.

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
  settings, about and extensions screens, `JvmRepositoryManager` for the desktop target
