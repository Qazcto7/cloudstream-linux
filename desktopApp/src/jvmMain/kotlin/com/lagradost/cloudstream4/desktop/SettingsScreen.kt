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
import com.lagradost.cloudstream4.theme.primaryColorPreferenceEntries
import com.lagradost.cloudstream4.theme.themePreferenceEntries
import com.mihon.common.preference.FilePreferenceStore
import com.mihon.presentation.settings.Preference
import com.mihon.presentation.settings.PreferenceScreen
import kotlinx.collections.immutable.persistentListOf

private val desktopDnsPreferenceEntries: Map<Int, String> = linkedMapOf(
    0 to "System",
    2 to "Cloudflare",
    1 to "Google",
    4 to "AdGuard",
    5 to "DNS.WATCH",
    6 to "Quad9",
    7 to "DNS.SB",
    8 to "Canadian Shield",
)

@Composable
fun SettingsScreen(settings: AppSettings) {
    val items: List<Preference> = persistentListOf(
        Preference.PreferenceGroup(
            title = "Appearance",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = settings.ui.theme,
                    entries = themePreferenceEntries,
                    title = "Theme",
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = settings.ui.primaryColor,
                    entries = primaryColorPreferenceEntries,
                    title = "Primary color",
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = "Extensions & providers",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.provider.enableNsfwOnProviders,
                    title = "Show NSFW providers",
                    subtitle = "Include 18+ providers in extension listings",
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.plugins.autoUpdate,
                    title = "Auto-update plugins",
                    subtitle = "Refresh installed plugins when repositories change",
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.general.jsdelivrProxy,
                    title = "Use jsDelivr proxy",
                    subtitle = "Fetch GitHub-hosted manifests through cdn.jsdelivr.net",
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = "Network",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = settings.general.desktopDns,
                    entries = desktopDnsPreferenceEntries,
                    title = "DNS over HTTPS",
                    subtitle = "Bypass ISP DNS blocks (Cloudflare is recommended)",
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = "Discord",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.discord.enabled,
                    title = "Discord Rich Presence",
                    subtitle = "Show what you are browsing and watching on Discord",
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = settings.discord.showBrowsing,
                    title = "Show browsing status",
                    subtitle = "Show the current CloudStream screen when nothing is playing",
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = settings.discord.clientId,
                    title = "Discord Application ID",
                    subtitle = "Used for Rich Presence (leave default or use your own Discord app)",
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = "Storage",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = "Preferences file",
                    subtitle = FilePreferenceStore.defaultFile().toString(),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = "Repositories file",
                    subtitle = DesktopPaths.repositoriesFile.toString(),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = "Plugins folder",
                    subtitle = DesktopPaths.pluginsDir.toString(),
                ),
            ),
        ),
    )

    Column(modifier = Modifier.fillMaxSize().padding(top = 28.dp)) {
        Column(modifier = Modifier.padding(horizontal = 28.dp)) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Appearance, extensions and where CloudStream keeps your data.",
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
