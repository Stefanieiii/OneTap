package tech.huangsh.onetap.data.model

/**
 * 一段戏曲（可以是视频，也可以是纯音频）。
 *
 * ============ 为什么"戏曲"要单独建模，不复用 AppInfo ============
 *
 * App 和戏曲的本质差别：
 *
 * | 维度 | App | 戏曲 |
 * |---|---|---|
 * | 数量 | 固定几个 | 可能几十上百个 |
 * | 来源 | 系统安装列表 | 用户自己放的文件 |
 * | 组织方式 | 平铺 | 需要按剧名分组（一部戏可能分上下集）|
 * | 进度 | 无状态 | **必须记住播到哪了**（一部戏 2 小时，看不完）|
 *
 * 最后一条最关键：奶奶看《朝阳沟》看到 40 分钟困了，
 * 第二天点开必须**接着看**，而不是从头再来。
 * 这是 H2 需求里"断点续播"的来源。
 *
 * @param id 唯一标识（用文件路径的 hash，保证稳定）
 * @param title 显示名称（从文件名清洗出来，如"朝阳沟 上集"）
 * @param filePath 文件绝对路径（可能在内置存储，也可能在 SD 卡）
 * @param durationMs 时长（毫秒），扫描时可能拿不到，先填 0
 * @param isVideo true=视频，false=纯音频
 * @param lastPositionMs 上次播到的位置（断点续播用）
 * @param lastPlayedAt 上次播放时间戳（用于"最近播放"排序）
 */
data class Opera(
    val id: Long,
    val title: String,
    val filePath: String,
    val durationMs: Long = 0L,
    val isVideo: Boolean = true,
    val lastPositionMs: Long = 0L,
    val lastPlayedAt: Long = 0L
) {
    /**
     * 播放进度百分比（0.0 ~ 1.0）。
     * 时长未知时返回 0。
     */
    val progress: Float
        get() = if (durationMs > 0) {
            (lastPositionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        } else 0f

    /**
     * 是否看完了（进度超过 95%）。
     * 用于决定下次点开是"继续"还是"重看"。
     */
    val isFinished: Boolean
        get() = durationMs > 0 && lastPositionMs.toFloat() / durationMs > 0.95f

    /**
     * 是否看过一部分但没看完 —— 这种情况最需要"继续播放"。
     */
    val hasProgress: Boolean
        get() = lastPositionMs > 5000 && !isFinished
}
