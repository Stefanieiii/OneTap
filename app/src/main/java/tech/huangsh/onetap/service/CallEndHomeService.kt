package tech.huangsh.onetap.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/**
 * 通话结束后自动回桌面。
 *
 * ============================================================
 * 【用户的问题 —— 2026-12-14】
 * ============================================================
 *
 * "另外这个打完电话自动回桌面是包括视频吗？"
 *
 * 答案：**包括**。视频通话和语音通话都会处理。
 *
 * ============================================================
 * 【⚠️ 重要：第一版实现是错的，这里说明为什么重写】
 * ============================================================
 *
 * 第一版用 Activity 类名判断：
 *   cls.contains("VoIP") || cls.contains("Call") || cls.contains("Video")
 *
 * 问题：
 *   1. 微信做了**代码混淆**，Activity 类名被改成 a.b.c 之类的短名，
 *      "VoIP"/"Call"/"Video" 这些关键词根本不会出现。
 *   2. 类名里出现 "Call" 的也可能是 Callback、CallLog 等无关页面，
 *      会误触发。
 *
 * 结果：这个功能在真机上**基本不会生效**。
 *
 * ============================================================
 * 【正确方案：用 AudioManager 的通话模式判断】
 * ============================================================
 *
 * Android 有个 AudioManager.getMode()，它表示**音频的工作模式**：
 *
 *   MODE_NORMAL (0)          普通模式（听音乐、看视频）
 *   MODE_RINGTONE (1)        来电响铃
 *   MODE_IN_CALL (2)         系统电话通话中
 *   MODE_IN_COMMUNICATION (3) **VoIP 网络通话中** ← 就是我们要的
 *   MODE_INVALID (-2)
 *
 * 关键点：
 *   微信视频/语音通话会把自己的音频设为 MODE_IN_COMMUNICATION。
 *   这是**系统级状态**，不依赖微信的类名，也不受混淆影响。
 *
 * 而且：
 *   - 视频通话 → 也是 MODE_IN_COMMUNICATION
 *   - 语音通话 → 也是 MODE_IN_COMMUNICATION
 *   - 系统电话 → MODE_IN_CALL（也一并处理）
 *
 * 所以这一个判断同时覆盖了**视频、语音、系统电话**三种情况。
 *
 * ============================================================
 * 【怎么触发检查（不轮询，省电）】
 * ============================================================
 *
 * 用无障碍服务的窗口事件作为"采样时机"：
 *   收到任何窗口变化 → 顺便查一次 AudioManager.getMode()
 *
 * 为什么这样就够：
 *   - 通话**开始**时，微信会打开通话界面 → 有窗口事件 → 查到 mode=3
 *   - 通话**结束**时，微信会关掉通话界面回到聊天页 → 有窗口事件 → 查到 mode=0
 *
 * 两个关键时刻都有窗口事件，不需要定时轮询。
 *
 * ⚠️ 边界情况：
 *   如果通话结束后微信不切换窗口（停留在通话结束页），
 *   就收不到事件，功能不触发 —— 这是"漏判"，可以接受。
 *   宁可漏判，不可误判。
 *
 * ============================================================
 * 【💡 类比：这就像用"电流检测"判断设备是否工作】
 * ============================================================
 *
 * 第一版的思路是"看设备外壳上写了什么字"（Activity 类名），
 * 但外壳被喷漆盖住了（代码混淆），看不到。
 *
 * 新版是"串一个电流表，看有没有电流"（AudioManager mode），
 * 不管设备长什么样，只要在工作就有电流。
 *
 * ============================================================
 * 【设计决策：默认关闭】
 * ============================================================
 *
 * 1. 需要无障碍服务（敏感权限）
 * 2. 误判会导致"奶奶看微信时被弹回桌面"
 * 3. MIUI 可能定期关闭无障碍服务
 *
 * 所以默认关闭，家属在设置里手动开。
 */
class CallEndHomeService : AccessibilityService() {

