package com.sojib.dtube

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.R
import com.sojib.dtube.data.FileManagerRepository
import com.sojib.dtube.data.LocalMediaScanner
import com.sojib.dtube.data.SettingsPreferencesRepository
import com.sojib.dtube.database.DTubeDatabase
import com.sojib.dtube.downloader.DownloadController
import com.sojib.dtube.downloader.MediaUrlAnalyzer
import com.sojib.dtube.player.MusicPlayerController
import com.sojib.dtube.shields.ShieldsEngine

class AppContainer(context: Context) {
    val database: DTubeDatabase = DTubeDatabase.getInstance(context)
    val settingsRepository: SettingsPreferencesRepository = SettingsPreferencesRepository(context)
    val mediaScanner: LocalMediaScanner = LocalMediaScanner(context)
    val fileManagerRepository: FileManagerRepository = FileManagerRepository(context, database.downloadDao())
    val urlAnalyzer: MediaUrlAnalyzer = MediaUrlAnalyzer(context)
    val downloadController: DownloadController = DownloadController(context, database.downloadDao(), settingsRepository)
    val musicPlayerController: MusicPlayerController = MusicPlayerController(context, database.mediaLibraryDao())
    val shieldsEngine: ShieldsEngine = ShieldsEngine(database.shieldsDao(), settingsRepository)
}

class DTubeApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        container = AppContainer(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                getString(R.string.channel_downloads_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_downloads_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "dtube_downloads_channel"
    }
}
