# 小牛音乐 (XiaoNiu Music)

一个用于播放飞牛 NAS（fnOS）上音乐的 Android 原生 App（Kotlin + Jetpack Compose）。

通过 **WebDAV 协议**连接飞牛 NAS，浏览音乐目录并**流式播放**（不下载到手机），支持 IPv6 地址直连，支持后台播放与通知栏控制。

## 功能特性

- **WebDAV 连接**：账号密码认证，自动规范化 IPv6 地址（无需手动加方括号）
- **目录浏览**：面包屑导航、返回上级、文件夹/音频文件图标区分
- **流式播放**：基于 Media3 (ExoPlayer)，支持 mp3 / flac / wav / ogg / m4a / aac / opus / ape / wma 等格式
- **播放控制**：播放队列、上一首/下一首、进度拖拽、全部播放
- **后台播放**：MediaSessionService + 通知栏控制（播放/暂停/切歌）
- **深色模式**：跟随系统，Android 12+ 使用动态取色
- **配置持久化**：服务器配置保存在本地 DataStore，重启不丢失

## 在飞牛 NAS 上开启 WebDAV

1. 打开飞牛 fnOS 管理界面
2. 进入「**系统设置 → 服务 → WebDAV**」
3. 打开 WebDAV 开关，记下端口（默认 `5005`，HTTPS 为 `5006`）
4. WebDAV 根路径一般为 `/dav`（可在 App 设置中修改）
5. 使用你的飞牛账号/密码，或在「应用权限」中给账号授权 WebDAV 访问

> IPv6 访问：手机和 NAS 需在可互通 IPv6 的网络（同一局域网、或 NAS 有公网 IPv6）。App 中直接填写 IPv6 地址即可，例如 `240e:390:xxxx:xxxx::1`。

## 构建（Android Studio）

1. 用 **Android Studio**（建议 Ladybug 或更新版本）打开本目录
2. 若提示缺少 `gradle-wrapper.jar`（本仓库未附带二进制文件），任选其一：
   - 新建一个空项目，把 `gradle/wrapper/gradle-wrapper.jar` 复制到本项目 `gradle/wrapper/` 下
   - 或在项目终端执行 `gradle wrapper --gradle-version 8.9`（需已安装 Gradle）
3. 等待 Gradle 同步完成（会自动下载依赖，需要网络）
4. 点击 **Run ▶** 安装到手机

### 环境要求

- Android Studio Ladybug 或更高（内置 JDK 17）
- minSdk 26（Android 8.0），targetSdk 34
- Gradle 8.9 + AGP 8.5.2 + Kotlin 2.0.20

## 使用说明

1. 打开 App 进入「设置」页
2. 填写：
   - **协议**：http / https（与 NAS 端开启的保持一致）
   - **服务器地址**：NAS 的 IPv6 地址或域名（如 `240e:390::1` 或 `nas.example.com`）
   - **端口**：如 `5005`
   - **WebDAV 路径**：如 `/dav`
   - **用户名 / 密码**：飞牛账号
3. 点「测试连接」，出现「连接成功」后点「保存并应用」
4. 回到「文件」页浏览 NAS 音乐目录，点击歌曲即可播放

## 项目结构

```
app/src/main/java/com/xiaoniu/music/
├── MainActivity.kt            # 入口 + 底部导航 + 通知权限
├── MusicApp.kt                # Application
├── data/
│   ├── ServerConfig.kt        # 配置模型 + DataStore 持久化 + IPv6 规范化
│   ├── WebDavClient.kt        # PROPFIND 目录枚举 / 连接测试 / XML 解析
│   ├── MusicItem.kt           # 目录条目模型 + 音频扩展名表
│   └── MusicRepository.kt     # 仓库：浏览 + 构造带认证的媒体源
├── playback/
│   ├── PlaybackService.kt     # MediaSessionService（后台播放）
│   └── PlayerController.kt    # ExoPlayer 单例 + 状态 StateFlow
└── ui/
    ├── FileBrowserScreen.kt   # 文件浏览 + 迷你播放条
    ├── PlayerScreen.kt        # 全屏播放页
    ├── ServerConfigScreen.kt  # NAS 连接设置
    ├── viewmodel/AppViewModel.kt
    └── theme/Theme.kt         # Material3 主题（动态取色）
```

## 常见问题

| 问题 | 原因 / 解决 |
| --- | --- |
| 测试连接失败 | 检查 NAS 是否开启 WebDAV、端口是否正确、手机与 NAS 网络是否互通（IPv6） |
| 认证失败 | 用户名/密码错误，或在 fnOS 中未给账号 WebDAV 权限 |
| 播放无声音/卡顿 | 网络带宽不足；FLAC 高清文件建议局域网或高速 IPv6 环境 |
| 无法访问公网 IPv6 | 确认运营商分配了公网 IPv6、NAS 防火墙放行对应端口 |
