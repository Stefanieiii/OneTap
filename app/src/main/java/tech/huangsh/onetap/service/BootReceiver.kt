package tech.huangsh.onetap.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import tech.huangsh.onetap.ui.activity.MainActivity
import tech.huangsh.onetap.utils.AlarmScheduler

/**
 * 开机广播：重启后做三件事。
 *
 * 1. 重新注册定点播报（AlarmManager 重启即清空）
 * 2. 拉起保活服务（避免第一次按 Home 时冷启动 3.6 秒）
 * 3. **把桌面拉到前台**（关键，见下）
 *
 * ============ 为什么要在开机时拉桌面 ============
 *
 * 实测发现：如果关机前最后用的是抖音，开机后系统会**恢复抖音**，
 * 屏幕一亮就是视频在放。
 *
 * 对奶奶来说这是困惑的："我明明刚开机，怎么就在放视频了？"
 * 她不知道要按 Home，也不知道刚才发生了什么。
 *
 * 所以开机后主动把桌面拉到前台 —— 让"开机 = 看到熟悉的桌面"成为固定认知。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        AlarmScheduler.scheduleDailySpeak(context)

        // 开机后立刻拉起保活服务，避免用户第一次按 Home 时冷启动
        // 注意：Android 8+ 对后台启动前台服务有限制，
        //      但 BOOT_COMPLETED 属于允许的例外场景之一。
        try {
            KeepAliveService.start(context)
            Log.i("BootReceiver", "开机后已启动保活服务")
        } catch (e: Exception) {
            Log.e("BootReceiver", "开机启动保活服务失败", e)
        }

        // ============================================================
        // 🏠 开机后直接启动悬浮「回家」按钮（2026-12-16 修复）
        // ============================================================
        //
        // 【修复的是什么】
        //
        // 以前这里**不启动** FloatingHomeService，只靠下面那句
        // startActivity(MainActivity) 把桌面拉起来，再由
        // MainActivity.onCreate 去启动悬浮按钮。
        //
        // 这条链路有个致命断点：
        //
        //     开机 → BootReceiver 启动 MainActivity
        //          → ❌ Android 10+ 禁止后台启动 Activity
        //          → ❌ MIUI 也会拦截
        //          → MainActivity 没起来
        //          → FloatingHomeService 也没被启动
        //          → 悬浮按钮不存在
        //
        // 【后果为什么严重】
        //
        // 抖音极速版会**吃掉 Home 键**，奶奶按底部圆圈出不来。
        // 悬浮按钮是她出抖音的**唯一指望**。
        // 按钮不在 → 她就困在抖音里出不来。
        //
        // （还有一条备用路：熄屏再开屏会回桌面，见 ScreenOnHomeReceiver。
        //   但奶奶慌的时候未必想得到这个。）
        //
        // 【为什么直接启动就能成】
        //
        // 前台服务在 BOOT_COMPLETED 场景属于系统**允许的例外**，
        // 不需要依赖 Activity 先起来。
        // 而且 Service 是单例 —— 就算 MainActivity 后面也调用
        // FloatingHomeService.start()，系统也只会复用同一个实例，
        // 不会出现两个悬浮按钮。
        //
        // ⚠️ 必须放在拉桌面**之前**：
        //    这样即使拉桌面被系统拦下，按钮也已经起来了。
        try {
            FloatingHomeService.start(context)
            Log.i("BootReceiver", "开机后已启动悬浮回家按钮")
        } catch (e: Exception) {
            Log.e("BootReceiver", "开机启动悬浮回家按钮失败（抖音里可能出不来）", e)
        }

        // 把桌面拉到前台
        try {
            val homeIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            context.startActivity(homeIntent)
            Log.i("BootReceiver", "开机后已拉起桌面")
        } catch (e: Exception) {
            // Android 10+ 对后台启动 Activity 有限制，可能失败。
            // 失败也不影响桌面本身可用（按 Home 就出来），所以只记日志不抛。
            // 悬浮按钮已在上面启动，所以这条失败也不会让奶奶困在抖音。
            Log.e("BootReceiver", "开机拉起桌面失败（不影响按 Home 使用）", e)
        }
    }
}
