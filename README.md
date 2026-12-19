# AuraPlay 声影

一款 Apple 质感 Android 本地与网络音视频播放器，支持横屏自适应车机沉浸模式、双账号模式（本地离线 / Google 云端）与 GitHub Releases 在线检查更新。

## 核心特性

- **Apple 风格封面滑动播放页**：支持 3D 景深封面左右滑动切歌、封面动态取色液态背景、同步 LRC 歌词与动态取色实时频谱。
- **在线自动匹配封面与同步歌词**：自动或一键通过 LRCLIB 与 iTunes Search API 匹配同步歌词和高清专辑封面（本地离线缓存）。
- **横屏车机沉浸模式**：横屏自动进入大触控车机驾驶舱界面，适配 1280×480 / 1920×720 / 2560×1080 等多种分辨率。
- **本地与 Google 双模式**：支持免登录本地离线模式与 Google 账号云端同步模式随时自由切换，并内置 Gemini AI 音乐助手。
- **多源播放与插件协议**：支持首次自动扫描 + 手动扫描本地媒体、WebDAV、SMB/NAS 局域网串流，内置开放电台并支持 LX / MoeKoe 声明式清单协议。
- **音频工具箱**：支持视频提取为 MP3、MP3 波形裁剪与手机铃声/通知音/闹钟一键设置。
- **5 套精选主题**：Apple 暗夜液态、Apple 极简纯白、车机曜黑夜驾、黑胶琥珀暖调、极光星云渐变。
- **关于软件与在线更新**：内置软件合规声明、GitHub 仓库绑定与 GitHub Releases 在线版本检查。

## 下载最新 APK 与在线更新

项目开源仓库：[https://github.com/xfkw/AuraPlay](https://github.com/xfkw/AuraPlay)

本仓库已配置 GitHub Actions 自动编译与发布：

1. **GitHub Releases 直接下载（推荐）**：打开 [Releases 页面](https://github.com/xfkw/AuraPlay/releases)，点击最新发布的 **`AuraPlay 最新安装包 (Latest APK)`** 直接下载 `AuraPlay-debug.apk` 安装。
2. **应用内在线检查更新**：应用已默认内置本仓库地址，打开 App 首页「关于软件 · 声明与在线更新」即可一键检测 Releases 更新并跳转浏览器下载最新安装包。
3. **Actions 产物下载**：也可在仓库顶部 **Actions → Build Android APK → Artifacts** 中下载 `AuraPlay-APK`。

## 软件声明与免责条款

- 本软件为个人学习与开源交流项目，免费开源、无广告。
- 本软件仅提供本地及用户自备网络媒体的播放能力，不托管、不存储、不提供任何受版权保护的音视频资源；所有第三方音源及网络媒体内容均由用户自行添加与管理，请尊重版权并遵守当地法律法规。
- 车机沉浸模式仅供安全停放时或由副驾驶操作，行车途中请专注驾驶安全。
