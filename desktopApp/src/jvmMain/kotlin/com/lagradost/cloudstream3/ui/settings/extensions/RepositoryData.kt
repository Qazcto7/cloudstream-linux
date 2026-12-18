package com.lagradost.cloudstream3.ui.settings.extensions

/** Desktop counterpart of the Android app's serializable repository metadata class. */
data class RepositoryData(
    val iconUrl: String? = null,
    val name: String = "",
    val url: String = "",
    val description: String? = null,
) {
    constructor(name: String, url: String) : this(
        iconUrl = null,
        name = name,
        url = url,
        description = null,
    )

    constructor(iconUrl: String?, name: String, url: String) : this(
        iconUrl = iconUrl,
        name = name,
        url = url,
        description = null,
    )
}
