package android.os

import java.io.File

object Environment {
    const val DIRECTORY_MUSIC = "Music"
    const val DIRECTORY_PODCASTS = "Podcasts"
    const val DIRECTORY_RINGTONES = "Ringtones"
    const val DIRECTORY_ALARMS = "Alarms"
    const val DIRECTORY_NOTIFICATIONS = "Notifications"
    const val DIRECTORY_PICTURES = "Pictures"
    const val DIRECTORY_MOVIES = "Movies"
    const val DIRECTORY_DOWNLOADS = "Download"
    const val DIRECTORY_DCIM = "DCIM"
    const val DIRECTORY_DOCUMENTS = "Documents"

    @JvmStatic
    fun getExternalStorageDirectory(): File = File(System.getProperty("user.home"))

    @JvmStatic
    fun getExternalStoragePublicDirectory(type: String?): File =
        File(System.getProperty("user.home"), type ?: "")

    @JvmStatic
    fun getDataDirectory(): File = File(System.getProperty("user.home"))

    @JvmStatic
    fun getDownloadCacheDirectory(): File = File(System.getProperty("java.io.tmpdir"))
}
