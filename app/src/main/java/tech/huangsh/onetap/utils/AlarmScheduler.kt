package tech.huangsh.onetap.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import tech.huangsh.onetap.service.HourlyChimeService
import tech.huangsh.onetap.service.TimeWeatherSpeakService
import java.util.Calendar

/**
 * 定点播报调度器：每天在指定时间拉起 TimeWeatherSpeakService。
 *
 * 幂等设计：可以重复调用，效果一样（重复注册会覆盖旧的）。
 */
object AlarmScheduler {

    private const val REQUEST_CODE = 1001
    private const val DEFAULT_HOUR = 7
    private const val DEFAULT_MINUTE = 0

    /**
     * 注册（或更新）每天一次的定点播报。
     * 默认早 7:00，可通过 SharedPreferences 覆盖（后续在设置页开放配置）。
     */
    fun scheduleDailySpeak(context: Context, hour: Int = DEFAULT_HOUR, minute: Int = DEFAULT_MINUTE) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val triggerAt = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            // 如果今天这个点已经过了，就安排到明天
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val intent = Intent(context, TimeWeatherSpeakService::class.java)
        val pendingIntent = PendingIntent.getService(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            // Android 12+ 用 canScheduleExactAlarms；这里用 inexact 保证兼容
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                triggerAt.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent
            )
        } catch (e: SecurityException) {
            // 极端情况下权限不足，退化为一次性精确闹钟
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt.timeInMillis,
                    pendingIntent
                )
            }
        }
    }

    /**
     * 取消定点播报。
     */
    fun cancelDailySpeak(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, TimeWeatherSpeakService::class.java)
        val pendingIntent = PendingIntent.getService(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        pendingIntent?.let { alarmManager.cancel(it) }
    }

    // ================================================================
    // 整点报时（2026-12-14 新增）
    // ================================================================

    private const val CHIME_REQUEST_CODE = 1002

    /**
     * 注册整点报时。
     *
     * 【实现方式】
     *
     * 用 setInexactRepeating + INTERVAL_HOUR，每小时触发一次。
     * Service 内部会自己判断"这个点该不该报"（深夜不报）。
     *
     * 【为什么不用 setExact】
     *
     * 精确闹钟（setExact）在 Android 12+ 需要 SCHEDULE_EXACT_ALARM 权限，
     * 用户要在设置里手动授予，很麻烦。
     *
     * 报时差个几分钟完全没关系 —— 奶奶不会盯着秒表核对。
     * 所以用 inexact 就好，省掉一堆权限麻烦。
     *
     * 【💡 类比】
     *
     * 这就像用普通 RC 振荡器代替晶振：
     * 精度差一点（可能差几秒），但不需要额外的校准电路。
     * 对"整点报时"这种需求，几秒误差完全可接受。
     */
    fun scheduleHourlyChime(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // 从下一个整点开始
        val triggerAt = Calendar.getInstance().apply {
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.HOUR_OF_DAY, 1)
        }

        val intent = Intent(context, HourlyChimeService::class.java)
        val pendingIntent = PendingIntent.getService(
            context,
            CHIME_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                triggerAt.timeInMillis,
                AlarmManager.INTERVAL_HOUR,
                pendingIntent
            )
            Log.i("AlarmScheduler", "整点报时已注册，首次触发：${triggerAt.time}")
        } catch (e: Exception) {
            Log.e("AlarmScheduler", "注册整点报时失败", e)
        }
    }

    /**
     * 取消整点报时。
     */
    fun cancelHourlyChime(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, HourlyChimeService::class.java)
        val pendingIntent = PendingIntent.getService(
            context,
            CHIME_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        pendingIntent?.let { alarmManager.cancel(it) }
        Log.i("AlarmScheduler", "整点报时已取消")
    }

    /**
     * 按用户设置同步整点报时闹钟：开 → 注册，关 → 取消。
     *
     * ============================================================
     * 【为什么要这个方法（2026-12-16 新增）】
     * ============================================================
     *
     * 以前的逻辑是「**不管开关，闹钟一直挂着**」：
     *
     *     设置页关掉开关
     *       → 只改了 DataStore 里的一个布尔值
     *       → 闹钟**依然存在**（还是每小时一次）
     *       → 每小时到点，系统照样拉起 HourlyChimeService
     *       → Service 读设置，发现是关的，直接 return
     *
     * 这样每小时都要白跑一趟（拉起服务 + 读 DataStore ≈ 80ms）。
     * 虽然不多，但属于**纯浪费** —— 而且用户已经明确关掉了。
     *
     * 现在改成：关掉时**真的把闹钟删掉**，系统压根不会唤醒。
     *
     * ============================================================
     * 【调用点必须成对】
     * ============================================================
     *
     * 凡是"可能把闹钟注册回来"的地方，都要用这个方法而不是
     * 直接调 scheduleHourlyChime()：
     *
     *   1. SettingsViewModel.updateHourlyChimeEnabled()  —— 用户拨开关
     *   2. OneTapApp.onCreate()                          —— 每次进程启动
     *
     * ⚠️ 漏掉第 2 处的话，用户关掉后一重启 App 闹钟就又回来了。
     *
     * @param enabled true = 注册闹钟；false = 取消闹钟
     */
    fun syncHourlyChime(context: Context, enabled: Boolean) {
        if (enabled) {
            scheduleHourlyChime(context)
        } else {
            cancelHourlyChime(context)
        }
    }
}
