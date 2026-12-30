# 更新日志

本项目版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)：`主版本.次版本.修订号`。

- **主版本**：不兼容的改动（如最低系统版本提高、数据结构变更导致旧数据不可用）
- **次版本**：新增功能，向下兼容
- **修订号**：问题修复与优化，不改功能

发版时 `app/build.gradle.kts` 里的 `versionCode` 必须递增、`versionName` 与 git tag 保持一致。

## [1.0] - 2026-12-30

首个发布版本，基于 [huangshihai/OneTap](https://github.com/huangshihai/OneTap) 二次开发。

### 新增

- 戏曲播放：扫描 `OneTap/戏曲/` 等目录，大字卡片列表，封面缩略图，断点续播
- 整点报时：默认 6:00–21:00 每小时播报，起止时间可在设置中调整
- 卡片播报：点击卡片先念出名称，长按播放教学语音
- 桌面保活：前台常驻服务，减少按 Home 后的冷启动等待
- 悬浮回家按钮：应对抖音等应用占用 Home 键的情况
- 开屏回桌面、打完电话自动回桌面
- 首次启动引导：默认桌面、省电白名单、悬浮窗、通知、自启动五项检查
- 设置项：语音、显示、主题、整点报时、卡片播报、桌面启动器等

### 修复

- 补 `FOREGROUND_SERVICE_SPECIAL_USE` 权限，解决 Android 14+ 启动 specialUse 前台服务抛 SecurityException
- 恢复 `gradlew` 可执行权限，修复 macOS/Linux 下无法执行的问题
- 移除构建失败的 Gradle 模板残留测试文件
- 引入 lint baseline，`gradlew build` 在干净环境可完整通过

### 工程化

- 移除本机专属配置（JDK 路径、`local.properties`），补充 `.gitignore` 规则
- 新增 `.editorconfig`、GitHub Actions CI（自动构建 Debug 包并跑单测）
- 依赖版本统一收敛到 `gradle/libs.versions.toml`
