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
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.network.AppUpdateCheckState
import com.example.data.network.AppUpdateChecker
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CinemaViolet
import com.example.ui.theme.LuminousCyan
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AboutAndUpdateSheet(
    githubRepoUrl: String,
    autoCheckUpdates: Boolean,
    updateCheckState: AppUpdateCheckState,
    onSaveGithubRepoUrl: (String) -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var repoInput by remember(githubRepoUrl) { mutableStateOf(githubRepoUrl) }
    val parsedRepo = remember(githubRepoUrl) { AppUpdateChecker.parseGitHubRepo(githubRepoUrl) }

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
                        text = "绑定你的 GitHub 仓库地址后，软件可通过 GitHub Releases 自动检查最新编译的 APK，并一键跳转浏览器下载更新（无需高危安装权限）。",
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
                                    onClick = { copyToClipboard(context, parsedRepo.htmlUrl) },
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
                            Text("保存仓库地址")
                        }
                        Button(
                            onClick = {
                                if (repoInput.trim() != githubRepoUrl.trim() && repoInput.isNotBlank()) {
                                    onSaveGithubRepoUrl(repoInput)
                                }
                                onCheckForUpdates()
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
                                label = { Text("GitHub 仓库主页") },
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
                                "配置仓库地址后，启动应用时静默检测最新 Release",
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
                                    if (rel.publishedAt.isNotBlank()) {
                                        val sizeInfo = if (rel.apkSizeBytes > 0L) {
                                            " · ${formatMegabytes(rel.apkSizeBytes)}"
                                        } else ""
                                        Text(
                                            text = "发布时间：${rel.publishedAt}$sizeInfo",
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
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (!rel.apkDownloadUrl.isNullOrBlank()) {
                                            Button(
                                                onClick = { openUrlInBrowser(context, rel.apkDownloadUrl) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("download_latest_apk_btn")
                                            ) {
                                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("下载最新 APK")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { openUrlInBrowser(context, rel.releaseHtmlUrl) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("open_release_page_btn")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("查看发布页")
                                        }
                                    }
                                }
                            }
                        }

                        is AppUpdateCheckState.UpToDate -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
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
                                        text = updateCheckState.release?.let { rel ->
                                            val buildInfo = rel.remoteVersionCode?.let { " / Build $it" }.orEmpty()
                                            "当前 v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) 已是最新版本（远程最新：${rel.tagName}$buildInfo）"
                                        } ?: "当前仓库暂无已发布的 Release 版本。",
                                        style = MaterialTheme.typography.bodySmall
                                    )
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
                                Text(
                                    text = updateCheckState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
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
                body = "应用支持「本地离线模式」与「Google 登录模式」随时切换：本地模式下不连接云端数据库，所有歌单、进度与封面缓存仅留存在本机；WebDAV / SMB 账号密码与音源密钥均经 Android Keystore 本地加密保存。仅在你主动启用在线歌词/封面匹配（LRCLIB、iTunes 公开接口）、AI 音乐助手、检查更新或 Google 云同步时发起必要网络请求。"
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
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "未找到可用的浏览器应用", Toast.LENGTH_SHORT).show()
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("GitHub Repo", text))
    Toast.makeText(context, "已复制仓库地址", Toast.LENGTH_SHORT).show()
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
