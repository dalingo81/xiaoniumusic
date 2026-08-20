package com.xiaoniu.music

import android.app.Application
import com.xiaoniu.music.data.AppContextHolder
import com.xiaoniu.music.data.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MusicApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // 全局 Context 统一在 Application 中初始化，供 DataStore / 工具类使用，
        // 避免依赖 Activity 的生命周期。
        AppContextHolder.context = applicationContext
        // 后台预读服务器配置到内存缓存，减少播放器首次创建时的磁盘 IO。
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            MusicRepository.instance.restoreConfig()
        }
    }
}
