package com.xiaoniu.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "server_config")

/** NAS 连接配置 */
data class ServerConfig(
    val scheme: String = "http",
    val host: String = "",          // IPv6 地址或域名，如 240e:xx::1 或 nas.example.com
    val port: String = "5005",
    val basePath: String = "/dav",  // WebDAV 根路径
    val username: String = "",
    val password: String = "",
) {
    /** 规范化 host：IPv6 裸地址自动加方括号 */
    fun normalizedHost(): String {
        val h = host.trim().removePrefix("http://").removePrefix("https://")
        return if (h.contains(":") && !h.startsWith("[") && !h.contains(".") && !h.contains("_") && !h.contains("-")) {
            "[$h]"
        } else h
    }

    /** 如 http://[240e:xx::1]:5005/dav */
    fun baseUrl(): String {
        val h = normalizedHost()
        return buildString {
            append(scheme).append("://").append(h)
            if (port.isNotBlank()) append(":").append(port.trim())
            val bp = basePath.trim()
            if (bp.isNotBlank()) {
                if (!bp.startsWith("/")) append("/")
                append(bp.trimEnd('/'))
            }
        }
    }

    fun isComplete(): Boolean =
        host.isNotBlank() && username.isNotBlank()

    /** Authorization 头值 */
    fun basicAuth(): String =
        "Basic " + android.util.Base64.encodeToString(
            "$username:$password".toByteArray(),
            android.util.Base64.NO_WRAP
        )
}

object ServerConfigStore {
    private val KEY_SCHEME = stringPreferencesKey("scheme")
    private val KEY_HOST = stringPreferencesKey("host")
    private val KEY_PORT = stringPreferencesKey("port")
    private val KEY_BASE_PATH = stringPreferencesKey("base_path")
    private val KEY_USERNAME = stringPreferencesKey("username")
    private val KEY_PASSWORD = stringPreferencesKey("password")

    /** 内存缓存：避免频繁访问磁盘（DataStore 文件很小，仅首次读取可能有一次磁盘 IO） */
    @Volatile
    private var cached: ServerConfig? = null

    val config: Flow<ServerConfig> = AppContextHolder.context.dataStore.data.map { prefs ->
        ServerConfig(
            scheme = prefs[KEY_SCHEME] ?: "http",
            host = prefs[KEY_HOST] ?: "",
            port = prefs[KEY_PORT] ?: "5005",
            basePath = prefs[KEY_BASE_PATH] ?: "/dav",
            username = prefs[KEY_USERNAME] ?: "",
            // 密码以 AES-GCM 加密存储；旧版本明文数据解密失败时直接回退
            password = SecureStorage.decrypt(prefs[KEY_PASSWORD])
                ?: prefs[KEY_PASSWORD]
                ?: "",
        ).also { cached = it }
    }

    /** 读取当前配置：优先内存缓存，避免阻塞主线程 */
    suspend fun current(): ServerConfig = cached ?: config.first()

    suspend fun save(cfg: ServerConfig) {
        AppContextHolder.context.dataStore.edit { prefs ->
            prefs[KEY_SCHEME] = cfg.scheme
            prefs[KEY_HOST] = cfg.host.trim()
            prefs[KEY_PORT] = cfg.port.trim()
            prefs[KEY_BASE_PATH] = cfg.basePath.trim()
            prefs[KEY_USERNAME] = cfg.username
            // 密码经 Keystore 加密后落盘，避免明文泄露
            prefs[KEY_PASSWORD] = SecureStorage.encrypt(cfg.password) ?: cfg.password
        }
    }
}

/** 简单的全局 Context 持有者，避免传参（由 MusicApp 初始化） */
object AppContextHolder {
    lateinit var context: Context
}
