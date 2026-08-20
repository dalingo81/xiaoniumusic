package com.xiaoniu.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xiaoniu.music.data.FavoritesStore
import com.xiaoniu.music.playback.PlayMode
import com.xiaoniu.music.playback.PlaybackUiState
import com.xiaoniu.music.playback.PlayerController
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(onBack: () -> Unit) {
    val state by PlayerController.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("正在播放") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        content = { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (state.currentItem == null) {
                    EmptyPlayer(Modifier.align(Alignment.Center))
                } else {
                    PlayerBody(state = state)
                }
            }
        },
    )
}

@Composable
private fun EmptyPlayer(modifier: Modifier = Modifier) {
    Text(
        "还没有播放任何歌曲\n去文件页选择一首吧",
        modifier = modifier,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PlayerBody(state: PlaybackUiState) {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val background = MaterialTheme.colorScheme.background

    val favorites by FavoritesStore.favorites.collectAsState(initial = emptySet())
    val scope = rememberCoroutineScope()
    val currentPath = state.currentItem?.path
    val isFavorite = currentPath != null && currentPath in favorites

    val (modeIcon, modeLabel) = when (state.playMode) {
        PlayMode.SEQUENCE -> Icons.Filled.Repeat to "顺序播放"
        PlayMode.LOOP_ALL -> Icons.Filled.Repeat to "列表循环"
        PlayMode.LOOP_ONE -> Icons.Filled.RepeatOne to "单曲循环"
        PlayMode.SHUFFLE -> Icons.Filled.Shuffle to "随机播放"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 封面占位
        Surface(
            modifier = Modifier.size(260.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.matchParentSize()) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.6f),
                                primaryContainer,
                                background,
                            )
                        )
                    )
                }
                Icon(
                    Icons.Filled.MusicNote,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(96.dp),
                    tint = Color.White.copy(alpha = 0.85f),
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        Text(
            state.currentItem?.displayName ?: "",
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (state.queue.isNotEmpty())
                "${state.currentIndex + 1} / ${state.queue.size}"
            else "",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(24.dp))

        // 进度条
        val position = state.positionMs.coerceAtLeast(0L)
        val duration = state.durationMs.coerceAtLeast(0L)
        var isDragging by remember(state.currentItem?.path) { mutableStateOf(false) }
        var sliderValue by remember(state.currentItem?.path) { mutableStateOf(position.toFloat()) }
        val sliderPosition = if (isDragging) {
            sliderValue
        } else {
            position.toFloat().coerceIn(0f, duration.coerceAtLeast(1L).toFloat())
        }

        Slider(
            value = sliderPosition,
            onValueChange = {
                if (!isDragging) isDragging = true
                sliderValue = it
            },
            onValueChangeFinished = {
                PlayerController.seekTo(sliderValue.toLong())
                isDragging = false
            },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                formatDuration(if (isDragging) sliderValue.toLong() else position),
                style = MaterialTheme.typography.labelSmall,
            )
            Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall)
        }

        Spacer(Modifier.height(12.dp))

        // 播放模式 + 收藏
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = { PlayerController.cyclePlayMode() }) {
                Icon(
                    modeIcon,
                    contentDescription = modeLabel,
                    tint = if (state.playMode == PlayMode.SEQUENCE)
                        MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = {
                val p = currentPath ?: return@IconButton
                scope.launch { FavoritesStore.toggle(p) }
            }) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isFavorite) "取消收藏" else "收藏",
                    tint = if (isFavorite) Color(0xFFE53935)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // 控制按钮
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { PlayerController.previous() }, modifier = Modifier.size(64.dp)) {
                Icon(
                    Icons.Filled.SkipPrevious,
                    contentDescription = "上一首",
                    modifier = Modifier.size(40.dp),
                )
            }
            Spacer(Modifier.size(24.dp))
            Surface(
                modifier = Modifier.size(88.dp),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary,
            ) {
                IconButton(
                    onClick = { PlayerController.toggle() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(Modifier.size(24.dp))
            IconButton(onClick = { PlayerController.next() }, modifier = Modifier.size(64.dp)) {
                Icon(
                    Icons.Filled.SkipNext,
                    contentDescription = "下一首",
                    modifier = Modifier.size(40.dp),
                )
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSec = ms / 1000
    val m = totalSec / 60
    val s = totalSec % 60
    val h = m / 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m % 60, s)
    } else {
        String.format("%02d:%02d", m, s)
    }
}
