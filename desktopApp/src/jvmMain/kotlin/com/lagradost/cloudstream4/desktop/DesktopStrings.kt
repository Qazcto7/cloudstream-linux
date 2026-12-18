package com.lagradost.cloudstream4.desktop

import androidx.compose.runtime.staticCompositionLocalOf

enum class DesktopLanguage(val code: String, val nativeName: String) {
    Turkish("tr", "Türkçe"),
    English("en", "English"),
}

fun desktopLanguageFromCode(code: String?): DesktopLanguage {
    val normalized = code?.trim()?.lowercase().orEmpty()
    return if (normalized.startsWith("en")) DesktopLanguage.English else DesktopLanguage.Turkish
}

/** All user-facing strings for the Linux desktop UI in Turkish and English. */
class DesktopStrings(currentLanguage: DesktopLanguage) {
    val language: DesktopLanguage = currentLanguage
    private val english = language == DesktopLanguage.English

    private fun t(turkish: String, englishText: String): String =
        if (english) englishText else turkish

    private fun plural(count: Int, singular: String, plural: String): String =
        if (count == 1) singular else plural

    // Navigation
    val home = t("Ana Sayfa", "Home")
    val library = t("Kitaplık", "Library")
    val extensions = t("Eklentiler", "Extensions")
    val settings = t("Ayarlar", "Settings")
    val about = t("Hakkında", "About")

