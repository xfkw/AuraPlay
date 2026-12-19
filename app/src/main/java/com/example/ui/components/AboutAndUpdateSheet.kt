package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.network.AppUpdateCheckState
import com.example.data.network.AppUpdateChecker
import com.example.data.network.GitHubReleaseInfo
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CinemaViolet
import com.example.ui.theme.LuminousCyan
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AboutAndUpdateSheet(
    githubRepoUrl: String,
    autoCheckUpdates: Boolean,
    useGithubMirror: Boolean,
    hasGithubToken: Boolean,
    updateCheckState: AppUpdateCheckState,
    onSaveGithubRepoUrl: (String) -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onToggleUseGithubMirror: (Boolean) -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onCheckForUpdates: (repoUrlOverride: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var repoInput by remember(githubRepoUrl) { mutableStateOf(githubRepoUrl) }
    var showTokenEditor by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf("") }
    val parsedRepo = remember(repoInput, githubRepoUrl) {
        AppUpdateChecker.parseGitHubRepo(repoInput.ifBlank { githubRepoUrl })
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("about_and_update_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Brand & Version Header Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                        CinemaViolet.copy(alpha = 0.28f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "版本 v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelLarge,
                            color = LuminousCyan
                        )
                        Text(
                            text = "本地与网络沉浸音视频播放器 · 支持车机模式与双账号模式",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 2. GitHub Repository & Online Update Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = LuminousCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "开源仓库与在线更新",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = "通过 GitHub Releases（含无频率限制备用通道与国内镜像加速）检测最新版本，并跳转浏览器下载 APK 直接覆盖安装（无需高危安装权限）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        singleLine = true,
                        label = { Text("GitHub 仓库地址") },
                        placeholder = { Text("https://github.com/xfkw/AuraPlay") },
                        trailingIcon = {
                            if (parsedRepo != null) {
                                IconButton(
                                    onClick = { copyToClipboard(context, parsedRepo.htmlUrl, "已复制仓库地址") },
                                    modifier = Modifier.testTag("copy_repo_url_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "复制仓库地址"
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_url_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onSaveGithubRepoUrl(repoInput) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_repo_url_btn")
                        ) {
                            Text("保存地址")
                        }
                        Button(
                            onClick = {
                                val overrideUrl = repoInput.trim().takeIf {
                                    it.isNotBlank() && it != githubRepoUrl.trim()
                                }
                                onCheckForUpdates(overrideUrl)
                            },
                            enabled = updateCheckState !is AppUpdateCheckState.Checking,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("check_update_now_btn")
                        ) {
                            if (updateCheckState is AppUpdateCheckState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("检查中…")
                            } else {
                                Icon(Icons.Rounded.NewReleases, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("检查更新")
                            }
                        }
                    }

                    // Quick links row when repository is configured
                    if (parsedRepo != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AssistChip(
                                onClick = { openUrlInBrowser(context, parsedRepo.htmlUrl) },
                                label = { Text("GitHub 主页") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("open_repo_home_chip")
                            )
                            AssistChip(
                                onClick = { openUrlInBrowser(context, parsedRepo.releasesPageUrl) },
                                label = { Text("Releases 安装包") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("open_repo_releases_chip")
                            )
                            AssistChip(
                                onClick = { openUrlInBrowser(context, parsedRepo.issuesPageUrl) },
                                label = { Text("反馈问题") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("open_repo_issues_chip")
                            )
                            AssistChip(
                                onClick = { showTokenEditor = !showTokenEditor },
                                label = { Text(if (hasGithubToken) "私有 Token（已配置）" else "私有仓库 Token") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("toggle_github_token_chip")
                            )
                        }
                    }

                    // Optional encrypted private-repo token editor
                    if (showTokenEditor || (updateCheckState is AppUpdateCheckState.Error && updateCheckState.message.contains("404"))) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "私有仓库访问 Token（公开仓库无需填写）",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "如果仓库为 Private，请将仓库设为 Public，或在此填入仅具 Contents: Read 权限的 GitHub Token（本地 Keystore 加密保存）。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = tokenInput,
                                    onValueChange = { tokenInput = it },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    label = { Text(if (hasGithubToken) "输入新 Token 替换（留空点击保存可清除）" else "ghp_... 或 github_pat_...") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("github_token_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            onSaveGithubToken(tokenInput)
                                            tokenInput = ""
                                            showTokenEditor = false
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("save_github_token_btn")
                                    ) {
                                        Text(if (tokenInput.isBlank() && hasGithubToken) "清除 Token" else "加密保存 Token")
                                    }
                                    if (showTokenEditor) {
                                        OutlinedButton(
                                            onClick = { showTokenEditor = false },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("收起")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("启动时自动检查更新", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "发现新版本时在首页顶部弹出提示横幅",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoCheckUpdates,
                            onCheckedChange = onToggleAutoCheckUpdates,
                            modifier = Modifier.testTag("auto_check_updates_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("国内加速线路（GitHub 镜像）", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "直连超时时自动切换备用通道，并提供镜像加速下载 APK",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useGithubMirror,
                            onCheckedChange = onToggleUseGithubMirror,
                            modifier = Modifier.testTag("use_github_mirror_switch")
                        )
                    }

                    // Live Update Result Banner
                    when (updateCheckState) {
                        AppUpdateCheckState.Idle -> Unit
                        AppUpdateCheckState.Checking -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text(
                                        "正在连接 GitHub Releases 获取最新版本信息…",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        is AppUpdateCheckState.Available -> {
                            val rel = updateCheckState.release
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = LuminousCyan.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val remoteBuildSuffix = rel.remoteVersionCode?.let { " (Build $it)" }.orEmpty()
                                    Text(
                                        text = if (rel.isRollingLatestTag) {
                                            "发现最新持续构建安装包：${rel.releaseName}"
                                        } else {
                                            "发现新版本：${rel.tagName}$remoteBuildSuffix（当前 v${BuildConfig.VERSION_NAME}）"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = LuminousCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (rel.publishedAt.isNotBlank() || rel.apkSizeBytes > 0L) {
                                        val parts = buildList {
                                            if (rel.publishedAt.isNotBlank()) add("发布时间：${rel.publishedAt}")
                                            if (rel.apkSizeBytes > 0L) add("体积：${formatMegabytes(rel.apkSizeBytes)}")
                                            if (rel.resolvedViaFallback) add("备用通道")
                                        }
                                        Text(
                                            text = parts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = rel.changelog,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!rel.apkDownloadUrl.isNullOrBlank()) {
                                        val primaryUrl = if (useGithubMirror) {
                                            AppUpdateChecker.buildMirrorDownloadUrl(rel.apkDownloadUrl)
                                        } else {
                                            rel.apkDownloadUrl
                                        }
                                        Button(
                                            onClick = { openUrlInBrowser(context, primaryUrl) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("download_latest_apk_btn")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (useGithubMirror) "镜像加速下载最新 APK" else "下载最新 APK")
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val altUrl = if (useGithubMirror) {
                                                        rel.apkDownloadUrl
                                                    } else {
                                                        AppUpdateChecker.buildMirrorDownloadUrl(rel.apkDownloadUrl)
                                                    }
                                                    openUrlInBrowser(context, altUrl)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("download_latest_apk_alt_btn")
                                            ) {
                                                Text(if (useGithubMirror) "GitHub 直连" else "镜像加速")
                                            }
                                            OutlinedButton(
                                                onClick = { openUrlInBrowser(context, rel.releaseHtmlUrl) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("open_release_page_btn")
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("发布页")
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = { openUrlInBrowser(context, rel.releaseHtmlUrl) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("open_release_page_btn")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("打开发布页下载")
                                        }
                                    }
                                }
                            }
                        }

                        is AppUpdateCheckState.UpToDate -> {
                            val rel = updateCheckState.release
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = LuminousCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = rel?.let {
                                                val buildInfo = it.remoteVersionCode?.let { b -> " / Build $b" }.orEmpty()
                                                "当前 v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) 已是最新版本（远程最新：${it.tagName}$buildInfo）"
                                            } ?: "当前仓库暂无已发布的 Release 版本。",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    if (rel?.apkDownloadUrl != null) {
                                        val dlUrl = if (useGithubMirror) {
                                            AppUpdateChecker.buildMirrorDownloadUrl(rel.apkDownloadUrl)
                                        } else {
                                            rel.apkDownloadUrl
                                        }
                                        OutlinedButton(
                                            onClick = { openUrlInBrowser(context, dlUrl) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("redownload_current_apk_btn")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("仍要下载 ${rel.apkFileName ?: "当前版本 APK"}")
                                        }
                                    }
                                }
                            }
                        }

                        is AppUpdateCheckState.Error -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = updateCheckState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    if (parsedRepo != null) {
                                        OutlinedButton(
                                            onClick = { openUrlInBrowser(context, parsedRepo.releasesPageUrl) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("error_open_releases_btn")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("直接在浏览器打开 Releases 页面")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Software Statements & Compliance Disclaimers
            Text(
                text = "软件声明与免责条款",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            StatementCard(
                icon = Icons.Rounded.Info,
                tint = LuminousCyan,
                title = "开源与非商业使用声明",
                body = "AuraPlay 声影为个人开发与开源交流项目，软件免费使用、无内置商业广告、无强制订阅付费。欢迎在 GitHub 仓库提交改进建议或参与源码共建。"
            )

            StatementCard(
                icon = Icons.Rounded.Gavel,
                tint = CinemaAmber,
                title = "版权与第三方音源免责声明",
                body = "本软件仅作为本地媒体与网络流媒体播放工具，不托管、不存储、不分发任何受版权保护的音视频内容。所有本地目录、WebDAV / SMB 私有服务器、第三方自定义音源及 LX / MoeKoe 协议清单均由用户自行添加与管理，请严格遵守所在地区版权与网络安全法律法规。"
            )

            StatementCard(
                icon = Icons.Rounded.Security,
                tint = CinemaViolet,
                title = "隐私保护与双模式数据安全声明",
                body = "应用支持「本地离线模式」与「Google 登录模式」随时切换：本地模式下不连接云端数据库，所有歌单、进度与封面缓存仅留存在本机；WebDAV / SMB 账号密码、私有仓库 Token 与音源密钥均经 Android Keystore 本地加密保存。仅在你主动启用在线歌词/封面匹配（LRCLIB、iTunes 公开接口）、AI 音乐助手、检查更新或 Google 云同步时发起必要网络请求。"
            )

            StatementCard(
                icon = Icons.Rounded.DirectionsCar,
                tint = MaterialTheme.colorScheme.primary,
                title = "横屏车机模式行车安全提示",
                body = "车机沉浸模式专为车载横屏视觉与大按钮触控优化。为了您与他人的出行安全，请务必在车辆安全停靠后再进行文件导入、音源配置或歌词编辑等操作，切勿在行驶途中分心操作屏幕。"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 4. Open-Source Stack & Credits
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "开源技术与开放服务致谢",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "AndroidX Media3",
                        "Jetpack Compose M3",
                        "Room DB",
                        "SMBJ / OkHttp",
                        "Coil",
                        "LRCLIB",
                        "iTunes Search API",
                        "Firebase & Gemini AI"
                    ).forEach { tech ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = tech,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "包名：${BuildConfig.APPLICATION_ID} · 遵循最小权限原则构建",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    release: GitHubReleaseInfo,
    useGithubMirror: Boolean,
    onOpenDetails: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val remoteBuildSuffix = release.remoteVersionCode?.let { " (Build $it)" }.orEmpty()
    val downloadUrl = release.apkDownloadUrl?.let { raw ->
        if (useGithubMirror) AppUpdateChecker.buildMirrorDownloadUrl(raw) else raw
    } ?: release.releaseHtmlUrl

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = LuminousCyan
            )
        },
        title = {
            Text(
                text = "发现新版本 ${release.tagName}$remoteBuildSuffix",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val sizeLabel = if (release.apkSizeBytes > 0L) {
                    " · ${formatMegabytes(release.apkSizeBytes)}"
                } else ""
                Text(
                    text = "当前版本：v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})$sizeLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = LuminousCyan
                )
                Text(
                    text = release.changelog,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "点击「立即下载」将跳转浏览器下载 APK，完成后直接点击即可覆盖安装并保留全部数据。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    openUrlInBrowser(context, downloadUrl)
                    onDismiss()
                },
                modifier = Modifier.testTag("dialog_download_update_btn")
            ) {
                Text(if (useGithubMirror) "镜像加速下载" else "立即下载")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    onDismiss()
                    onOpenDetails()
                }) {
                    Text("详情")
                }
                TextButton(onClick = onDismiss) {
                    Text("稍后")
                }
            }
        }
    )
}

@Composable
private fun StatementCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun openUrlInBrowser(context: Context, url: String) {
    val uri = Uri.parse(url)
    val directIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(directIntent)
    }.onFailure {
        runCatching {
            val chooser = Intent.createChooser(directIntent, "选择浏览器下载更新").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            copyToClipboard(context, url, "无法拉起浏览器，已复制下载链接到剪贴板")
        }
    }
}

private fun copyToClipboard(context: Context, text: String, toastMessage: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("AuraPlay Link", text))
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
