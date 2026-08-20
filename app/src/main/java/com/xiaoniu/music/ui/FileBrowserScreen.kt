package com.xiaoniu.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xiaoniu.music.data.MusicItem
import com.xiaoniu.music.ui.viewmodel.AppViewModel
import com.xiaoniu.music.ui.viewmodel.BrowserState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    viewModel: AppViewModel,
    onOpenPlayer: () -> Unit,
) {
    val browser by viewModel.browser.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val playback by com.xiaoniu.music.playback.PlayerController.state.collectAsState()

    // 收藏模式下仅展示当前目录中已收藏的音频
    val visibleItems = remember(browser.items, browser.favoritesOnly, favorites) {
        if (browser.favoritesOnly) {
            browser.items.filter { it.isAudio && it.path in favorites }
        } else browser.items
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("小牛音乐", style = MaterialTheme.typography.titleLarge)
                        Breadcrumb(path = browser.path, onNavigate = viewModel::loadFolder)
                    }
                },
                actions = {
                    if (browser.path.isNotEmpty()) {
                        IconButton(onClick = viewModel::goUp) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "上级目录")
                        }
                    }
                    IconButton(onClick = viewModel::toggleFavoritesOnly) {
                        Icon(
                            if (browser.favoritesOnly) Icons.Filled.Favorite
                            else Icons.Filled.FavoriteBorder,
                            contentDescription = "只看收藏",
                            tint = if (browser.favoritesOnly) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { viewModel.loadFolder(browser.path) }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        content = { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when {
                    browser.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    browser.error != null -> ErrorView(browser.error!!) {
                        viewModel.loadFolder(browser.path)
                    }
                    visibleItems.isEmpty() -> Text(
                        if (browser.favoritesOnly) "此目录没有收藏的歌曲"
                        else "此目录没有内容",
                        Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            bottom = 96.dp
                        ),
                    ) {
                        // “播放全部”入口：仅当可见列表中有音频（收藏模式下为收藏的歌曲）
                        val audioCount = visibleItems.count { it.isAudio }
                        if (audioCount > 0) {
                            item {
                                TextButton(
                                    onClick = viewModel::playAllInFolder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("播放全部（$audioCount 首）")
                                }
                            }
                        }
                        items(visibleItems, key = { it.path }) { item ->
                            FileRow(
                                item = item,
                                onClick = {
                                    if (item.isDirectory) viewModel.enterFolder(item)
                                    else viewModel.playItem(item)
                                },
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (playback.currentItem != null) {
                MiniPlayer(
                    playback = playback,
                    onClick = onOpenPlayer,
                )
            }
        },
    )
}

@Composable
private fun Breadcrumb(path: String, onNavigate: (String) -> Unit) {
    if (path.isEmpty()) return
    val segments = path.trim('/').split('/')
    Row {
        var acc = ""
        segments.forEachIndexed { index, seg ->
            val isLast = index == segments.lastIndex
            TextButton(
                onClick = { onNavigate(acc) },
                enabled = !isLast,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
            ) {
                Text(
                    seg,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isLast) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.primary,
                )
            }
            if (!isLast) {
                Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            acc = if (acc.isEmpty()) seg else "$acc/$seg"
        }
    }
}

@Composable
private fun FileRow(item: MusicItem, onClick: () -> Unit) {
    val icon = when {
        item.isDirectory -> Icons.Filled.Folder
        item.isAudio -> Icons.Filled.MusicNote
        else -> Icons.Filled.LibraryMusic
    }
    ListItem(
        headlineContent = {
            Text(item.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            if (!item.isDirectory && item.size > 0) {
                Text(formatSize(item.size))
            } else if (!item.isDirectory) {
                Text("未知大小")
            }
        },
        leadingContent = {
            Icon(
                icon,
                contentDescription = null,
                tint = if (item.isDirectory) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

@Composable
private fun ErrorView(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "加载失败",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(16.dp))
        TextButton(onClick = onRetry) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("重试")
        }
    }
}

@Composable
fun MiniPlayer(
    playback: com.xiaoniu.music.playback.PlaybackUiState,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    playback.currentItem?.displayName ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    if (playback.isPlaying) "播放中" else "已暂停",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                )
            }
            IconButton(onClick = { com.xiaoniu.music.playback.PlayerController.toggle() }) {
                Icon(
                    if (playback.isPlaying) Icons.Filled.Pause
                    else Icons.Filled.PlayArrow,
                    contentDescription = if (playback.isPlaying) "暂停" else "播放",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return ""
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024
        i++
    }
    return if (i == 0) "${bytes} B" else String.format("%.1f %s", value, units[i])
}
