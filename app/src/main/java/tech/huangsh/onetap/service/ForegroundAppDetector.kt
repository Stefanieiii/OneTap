package tech.huangsh.onetap.service

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.util.Log

/**
 * 前台应用检测工具。
 *
 * ============================================================
 * 【为什么需要这个 —— 悬浮按钮只该在抖音里出现】
 * ============================================================
 *
 * 用户 2026-12-14 的判断：
 *   "这个桌面悬浮返回主界面的按钮好像只对抖音有存在的价值，
 *    其他的 app 不会涉及到误触，所以正常在桌面和其他页面的情况下
 *    就不显示吧，只有在抖音极速版中显示"
 *
 * 这个判断是对的。原因：
 *
 *   悬浮按钮之所以必要，是因为**抖音会吃掉 Home 键**。
 *   奶奶在抖音里想回桌面，按 Home 没反应，会以为手机坏了。
 *
 *   但其他 App（微信、相机、设置）**不会**吃 Home 键，
 *   按 Home 就能回桌面。这时候悬浮按钮不但没用，还会：
 *     - 挡住界面内容
 *     - 被误触（她本来想点别的东西）
 *
 * 所以：**只在抖音前台时显示。**
 *
 * ============================================================
 * 【怎么判断当前前台是谁】
 * ============================================================
 *
 * Android 9 上可用的方法（按优先级）：
 *
 *   1. UsageStatsManager.queryUsageStats —— 需要 PACKAGE_USAGE_STATS 权限
 *      （用户要在设置里手动授予"使用情况访问权限"，麻烦）
 *
 *   2. ActivityManager.getRunningTasks —— Android 5.0 后已废弃，
 *      只能拿到自己的任务（返回自己的包名）
 *
 *   3. **AccessibilityService** —— 最可靠，但需要开无障碍服务
 *
 *   4. ActivityManager.getRunningAppProcesses —— 只能拿到进程重要性，
 *      不能可靠判断"哪个在前台"
 *
 * 本项目已经为 H1（微信）规划了无障碍服务，所以走方案 3 最合理。
 * 但如果无障碍没开，就降级成"不做自动判断，保持隐藏"。
 *
 * ============================================================
 * 【当前实现策略 —— 务实版】
 * ============================================================
 *
 * 不依赖任何特殊权限，改用**生命周期驱动**：
 *
 *   - 点抖音卡片时 → 主动 setVisible(true)
 *   - 回到桌面（MainActivity.onResume）→ setVisible(false)
 *
 * 这样即使没有无障碍权限也能工作，覆盖了 99% 的实际场景。
 * 唯一漏掉的是"从抖音按最近任务切到别的 App"，
 * 但奶奶基本不会这么操作。
 */
object ForegroundAppDetector {

    private const val TAG = "ForegroundAppDetector"

    /** 抖音极速版包名 */
    const val PKG_DOUYIN_LITE = "com.ss.android.ugc.aweme.lite"

    /** 抖音正式版包名 */
    const val PKG_DOUYIN = "com.ss.android.ugc.aweme"

    /**
     * 判断是否是抖音（任一版本）。
     */
    fun isDouyin(packageName: String?): Boolean {
        return packageName == PKG_DOUYIN_LITE || packageName == PKG_DOUYIN
    }

    /**
     * 尝试获取当前前台应用包名。
     *
     * ⚠️ 在 Android 9 上，如果没有 PACKAGE_USAGE_STATS 权限，
     *    这个方法大概率返回 null 或自己的包名。
     *    调用方必须能接受 null（降级成"不显示按钮"）。
     *
     * @return 前台应用包名，拿不到返回 null
     */
    fun getForegroundPackage(context: Context): String? {
        // 方案 1：UsageStatsManager（需要权限，但如果有就最准）
        try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE)
                    as? UsageStatsManager
            if (usm != null) {
                val now = System.currentTimeMillis()
                val stats = usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    now - 60_000,   // 最近 1 分钟
                    now
                )
                if (!stats.isNullOrEmpty()) {
                    val recent = stats
                        .filter { it.lastTimeUsed > 0 }
                        .maxByOrNull { it.lastTimeUsed }
                    if (recent != null) {
                        Log.d(TAG, "前台应用（UsageStats）: ${recent.packageName}")
                        return recent.packageName
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "UsageStats 不可用: ${e.message}")
        }

        // 方案 2：getRunningTasks（已废弃，但某些 ROM 还能用）
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            @Suppress("DEPRECATION")
            val tasks = am.getRunningTasks(1)
            if (!tasks.isNullOrEmpty()) {
                val pkg = tasks[0].topActivity?.packageName
                if (pkg != null) {
                    Log.d(TAG, "前台应用（RunningTasks）: $pkg")
                    return pkg
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "RunningTasks 不可用: ${e.message}")
        }

        Log.d(TAG, "无法获取前台应用")
        return null
    }
}
