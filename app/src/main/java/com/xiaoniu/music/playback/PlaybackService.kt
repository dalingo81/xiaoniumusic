package com.xiaoniu.music.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.xiaoniu.music.MainActivity

/** 前台播放服务：托管 ExoPlayer 与 MediaSession，支持通知栏与后台播放 */
class PlaybackService : MediaSessionService() {

    override fun onCreate() {
        super.onCreate()
        PlayerController.init(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 无论是否已有媒体都提升为前台并发布通知：
        // 1) 由 startForegroundService 启动的服务必须在 5 秒内调用 startForeground，
        //    否则系统会抛 RemoteServiceException（ANR）；
        // 2) 未播放时显示默认通知，播放后随状态刷新为歌曲信息。
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (e: Exception) {
            android.util.Log.e("XiaoniuMusic", "启动前台通知失败: ${e.message}")
        }
        return START_NOT_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        PlayerController.sessionOrNull()

    override fun onTaskRemoved(rootIntent: Intent?) {
        // 任务被划掉后：仅当仍有媒体且正在播放时保持后台运行，否则退出服务。
        // 与 onStartCommand 提升前台的条件统一为「存在正在播放的媒体」。
        val player = PlayerController.playerOrNull()
        val keepAlive = player != null && player.currentMediaItem != null && player.playWhenReady
        if (!keepAlive) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        PlayerController.release()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        createChannelIfNeeded()
        val player = PlayerController.playerOrNull()
        val title = player?.currentMediaItem?.mediaMetadata?.title?.toString()
            ?: "小牛音乐"
        val text = when {
            player == null -> "未在播放"
            player.isPlaying -> "正在播放"
            else -> "已暂停"
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "播放", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "playback"
    }
}
