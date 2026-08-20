package com.xiaoniu.music.playback

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.xiaoniu.music.data.MusicItem
import com.xiaoniu.music.data.MusicRepository
import com.xiaoniu.music.data.ServerConfig
import com.xiaoniu.music.data.ServerConfigStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** 播放模式 */
enum class PlayMode { SEQUENCE, LOOP_ALL, LOOP_ONE, SHUFFLE }

/** UI 可见的播放状态 */
data class PlaybackUiState(
    val queue: List<MusicItem> = emptyList(),
    val currentIndex: Int = -1,
    val currentItem: MusicItem? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isReady: Boolean = false,
    val playMode: PlayMode = PlayMode.SEQUENCE,
)

/**
 * 全局播放控制器：持有 ExoPlayer 与 MediaSession，
 * UI 通过它发起播放、观察状态。
 */
object PlayerController {

    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private var queueItems: List<MusicItem> = emptyList()
    private var appContext: Context? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /** 播放中定时同步进度，让 UI 进度条实时走动 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickerJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) startTicker() else stopTicker()
            syncState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = syncState()

        override fun onPlaybackStateChanged(playbackState: Int) = syncState()

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) = syncState()

        override fun onPlayerError(error: PlaybackException) {
            android.util.Log.e(
                "XiaoniuMusic",
                "播放失败: code=${error.errorCode} msg=${error.message} cause=${error.cause}"
            )
            syncState()
        }
    }

    /** 上次已应用到播放器的配置；只有真正变化时才重建，避免中断播放 */
    private var appliedConfig: ServerConfig? = null

    fun init(context: Context) {
        if (::player.isInitialized) return
        createPlayer(context)
    }

    /**
     * 应用服务器配置：配置变化时重建播放器（刷新认证头），
     * 否则只确保播放器已创建。注意保留 [appliedConfig] 为全局状态，
     * 这样即使 Activity/ViewModel 重建导致重复订阅配置流也不会误重建。
     */
    fun applyConfig(context: Context, cfg: ServerConfig) {
        if (cfg != appliedConfig) {
            appliedConfig = cfg
            rebuild(context)
        } else {
            init(context)
        }
    }

    /** 根据最新配置重建播放器（认证头变化时调用） */
    fun rebuild(context: Context) {
        if (::session.isInitialized) session.release()
        if (::player.isInitialized) {
            player.removeListener(listener)
            player.release()
        }
        createPlayer(context)
    }

    private fun createPlayer(context: Context) {
        appContext = context.applicationContext
        // 优先用内存中的配置；仅当服务先于配置预读完成时有一次磁盘读取（文件极小）
        val cfg = runBlocking {
            MusicRepository.instance.currentConfig ?: ServerConfigStore.current()
        }
        val factory = MusicRepository.instance.createMediaSourceFactory(cfg.basicAuth())
        // 加大缓冲，抗网络抖动，避免“播放一会就停”
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(30_000, 60_000, 2_000, 5_000)
            .build()
        val exo = ExoPlayer.Builder(context, factory)
            .setLoadControl(loadControl)
            .build()
        player = exo
        // 锁屏后保持 CPU/Wi-Fi 唤醒，防止播放中断
        player.setWakeMode(C.WAKE_MODE_NETWORK)
        player.setHandleAudioBecomingNoisy(true)
        player.addListener(listener)
        applyPlayMode(_state.value.playMode)
        session = MediaSession.Builder(context, exo).build()
    }

    fun release() {
        stopTicker()
        if (::session.isInitialized) session.release()
        if (::player.isInitialized) player.release()
    }

    /** 供 PlaybackService 返回 MediaSession */
    fun sessionOrNull(): MediaSession? = if (::session.isInitialized) session else null

    /** 供 PlaybackService 判断是否仍在播放 */
    fun playerOrNull(): ExoPlayer? = if (::player.isInitialized) player else null

    /** 播放一组歌曲，从 [startIndex] 开始 */
    fun playQueue(items: List<MusicItem>, startIndex: Int) {
        if (items.isEmpty() || startIndex !in items.indices) return
        // 拉起前台播放服务，防止退到后台/锁屏后进程被系统杀死
        startForegroundService()
        queueItems = items
        val mediaItems = items.map { MusicRepository.instance.toMediaItem(it) }
        player.setMediaItems(mediaItems, startIndex, 0L)
        player.prepare()
        player.play()
        syncState()
    }

    /** 启动 MediaSessionService 并在服务中提升为前台（带通知栏） */
    private fun startForegroundService() {
        val ctx = appContext ?: return
        try {
            val intent = Intent(ctx, PlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(ctx, intent)
            } else {
                ctx.startService(intent)
            }
        } catch (e: Exception) {
            android.util.Log.e("XiaoniuMusic", "启动播放服务失败: ${e.message}")
        }
    }

    /** 把当前文件夹中的歌曲追加/重排为播放队列（用于“全部播放”） */
    fun playAll(items: List<MusicItem>) {
        if (items.isEmpty()) return
        playQueue(items, 0)
    }

    fun toggle() {
        if (!::player.isInitialized) return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun next() {
        if (!::player.isInitialized) return
        if (player.hasNextMediaItem()) player.seekToNextMediaItem()
    }

    fun previous() {
        if (!::player.isInitialized) return
        if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        if (::player.isInitialized) player.seekTo(positionMs)
    }

    /** 循环切换播放模式：顺序 -> 列表循环 -> 单曲循环 -> 随机 -> 顺序 */
    fun cyclePlayMode() {
        val next = when (_state.value.playMode) {
            PlayMode.SEQUENCE -> PlayMode.LOOP_ALL
            PlayMode.LOOP_ALL -> PlayMode.LOOP_ONE
            PlayMode.LOOP_ONE -> PlayMode.SHUFFLE
            PlayMode.SHUFFLE -> PlayMode.SEQUENCE
        }
        applyPlayMode(next)
    }

    private fun applyPlayMode(mode: PlayMode) {
        _state.update { it.copy(playMode = mode) }
        if (!::player.isInitialized) return
        player.setRepeatMode(
            when (mode) {
                PlayMode.LOOP_ONE -> Player.REPEAT_MODE_ONE
                PlayMode.LOOP_ALL -> Player.REPEAT_MODE_ALL
                else -> Player.REPEAT_MODE_OFF
            }
        )
        player.shuffleModeEnabled = mode == PlayMode.SHUFFLE
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                syncState()
                delay(500)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun syncState() {
        if (!::player.isInitialized) return
        val index = player.currentMediaItemIndex
        _state.value = PlaybackUiState(
            queue = queueItems,
            currentIndex = index,
            currentItem = queueItems.getOrNull(index),
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition,
            durationMs = player.duration.takeIf { it > 0 } ?: 0L,
            isReady = player.playbackState == Player.STATE_READY,
            playMode = _state.value.playMode,
        )
    }
}
