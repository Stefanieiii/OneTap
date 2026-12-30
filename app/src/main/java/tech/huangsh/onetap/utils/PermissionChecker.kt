package tech.huangsh.onetap.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/**
 * 关键权限/配置检查。
 *
 * ============================================================
 * 【为什么需要这个 —— 用户 2026-12-14 选择的 A2】
 * ============================================================
 *
 * 用户原话（选项描述）：
 *   "避免漏配（自启动/无障碍/省电）"
 *
 * ============================================================
 * 【为什么"漏配"是真实问题】
 * ============================================================
 *
 * 这个 App 依赖几个**系统级配置**才能正常工作：
 *
 *   1. 设为默认桌面  → 否则按 Home 回不到这个桌面
 *   2. 自启动/后台运行 → 否则 MIUI 一锁屏就杀掉进程
 *   3. 省电策略无限制 → 否则深度睡眠后闹钟不响
 *   4. 悬浮窗权限    → 否则抖音里的"回家"按钮出不来
 *   5. 通知权限      → 否则保活服务的前台通知不显示（可能被杀）
 *
 * **这些配置一旦漏了，表现是"功能时好时坏"**，
 * 而不是"直接报错"。这比崩溃更难排查。
 *
 * 典型症状：
 *   - "早上闹钟没响" → 省电策略限制
 *   - "回家按钮不见了" → 悬浮窗权限被关
 *   - "按 Home 回到系统桌面了" → 默认桌面被改回去
 *
 * ============================================================
 * 【💡 类比：这就像仪器的"开机自检"】
 * ============================================================
 *
 * 示波器开机时会自检各通道、探头、校准状态，
 * 有问题就在屏幕上提示"CH1 探头未连接"。
 *
 * 如果不自检，你可能测了半天才发现数据全是错的。
 *
 * 这个类就是 OneTap 的"开机自检"。
 */
object PermissionChecker {

    private const val TAG = "PermissionChecker"

    /**
     * 一项检查结果。
     *
     * @param title 项目名称（给用户看的）
     * @param description 为什么需要它（说人话）
     * @param satisfied 是否已满足
     * @param actionHint 怎么去设置（按钮文字）
     */
    data class CheckItem(
        val id: String,
        val title: String,
        val description: String,
        val satisfied: Boolean,
        val actionHint: String,
        val required: Boolean = true
    )

    /**
     * 检查所有关键配置。
     *
     * @return 检查项列表，required 的项全部 satisfied 才算"全部就绪"
     */
    fun checkAll(context: Context): List<CheckItem> {
        return listOf(
            checkDefaultLauncher(context),
            checkBatteryOptimization(context),
            checkOverlayPermission(context),
            checkNotificationPermission(context),
            checkAutoStart(context)
        )
    }

    /** 是否全部必需项都满足 */
    fun isAllReady(context: Context): Boolean {
        return checkAll(context).filter { it.required }.all { it.satisfied }
    }

    // ================================================================
    // 1. 默认桌面
    // ================================================================

    private fun checkDefaultLauncher(context: Context): CheckItem {
        val isDefault = LauncherUtils.isDefaultLauncher(context)
        return CheckItem(
            id = "default_launcher",
            title = "设为默认桌面",
            description = "不设的话，按手机下方的圆圈键回不到这个桌面",
            satisfied = isDefault,
            actionHint = "去设置默认桌面",
            required = true
        )
    }

    // ================================================================
    // 2. 省电策略（电池优化白名单）
    // ================================================================

    private fun checkBatteryOptimization(context: Context): CheckItem {
        val satisfied = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                pm.isIgnoringBatteryOptimizations(context.packageName)
            } else {
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "检查省电策略失败", e)
            true   // 检查失败时当作已满足，避免误报
        }

        return CheckItem(
            id = "battery",
            title = "关闭省电限制",
            description = "不关的话，手机睡一会儿就叫不醒了，闹钟和播报会失效",
            satisfied = satisfied,
            actionHint = "去关闭省电限制",
            required = true
        )
    }

    // ================================================================
    // 3. 悬浮窗权限
    // ================================================================

    private fun checkOverlayPermission(context: Context): CheckItem {
        val satisfied = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "检查悬浮窗权限失败", e)
            false
        }

        return CheckItem(
            id = "overlay",
            title = "允许显示悬浮窗",
            description = "抖音会吃掉返回键，需要那个小房子按钮才能回到桌面",
            satisfied = satisfied,
            actionHint = "去开启悬浮窗",
            required = true
        )
    }

    // ================================================================
    // 4. 通知权限
    // ================================================================

    private fun checkNotificationPermission(context: Context): CheckItem {
        val satisfied = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Android 13+ 需要运行时权限
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED
            } else {
                // 更低版本默认有权限（但用户可能在设置里关掉了通知）
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
                        as? android.app.NotificationManager
                nm?.areNotificationsEnabled() ?: true
            }
        } catch (e: Exception) {
            Log.e(TAG, "检查通知权限失败", e)
            true
        }

        return CheckItem(
            id = "notification",
            title = "允许发送通知",
            description = "桌面需要常驻后台，没有通知会被系统清理掉",
            satisfied = satisfied,
            actionHint = "去开启通知",
            required = false   // 非必需：不开启也能用，只是稳定性差一点
        )
    }

    // ================================================================
    // 5. 自启动（MIUI 特有，无法直接查询）
    // ================================================================

    private fun checkAutoStart(context: Context): CheckItem {
        // ⚠️ 自启动权限**没有标准 API 可以查询**。
        //
        // MIUI/EMUI/ColorOS 都是厂商自己加的开关，不给第三方查询接口。
        //
        // 所以这一项只能**引导用户手动去开**，无法自动检测。
        // 这里固定返回 false，让用户至少看到一次这个提醒。
        //
        // 但为了不每次都烦人，用 SharedPreferences 记住"已确认过"。
        val prefs = context.getSharedPreferences("onetap_setup", Context.MODE_PRIVATE)
        val confirmed = prefs.getBoolean("autostart_confirmed", false)

        return CheckItem(
            id = "autostart",
            title = "允许自启动",
            description = "在「设置 → 应用管理 → OneTap → 自启动」里打开（小米手机必须做）",
            satisfied = confirmed,
            actionHint = "我已开启，不再提醒",
            required = false   // 无法检测，只能提醒一次
        )
    }

    /** 标记"自启动已确认"，不再提醒 */
    fun markAutoStartConfirmed(context: Context) {
        context.getSharedPreferences("onetap_setup", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("autostart_confirmed", true)
            .apply()
    }

    // ================================================================
    // 跳转到对应的系统设置页
    // ================================================================

    /**
     * 根据检查项 id 跳转到对应设置页。
     *
     * ⚠️ 这些 Intent 在不同 ROM 上可能失败，
     *    失败时降级到"应用详情页"或"设置首页"。
     */
    fun openSettingFor(context: Context, itemId: String): Boolean {
        return try {
            when (itemId) {
                "default_launcher" -> {
                    // Android 10+ 有专门的默认桌面设置页
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.startActivity(
                            Intent(Settings.ACTION_HOME_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } else {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    true
                }

                "battery" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                .setData(Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    true
                }

                "overlay" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                                .setData(Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    true
                }

                "notification" -> {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    true
                }

                "autostart" -> {
                    // 打开应用详情页，用户自己找"自启动"
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    true
                }

                else -> false
            }
        } catch (e: Exception) {
            Log.e(TAG, "跳转设置失败: $itemId", e)
            // 降级：打开应用详情页
            try {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            } catch (e2: Exception) {
                false
            }
        }
    }
}
