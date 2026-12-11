package com.sojib.dtube.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.sojib.dtube.data.AppSettings
import com.sojib.dtube.data.VideoQualityPreference
import com.sojib.dtube.ui.theme.PurpleAccent
import com.sojib.dtube.ui.theme.TealAccent
import com.sojib.dtube.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeChange: (ThemeMode) -> Unit,
    onDownloadFolderSelected: (String?, String) -> Unit,
    onQualityChange: (VideoQualityPreference) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleResumeVideo: (Boolean) -> Unit,
    onToggleHeadsetPause: (Boolean) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onToggleJavascript: (Boolean) -> Unit,
    onToggleSafeBrowsing: (Boolean) -> Unit,
    onOpenShields: () -> Unit,
    onClearCache: () -> Unit,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    var showQualityDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = uri.lastPathSegment?.substringAfter(':') ?: "Custom Folder"
            onDownloadFolderSelected(uri.toString(), label)
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleNotifications(granted)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        // Appearance
        item {
            SectionLabel("Appearance")
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = TealAccent)
                        Spacer(Modifier.width(10.dp))
                        Text("App Theme", style = MaterialTheme.typography.titleSmall)
                    }
                    ThemeOptionRow("Dark Theme", settings.themeMode == ThemeMode.DARK) { onThemeChange(ThemeMode.DARK) }
                    ThemeOptionRow("Light Theme", settings.themeMode == ThemeMode.LIGHT) { onThemeChange(ThemeMode.LIGHT) }
                    ThemeOptionRow("System Default", settings.themeMode == ThemeMode.SYSTEM) { onThemeChange(ThemeMode.SYSTEM) }
                }
            }
        }

        // Downloads
        item {
            SectionLabel("Downloader")
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    SettingClickRow(
                        icon = Icons.Default.Folder,
                        title = "Download Location",
                        subtitle = settings.downloadFolderLabel,
                        testTag = "settings_download_location",
                        onClick = { folderPicker.launch(null) }
                    )
                    if (settings.downloadFolderUri != null) {
                        TextButton(
                            onClick = { onDownloadFolderSelected(null, "DTube Library (App & Downloads)") },
                            modifier = Modifier.padding(start = 42.dp)
                        ) {
                            Text("Reset to default DTube Library")
                        }
                    }
                    SettingClickRow(
                        icon = Icons.Default.HighQuality,
                        title = "Default Video Quality",
                        subtitle = settings.defaultVideoQuality.label,
                        testTag = "settings_video_quality",
                        onClick = { showQualityDialog = true }
                    )
                    SettingSwitchRow(
                        icon = Icons.Default.Notifications,
                        title = "Download Notifications",
                        subtitle = "Show progress & completion alerts",
                        checked = settings.downloadNotificationsEnabled,
                        testTag = "settings_notifications_switch",
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleNotifications(enabled)
                            }
                        }
                    )
                }
            }
        }

        // Playback
        item {
            SectionLabel("Playback")
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    SettingSwitchRow(
                        icon = Icons.Default.PlayCircle,
                        title = "Resume Video Position",
                        subtitle = "Continue videos from where you left off",
                        checked = settings.resumeVideoPosition,
                        testTag = "settings_resume_video_switch",
                        onCheckedChange = onToggleResumeVideo
                    )
                    SettingSwitchRow(
                        icon = Icons.Default.PlayCircle,
                        title = "Pause on Headset Unplug",
                        subtitle = "Automatically pause audio when disconnected",
                        checked = settings.pauseOnHeadsetDisconnect,
                        testTag = "settings_headset_pause_switch",
                        onCheckedChange = onToggleHeadsetPause
                    )
                    SettingClickRow(
                        icon = Icons.Default.Speed,
                        title = "Default Playback Speed",
                        subtitle = "${settings.defaultPlaybackSpeed}x",
                        testTag = "settings_playback_speed",
                        onClick = { showSpeedDialog = true }
                    )
                }
            }
        }

        // Browser & Privacy
        item {
            SectionLabel("Browser & Privacy")
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    SettingClickRow(
                        icon = Icons.Default.Shield,
                        title = "Shields Ad & Tracker Blocking",
                        subtitle = if (settings.shieldsEnabled) "Active (${settings.totalBlockedRequests} blocked)" else "Paused",
                        testTag = "settings_shields_row",
                        onClick = onOpenShields
                    )
                    SettingSwitchRow(
                        icon = Icons.Default.Language,
                        title = "Enable JavaScript",
                        subtitle = "Allow interactive web pages in D Tube Browser",
                        checked = settings.javascriptEnabled,
                        testTag = "settings_js_switch",
                        onCheckedChange = onToggleJavascript
                    )
                    SettingSwitchRow(
                        icon = Icons.Default.PrivacyTip,
                        title = "Safe Browsing Protection",
                        subtitle = "Use Android WebView Safe Browsing checks",
                        checked = settings.safeBrowsingEnabled,
                        testTag = "settings_safebrowsing_switch",
                        onCheckedChange = onToggleSafeBrowsing
                    )
                    SettingClickRow(
                        icon = Icons.Default.CleaningServices,
                        title = "Clear App Cache",
                        subtitle = "Remove temporary cached files",
                        testTag = "settings_clear_cache",
                        onClick = onClearCache
                    )
                    SettingClickRow(
                        icon = Icons.Default.CleaningServices,
                        title = "Clear Browser History & Cookies",
                        subtitle = "Erase local browsing history and site cookies",
                        testTag = "settings_clear_history",
                        onClick = onClearHistory
                    )
                }
            }
        }

        // About
        item {
            SectionLabel("About D Tube")
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    SettingClickRow(
                        icon = Icons.Default.Info,
                        title = "About D Tube",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} • Developed by MD Sojib",
                        testTag = "settings_about_row",
                        onClick = { showAboutDialog = true }
                    )
                    SettingClickRow(
                        icon = Icons.Default.Code,
                        title = "Open Source Licenses",
                        subtitle = "AndroidX, Media3 ExoPlayer, Room, OkHttp, Coil",
                        testTag = "settings_licenses_row",
                        onClick = { showLicensesDialog = true }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showQualityDialog) {
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Default Video Quality") },
            text = {
                Column {
                    VideoQualityPreference.entries.forEach { q ->
                        ThemeOptionRow(q.label, settings.defaultVideoQuality == q) {
                            onQualityChange(q)
                            showQualityDialog = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQualityDialog = false }) { Text("Close") } }
        )
    }

    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Default Playback Speed") },
            text = {
                Column {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        ThemeOptionRow("${spd}x", settings.defaultPlaybackSpeed == spd) {
                            onSpeedChange(spd)
                            showSpeedDialog = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeedDialog = false }) { Text("Close") } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("D Tube") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    Text("Package: ${BuildConfig.APPLICATION_ID}")
                    Text("Developer: MD Sojib")
                    Text(
                        "D Tube is a native Kotlin & Jetpack Compose media downloader, privacy-shielded browser, local file manager, and Media3 music & video player.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("OK") } }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open Source Licenses") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• Jetpack Compose, Navigation, Room, WorkManager, DataStore — Apache License 2.0")
                    Text("• AndroidX Media3 (ExoPlayer, Session, UI) — Apache License 2.0")
                    Text("• OkHttp — Apache License 2.0")
                    Text("• Coil Image Loading — Apache License 2.0")
                    Text("• Kotlin & Kotlinx Coroutines — Apache License 2.0")
                }
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = TealAccent,
        modifier = Modifier.padding(bottom = 6.dp, start = 4.dp)
    )
}

@Composable
private fun ThemeOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SettingClickRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = TealAccent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
