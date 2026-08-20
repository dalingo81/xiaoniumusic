package com.xiaoniu.music.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URLDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * 基于 OkHttp 的 WebDAV 客户端。
 * 用 PROPFIND 枚举目录，GET/Range 由播放器直接流式请求。
 */
class WebDavClient(private val config: ServerConfig) {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    private val propfindXml =
        """<?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:">
              <d:prop>
                <d:displayname/>
                <d:getcontentlength/>
                <d:getlastmodified/>
                <d:resourcetype/>
              </d:prop>
            </d:propfind>""".trimIndent()

    /**
     * 列出目录 [path] 下的条目（不含自身）。
     * [path] 为空表示 WebDAV 根，如 "/music/专辑A"。
     */
    suspend fun list(path: String): List<MusicItem> = withContext(Dispatchers.IO) {
        val base = config.baseUrl().trimEnd('/')
        val url = if (path.isEmpty() || path == "/") {
            base + "/"
        } else {
            base + "/" + encodePath(path) + "/"
        }
        android.util.Log.d(TAG, "PROPFIND url=$url")
        val request = Request.Builder()
            .url(url)
            .method("PROPFIND", propfindXml.toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .header("Depth", "1")
            .header("Authorization", config.basicAuth())
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("PROPFIND 失败: HTTP ${resp.code}")
            }
            val body = resp.body?.string().orEmpty()
            parsePropfind(body, currentPath = normalize(path))
        }
    }

    /** 测试连接是否可用（对根路径发一个 PROPFIND，返回 OK 或错误信息） */
    suspend fun testConnection(): String? = withContext(Dispatchers.IO) {
        try {
            val url = config.baseUrl().trimEnd('/') + "/"
            val request = Request.Builder()
                .url(url)
                .method("PROPFIND", propfindXml.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .header("Depth", "0")
                .header("Authorization", config.basicAuth())
                .build()
            client.newCall(request).execute().use { resp ->
                when {
                    resp.code in 200..399 -> null
                    resp.code == HttpURLConnection.HTTP_UNAUTHORIZED ->
                        "认证失败：请检查用户名和密码"
                    resp.code == HttpURLConnection.HTTP_NOT_FOUND ->
                        "路径不存在：请检查 WebDAV 路径"
                    else -> "连接失败: HTTP ${resp.code}"
                }
            }
        } catch (e: Exception) {
            "连接失败: ${e.message}"
        }
    }

    // ---------- 解析 ----------

    private fun parsePropfind(xml: String, currentPath: String): List<MusicItem> {
        val result = mutableListOf<MusicItem>()
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        val parser = factory.newPullParser()
        parser.setInput(xml.reader())

        var currentHref: String? = null
        var currentName: String? = null
        var size = 0L
        var modified = 0L
        var isCollection = false
        var inHref = false
        var inDisplayName = false
        var inContentLength = false
        var inResourceType = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name
                    when {
                        tag.equals("response", ignoreCase = true) -> { /* 新条目 */ }
                        tag.equals("href", ignoreCase = true) -> inHref = true
                        tag.equals("displayname", ignoreCase = true) -> inDisplayName = true
                        tag.equals("getcontentlength", ignoreCase = true) -> inContentLength = true
                        tag.equals("resourcetype", ignoreCase = true) -> inResourceType = true
                        tag.equals("collection", ignoreCase = true) -> if (inResourceType) isCollection = true
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text
                    when {
                        inHref -> currentHref = text.trim()
                        inDisplayName -> currentName = text.trim()
                        inContentLength -> size = text.trim().toLongOrNull() ?: 0L
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name
                    when {
                        tag.equals("href", ignoreCase = true) -> inHref = false
                        tag.equals("displayname", ignoreCase = true) -> inDisplayName = false
                        tag.equals("getcontentlength", ignoreCase = true) -> inContentLength = false
                        tag.equals("resourcetype", ignoreCase = true) -> inResourceType = false
                        tag.equals("response", ignoreCase = true) -> {
                            val href = currentHref
                            if (href != null) {
                                val item = buildItem(href, currentName, size, isCollection, currentPath)
                                if (item != null) result.add(item)
                            }
                            currentHref = null
                            currentName = null
                            size = 0L
                            isCollection = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun buildItem(
        href: String,
        displayName: String?,
        size: Long,
        isCollection: Boolean,
        currentPath: String,
    ): MusicItem? {
        // 1) 提取路径：兼容 绝对URL / 绝对路径 / 相对路径 三种 href
        var p = href.substringBefore('?').trim()
        val schemeIdx = p.indexOf("://")
        if (schemeIdx >= 0) {
            // http://host:port/foo/bar -> foo/bar
            p = p.substring(schemeIdx + 3)
            p = p.substringAfter('/', "")
        }
        // 2) URL 解码
        val decoded = try {
            URLDecoder.decode(p, "UTF-8")
        } catch (e: Exception) {
            p
        }
        // 3) 去掉 basePath 前缀，得到相对 WebDAV 根的路径（避免播放 URL 重复拼接 basePath）
        val basePath = normalize(config.basePath)
        var rel = decoded.trim('/')
        if (basePath.isNotEmpty()) {
            when {
                rel == basePath -> rel = ""
                rel.startsWith("$basePath/") -> rel = rel.removePrefix(basePath).trimStart('/')
            }
        }
        // 4) 跳过自身
        if (normalize(rel) == normalize(currentPath)) return null
        val name = displayName?.takeIf { it.isNotBlank() }
            ?: rel.substringAfterLast('/').takeIf { it.isNotBlank() }
            ?: return null
        android.util.Log.d(TAG, "buildItem href=$href -> rel=$rel name=$name isDir=$isCollection")
        return MusicItem(
            name = name,
            path = rel,
            isDirectory = isCollection,
            size = size,
            modified = 0L,
            isAudio = !isCollection && name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS,
        )
    }

    companion object {
        private const val TAG = "XiaoniuWebDav"

        /** 规范化 WebDAV 路径：去掉首尾斜杠 */
        fun normalize(p: String): String = p.trim().trim('/')

        /** 对路径分段做 URL 编码（中文、空格等） */
        fun encodePath(path: String): String {
            return path.split('/')
                .filter { it.isNotBlank() }
                .joinToString("/") { seg ->
                    java.net.URLEncoder.encode(seg, "UTF-8")
                        .replace("+", "%20")
                }
        }
    }
}