    // Providers / browsing
    val noProvidersTitle = t("Henüz sağlayıcı yok", "No providers yet")
    val noProvidersSubtitle = t(
        "Eklentiler sekmesinden bir repo ekleyip sağlayıcıları yükleyebilirsin.",
        "Add a repository in the Extensions tab and install providers.",
    )
    val pluginErrorsTitle = t("Eklenti hataları", "Plugin errors")
    val loadingHome = t("Ana sayfa yükleniyor…", "Loading home…")
    val providerReturnedNoHome = t(
        "Sağlayıcı ana sayfa döndürmedi.",
        "Provider returned no home page.",
    )
    val searching = t("Aranıyor…", "Searching…")
    val noProviderResponse = t("Sağlayıcıdan yanıt gelmedi.", "No response from provider.")
    fun loadingItem(name: String) = t("Yükleniyor: $name", "Loading: $name")
    val detailsUnavailable = t("Detay bilgisi alınamadı.", "Could not load details.")
    val providerFilterAll = t("Tümü", "All")
    val providerFilterNsfw = "+18"
    val providerFilterMovies = t("Film", "Movies")
    val providerFilterSeries = t("Dizi", "Series")
    val providerFilterAnime = t("Anime", "Anime")
    val providerFilterLive = t("Canlı", "Live")
    val noMatchingProviders = t(
        "Bu filtreye uygun sağlayıcı yok.",
        "No providers match this filter.",
    )
    fun pluginErrorCount(count: Int) =
        t("$count eklenti hatası", "$count ${plural(count, "plugin error", "plugin errors")}")
    val searchPlaceholder = t("Film veya dizi ara...", "Search movies or series...")
    val search = t("Ara", "Search")
    val back = t("Geri", "Back")
    val dismiss = t("Kapat", "Dismiss")
    val searchToWatch = t("İzlemek için ara", "Search to watch")
    val searchHint = t(
        "Yukarıdaki arama çubuğuyla film, dizi ve canlı yayın bulabilirsin.",
        "Use the search bar above to find movies, series and live streams.",
    )
    val loadHomeButton = t("Ana sayfayı yükle", "Load home page")
    val homeEmpty = t("Ana sayfa boş.", "Home page is empty.")
    val latest = t("Son eklenenler", "Latest")
    val play = t("Oynat", "Play")
    val info = t("Bilgi", "Info")
    fun episodeCountBadge(count: Int) =
        t("$count Bölüm", "$count ${plural(count, "Episode", "Episodes")}")
    fun resultsFor(query: String, count: Int) = t(
        "\"$query\" için $count sonuç",
        "$count ${plural(count, "result", "results")} for \"$query\"",
    )
    val noResults = t("Sonuç bulunamadı.", "No results found.")
    val playMovie = t("Filmi oynat", "Play movie")
    val openLiveStream = t("Canlı yayını aç", "Open live stream")
    fun episodeNumber(number: Int) = t("Bölüm $number", "Episode $number")
    val noPlayableLink = t("Oynatılabilir bağlantı bulunamadı.", "No playable link found.")
    val providerReturnedNoLink = t(
        "Sağlayıcı bağlantı döndürmedi.",
        "Provider returned no link.",
    )
    fun durationMinutes(minutes: Int) = t("$minutes dk", "$minutes min")
    val watch = t("İzle", "Watch")
    val episodesHeading = t("Bölümler", "Episodes")
    val noPlayableEpisodes = t(
        "Bu içerik için oynatılabilir bölüm bulunamadı.",
        "No playable episodes found for this title.",
    )
    val resolving = t("Çözülüyor…", "Resolving…")
    fun resolveFailed(message: String) =
        t("Bağlantı çözülemedi: $message", "Could not resolve link: $message")
    val linksHeading = t("Bağlantılar", "Links")
    fun subtitlesFound(count: Int) =
        t("$count altyazı bulundu", "$count ${plural(count, "subtitle", "subtitles")} found")
    val installMpvVlcHint = t(
        "Doğrudan oynatmak için mpv veya VLC kur",
        "Install mpv or VLC to play directly",
    )
    fun openedWith(player: String) = t("$player ile açıldı", "Opened in $player")
    fun playerLaunchFailed(message: String) =
        t("Oynatıcı başlatılamadı: $message", "Could not launch player: $message")
    val linkCopied = t("Bağlantı kopyalandı", "Link copied")
    fun clipboardFailed(message: String) =
        t("Panoya kopyalanamadı: $message", "Could not copy to clipboard: $message")
    val openedInBrowser = t("Tarayıcıda açıldı", "Opened in browser")
    fun browserOpenFailed(message: String) =
        t("Tarayıcı açılamadı: $message", "Could not open browser: $message")
    val rowsScrollLeft = t("Sola kaydır", "Scroll left")
    val rowsScrollRight = t("Sağa kaydır", "Scroll right")
    val streamFallback = t("Yayın", "Stream")
    val playWithMpv = t("mpv ile Oynat", "Play with mpv")
    val playWithVlc = t("VLC ile Oynat", "Play with VLC")
    val copy = t("Kopyala", "Copy")
    val open = t("Aç", "Open")
    fun timeoutMessage(seconds: Long) =
        t("Zaman aşımı (${seconds}sn)", "Timed out (${seconds}s)")

    // Extensions screen
    val extensionsTitle = t("Eklentiler", "Extensions")
    val extensionsSubtitle = t(
        "Depoları gez ve sağlayıcı eklentilerini yükle.",
        "Browse repositories and install provider plugins.",
    )
    val addRepository = t("Depo ekle", "Add repository")
    val repositories = t("Depolar", "Repositories")
    val allRepositories = t("Tüm depolar", "All repositories")
    fun pluginCount(count: Int) =
        t("$count eklenti", "$count ${plural(count, "plugin", "plugins")}")
    fun pluginsInRepository(count: Int, repository: String?) =
        if (repository != null) {
            t("$repository içinde $count eklenti", "$count ${plural(count, "plugin", "plugins")} in $repository")
        } else {
            pluginCount(count)
        }
    val loading = t("Yükleniyor…", "Loading…")
    val failedToLoad = t("Yüklenemedi", "Failed to load")
    val retry = t("Tekrar dene", "Retry")
    val remove = t("Kaldır", "Remove")
    val searchPlugins = t("Eklenti ara", "Search plugins")
    val noPluginsTitle = t("Henüz bir şey yok", "Nothing here yet")
    val noPluginsNoRepository = t(
        "Eklenti taramak için bir depo ekle.",
        "Add a repository to start browsing plugins.",
    )
    val noPluginsFilter = t(
        "Mevcut filtreyle eşleşen eklenti yok.",
        "No plugins match the current filter.",
    )
    val unavailable = t("Kullanılamıyor", "Unavailable")
    fun downloadFailed(message: String) =
        t("İndirme başarısız: $message", "Download failed: $message")
    val cancel = t("İptal", "Cancel")
    val install = t("Yükle", "Install")
    val addRepositoryPrompt = t(
        "Bir CloudStream depo manifest URL'si yapıştır.",
        "Paste a CloudStream repository manifest URL.",
    )
    val fetchingRepository = t("Depo alınıyor…", "Fetching repository…")
    val add = t("Ekle", "Add")

