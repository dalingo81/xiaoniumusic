package com.xiaoniu.music.data

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.flow.MutableStateFlow

/** 音乐数据仓库：浏览目录 + 为播放器构造带认证的媒体源 */
class MusicRepository {

    private val _currentConfig = MutableStateFlow<ServerConfig?>(null)

    /** 当前生效的配置（供播放器构造认证头） */
    val currentConfig: ServerConfig?
        get() = _currentConfig.value

    /** 仅更新内存中的配置（用于响应持久化流） */
    fun setCurrentConfig(cfg: ServerConfig) {
        _currentConfig.value = cfg
    }

    /** 应用并持久化配置 */
    suspend fun applyConfig(cfg: ServerConfig) {
        setCurrentConfig(cfg)
        ServerConfigStore.save(cfg)
    }

    /** 启动时从持久化配置恢复（走内存缓存，避免重复磁盘读取） */
    suspend fun restoreConfig() {
        if (_currentConfig.value == null) {
            _currentConfig.value = ServerConfigStore.current()
        }
    }

    suspend fun list(path: String): List<MusicItem> = client().list(path)

    suspend fun testConnection(cfg: ServerConfig): String? = WebDavClient(cfg).testConnection()

    fun buildMediaUrl(path: String): String {
        val base = currentConfig?.baseUrl()?.trimEnd('/') ?: ""
        val url = base + "/" + WebDavClient.encodePath(path)
        android.util.Log.d(TAG, "buildMediaUrl path=$path -> $url")
        return url
    }

    /** 把 NAS 上的音频条目转为 MediaItem（流式播放，认证头由播放器的 MediaSource 注入） */
    fun toMediaItem(item: MusicItem): MediaItem {
        val url = buildMediaUrl(item.path)
        return MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(item.displayName)
                    .build()
            )
            .build()
    }

    /** 返回一个支持 Basic Auth 的 MediaSource.Factory */
    fun createMediaSourceFactory(authHeader: String): DefaultMediaSourceFactory {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setDefaultRequestProperties(mapOf("Authorization" to authHeader))
        return DefaultMediaSourceFactory(dataSourceFactory)
    }

    private fun client(): WebDavClient =
        WebDavClient(currentConfig ?: ServerConfig())

    companion object {
        private const val TAG = "XiaoniuMusic"

        val instance = MusicRepository()
    }
}