    companion object {
        private const val TAG = "CallEndHome"

        /** 触发后的冷却时间（毫秒），防止连续弹回 */
        private const val COOLDOWN_MS = 30_000L

        /** 通话结束后等待多久再回桌面（毫秒），让微信自己的界面先稳定下来 */
        private const val SETTLE_DELAY_MS = 1500L

        /** 上次触发时间，用于冷却 */
        @Volatile
        private var lastTriggerTime = 0L

        /** 是否曾经检测到在通话中 */
        @Volatile
        private var wasInCall = false

        /** 服务实例 */
        @Volatile
        var instance: CallEndHomeService? = null
            private set

        /**
         * 判断服务是否已开启。
         */
        fun isEnabled(context: Context): Boolean {
            return try {
                val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE)
                        as? android.view.accessibility.AccessibilityManager
                val enabled = am?.getEnabledAccessibilityServiceList(
                    android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
                )
                enabled?.any {
                    it.resolveInfo.serviceInfo.packageName == context.packageName &&
                            it.resolveInfo.serviceInfo.name == CallEndHomeService::class.java.name
                } ?: false
            } catch (e: Exception) {
                Log.e(TAG, "检查无障碍服务状态失败", e)
                false
            }
        }

        /**
         * 打开系统无障碍设置页。
         */
        fun openAccessibilitySettings(context: Context) {
            try {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) {
                Log.e(TAG, "打开无障碍设置失败", e)
            }
        }
    }

    private lateinit var audioManager: AudioManager

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        Log.i(TAG, "通话结束回桌面服务已连接")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // ============================================================
        // 核心逻辑：用窗口事件作为采样时机，查音频模式判断通话状态
        // ============================================================
        //
        // 每次收到窗口变化，就查一次"现在是不是在通话"。
        // 这样不需要定时轮询，省电。
        val inCall = isInCall()
        val pkg = event?.packageName?.toString() ?: ""

        if (inCall) {
            if (!wasInCall) {
                Log.i(TAG, "检测到通话开始（pkg=$pkg）")
            }
            wasInCall = true
            return
        }

        // ============================================================
        // 当前不在通话 —— 如果之前通话过，说明刚结束
        // ============================================================
        if (!wasInCall) return

        // 冷却检查
        val now = System.currentTimeMillis()
        if (now - lastTriggerTime < COOLDOWN_MS) {
            Log.d(TAG, "冷却中，跳过")
            return
        }

        lastTriggerTime = now
        wasInCall = false
        Log.i(TAG, "检测到通话结束（pkg=$pkg），准备回桌面")

        // ============================================================
        // 延迟一下再回桌面
        // ============================================================
        //
        // 【为什么需要延迟】
        //
        // 通话刚结束时，微信可能还在做收尾动画、
        // 或者弹出"通话时长"的提示。
        //
        // 如果立刻回桌面：
        //   - 可能和微信的动画打架
        //   - 奶奶还没看清"通话已结束"就被弹走了
        //
        // 等 1.5 秒，让一切稳定下来再动作。
        //
        // ⚠️ 这里用 Handler 延迟，但无障碍服务的回调线程
        //    不能保证一直存活，所以要在主线程 post。
        android.os.Handler(mainLooper).postDelayed({
            try {
                Log.i(TAG, "执行回桌面")
                performGlobalAction(GLOBAL_ACTION_HOME)
            } catch (e: Exception) {
                Log.e(TAG, "回桌面失败", e)
            }
        }, SETTLE_DELAY_MS)
    }

    /**
     * 判断当前是否在通话中。
     *
     * ============================================================
     * 【为什么用 AudioManager.getMode()】
     * ============================================================
     *
     * 微信视频/语音通话时，会把音频模式设为 MODE_IN_COMMUNICATION。
     * 这是系统级状态，不受微信代码混淆影响。
     *
     * 同时兼容：
     *   MODE_IN_CALL          → 系统电话通话
     *   MODE_IN_COMMUNICATION → 微信/QQ 等网络通话
     *   MODE_RINGTONE         → 来电响铃中（也算"通话相关"）
     *
     * 三种都算"在通话"，覆盖了所有通话场景。
     */
    private fun isInCall(): Boolean {
        return try {
            when (audioManager.mode) {
                AudioManager.MODE_IN_CALL,
                AudioManager.MODE_IN_COMMUNICATION,
                AudioManager.MODE_RINGTONE -> true
                else -> false
            }
        } catch (e: Exception) {
            Log.e(TAG, "读取音频模式失败", e)
            false
        }
    }

    override fun onInterrupt() {
        Log.i(TAG, "通话结束回桌面服务被中断")
    }

    override fun onDestroy() {
        instance = null
        wasInCall = false
        Log.i(TAG, "通话结束回桌面服务已销毁")
        super.onDestroy()
    }
}
