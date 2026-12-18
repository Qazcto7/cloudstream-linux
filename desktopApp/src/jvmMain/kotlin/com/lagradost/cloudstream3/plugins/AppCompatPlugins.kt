package com.lagradost.cloudstream3.plugins

import android.app.Activity
import android.content.Context
import com.lagradost.cloudstream3.ui.settings.extensions.RepositoryData
import java.io.File

/**
 * Desktop counterparts of the Android app's plugin/repository glue classes so
 * extensions that reference them (self-update helpers, anti-tamper checks) load
 * and degrade gracefully on the JVM.
 */
data class PluginData(
    val internalName: String = "",
    val url: String? = null,
    val isOnline: Boolean = false,
    val filePath: String = "",
    val version: Int = 0,
)

data class SitePlugin(
    val url: String = "",
    val internalName: String = "",
    val name: String = "",
    val version: Int = 0,
    val status: Int = 0,
)

data class PluginWrapper(
    val plugin: SitePlugin = SitePlugin(),
    val repositoryData: RepositoryData = RepositoryData("", "", ""),
)

object RepositoryManager {
    fun getRepositories(): Array<RepositoryData> = emptyArray()

    suspend fun getRepoPlugins(repositoryData: RepositoryData): List<PluginWrapper>? = null

    suspend fun removeRepository(context: Context, repository: RepositoryData) = Unit
}

object PluginManager {
    /** Property getter compiles to `getPlugins(): Map`, matching the Android app's PluginManager. */
    val plugins: MutableMap<String, BasePlugin> = LinkedHashMap()

    fun getPluginsOnline(): Array<PluginData> = emptyArray()

    fun getPluginsLocal(): Array<PluginData> = emptyArray()

    suspend fun deletePlugin(file: File): Boolean =
        runCatching { file.delete() }.getOrDefault(false)

    suspend fun downloadPlugin(
        activity: Activity,
        pluginUrl: String,
        pluginHash: String?,
        internalName: String,
        repositoryUrl: String,
        loadPlugin: Boolean,
    ): Boolean = false

    suspend fun downloadPlugin(
        activity: Activity,
        pluginUrl: String,
        pluginHash: String?,
        internalName: String,
        file: File,
        loadPlugin: Boolean,
    ): Boolean = false
}
