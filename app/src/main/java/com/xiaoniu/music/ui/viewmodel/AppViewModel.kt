package com.xiaoniu.music.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xiaoniu.music.data.FavoritesStore
import com.xiaoniu.music.data.MusicItem
import com.xiaoniu.music.data.MusicRepository
import com.xiaoniu.music.data.ServerConfig
import com.xiaoniu.music.data.ServerConfigStore
import com.xiaoniu.music.playback.PlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 文件浏览页状态 */
data class BrowserState(
    val path: String = "",
    val items: List<MusicItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val configured: Boolean = false,
    val favoritesOnly: Boolean = false,
)

/** 服务器设置表单状态 */
data class ServerFormState(
    val scheme: String = "http",
    val host: String = "",
    val port: String = "5005",
    val basePath: String = "/dav",
    val username: String = "",
    val password: String = "",
    val testing: Boolean = false,
    val testResult: String? = null,
    val saved: Boolean = false,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MusicRepository.instance

    private val _browser = MutableStateFlow(BrowserState())
    val browser: StateFlow<BrowserState> = _browser.asStateFlow()

    private val _form = MutableStateFlow(ServerFormState())
    val form: StateFlow<ServerFormState> = _form.asStateFlow()

    private val _savedConfig = MutableStateFlow(ServerConfig())
    val savedConfig: StateFlow<ServerConfig> = _savedConfig.asStateFlow()

    private val _favorites = MutableStateFlow<Set<String>>(emptySet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    init {
        viewModelScope.launch {
            FavoritesStore.favorites.collect { _favorites.value = it }
        }
        viewModelScope.launch {
            ServerConfigStore.config.collect { cfg ->
                _savedConfig.value = cfg
                // 表单尚未编辑过时，用持久化配置填充
                val f = _form.value
                if (f.host.isEmpty() && f.username.isEmpty()) {
                    _form.value = ServerFormState(
                        scheme = cfg.scheme,
                        host = cfg.host,
                        port = cfg.port,
                        basePath = cfg.basePath,
                        username = cfg.username,
                        password = cfg.password,
                    )
                }
                _browser.value = _browser.value.copy(configured = cfg.isComplete())
                // 仅更新内存配置，避免与 save 形成回环
                repository.setCurrentConfig(cfg)
                // 由 PlayerController 判断配置是否变化，避免重复订阅 DataStore
                // 流时（Activity/viewModel 重建）无条件重建播放器导致播放中断
                PlayerController.applyConfig(getApplication(), cfg)
            }
        }
    }

    // ---------- 设置 ----------

    fun updateForm(transform: (ServerFormState) -> ServerFormState) {
        _form.value = transform(_form.value).copy(testResult = null)
    }

    fun testConnection() {
        val f = _form.value
        viewModelScope.launch {
            _form.value = f.copy(testing = true, testResult = null)
            val cfg = f.toConfig()
            val result = repository.testConnection(cfg)
            _form.value = _form.value.copy(
                testing = false,
                testResult = result ?: "连接成功",
            )
        }
    }

    fun saveServer() {
        val f = _form.value
        viewModelScope.launch {
            repository.applyConfig(f.toConfig())
            _form.value = f.copy(saved = true)
        }
    }

    // ---------- 浏览 ----------

    fun enterFolder(item: MusicItem) {
        if (item.isDirectory) loadFolder(item.path)
    }

    fun loadFolder(path: String) {
        viewModelScope.launch {
            _browser.value = _browser.value.copy(loading = true, error = null, path = path)
            runCatching { repository.list(path) }
                .onSuccess { items ->
                    val sorted = items.sortedWith(
                        compareByDescending<MusicItem> { it.isDirectory }
                            .thenBy { it.name.lowercase() }
                    )
                    _browser.value = _browser.value.copy(items = sorted, loading = false)
                }
                .onFailure { e ->
                    _browser.value = _browser.value.copy(
                        loading = false,
                        error = e.message ?: "加载失败",
                    )
                }
        }
    }

    fun goUp() {
        val path = _browser.value.path
        if (path.isEmpty()) return
        val parent = path.substringBeforeLast('/', "").trim('/')
        loadFolder(parent)
    }

    /** 切换「只看收藏」模式 */
    fun toggleFavoritesOnly() {
        _browser.value = _browser.value.copy(favoritesOnly = !_browser.value.favoritesOnly)
    }

    /** 当前应展示的条目：收藏模式下只显示当前目录中已收藏的音频 */
    fun visibleItems(): List<MusicItem> {
        val items = _browser.value.items
        return if (_browser.value.favoritesOnly) {
            items.filter { it.isAudio && it.path in _favorites.value }
        } else items
    }

    // ---------- 播放 ----------

    /** 播放指定歌曲，队列为当前可见列表中的全部音频（尊重收藏筛选） */
    fun playItem(item: MusicItem) {
        val queue = visibleItems().filter { it.isAudio }
        val index = queue.indexOfFirst { it.path == item.path }
        if (index >= 0) {
            PlayerController.playQueue(queue, index)
        }
    }

    fun playAllInFolder() {
        val queue = visibleItems().filter { it.isAudio }
        if (queue.isNotEmpty()) {
            PlayerController.playQueue(queue, 0)
        }
    }

    private fun ServerFormState.toConfig() = ServerConfig(
        scheme = scheme,
        host = host,
        port = port,
        basePath = basePath,
        username = username,
        password = password,
    )
}