    // Library screen
    val libraryTitle = t("Kitaplık", "Library")
    val librarySubtitle = t(
        "İzleme geçmişi, favoriler ve indirilenler.",
        "Watch history, favorites and downloads.",
    )
    val tabHistory = t("Geçmiş", "History")
    val tabFavorites = t("Favoriler", "Favorites")
    val tabDownloads = t("İndirilenler", "Downloads")
    val noHistory = t("Henüz izleme geçmişi yok.", "No watch history yet.")
    val noFavorites = t("Henüz favori yok.", "No favorites yet.")
    val noDownloads = t("Henüz indirme yok.", "No downloads yet.")
    val clearHistory = t("Geçmişi temizle", "Clear history")
    val addToFavorites = t("Favorilere ekle", "Add to favorites")
    val removeFromFavorites = t("Favorilerden çıkar", "Remove from favorites")
    val download = t("İndir", "Download")
    val deleteDownload = t("Sil", "Delete")
    val downloadStarted = t("İndirme başlatıldı", "Download started")
    val downloadStatusQueued = t("Sırada", "Queued")
    val downloadStatusDownloading = t("İndiriliyor…", "Downloading…")
    val downloadStatusCompleted = t("Tamamlandı", "Completed")
    val downloadStatusFailed = t("Başarısız", "Failed")
    fun downloadError(error: String): String = when (error) {
        "Cancelled" -> t("İptal edildi", "Cancelled")
        "Interrupted" -> t("Kesintiye uğradı", "Interrupted")
        "File not found" -> t("Dosya bulunamadı", "File not found")
        "ffmpeg is not installed" -> t("ffmpeg kurulu değil", "ffmpeg is not installed")
        else -> error
    }
    fun historyProgress(position: String, duration: String) =
        t("Kaldığın yer: $position / $duration", "Progress: $position / $duration")

