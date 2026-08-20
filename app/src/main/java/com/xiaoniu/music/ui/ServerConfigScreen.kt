package com.xiaoniu.music.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.xiaoniu.music.ui.viewmodel.AppViewModel
import com.xiaoniu.music.ui.viewmodel.ServerFormState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerConfigScreen(viewModel: AppViewModel) {
    val form by viewModel.form.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NAS 连接设置") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        content = { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text(
                    "连接飞牛 NAS 的 WebDAV 服务",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "请在飞牛 NAS 的「系统设置 → 服务 → WebDAV」中开启服务，并确保手机与 NAS 在同一网络（或 NAS 具备公网 IPv6）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(24.dp))

                // 协议
                Text("协议", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Row {
                    FilterChip(
                        selected = form.scheme == "http",
                        onClick = { viewModel.updateForm { it.copy(scheme = "http") } },
                        label = { Text("http") },
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterChip(
                        selected = form.scheme == "https",
                        onClick = { viewModel.updateForm { it.copy(scheme = "https") } },
                        label = { Text("https") },
                    )
                }
                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = form.host,
                    onValueChange = { v -> viewModel.updateForm { it.copy(host = v) } },
                    label = { Text("服务器地址") },
                    placeholder = { Text("NAS 的 IP 或域名，IPv6 如 240e:xxxx::1") },
                    supportingText = {
                        Text("IPv6 地址直接填写，无需加方括号；也可填域名如 nas.example.com")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))

                Row {
                    OutlinedTextField(
                        value = form.port,
                        onValueChange = { v ->
                            if (v.length <= 5 && v.all { it.isDigit() }) {
                                viewModel.updateForm { it.copy(port = v) }
                            }
                        },
                        label = { Text("端口") },
                        placeholder = { Text("5005") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = form.basePath,
                        onValueChange = { v -> viewModel.updateForm { it.copy(basePath = v) } },
                        label = { Text("WebDAV 路径") },
                        placeholder = { Text("/dav") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = form.username,
                    onValueChange = { v -> viewModel.updateForm { it.copy(username = v) } },
                    label = { Text("用户名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = form.password,
                    onValueChange = { v -> viewModel.updateForm { it.copy(password = v) } },
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(24.dp))

                Button(
                    onClick = viewModel::testConnection,
                    enabled = !form.testing && form.host.isNotBlank() && form.username.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (form.testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.width(18.dp).height(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("测试中…")
                    } else {
                        Text("测试连接")
                    }
                }

                form.testResult?.let { result ->
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (result == "连接成功") Icons.Filled.Check else Icons.Filled.Info,
                            contentDescription = null,
                            tint = if (result == "连接成功") MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            result,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (result == "连接成功") MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = viewModel::saveServer,
                    enabled = form.host.isNotBlank() && form.username.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (form.saved) "已保存" else "保存并应用")
                }

                Spacer(Modifier.height(8.dp))

                TextButton(onClick = { viewModel.loadFolder("") }) {
                    Text("保存后返回文件浏览", color = MaterialTheme.colorScheme.primary)
                }
            }
        },
    )
}
