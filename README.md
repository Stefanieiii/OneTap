# OneTap 一键通

[![Android CI](https://github.com/Stefanieiii/OneTap/actions/workflows/ci.yml/badge.svg)](https://github.com/Stefanieiii/OneTap/actions/workflows/ci.yml)

<div align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="120" height="120" alt="OneTap Logo">
  <br>
  <h3>为老年人量身定制的简化版Android桌面应用</h3>
  <p>让科技更贴心，让操作更简单</p>
</div>

## 📱 项目简介

OneTap（一键通）是一款专为老年人设计的Android桌面启动器应用。它简化了智能手机的操作界面，提供大字体、高对比度的显示效果，让老年人能够轻松使用智能手机的基本功能。

> 本项目 fork 自 [huangshihai/OneTap](https://github.com/huangshihai/OneTap)，在原有的桌面、联系人、天气功能之上，新增了**戏曲播放、整点报时、桌面保活与悬浮回家、首次启动引导**等能力。改动全部来自真实使用中遇到的问题——比如抖音会吃掉 Home 键、老人分不清哪个按钮是打电话、短视频会把媒体音量压到听不见。

### ✨ 主要特性

- 🏠 **简化桌面**：替代系统桌面，只留几张大卡片，一屏看全
- 👥 **联系人管理**：大头像显示，一键打微信视频、微信语音、拨打电话
- 🎭 **戏曲播放**：自动扫描手机里的戏曲音视频，大字卡片列表，断点续播
- 🔔 **卡片播报**：点卡片先念出名字再进应用，长按还有一句"这是干什么的"教学语音
- ⏰ **整点报时**：每到整点念一句"现在几点了"，时间段可设，晚上不吵人
- 🌤️ **天气与农历**：实时天气（Open-Meteo，无需 Key）+ 农历日期
- 🏡 **悬浮回家按钮**：抖音等应用吃掉 Home 键时，屏幕边上有个按钮能一键回桌面
- 📱 **常用应用**：快速访问常用APP，支持自定义排序
- 🎨 **主题设置**：蓝色/橙色主题，字体大小与对比度可调
- ♿ **无障碍设计**：大字体、高对比度、简化操作
- 🧭 **首次启动引导**：一次列出"默认桌面/省电白名单/悬浮窗/通知/自启动"五项检查，逐项跳转设置

## 🏗️ 技术架构

### 开发环境
- **开发语言**：Kotlin
- **最小SDK版本**：API 24 (Android 7.0)
- **目标SDK版本**：API 35 (Android 15)
- **编译SDK版本**：API 35

### 核心技术栈
- **UI框架**：Jetpack Compose + Material3
- **架构模式**：MVVM + Repository Pattern
- **依赖注入**：Dagger Hilt
- **数据库**：Room Database
- **数据存储**：DataStore Preferences
- **网络请求**：Retrofit + OkHttp
- **图片加载**：Coil
- **异步处理**：Kotlin Coroutines
- **导航**：Navigation Compose
- **音视频播放**：Media3 ExoPlayer（本地戏曲）
- **权限请求**：XXPermissions
- **拖拽排序**：Reorderable
- **农历计算**：lunar

### 项目结构
```
app/src/main/java/tech/huangsh/onetap/
├── data/                    # 数据层
│   ├── local/              # Room 数据库与 DAO
│   ├── model/              # 数据模型（联系人/应用/戏曲/设置/天气）
│   ├── remote/             # 网络 API（Open-Meteo 天气）
│   └── repository/         # 数据仓库
├── di/                     # Hilt 依赖注入模块
├── service/                # 系统服务（保活、整点报时、悬浮回家、无障碍、开机广播）
├── ui/                     # UI层
│   ├── activity/           # Activity
│   ├── screens/            # Compose 屏幕（home/contact/opera/settings/setup/components）
│   ├── theme/              # 主题配置
│   └── widget/             # 自定义 View
├── utils/                  # 工具类
└── viewmodel/              # ViewModel
```

## 🚀 功能模块

### 1. 主界面 (HomeScreen)
- 顶部显示时间、日期、星期、农历与实时天气，点喇叭可语音播报
- 六张大卡片，一屏内点到即用：
  - **抖音**：点一下直达推荐流
  - **打视频电话**：微信视频联系人列表
  - **打电话**：常用号码直拨
  - **微信**：进微信
  - **联系人管理**：家属维护联系人
  - **看戏**：进入本地戏曲列表
- 下方「其他常用 App」小格子，可自由增删排序

### 2. 联系人管理
- 添加/编辑/删除联系人，支持拍照或选图设头像
- 从系统通讯录批量导入
- 拖拽排序、置顶常用联系人
- 每个联系人可单独开关「电话 / 微信语音 / 微信视频」三种拨打方式

### 3. 应用管理
- 扫描已安装应用，按社交/工具/娱乐/生活分类筛选
- 自定义哪些应用出现在主页，支持搜索与拖拽排序
- 小米手机额外引导开启「获取应用列表」权限

### 4. 戏曲播放（本项目新增）
- **目录约定**：放在手机存储的 `OneTap/戏曲/` 即可；也支持 `Movies/OneTap/` 和外置 SD 卡同名目录
- **关键词兜底**：文件散落在别处也能识别——文件名含「豫剧、京剧、越剧、黄梅、评剧、昆曲、秦腔、梆子、川剧、粤剧」等会自动收进列表
- 直接遍历文件系统而非 MediaStore，刚拷进去的文件不用等系统索引
- 支持 mp4/mkv/avi/mov/wmv/flv/ts/webm/3gp 视频与 mp3/m4a/aac/wav/flac/ogg/wma/ape 音频
- 大字卡片列表 + 封面缩略图，**记住上次看到哪儿**，下次接着放

### 5. 语音与播报（本项目新增）
- **点卡片先念名字**：点下去先播「抖音，看视频」，约 1.2 秒后再进入，让老人确认点对了
- **长按教学语音**：长按卡片会解释"这是什么、怎么用"，不用人在旁边教
- **整点报时**：默认 6:00–21:00 每小时播报一次，起止时间可调，避免夜间打扰
- **定点播报**：到点自动播报时间与天气
- 播报前自动把媒体音量抬到可听范围（抖音等会把音量压到 2/15）

### 6. 桌面保活与「回家」（本项目新增）
- **前台常驻保活**：减少每次按 Home 都要冷启动的等待
- **悬浮回家按钮**：抖音会吃掉 Home 键，屏幕边缘的悬浮按钮可一键回桌面
- **开屏就回桌面**：老人习惯关屏再开，开启后无论停在哪个页面，亮屏即回桌面
- **打完电话自动回桌面**：依赖无障碍服务，默认关闭，家属按需开启
- **开机自启**：重启后自动恢复桌面与定时播报

### 7. 设置功能
- 语音设置（语音反馈开关、语速、音量、试听）
- 显示设置（字体大小 小/中/大、标准/高对比度）
- 主题设置（蓝色/橙色主题）
- 卡片播报（是否点卡片时说话）
- 整点报时（开关 + 起始/结束小时）
- 打完电话自动回桌面、开屏就回桌面
- 桌面启动器设置（查看/设置默认桌面、退出启动器模式）
- 重新检查手机设置（随时重进首次引导页）
- 高级设置（开机自启动、退出到系统桌面）

### 8. 首次启动引导（本项目新增）
启动后自动体检，把容易漏配、又不会报错的项一次列清，点一下直接跳到对应设置页：

| 检查项 | 漏了会怎样 |
|---|---|
| 设为默认桌面 | 按 Home 回到系统桌面，以为 App 没了 |
| 省电策略无限制 | 锁屏后进程被杀，报时不响 |
| 悬浮窗权限 | 抖音里的「回家」按钮出不来 |
| 通知权限 | 保活服务的前台通知不显示，易被回收 |
| 自启动权限 | 重启手机后桌面不自动恢复 |

### 9. 微信集成
- 微信视频通话、微信语音通话一键直达
- 基于无障碍服务定位微信控件，需在系统设置中开启对应服务

## 📋 权限说明

| 权限 | 用途 | 是否必须 |
|---|---|---|
| 电话 | 直接拨号 | 用到才申请 |
| 联系人 | 读取/管理联系人、批量导入 | 用到才申请 |
| 相机 | 拍摄联系人头像 | 可选 |
| 存储 | 读取头像图片、扫描戏曲文件 | 用到才申请 |
| 位置 | 获取天气（仅用于天气接口） | 可选 |
| 网络 | 天气数据、语音组件下载 | 必须 |
| 悬浮窗 | 显示「回家」悬浮按钮 | 建议开启 |
| 无障碍服务 | 微信一键拨打、通话结束回桌面 | 按需开启 |
| 通知 | 前台保活服务与报时通知 | 建议开启 |
| 精确闹钟 | 整点报时准点触发（Android 12+） | 建议开启 |
| 应用列表 | 扫描已安装应用供选择 | 必须 |
| 修改音频设置 | 播报前自动提高媒体音量 | 必须 |
| 忽略电池优化 | 防止桌面进程被系统杀死 | 建议开启 |
| 开机启动 | 重启后自动恢复 | 建议开启 |

> 所有数据（联系人、戏曲索引、设置）均保存在本机，不上传服务器；天气请求只发送经纬度。

## 🛠️ 开发设置

### 环境要求

| 项目 | 要求 | 说明 |
|---|---|---|
| JDK | **21** | AGP 8.10 在 JDK 25 上无法构建，别用高版本 |
| Android SDK | API 35 | compileSdk / targetSdk 均为 35 |
| Android Studio | 2024.2.1 或更高 | 也可以纯命令行构建 |
| Gradle | 8.11.1 | 用仓库自带的 `gradlew`，无需单独安装 |
| 手机系统 | Android 7.0（API 24）及以上 | 低于此版本无法安装 |

> **JDK 路径没有写进仓库**（`gradle.properties` 中不含 `org.gradle.java.home`），因为每台机器路径不同。
> 如果你的默认 JDK 不是 21，任选一种方式指定：
> - **Android Studio**：`Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK`，选 JDK 21
> - **命令行**：在用户级 `~/.gradle/gradle.properties` 中加一行 `org.gradle.java.home=/你的/jdk-21/路径`

### 构建项目

1. 克隆并进入目录
```bash
git clone https://github.com/Stefanieiii/OneTap.git
cd OneTap
```

2. 准备 `local.properties`（**该文件不入库**，里面是本机的 SDK 路径）
   - 用 Android Studio 打开项目，会**自动生成**
   - 纯命令行构建则手动创建，内容一行即可：
```properties
sdk.dir=C:/Users/你的用户名/AppData/Local/Android/Sdk
```

3. 编译 Debug 包
```bash
# Windows
gradlew.bat assembleDebug
# macOS / Linux
./gradlew assembleDebug
```
产物路径：`app/build/outputs/apk/debug/app-debug.apk`

4. 装到已连接并开启 USB 调试的手机
```bash
gradlew.bat installDebug
```

> 仓库的依赖源优先走阿里云镜像（见 `settings.gradle.kts`），国内直连即可。
> 如果所在网络访问 Google Maven 更顺畅，可把 `google()`、`mavenCentral()` 提到 `maven { }` 之前。

### 主要依赖版本
- AGP: 8.10.0
- Kotlin: 2.0.21
- Compose BOM: 2024.09.00
- Hilt: 2.56.2
- Room: 2.6.1
- Retrofit: 2.9.0
- Navigation: 2.7.5
- Media3 ExoPlayer: 1.4.1（本地戏曲音视频播放）

## 📦 下载与安装

### 方式一：直接下载 APK（推荐给家属）
1. 下载 [OneTap-v1.0.apk](https://github.com/Stefanieiii/OneTap/releases/download/v1.0/OneTap-v1.0.apk)（或到 [Releases](https://github.com/Stefanieiii/OneTap/releases) 页面选最新版本）
2. 传到手机（微信/QQ/数据线均可），点击安装
3. 首次安装需在系统弹窗里允许「安装未知来源应用」

### 方式二：自己编译
见上方 [构建项目](#构建项目)，产物在 `app/build/outputs/apk/debug/app-debug.apk`。

> `assembleRelease` 产出的是**未签名包，无法直接安装**。本仓库没有、也不应该包含签名证书；
> 要正式发布，请自行生成 keystore 并在 `app/build.gradle.kts` 里配置 `signingConfigs`。

### 首次使用（建议家属陪着设置一遍）

1. **授予基础权限** — 首次启动会依次请求电话、联系人、相机、位置等权限，按需允许
2. **跟着引导页走** — 应用会自动体检五项配置（默认桌面、省电白名单、悬浮窗、通知、自启动），点「去设置」逐项开启
3. **设为默认桌面** — 按 Home 键 → 选择「一键通」→「始终」；
   或 系统设置 → 应用 → 默认应用 → 桌面应用
4. **开启无障碍服务** — 微信一键视频/语音、通话结束自动回桌面都依赖它：
   系统设置 → 无障碍 → 已安装的服务 → 打开「打完电话自动回桌面」和微信自动化服务
5. **放戏曲文件** — 把音视频拷到手机存储的 `OneTap/戏曲/` 目录即可
6. **维护联系人与常用应用** — 进设置添加家人头像和号码，把抖音、微信等放进主页

## ❓ 常见问题

| 现象 | 原因与处理 |
|---|---|
| 编译报 `Unsupported class file major version` | JDK 版本太高，换成 JDK 21 |
| 报 `SDK location not found` | 缺 `local.properties`，按构建第 2 步生成 |
| 依赖下载卡住或失败 | 检查网络；或临时开代理后重试 |
| 装完按 Home 还是原桌面 | 没设默认桌面，见首次使用第 3 步 |
| 早上的报时不响 | 省电策略限制了后台，加入电池优化白名单 |
| 抖音里出不来「回家」按钮 | 悬浮窗权限没开 |
| 点微信视频没反应 | 无障碍服务没开，或微信版本控件有变化 |
| 报时/播报没声音 | 检查媒体音量与静音状态；本应用会尝试自动抬高媒体音量 |
| 戏曲列表是空的 | 确认文件放在 `OneTap/戏曲/`，且扩展名受支持 |

## 🤝 贡献指南

欢迎为OneTap项目贡献代码！

### 贡献流程
1. Fork本项目
2. 创建特性分支 (`git checkout -b feature/AmazingFeature`)
3. 提交更改 (`git commit -m 'Add some AmazingFeature'`)
4. 推送到分支 (`git push origin feature/AmazingFeature`)
5. 创建Pull Request

### 上游同步
本仓库 fork 自 `huangshihai/OneTap`，已把原仓库配置为 `upstream`：

```bash
git fetch upstream
git merge upstream/master
```

### 发布新版本

维护者自己发版时的固定流程：

1. 改 `app/build.gradle.kts`：`versionCode` 递增（每次必加 1）、`versionName` 改为新版本号
2. 在 [CHANGELOG.md](CHANGELOG.md) 顶部加一节，写明新增/修复
3. 提交并打 tag（tag 名与 `versionName` 一致，例如 `v1.1`）
```bash
git tag v1.1
git push origin master --tags
```
4. 构建并挂到 Release
```bash
gradlew.bat assembleDebug
gh release create v1.1 "app/build/outputs/apk/debug/app-debug.apk#OneTap-v1.1.apk" `
  --repo Stefanieiii/OneTap --title "OneTap 一键通 v1.1" --notes "见 CHANGELOG"
```
5. 更新 README「下载与安装」里的直链

### 代码规范
- 遵循Kotlin编码规范
- 使用有意义的变量和函数命名
- 添加适当的注释
- 界面文案统一放 `res/values/strings.xml`，不要在 Compose 里硬编码中文
- 缩进/换行等格式约定见 `.editorconfig`
- 提交前确保 `gradlew build` 通过（CI 也会跑）

## 📄 开源协议

本项目采用 [MIT License](LICENSE) 开源协议。

## 🙏 致谢

- [huangshihai/OneTap](https://github.com/huangshihai/OneTap) —— 本项目的基础
- [wechat_video_call](https://github.com/davidche1116/wechat_video_call)
- [微信控件混淆导致节点无法识别解决方案](https://zhuanlan.zhihu.com/p/1898312642701026938)
- [Open-Meteo](https://open-meteo.com/) —— 免费天气接口

---

<div align="center">
  <p>让科技更有温度，让每一次触碰都充满关怀 ❤️</p>
</div>
