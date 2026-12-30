# OneTap 一键通

<div align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="120" height="120" alt="OneTap Logo">
  <br>
  <h3>为老年人量身定制的简化版Android桌面应用</h3>
  <p>让科技更贴心，让操作更简单</p>
</div>

## 📱 项目简介

OneTap（一键通）是一款专为老年人设计的Android桌面启动器应用。它简化了智能手机的操作界面，提供大字体、高对比度的显示效果，让老年人能够轻松使用智能手机的基本功能。

> 本项目 fork 自 [huangshihai/OneTap](https://github.com/huangshihai/OneTap)，在原有的桌面、联系人、天气功能之上，新增了戏曲播放、整点报时、前台保活、悬浮回家按钮、首次使用引导等能力。

### ✨ 主要特性

- 🏠 **简化桌面**：替代系统桌面，提供简洁明了的主界面
- 👥 **联系人管理**：大头像显示，一键打微信视频、微信语音、拨打电话
- 📱 **常用应用**：快速访问常用APP，支持自定义排序
- 🎭 **戏曲播放**：自动扫描手机里的戏曲音视频，大字卡片列表，支持断点续播
- ⏰ **整点报时**：每到整点语音播报时间与天气，帮老人建立时间感
- 🌤️ **天气显示**：实时显示当前天气和农历日期
- 🔊 **语音辅助**：支持语音反馈，帮助视力不佳的用户
- 🎨 **主题设置**：支持蓝色/橙色主题，高对比度模式
- ♿ **无障碍设计**：大字体、高对比度、简化操作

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
- 显示当前时间、日期、星期
- 显示农历日期
- 实时天气信息
- 联系人快速拨号网格
- 常用应用快速启动

### 2. 联系人管理
- 添加/编辑/删除联系人
- 支持头像设置
- 拖拽排序功能
- 从系统通讯录导入
- 支持电话、微信语音、微信视频通话

### 3. 应用管理
- 扫描已安装应用
- 自定义常用应用列表
- 应用分类显示
- 拖拽排序

### 4. 设置功能
- 语音设置（语音反馈、语速、音量）
- 显示设置（字体大小、对比度）
- 主题设置（蓝色/橙色主题）
- 开机自启动设置

### 5. 微信集成
- 微信视频通话
- 微信语音通话
- 无障碍服务支持

## 📋 权限说明

应用需要以下权限来提供完整功能：

- **电话权限**：拨打电话功能
- **联系人权限**：读取和管理联系人
- **相机权限**：拍摄联系人头像
- **存储权限**：保存图片和数据
- **位置权限**：获取天气信息
- **网络权限**：获取天气数据
- **悬浮窗权限**：显示提醒窗口
- **无障碍服务**：微信自动化操作
- **开机启动权限**：自动启动应用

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

## 📦 安装与首次使用

### 获取可安装的 APK
- **自己编译**：`gradlew.bat assembleDebug`，产物在 `app/build/outputs/apk/debug/app-debug.apk`
- **直接装到手机**：`gradlew.bat installDebug`（手机需开启 USB 调试）
- **分发给别人**：把 `app-debug.apk` 发过去，手机上允许「安装未知来源应用」即可

> `assembleRelease` 产出的是**未签名包，无法直接安装**。本仓库没有、也不应该包含签名证书；
> 要正式发布，请自行生成 keystore 并在 `app/build.gradle.kts` 里配置 `signingConfigs`。

### 首次使用（建议家属陪着设置一遍）

1. **授予基础权限** — 首次启动会依次请求电话、联系人、相机、位置等权限，全部允许
2. **设为默认桌面** — 按 Home 键 → 选择「一键通」→「始终」；
   或 系统设置 → 应用 → 默认应用 → 桌面应用
3. **开启无障碍服务** — 微信一键视频/语音、通话结束自动回桌面都依赖它：
   系统设置 → 无障碍 → 已安装的服务 → 打开「打完电话自动回桌面」和微信自动化服务
4. **开启悬浮窗权限** — 抖音等应用会吃掉 Home 键，悬浮的「回家」按钮用来兜底
5. **加入电池优化白名单 / 允许自启动** — 小米、华为、OPPO、vivo 必做，否则桌面进程会被系统杀掉
6. **放戏曲文件** — 把音视频拷到手机存储的 `OneTap/戏曲/` 目录即可被识别；
   也支持 `Movies/OneTap/` 和外置 SD 卡的 `OneTap/戏曲/`，文件名含「豫剧」「京剧」「越剧」等关键词也能被找到

### 常见问题

| 现象 | 原因与处理 |
|---|---|
| 编译报 `Unsupported class file major version` | JDK 版本太高，换成 JDK 21 |
| 报 `SDK location not found` | 缺 `local.properties`，按上面第 2 步生成 |
| 依赖下载卡住或失败 | 检查网络；或临时开代理后重试 |
| 装完按 Home 还是原桌面 | 没设默认桌面，见首次使用第 2 步 |
| 点微信视频没反应 | 无障碍服务没开，或微信版本控件有变化 |
| 报时/播报没声音 | 检查媒体音量、是否被系统静音；首次播报可能被抖音等应用压低音量 |

## 🤝 贡献指南

欢迎为OneTap项目贡献代码！

### 贡献流程
1. Fork本项目
2. 创建特性分支 (`git checkout -b feature/AmazingFeature`)
3. 提交更改 (`git commit -m 'Add some AmazingFeature'`)
4. 推送到分支 (`git push origin feature/AmazingFeature`)
5. 创建Pull Request

### 代码规范
- 遵循Kotlin编码规范
- 使用有意义的变量和函数命名
- 添加适当的注释
- 确保代码通过所有测试

## 📄 开源协议

本项目采用 [MIT License](LICENSE) 开源协议。

## 🙏 致谢

- [wechat_video_call](https://github.com/davidche1116/wechat_video_call)
- [微信控件混淆导致节点无法识别解决方案](https://zhuanlan.zhihu.com/p/1898312642701026938)

---

<div align="center">
  <p>让科技更有温度，让每一次触碰都充满关怀 ❤️</p>
</div>
