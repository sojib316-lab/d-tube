package com.sojib.dtube.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.sojib.dtube.database.DownloadEntity
import com.sojib.dtube.database.DownloadMediaType
import com.sojib.dtube.database.DownloadStatus
import com.sojib.dtube.database.RecentPlayEntity
import com.sojib.dtube.downloader.DetectedMediaOption
import com.sojib.dtube.downloader.UrlAnalysisResult
import com.sojib.dtube.ui.theme.PurpleAccent
import com.sojib.dtube.ui.theme.TealAccent
import com.sojib.dtube.utils.FormatUtils
import com.sojib.dtube.utils.ShareUtils
import com.sojib.dtube.utils.StorageStats

@Composable
fun HomeScreen(
    urlInput: String,
    isAnalyzing: Boolean,
    analysisResult: UrlAnalysisResult?,
    downloads: List<DownloadEntity>,
    recentPlays: List<RecentPlayEntity>,
    storageStats: StorageStats,
    blockedCount: Long,
    onUrlChange: (String) -> Unit,
    onAnalyze: (String) -> Unit,
    onClearAnalysis: () -> Unit,
    onStartDownload: (DetectedMediaOption, String?) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenVideos: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenShields: () -> Unit,
    onOpenBrowserWithUrl: (String?) -> Unit,
    onPlayRecent: (RecentPlayEntity) -> Unit,
    onOpenDownloadItem: (DownloadEntity) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val activeCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
    }
    val completedCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.COMPLETED }
    }
    val totalDownloadedBytes = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED }.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Header with Brand Identity & URL Analyzer
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_home_banner_1797025376849),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.28f,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(24.dp))
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_launcher_art_1797025375574),
                                    contentDescription = "D Tube Logo",
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.app_tagline),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TealAccent
                                    )
                                }
                            }
                            Surface(
                                onClick = onOpenShields,
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.testTag("home_shields_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Shield,
                                        contentDescription = "Shields",
                                        tint = TealAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "$blockedCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TealAccent
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = onUrlChange,
                            placeholder = { Text(stringResource(R.string.url_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            trailingIcon = {
                                if (urlInput.isNotEmpty()) {
                                    IconButton(onClick = { onUrlChange("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear URL")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    onAnalyze(urlInput)
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TealAccent,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.7f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_url_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val pasted = ShareUtils.pasteFromClipboard(context)
                                    if (!pasted.isNullOrBlank()) {
                                        onUrlChange(pasted)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("home_paste_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.paste_label))
                            }
                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    onAnalyze(urlInput)
                                },
                                enabled = !isAnalyzing,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TealAccent,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                                    .testTag("home_analyze_button")
                            ) {
                                if (isAnalyzing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Analyzing…")
                                } else {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.analyze_label))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Inline URL Analysis Result Card
        item {
            AnimatedVisibility(visible = analysisResult != null) {
                analysisResult?.let { result ->
                    AnalysisResultCard(
                        result = result,
                        onDismiss = onClearAnalysis,
                        onStartDownload = onStartDownload,
                        onOpenBrowser = { onOpenBrowserWithUrl(it) }
                    )
                }
            }
        }

        // Quick Access Carousel
        item {
            Text(
                text = "Quick Access",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    QuickAccessTile(
                        title = "Downloader",
                        subtitle = "$activeCount active",
                        icon = Icons.Default.Download,
                        accent = TealAccent,
                        testTag = "quick_downloads",
                        onClick = onOpenDownloads
                    )
                }
                item {
                    QuickAccessTile(
                        title = "Music Player",
                        subtitle = "Audio library",
                        icon = Icons.Default.LibraryMusic,
                        accent = PurpleAccent,
                        testTag = "quick_music",
                        onClick = onOpenMusic
                    )
                }
                item {
                    QuickAccessTile(
                        title = "Video Player",
                        subtitle = "Local & saved",
                        icon = Icons.Default.Movie,
                        accent = TealAccent,
                        testTag = "quick_videos",
                        onClick = onOpenVideos
                    )
                }
                item {
                    QuickAccessTile(
                        title = "File Manager",
                        subtitle = "Organize files",
                        icon = Icons.Default.Folder,
                        accent = PurpleAccent,
                        testTag = "quick_files",
                        onClick = onOpenFiles
                    )
                }
                item {
                    QuickAccessTile(
                        title = "Browser",
                        subtitle = "Ad-shielded",
                        icon = Icons.Default.Language,
                        accent = TealAccent,
                        testTag = "quick_browser",
                        onClick = { onOpenBrowserWithUrl(null) }
                    )
                }
            }
        }

        // Download Statistics & Storage Summary
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Downloads", style = MaterialTheme.typography.titleSmall, color = TealAccent)
                        Text(
                            text = "$completedCount Completed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$activeCount active • ${FormatUtils.formatBytes(totalDownloadedBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(
                    onClick = onOpenFiles,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Storage", style = MaterialTheme.typography.titleSmall, color = PurpleAccent)
                        Text(
                            text = "${FormatUtils.formatBytes(storageStats.availableBytes)} Free",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        LinearProgressIndicator(
                            progress = { storageStats.usedFraction },
                            color = PurpleAccent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Recent Downloads
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Downloads", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onOpenDownloads) { Text("View All") }
            }
        }

        if (downloads.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = TealAccent)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Paste a direct media URL above or browse pages to start downloading.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(downloads.take(4), key = { "dl_${it.id}" }) { dl ->
                Card(
                    onClick = { onOpenDownloadItem(dl) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (dl.mediaType) {
                                DownloadMediaType.VIDEO -> Icons.Default.VideoFile
                                DownloadMediaType.AUDIO -> Icons.Default.AudioFile
                                DownloadMediaType.OTHER -> Icons.Default.Download
                            },
                            contentDescription = null,
                            tint = if (dl.mediaType == DownloadMediaType.AUDIO) PurpleAccent else TealAccent,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dl.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${dl.status.name} • ${FormatUtils.formatBytes(dl.downloadedBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Recently Played Media
        if (recentPlays.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("Recently Played", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(recentPlays.take(5), key = { "recent_${it.mediaKey}" }) { item ->
                Card(
                    onClick = { onPlayRecent(item) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(
                                    Brush.linearGradient(listOf(TealAccent.copy(alpha = 0.25f), PurpleAccent.copy(alpha = 0.25f))),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = TealAccent)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${item.mediaType} • ${item.subtitle}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAccessTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .width(132.dp)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(accent.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent)
            }
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun AnalysisResultCard(
    result: UrlAnalysisResult,
    onDismiss: () -> Unit,
    onStartDownload: (DetectedMediaOption, String?) -> Unit,
    onOpenBrowser: (String) -> Unit
) {
    val context = LocalContext.current

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("URL Analysis", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss analysis")
                }
            }

            when (result) {
                is UrlAnalysisResult.DirectMedia -> {
                    val opt = result.primary
                    Text(opt.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${opt.qualityLabel} • ${opt.mimeType} • ${if (opt.contentLength > 0) FormatUtils.formatBytes(opt.contentLength) else "Unknown size"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { onStartDownload(opt, null) },
                        colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = MaterialTheme.colorScheme.onPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analysis_download_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download ${opt.fileName}")
                    }
                }

                is UrlAnalysisResult.DiscoveredPageMedia -> {
                    Text("Found on: ${result.pageTitle}", style = MaterialTheme.typography.titleSmall)
                    result.options.forEach { opt ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(opt.fileName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    Text("${opt.qualityLabel} • ${opt.mimeType}", style = MaterialTheme.typography.labelSmall, color = TealAccent)
                                }
                                Button(onClick = { onStartDownload(opt, result.pageUrl) }) {
                                    Text("Download")
                                }
                            }
                        }
                    }
                }

                is UrlAnalysisResult.RestrictedPlatform -> {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = PurpleAccent)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "${result.platformName}: Download Unavailable",
                                style = MaterialTheme.typography.titleSmall,
                                color = PurpleAccent
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                result.explanation,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                ShareUtils.openInPackageOrBrowser(context, result.originalUrl, result.officialPackage)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Official App")
                        }
                        OutlinedButton(
                            onClick = { ShareUtils.shareText(context, result.platformName, result.originalUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                    TextButton(
                        onClick = { onOpenBrowser(result.originalUrl) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Open Original Content in Browser")
                    }
                }

                is UrlAnalysisResult.NoDirectMedia -> {
                    Text(result.pageTitle ?: "Web Page", style = MaterialTheme.typography.titleSmall)
                    Text(result.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        onClick = { onOpenBrowser(result.url) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Open in D Tube Browser")
                    }
                }

                is UrlAnalysisResult.Error -> {
                    Text(result.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
