package com.lagradost.cloudstream4.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.compose.LocalFocusOutlineDefault
import com.lagradost.cloudstream4.generated.resources.Res
import com.lagradost.cloudstream4.generated.resources.app_name
import com.lagradost.cloudstream4.generated.resources.default_icon
import com.lagradost.cloudstream4.rememberAppSettings
import com.lagradost.cloudstream4.theme.CloudStreamTheme
import com.lagradost.cloudstream4.theme.perfToColor
import com.lagradost.cloudstream4.theme.perfToMode
import com.lagradost.cloudstream4.viewmodels.ExtensionsAction
import com.lagradost.cloudstream4.viewmodels.ExtensionsViewModel2
import com.mihon.presentation.settings.collectAsState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private enum class DesktopDestination(val label: String) {
    Providers("Providers"),
    Extensions("Extensions"),
    Settings("Settings"),
    About("About"),
}

@Composable
fun CloudStreamDesktopApp() {
    val settings = rememberAppSettings()
    val themePreference by settings.ui.theme.collectAsState()
    val primaryColorPreference by settings.ui.primaryColor.collectAsState()
    val themeMode = remember(themePreference) { perfToMode(themePreference) }
    val primaryColor = remember(primaryColorPreference) { perfToColor(primaryColorPreference) }

    val pluginManager = remember { JvmPluginManager() }
    val repositoryManager = remember { JvmRepositoryManager(settings) }
    val extensionsViewModel = remember {
        ExtensionsViewModel2(settings = settings, manager = repositoryManager)
    }
    LaunchedEffect(extensionsViewModel) {
        extensionsViewModel.onAction(ExtensionsAction.Init)
    }
    LaunchedEffect(pluginManager) {
        pluginManager.loadAllInstalled()
    }

    CloudStreamTheme(mode = themeMode, primaryColor = primaryColor) {
        CompositionLocalProvider(LocalFocusOutlineDefault provides false) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                var destination by remember { mutableStateOf(DesktopDestination.Providers) }
                Row(modifier = Modifier.fillMaxSize()) {
                    DesktopSidebar(current = destination, onSelect = { destination = it })
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (destination) {
                            DesktopDestination.Providers -> ProvidersScreen(pluginManager)
                            DesktopDestination.Extensions -> ExtensionsScreen(extensionsViewModel, pluginManager)
                            DesktopDestination.Settings -> SettingsScreen(settings)
                            DesktopDestination.About -> AboutScreen()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSidebar(
    current: DesktopDestination,
    onSelect: (DesktopDestination) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(220.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 18.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.default_icon),
                contentDescription = null,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(Res.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Linux desktop",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(28.dp))
        DesktopDestination.entries.forEach { destination ->
            val selected = destination == current
            Surface(
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onBackground,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(destination) },
            ) {
                Text(
                    text = destination.label,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "Desktop preview · v4.9.1",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}
