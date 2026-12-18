package com.lagradost.cloudstream4.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream4.compose.BlackButton
import com.lagradost.cloudstream4.compose.BlackTextField
import com.lagradost.cloudstream4.compose.WhiteButton
import com.lagradost.cloudstream4.viewmodels.AddRepositoryDialog
import com.lagradost.cloudstream4.viewmodels.ExtensionsAction
import com.lagradost.cloudstream4.viewmodels.ExtensionsState
import com.lagradost.cloudstream4.viewmodels.ExtensionsViewModel2
import com.lagradost.cloudstream4.viewmodels.Plugin
import com.lagradost.cloudstream4.viewmodels.PluginStatus
import com.lagradost.cloudstream4.viewmodels.Repository
import com.lagradost.cloudstream4.viewmodels.RepositoryStatus
import kotlinx.coroutines.launch
import java.nio.file.Path
import kotlin.uuid.Uuid

@Composable
fun ExtensionsScreen(viewModel: ExtensionsViewModel2, pluginManager: JvmPluginManager) {
    val strings = LocalDesktopStrings.current
    val state by viewModel.state.collectAsState()
    var searchQuery by remember { mutableStateOf(state.pluginFilter.query.query) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.effect.collect { _ -> }
    }

    LaunchedEffect(state.plugins) {
        state.plugins.data.values.forEach { plugin ->
            plugin.downloadLocation?.let { location ->
                pluginManager.ensureLoaded(Path.of(location))
            }
        }
    }

    state.addDialog?.let { dialog ->
        AddRepositoryDialogUi(
            dialog = dialog,
            onUrlChange = { url ->
                viewModel.onAction(
                    ExtensionsAction.SetRepositoryDialog(dialog.copy(url = url, error = null))
                )
            },
            onConfirm = {
                viewModel.onAction(ExtensionsAction.DownloadRepositoryWithDialog(dialog.url))
            },
            onDismiss = {
                viewModel.onAction(ExtensionsAction.SetRepositoryDialog(null))
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.extensionsTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = strings.extensionsSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            WhiteButton(
                text = strings.addRepository,
                onClick = {
                    viewModel.onAction(
                        ExtensionsAction.SetRepositoryDialog(AddRepositoryDialog())
                    )
                },
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            RepositoryPanel(
                state = state,
                onAction = viewModel::onAction,
                modifier = Modifier.width(310.dp).fillMaxHeight(),
            )
            PluginPanel(
                state = state,
                searchQuery = searchQuery,
                onSearchQueryChange = { query ->
                    searchQuery = query
                    viewModel.onAction(ExtensionsAction.Search(query))
                },
                onAction = viewModel::onAction,
                onDeletePlugin = { plugin ->
                    val location = plugin.downloadLocation
                    scope.launch {
                        if (location != null) {
                            pluginManager.unloadPlugin(Path.of(location))
                        }
                        viewModel.onAction(ExtensionsAction.DeletePlugin(plugin.uuid))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun RepositoryPanel(
    state: ExtensionsState,
    onAction: (ExtensionsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalDesktopStrings.current
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = strings.repositories,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${state.repositories.data.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item(key = "all-repositories") {
                val selected = state.pluginFilter.repository == null
                SelectableRow(
                    selected = selected,
                    onClick = { onAction(ExtensionsAction.SelectRepository(null)) },
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.allRepositories,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Text(
                            text = strings.pluginCount(state.plugins.data.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                Color.White.copy(alpha = 0.8f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
            items(state.repositories.sorted, key = { it.toString() }) { uuid ->
                val repository = state.repositories[uuid] ?: return@items
                RepositoryRow(
                    repository = repository,
                    pluginCount = state.plugins.state.repositories[uuid]?.total ?: 0,
                    selected = state.pluginFilter.repository == uuid,
                    onClick = { onAction(ExtensionsAction.SelectRepository(uuid)) },
                    onRetry = { onAction(ExtensionsAction.ReloadRepository(uuid)) },
                    onRemove = { onAction(ExtensionsAction.DeleteRepository(uuid)) },
                )
            }
        }
    }
}

@Composable
private fun RepositoryRow(
    repository: Repository,
    pluginCount: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    val strings = LocalDesktopStrings.current
    SelectableRow(selected = selected, onClick = onClick) {
        val secondaryColor = if (selected) {
            Color.White.copy(alpha = 0.8f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = repository.info.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            when (val status = repository.status) {
                RepositoryStatus.Loading -> Text(
                    text = strings.loading,
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryColor,
                )

                RepositoryStatus.Success -> Text(
                    text = strings.pluginCount(pluginCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryColor,
                )

                is RepositoryStatus.Failure -> Text(
                    text = status.cause.message ?: strings.failedToLoad,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (repository.status is RepositoryStatus.Failure) {
                Text(
                    text = strings.retry,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(onClick = onRetry).padding(vertical = 2.dp),
                )
            }
            Text(
                text = strings.remove,
                style = MaterialTheme.typography.labelSmall,
                color = secondaryColor,
                modifier = Modifier.clickable(onClick = onRemove).padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun SelectableRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun PluginPanel(
    state: ExtensionsState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onAction: (ExtensionsAction) -> Unit,
    onDeletePlugin: (Plugin) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalDesktopStrings.current
    Column(modifier = modifier) {
        BlackTextField(
            value = searchQuery,
            placeHolder = strings.searchPlugins,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            onValueChange = onSearchQueryChange,
        )
        Spacer(Modifier.height(10.dp))
        val plugins = state.plugins.sorted.mapNotNull { uuid ->
            state.plugins[uuid]?.let { uuid to it }
        }
        val selectedRepository = state.pluginFilter.repository
            ?.let { state.repositories[it]?.info?.name }
        val summary = strings.pluginsInRepository(plugins.size, selectedRepository)
        Text(
            text = summary,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (plugins.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = strings.noPluginsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (state.repositories.data.isEmpty()) {
                            strings.noPluginsNoRepository
                        } else {
                            strings.noPluginsFilter
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(plugins, key = { it.first.toString() }) { (uuid, plugin) ->
                    PluginCard(
                        plugin = plugin,
                        uuid = uuid,
                        onAction = onAction,
                        onDelete = { onDeletePlugin(plugin) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PluginCard(
    plugin: Plugin,
    uuid: Uuid,
    onAction: (ExtensionsAction) -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalDesktopStrings.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = plugin.info.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "v${plugin.info.version}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (plugin.info.status == 0) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.unavailable,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                val meta = buildList {
                    if (plugin.info.authors.isNotEmpty()) {
                        add(plugin.info.authors.joinToString(", "))
                    }
                    plugin.info.language?.let { add(it) }
                    if (plugin.info.tvTypes.isNotEmpty()) {
                        add(plugin.info.tvTypes.joinToString("/") { it.name })
                    }
                }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                plugin.info.description?.takeIf { it.isNotBlank() }?.let { description ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when (val status = plugin.status) {
                    is PluginStatus.Downloading -> {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        val total = status.total
                        val label = if (total != null && total > 0) {
                            val fraction = (status.progress.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            "${(fraction * 100).toInt()}% · ${formatBytes(status.progress)} / ${formatBytes(total)}"
                        } else {
                            formatBytes(status.progress)
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is PluginStatus.Failed -> {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.downloadFailed(
                                status.cause.message ?: status.cause::class.simpleName ?: "error"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    PluginStatus.Idle -> Unit
                }
            }
            Spacer(Modifier.width(16.dp))
            PluginAction(plugin = plugin, uuid = uuid, onAction = onAction, onDelete = onDelete)
        }
    }
}

@Composable
private fun PluginAction(
    plugin: Plugin,
    uuid: Uuid,
    onAction: (ExtensionsAction) -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalDesktopStrings.current
    when (plugin.status) {
        is PluginStatus.Downloading -> BlackButton(
            text = strings.cancel,
            onClick = { onAction(ExtensionsAction.CancelPluginDownloader(uuid)) },
        )

        is PluginStatus.Failed -> WhiteButton(
            text = strings.retry,
            onClick = { onAction(ExtensionsAction.DownloadPlugin(uuid)) },
        )

        PluginStatus.Idle -> when {
            plugin.downloadLocation != null -> BlackButton(
                text = strings.remove,
                onClick = onDelete,
            )

            plugin.info.status == 0 || plugin.source == null -> Text(
                text = strings.unavailable,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> WhiteButton(
                text = strings.install,
                onClick = { onAction(ExtensionsAction.DownloadPlugin(uuid)) },
            )
        }
    }
}

@Composable
private fun AddRepositoryDialogUi(
    dialog: AddRepositoryDialog,
    onUrlChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalDesktopStrings.current
    AlertDialog(
        onDismissRequest = { if (!dialog.loading) onDismiss() },
        containerColor = MaterialTheme.colorScheme.background,
        titleContentColor = MaterialTheme.colorScheme.onBackground,
        textContentColor = MaterialTheme.colorScheme.onBackground,
        title = { Text(strings.addRepository) },
        text = {
            Column {
                Text(
                    text = strings.addRepositoryPrompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                BlackTextField(
                    value = dialog.url,
                    placeHolder = "https://example.com/repo.json",
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    onValueChange = { if (!dialog.loading) onUrlChange(it) },
                )
                if (dialog.loading) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.fetchingRepository,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                dialog.error?.let { error ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = error.message ?: error.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (!dialog.loading) {
                WhiteButton(
                    text = strings.add,
                    onClick = { if (dialog.url.isNotBlank()) onConfirm() },
                )
            }
        },
        dismissButton = {
            if (!dialog.loading) {
                BlackButton(text = strings.cancel, onClick = onDismiss)
            }
        },
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

