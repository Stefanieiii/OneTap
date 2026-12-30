package tech.huangsh.onetap.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log

/**
 * 网络与 SIM 卡状态检测。
 *
 * ============================================================
 * 【为什么需要这个 —— 用户 2026-12-14 的真实场景】
 * ============================================================
 *
 * 用户的原话：
 *   "我添加了一个联系人后，打视频电话跟普通电话时我点击卡片
 *    黑屏一会就会回退到桌面，也有可能是正常现象，
 *    因为我现在没插卡，也没登录微信"
 *
 * 当时那其实是 bug（见 E+8）。但**他提出的问题本身是对的**：
 *
 *   没插卡时点"打电话" → 拨号盘打开，提示"无 SIM 卡"
 *   没联网时点"打视频电话" → 微信打开，提示"网络不可用"
 *
 * 对年轻人来说，看到系统提示就知道原因。
 * 但奶奶不认识这些提示，她只会觉得：
 *   「我点了，怎么打不出去？是不是坏了？」
 *
 * ============================================================
 * 【解决方案：提前拦截 + 语音说明原因】
 * ============================================================
 *
 * 在**跳转之前**先检查：
 *   - 打电话：有没有 SIM 卡？
 *   - 打视频：有没有网络？
 *
 * 不满足就**不跳转**，直接用语音告诉她为什么、该怎么办。
 *
 * 【💡 类比】
 *
 * 就像示波器测量前先自检探头是否接好。
 * 探头没接就测，测出来的是一条直线 —— 你会以为是信号没了，
 * 实际是"测量条件不满足"。
 *
 * 提前自检并报错，比测出一个错误结果好得多。
 */
object NetworkUtils {

    private const val TAG = "NetworkUtils"

    /**
     * 检查是否有可用的网络连接。
     *
     * @return true = 能上网（WiFi 或移动数据），false = 没网
     */
    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                    as? ConnectivityManager ?: return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                val hasInternet = caps.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                )
                // ⚠️ 要同时检查 VALIDATED，否则连上了 WiFi 但没有外网
                //    （比如连了个需要认证的热点）也会被判定为"有网"
                val validated = caps.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                )
                Log.d(TAG, "网络状态: internet=$hasInternet validated=$validated")
                hasInternet && validated
            } else {
                @Suppress("DEPRECATION")
                val info = cm.activeNetworkInfo
                @Suppress("DEPRECATION")
                val connected = info?.isConnectedOrConnecting == true
                Log.d(TAG, "网络状态（旧 API）: $connected")
                connected
            }
        } catch (e: Exception) {
            Log.e(TAG, "检测网络失败", e)
            // ⚠️ 检测失败时返回 true（放行）
            //
            // 理由：宁可让用户点进去看到系统提示，
            //       也不要因为我们的检测代码出错而**误拦住正常使用**。
            // 这叫"失败开放"（fail-open），比"失败关闭"安全。
            true
        }
    }

    /**
     * 检查是否有可用的 SIM 卡。
     *
     * @return true = 至少有一张卡，false = 无卡
     */
    fun hasSimCard(context: Context): Boolean {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE)
                    as? TelephonyManager ?: return true

            // 方案 1：读 SIM 状态（最直接）
            val state = tm.simState
            Log.d(TAG, "SIM 状态: $state")
            if (state == TelephonyManager.SIM_STATE_READY) {
                return true
            }

            // 方案 2：双卡手机要逐个查
            //
            // ⚠️ 注意：tm.simState 在双卡手机上只反映"默认卡"，
            //    如果卡 1 没插但卡 2 插了，可能误判为无卡。
            //    所以再用 SubscriptionManager 查一遍。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                try {
                    val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE)
                            as? SubscriptionManager
                    val subs = sm?.activeSubscriptionInfoList
                    if (!subs.isNullOrEmpty()) {
                        Log.d(TAG, "活跃卡数量: ${subs.size}")
                        return true
                    }
                } catch (e: SecurityException) {
                    // Android 10+ 需要 READ_PHONE_STATE 权限才能读
                    Log.d(TAG, "读订阅信息需要权限: ${e.message}")
                }
            }

            // 两个方案都判断为无卡
            false
        } catch (e: Exception) {
            Log.e(TAG, "检测 SIM 卡失败", e)
            // 同上，失败时放行
            true
        }
    }

    /**
     * 生成给用户听的提示文案。
     *
     * 原则：
     *   1. 说人话，不说技术词（"没有网"不说"网络不可用"）
     *   2. 告诉她**怎么办**，不只是说哪里坏了
     *   3. 简短（一句话能听完）
     */
    fun getNetworkErrorMessage(): String {
        return "现在没有网，打不了视频。等一下再试，或者叫家里人看看。"
    }

    fun getSimErrorMessage(): String {
        return "手机里没有电话卡，打不了电话。叫家里人帮你装一下卡。"
    }
}
