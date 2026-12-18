package com.lagradost.cloudstream4.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.AppSettings
import com.mihon.common.preference.FilePreferenceStore
import com.mihon.presentation.settings.Preference
import com.mihon.presentation.settings.PreferenceScreen
import kotlinx.collections.immutable.persistentListOf

private fun desktopDnsPreferenceEntries(strings: DesktopStrings): Map<Int, String> = linkedMapOf(
    0 to strings.dnsSystem,
    2 to "Cloudflare",
    1 to "Google",
    4 to "AdGuard",
    5 to "DNS.WATCH",
    6 to "Quad9",
    7 to "DNS.SB",
    8 to "Canadian Shield",
)

private val languagePreferenceEntries: Map<String, String> = linkedMapOf(
    "tr" to DesktopLanguage.Turkish.nativeName,
    "en" to DesktopLanguage.English.nativeName,
)

@Composable
fun SettingsScreen(settings: AppSettings) {
    val strings = LocalDesktopStrings.current
    val items: List<Preference> = persistentListOf(
        Preference.PreferenceGroup(
            title = strings.appearance,
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = settings.general.locale,
                    entries = languagePreferenceEntries,
                    title = strings.languageSetting,
                    subtitleProvider = { value, entries ->
                        entries[value] ?: desktopLanguageFromCode(value).nativeName
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = settings.ui.theme,
                    entries = strings.themeEntries,
                    title = strings.theme,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = settings.ui.primaryColor,
                    entries = strings.primaryColorEntries,
                    title = strings.primaryColor,
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = strings.extensionsAndProviders,
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.provider.enableNsfwOnProviders,
                    title = strings.showNsfw,
                    subtitle = strings.showNsfwSubtitle,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.plugins.autoUpdate,
                    title = strings.autoUpdatePlugins,
                    subtitle = strings.autoUpdatePluginsSubtitle,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.general.jsdelivrProxy,
                    title = strings.useJsdelivr,
                    subtitle = strings.useJsdelivrSubtitle,
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = strings.network,
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = settings.general.desktopDns,
                    entries = desktopDnsPreferenceEntries(strings),
                    title = strings.dnsOverHttps,
                    subtitle = strings.dnsSubtitle,
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = strings.discord,
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.discord.enabled,
                    title = strings.discordRichPresence,
                    subtitle = strings.discordRichPresenceSubtitle,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.discord.showBrowsing,
                    title = strings.showBrowsing,
                    subtitle = strings.showBrowsingSubtitle,
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = settings.discord.clientId,
                    title = strings.discordAppId,
                    subtitle = strings.discordAppIdSubtitle,
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = strings.storage,
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = strings.preferencesFile,
                    subtitle = FilePreferenceStore.defaultFile().toString(),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = strings.repositoriesFile,
                    subtitle = DesktopPaths.repositoriesFile.toString(),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = strings.pluginsFolder,
                    subtitle = DesktopPaths.pluginsDir.toString(),
                ),
            ),
        ),
    )

    Column(modifier = Modifier.fillMaxSize().padding(top = 28.dp)) {
        Column(modifier = Modifier.padding(horizontal = 28.dp)) {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = strings.settingsSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(16.dp))
        PreferenceScreen(
            items = items,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        )
    }
}
