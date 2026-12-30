package tech.huangsh.onetap

import android.app.Application
import android.os.SystemClock
import android.util.Log
import dagger.hilt.android.HiltAndroidApp
import coil.ImageLoader
import coil.ImageLoaderFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import tech.huangsh.onetap.data.repository.SettingsRepository
import tech.huangsh.onetap.utils.AlarmScheduler
import tech.huangsh.onetap.utils.PerformanceUtils

/**
 * 一键通应用类
 */
@HiltAndroidApp
class OneTapApp : Application(), ImageLoaderFactory {

    private lateinit var imageLoader: ImageLoader

    companion object {
        /** 进程启动时刻（用于测量各阶段耗时） */
        val PROCESS_START = SystemClock.uptimeMillis()
    }

    override fun onCreate() {
        super.onCreate()
        val t0 = SystemClock.uptimeMillis()

        // 初始化优化的图片加载器
        imageLoader = PerformanceUtils.getOptimizedImageLoader(this)
        val t1 = SystemClock.uptimeMillis()

        // 预加载常用资源
        preloadResources()

        // ============================================================
        // 注册「开屏回主界面」广播（2026-12-14 新增）
        // ============================================================
        //
        // 【为什么在 Application 里注册，不在 Activity 里】
        //
        // 这个功能必须"任何时候都生效"：
        //   奶奶在微信里息屏 → 开屏要回桌面
        //   奶奶在抖音里息屏 → 开屏要回桌面
        //   奶奶在设置里息屏 → 开屏要回桌面
        //
        // 如果注册在 MainActivity 里，当她在其他 App 时
        // MainActivity 可能已被销毁，广播就收不到了。
        //
        // Application 的生命周期跟进程一致，最可靠。
        //
        // ⚠️ 这个注册很轻（只是注册广播监听器，不启动任何服务），
        //    放在主线程没问题。
        tech.huangsh.onetap.service.ScreenOnHomeReceiver.register(this)

        // 注册定点播报（幂等，可重复调用；重启后 BootReceiver 会再注册）
        // 注意：这会读写 SharedPreferences + AlarmManager，有一定开销，
        // 放到后台线程，避免拖慢首帧
        Thread {
            val t2 = SystemClock.uptimeMillis()
            AlarmScheduler.scheduleDailySpeak(this)

            // ============================================================
            // 整点报时：**按用户设置**决定注册还是取消（2026-12-16 改）
            // ============================================================
            //
            // 【为什么要在这里判断，不能无脑注册】
            //
            // 这个方法在**每次进程启动**时都会跑。
            // 如果这里无脑调 scheduleHourlyChime()，就会出现：
            //
            //     用户在设置页关掉整点报时
            //       → SettingsViewModel 取消了闹钟（对了）
            //       → 但用户下次重启 App
            //       → 这个 onCreate 又把闹钟注册回来（白关了）
            //       → 每小时继续空跑
            //
            // 所以这里必须读一下设置，和设置页保持同一个口径
            // —— 两边都走 AlarmScheduler.syncHourlyChime()。
            //
            // ⚠️ 读设置会阻塞（DataStore + runBlocking），
            //    但这里**已经在后台 Thread 里**，不阻塞主线程/首帧。
            AlarmScheduler.syncHourlyChime(this, isHourlyChimeEnabled())

            Log.i("OneTapStartup", "AlarmScheduler 耗时 ${SystemClock.uptimeMillis() - t2}ms")
        }.start()

        val t3 = SystemClock.uptimeMillis()
        Log.i(
            "OneTapStartup",
            "Application.onCreate 完成：总 ${t3 - PROCESS_START}ms " +
                    "(ImageLoader ${t1 - t0}ms)"
        )
    }

    override fun newImageLoader(): ImageLoader {
        return imageLoader
    }

    /**
     * 读用户设置：整点报时是否开启。
     *
     * ============================================================
     * ⚠️ 这个方法会阻塞当前线程
     * ============================================================
     *
     * 内部用 `runBlocking` 同步读 DataStore。
     * **只能在后台线程调用**（当前唯一调用点是 onCreate 里的
     * 那个 `Thread {}`）。
     *
     * 为什么不改成 suspend：调用点是一段普通的 `Thread {}` 代码，
     * 不是协程环境。改成协程要重写整个启动流程，
     * 而这里本来就在后台线程，没必要。
     *
     * ============================================================
     * 【为什么读失败按 true（开）处理】
     * ============================================================
     *
     * `Settings.hourlyChimeEnabled` 的默认值就是 `true`。
     * 如果因为 DataStore 还没准备好而读失败/超时，
     * 按默认值处理才和"全新安装"的行为一致。
     * （反过来按 false 处理的话，用户明明没关，功能却没了。）
     *
     * 而且这个判断只影响"是否注册闹钟"，
     * 真读错了 Service 内部还会再判断一次，不会念错。
     *
     * @return true = 开启（默认）；false = 用户已关闭
     */
    private fun isHourlyChimeEnabled(): Boolean {
        return try {
            runBlocking {
                withTimeoutOrNull(1500) {
                    SettingsRepository(this@OneTapApp)
                        .settings
                        .first()
                        .hourlyChimeEnabled
                }
            } ?: true       // 超时 → 按默认值（开）
        } catch (e: Exception) {
            Log.w("OneTapStartup", "读整点报时设置失败，按默认值（开）处理", e)
            true            // 读失败 → 按默认值（开）
        }
    }

    /**
     * 预加载常用资源
     */
    private fun preloadResources() {
        // 在这里可以预加载一些常用资源
        // 例如：默认图标、占位图等
    }
}