    // Settings screen
    val settingsTitle = t("Ayarlar", "Settings")
    val settingsSubtitle = t(
        "Görünüm, eklentiler ve CloudStream'in verilerini nerede tuttuğu.",
        "Appearance, extensions and where CloudStream keeps your data.",
    )
    val appearance = t("Görünüm", "Appearance")
    val languageSetting = t("Dil", "Language")
    val theme = t("Tema", "Theme")
    val primaryColor = t("Ana renk", "Primary color")
    val extensionsAndProviders = t("Eklentiler ve sağlayıcılar", "Extensions & providers")
    val showNsfw = t("NSFW sağlayıcılarını göster", "Show NSFW providers")
    val showNsfwSubtitle = t(
        "18+ sağlayıcıları eklenti listelerine dahil et",
        "Include 18+ providers in extension listings",
    )
    val autoUpdatePlugins = t("Eklentileri otomatik güncelle", "Auto-update plugins")
    val autoUpdatePluginsSubtitle = t(
        "Depolar değiştiğinde yüklü eklentileri yenile",
        "Refresh installed plugins when repositories change",
    )
    val useJsdelivr = t("jsDelivr proxy kullan", "Use jsDelivr proxy")
    val useJsdelivrSubtitle = t(
        "GitHub manifestlerini cdn.jsdelivr.net üzerinden al",
        "Fetch GitHub-hosted manifests through cdn.jsdelivr.net",
    )
    val network = t("Ağ", "Network")
    val dnsOverHttps = t("DNS over HTTPS", "DNS over HTTPS")
    val dnsSubtitle = t(
        "ISS DNS engellerini aş (Cloudflare önerilir)",
        "Bypass ISP DNS blocks (Cloudflare is recommended)",
    )
    val dnsSystem = t("Sistem", "System")
    val discord = t("Discord", "Discord")
    val discordRichPresence = t("Discord Rich Presence", "Discord Rich Presence")
    val discordRichPresenceSubtitle = t(
        "Discord'da ne izlediğini ve göz attığını göster",
        "Show what you are browsing and watching on Discord",
    )
    val showBrowsing = t("Gezinme durumunu göster", "Show browsing status")
    val showBrowsingSubtitle = t(
        "Bir şey oynatılmıyorken mevcut CloudStream ekranını göster",
        "Show the current CloudStream screen when nothing is playing",
    )
    val discordAppId = t("Discord Uygulama Kimliği", "Discord Application ID")
    val discordAppIdSubtitle = t(
        "Rich Presence için kullanılır (varsayılanı bırak veya kendi Discord uygulamanı kullan)",
        "Used for Rich Presence (leave default or use your own Discord app)",
    )
    val storage = t("Depolama", "Storage")
    val preferencesFile = t("Ayarlar dosyası", "Preferences file")
    val repositoriesFile = t("Depolar dosyası", "Repositories file")
    val pluginsFolder = t("Eklentiler klasörü", "Plugins folder")

    val themeEntries: Map<String, String>
        get() = linkedMapOf(
            "AmoledLight" to t("Amoled Açık", "Amoled Light"),
            "Amoled" to "Amoled",
            "Black" to t("Koyu", "Dark"),
            "Light" to t("Açık", "Light"),
            "Dracula" to "Dracula",
            "Lavender" to t("Lavanta", "Lavender"),
            "SilentBlue" to t("Sessiz Mavi", "Silent Blue"),
            "System" to t("Sistemi takip et", "Follow system"),
        )

    val primaryColorEntries: Map<String, String>
        get() = linkedMapOf(
            "Normal" to t("Normal", "Normal"),
            "Blue" to t("Mavi", "Blue"),
            "Purple" to t("Mor", "Purple"),
            "Green" to t("Yeşil", "Green"),
            "GreenApple" to t("Yeşil Elma", "Green Apple"),
            "Red" to t("Kırmızı", "Red"),
            "Banana" to t("Muz", "Banana"),
            "Party" to t("Parti", "Party"),
            "Pink" to t("Pembe", "Pink"),
            "CarnationPink" to t("Karanfil Pembesi", "Carnation Pink"),
            "Maroon" to t("Bordo", "Maroon"),
            "DarkGreen" to t("Koyu Yeşil", "Dark Green"),
            "NavyBlue" to t("Lacivert", "Navy Blue"),
            "Grey" to t("Gri", "Grey"),
            "White" to t("Beyaz", "White"),
            "Brown" to t("Kahverengi", "Brown"),
            "Orange" to t("Turuncu", "Orange"),
            "DandelionYellow" to t("Karahindiba Sarısı", "Dandelion Yellow"),
            "CoolBlue" to t("Soğuk Mavi", "Cool Blue"),
            "Lavender" to t("Lavanta", "Lavender"),
        )

