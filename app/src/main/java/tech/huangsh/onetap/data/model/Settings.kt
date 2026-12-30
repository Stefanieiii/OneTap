package tech.huangsh.onetap.data.model

/**
 * 设置项数据模型
 */
data class Settings(
    val voiceEnabled: Boolean = true,
    val voiceSpeed: Float = 1.0f,
    val voiceVolume: Float = 0.8f,
    val fontSize: FontSize = FontSize.MEDIUM,
    val contrastMode: ContrastMode = ContrastMode.NORMAL,
    val themeMode: ThemeMode = ThemeMode.BLUE,
    val launcherMode: Boolean = true,
    val floatingBallEnabled: Boolean = true,
    val autoStartEnabled: Boolean = true,
    val password: String = "123456", // 默认密码（当前版本未启用，保留以兼容已写入的 DataStore 数据）
    val isDefaultLauncher: Boolean = false, // 是否为默认桌面
    val showExitLauncher: Boolean = true, // 是否显示退出桌面功能
    val launcherExitConfirmation: Boolean = true, // 退出桌面时是否需要确认

    // ===== 卡片播报（给不识字的长辈用）=====
    /**
     * 点击卡片时先念出名称再进入。
     *
     * 为什么默认开启：长辈不识字，图标是唯一的信息来源。
     * 点下去先听到"抖音，看视频"，既确认了"点对了"，又知道了"这是什么"。
     */
    val announceOnTap: Boolean = true,

    /**
     * 点击后延迟多少毫秒再真正进入 App。
     *
     * 太短（<600ms）念不完就跳走了，她听不到；
     * 太长（>2500ms）会觉得"点了没反应"，开始乱点。
     * 1200ms 大约能念完 3~4 个字。
     */
    val announceDelayMs: Int = 1200,

    /**
     * 长按卡片时念教学语音（"这是抖音，点一下就进去看视频"）。
     * 让她自己摸索，不用人在旁边教。
     */
    val announceOnLongPress: Boolean = true,

    // ===== 整点报时（2026-12-14 新增）=====

    /**
     * 是否开启整点报时。
     *
     * 【为什么默认开启】
     *
     * 老人对时间的感觉和年轻人不同：手机揣兜里、放桌上，不一定看得到。
     * 老式挂钟整点会敲钟，这个功能就是电子版的敲钟。
     *
     * 默认开启，不需要的可以在设置里关掉。
     */
    val hourlyChimeEnabled: Boolean = true,

    /**
     * 报时起始小时（24 小时制，含）。
     *
     * 默认 6 点：早上 6 点开始报，符合农村作息（起得早）。
     */
    val chimeStartHour: Int = 6,

    /**
     * 报时结束小时（24 小时制，含）。
     *
     * 默认 21 点：晚上 9 点后不再报，避免吵醒她。
     */
    val chimeEndHour: Int = 21,

    // ===== 通话结束回桌面（2026-12-14 新增）=====

    /**
     * 通话结束后是否自动回桌面。
     *
     * 【为什么默认关闭】
     *
     * 这个功能依赖无障碍服务，且有误判风险：
     * 如果判断逻辑出错，可能在奶奶看微信消息时突然弹回桌面。
     *
     * 默认关闭，家属在设置里手动开启。
     * 这样即使有 bug，也不会影响默认体验。
     */
    val callEndHomeEnabled: Boolean = false,
) {
    // 以下属性是为了方便UI使用而添加的计算属性
    val voiceAssistantEnabled: Boolean get() = voiceEnabled
    val voiceFeedbackEnabled: Boolean get() = voiceEnabled
    val highContrast: Boolean get() = contrastMode == ContrastMode.HIGH
}

/**
 * 字体大小枚举
 */
enum class FontSize {
    SMALL,
    MEDIUM,
    LARGE;

    val intValue: Int
        get() = when (this) {
            SMALL -> 0
            MEDIUM -> 1
            LARGE -> 2
        }
}

/**
 * 对比度模式枚举
 */
enum class ContrastMode {
    NORMAL,
    HIGH
}

/**
 * 主题模式枚举
 */
enum class ThemeMode {
    BLUE,
    ORANGE
}

/**
 * 应用分类枚举
 */
enum class AppCategory {
    SOCIAL,
    TOOLS,
    ENTERTAINMENT,
    LIFE,
    OTHER
}

/**
 * 联系人操作类型
 */
enum class ContactAction {
    VIDEO_CALL,
    VOICE_CALL,
    PHONE_CALL
}