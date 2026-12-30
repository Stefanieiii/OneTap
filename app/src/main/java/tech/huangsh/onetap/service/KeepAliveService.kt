package tech.huangsh.onetap.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import tech.huangsh.onetap.R
import tech.huangsh.onetap.ui.activity.MainActivity

/**
 * 常驻保活服务。
 *
 * ============ 为什么需要它 ============
 *
 * 问题：OneTap 作为桌面，被 MIUI 杀掉后再打开要 3.6 秒冷启动。
 *       奶奶点了抖音想回主页，按 Home 后如果桌面正在冷启动，她会对着
 *       空白屏幕等 3 秒，很容易以为"手机卡死了"。
 *
 * 方案：用前台服务（Foreground Service）把自己钉在内存里。
 *
 * ============ 原理（用电路类比） ============
 *
 * 普通后台进程像"待机电路"—— 系统内存紧张时优先断电（进程回收）。
 *
 * 前台服务像"加了不间断电源（UPS）的主控芯片"——
 * 系统知道它正在为"用户可见的功能"服务，所以不会轻易断它的电。
 * 代价是必须挂一个"工作指示灯"（通知栏那条常驻通知），
 * 告诉系统"我确实在干活，不是偷偷跑"。
 *
 * ============ 效果 ============
 *
 * 加了这个服务后，进程常驻内存，按 Home 回到桌面是**热启动**（0ms），
 * 而不是 3.6 秒冷启动。
 */
class KeepAliveService : Service() {

    companion object {
        private const val TAG = "KeepAliveService"
        private const val CHANNEL_ID = "onetap_keepalive"
        private const val NOTIFICATION_ID = 1001

        /**
         * 启动保活服务。
         *
         * ⚠️ Android 8.0+ 要求前台服务必须先 startForegroundService()，
         *    再在 5 秒内调用 startForeground()，否则会崩（RemoteServiceException）。
         */
        fun start(context: Context) {
            try {
                val intent = Intent(context, KeepAliveService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                Log.i(TAG, "保活服务已启动")
            } catch (e: Exception) {
                // MIUI 可能拒绝后台启动服务，不能让它拖垮整个 App
                Log.e(TAG, "保活服务启动失败", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, KeepAliveService::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "保活服务停止失败", e)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 必须在 onStartCommand 里（5 秒内）调用 startForeground
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
            Log.i(TAG, "已进入前台状态，进程受保护")
        } catch (e: Exception) {
            Log.e(TAG, "startForeground 失败", e)
        }

        // START_STICKY：被系统杀掉后自动重启。
        // 对奶奶的设备来说这很重要 —— 万一被杀，系统会自己把它拉回来。
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * 创建通知渠道（Android 8.0+ 必须）
     *
     * 用 IMPORTANCE_MIN（最低优先级）：通知栏里收成一行小字，不弹窗、不响铃，
     * 奶奶基本不会注意到它，但系统仍然认它是前台服务。
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "桌面常驻",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "保持桌面快速响应，避免每次都要重新加载"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        // 点通知回到桌面（一般不会点，但点了也应该有合理行为）
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        PendingIntent.FLAG_IMMUTABLE
                    } else 0
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("桌面运行中")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(contentIntent)
            .setOngoing(true)          // 不可被划掉
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .setShowWhen(false)        // 不显示时间，减少存在感
            .build()
    }
}