    // About screen
    val aboutVersion = t("Linux masaüstü önizleme — 4.9.1", "Linux desktop preview — 4.9.1")
    val aboutPortTitle = t("Bu port hakkında", "About this port")
    val aboutPortDescription = t(
        "CloudStream'in ortak Compose Multiplatform arayüzü ve ağ kütüphanesi, " +
            "yerel bir Linux masaüstü uygulaması olarak paketlendi. .cs3 eklentileri " +
            "yüklenirken DEX'ten JVM bayt koduna çevrilir; böylece sağlayıcılarda " +
            "gezinti ve arama yapılabilir. Yayınlar gömülü libmpv oynatıcıda oynatılır " +
            "(harici mpv/VLC yedeğiyle) ve küçük bir Android uyumluluk katmanı " +
            "çerçeveye bağımlı eklentilerin yüklenmesini sağlar.",
        "CloudStream's shared Compose Multiplatform UI and networking library, " +
            "packaged as a native Linux desktop application. .cs3 extensions are " +
            "translated from DEX to JVM bytecode at load time, so providers can be " +
            "browsed and searched. Streams play in an embedded libmpv player (with " +
            "external mpv/VLC fallback), and a small Android compatibility layer keeps " +
            "framework-dependent extensions loadable.",
    )
    val dataLocations = t("Veri konumları", "Data locations")
    val preferencesLabel = t("Ayarlar", "Preferences")
    val repositoriesLabel = t("Depolar", "Repositories")
    val pluginsLabel = t("Eklentiler", "Plugins")
    val cacheLabel = t("Önbellek", "Cache")

    // Embedded player
    val nowPlaying = t("Şimdi oynatılıyor", "Now playing")
    val close = t("Kapat", "Close")
    val fullscreen = t("Tam ekran", "Fullscreen")
    val exitFullscreen = t("Tam ekrandan çık", "Exit fullscreen")
    val playbackFailed = t("Oynatma başarısız", "Playback failed")
    val openingStreamTimeout = t(
        "Yayın açılırken zaman aşımı.",
        "Timed out while opening stream.",
    )
    val openInMpv = t("mpv ile aç", "Open in mpv")
    val openInVlc = t("VLC ile aç", "Open in VLC")
    val openedExternalPlayer = t(
        "Harici oynatıcıda açıldı",
        "Opened in external player",
    )
    fun externalPlayerFailed(message: String) =
        t("Harici oynatıcı başlatılamadı: $message", "External player failed: $message")
    val copyUrl = t("URL'yi kopyala", "Copy URL")
    val urlCopied = t("URL panoya kopyalandı", "URL copied to clipboard")
    fun clipboardError(message: String) =
        t("Pano hatası: $message", "Clipboard error: $message")
    val openingStream = t("Yayın açılıyor…", "Opening stream…")
    val replay = t("Tekrar oynat", "Replay")
    val pause = t("Duraklat", "Pause")
    val volume = t("Ses", "Vol")

    // Discord Rich Presence
    fun discordBrowsing(screen: String) = t("Geziniyor: $screen", "Browsing $screen")
    val discordCloudStreamLinux = "CloudStream for Linux"
    val discordWatching = t("CloudStream'de izleniyor", "Watching on CloudStream")
    val discordLive = t("Canlı", "Live")
    val discordPaused = t("Duraklatıldı", "Paused")
    val discordLivePaused = t("Canlı (Duraklatıldı)", "Live (Paused)")
    val discordMedia = t("Medya", "Media")
}

private val turkishStrings = DesktopStrings(DesktopLanguage.Turkish)
private val englishStrings = DesktopStrings(DesktopLanguage.English)

fun desktopStrings(language: DesktopLanguage): DesktopStrings = when (language) {
    DesktopLanguage.Turkish -> turkishStrings
    DesktopLanguage.English -> englishStrings
}

fun desktopStrings(code: String?): DesktopStrings = desktopStrings(desktopLanguageFromCode(code))

val LocalDesktopLanguage = staticCompositionLocalOf { DesktopLanguage.Turkish }
val LocalDesktopStrings = staticCompositionLocalOf { turkishStrings }
