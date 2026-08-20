package com.xiaoniu.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.xiaoniu.music.playback.PlaybackService
import com.xiaoniu.music.ui.FileBrowserScreen
import com.xiaoniu.music.ui.PlayerScreen
import com.xiaoniu.music.ui.ServerConfigScreen
import com.xiaoniu.music.ui.theme.XiaoNiuMusicTheme
import com.xiaoniu.music.ui.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 启动播放服务：前台服务必须用 startForegroundService 启动，
        // 服务内部会及时调用 startForeground，避免 5 秒超时崩溃
        ContextCompat.startForegroundService(this, Intent(this, PlaybackService::class.java))

        // Android 13+ 通知权限
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }

        setContent {
            XiaoNiuMusicTheme {
                App(viewModel)
            }
        }
    }
}

@Composable
private fun App(viewModel: AppViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val context = LocalContext.current

    Scaffold(
        bottomBar = {
            if (currentRoute != "player") {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == "browser",
                        onClick = {
                            navController.navigate("browser") {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        label = { Text("文件") },
                    )
                    NavigationBarItem(
                        selected = currentRoute == "player",
                        onClick = { navController.navigate("player") },
                        icon = { Icon(Icons.Filled.MusicNote, contentDescription = null) },
                        label = { Text("播放") },
                    )
                    NavigationBarItem(
                        selected = currentRoute == "settings",
                        onClick = {
                            navController.navigate("settings") {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text("设置") },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "browser",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            composable("browser") {
                FileBrowserScreen(
                    viewModel = viewModel,
                    onOpenPlayer = { navController.navigate("player") },
                )
            }
            composable("player") {
                PlayerScreen(onBack = { navController.popBackStack() })
            }
            composable("settings") {
                ServerConfigScreen(viewModel = viewModel)
            }
        }
    }
}
