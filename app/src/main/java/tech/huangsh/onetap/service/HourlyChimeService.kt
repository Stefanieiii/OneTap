package tech.huangsh.onetap.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tech.huangsh.onetap.data.repository.SettingsRepository
import tech.huangsh.onetap.utils.AlarmScheduler
import tech.huangsh.onetap.utils.DateUtils
import tech.huangsh.onetap.utils.SpeechUtils
import tech.huangsh.onetap.utils.VoiceAssistant
import java.util.Calendar
import javax.inject.Inject

/**
 * 整点报时服务。
 *
 * ============================================================
 * 【为什么需要整点报时】
 * ============================================================
 *
 * 老人对时间的感觉和年轻人不同：
 *   - 年轻人：看手机、看手表，随时知道几点
 *   - 老人：手机揣兜里、放桌上，不一定看得到
 *
 * 尤其奶奶在家里做家务、晒太阳、串门时，
 * 知道"现在几点了"能帮她安排吃饭、吃药、睡觉。
 *
 * 老式挂钟会整点敲钟（当当当），这个功能就是**电子版的敲钟**。
 *
 * ============================================================
 * 【为什么做成独立 Service 而不是在主 App 里计时】
 * ============================================================
 *
 * 1. 主 App 可能被系统杀掉（MIUI 尤其激进）
 *    Service + AlarmManager 更可靠
 *
 * 2. 报时不需要界面
 *    拉起 Service → 说一句话 → 自己停掉，几乎不耗电
 *
 * 3. 与定点播报（TimeWeatherSpeakService）复用同一套调度思路
 *
 * ============================================================
 * 【💡 类比】
 * ============================================================
 *
 * 这就像一个**独立的定时器电路**：
 *   - AlarmManager = 晶振 + 计数器（负责数时间）
 *   - 本 Service    = 输出级（负责响铃）
 *
 * 计数器不依赖主电路是否工作，所以主电路休眠了照样能响。
 */
@AndroidEntryPoint
class HourlyChimeService : Service() {

    /**
     * TTS 播报器（Hilt 全局单例）。
     *
     * ============================================================
     * 🔴 2026-12-16 改：从"手动 new"改成 Hilt 注入
     * ============================================================
     *
     * 【以前是什么样】
     *
     *     private var voiceAssistant: VoiceAssistant? = null
     *
     *     override fun onCreate() {
     *         voiceAssistant = VoiceAssistant(this)   // ← 手动造一个
     *     }
     *
     * 【为什么要改】
     *
     * `VoiceAssistant` 类上标了 `@Singleton` —— Hilt 在**全进程**只维护
     * 一个实例。而手动 `new` 会绕过 Hilt，**另外造出第二个**。
     *
     * 结果：进程里同时存在 2 个 `TextToSpeech` 引擎，
     *      各自去绑定一次系统 TTS 服务（com.xiaomi.mibrain.speech），
     *      重复占内存、重复跨进程绑定。
     *
     * 【现在】
     *
     * 用 Hilt 注入，和 `TimeWeatherSpeakService` 保持一致 ——
     * 全进程共用同一个 TTS 实例。
     *
     * ⚠️ 配套注意：改单例后，`onDestroy` 里**不能再 shutdown()**，
     *    因为那是全局共用的引擎。详见 onDestroy 的注释。
     */
    @Inject
    lateinit var voiceAssistant: VoiceAssistant

    /**
     * 报时工作用的协程作用域（IO 线程池）。
     *
     * ⚠️ 为什么必须自己开作用域，不能用主线程：
     *    见 onStartCommand 里的详细说明。
     *
     * 用 SupervisorJob：单个报时任务失败不影响其他任务。
     * 用 Dispatchers.IO：等 TTS 是"等待"而非"计算"，不该占 CPU 线程池。
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "整点报时服务启动")
        // ⚠️ 这里不再 new VoiceAssistant —— Hilt 会自动注入
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // ============================================================
        // 🔴 2026-12-16 修复：耗时工作全部挪出主线程
        // ============================================================
        //
        // 【以前的问题】
        //
        // 这个方法（以及它调用的所有东西）跑在**进程主线程** ——
        // 也就是和界面同一个线程。而旧代码在这里做了三件耗时的事：
        //
        //     runBlocking 读 DataStore       最多 2 秒
        //     Thread.sleep 轮询等 TTS 就绪   最多 3 秒
        //     Thread.sleep 等 TTS 念完       3 秒
        //     ─────────────────────────────────────
        //     合计                           最多 8 秒
        //
        // 后果：整点报时触发的那一瞬间，如果奶奶正好在桌面上
        //      滑动或点卡片，**界面会僵住最多 8 秒**。
        //      严重时还会弹"应用无响应"对话框 —— 她会以为手机坏了。
        //
        // 一天报 16 次（默认 6~21 点），长期跑迟早撞上。
        //
        // 【为什么以前误判为没问题】
        //
        // 旧注释写着"这是一个独立的后台 Service，没有界面，
        // 阻塞几百毫秒完全无感"。
        //
        // 前半句对（确实是独立 Service），**后半句错**：
        // Service 的 onStartCommand / onCreate 回调默认就跑在
        // **主线程**。Service ≠ 后台线程。这是 Android 新手的经典坑。
        //
        // 【现在怎么做】
        //
        // onStartCommand 只负责"接活"，**立刻返回**，主线程零阻塞；
        // 真正的报时工作丢进 IO 线程池的协程里执行。
        //
        // 这样无论报时逻辑多慢，奶奶的桌面都不会卡。
        scope.launch {
            try {
                doChime()
            } catch (e: Exception) {
                Log.e(TAG, "整点报时异常", e)
            } finally {
                // 无论成功失败都要停掉自己，避免服务常驻耗电
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    /**
     * 真正的报时逻辑。**在 IO 线程执行，可以放心阻塞/等待。**
     *
     * 所有原来的 `Thread.sleep` 都换成了 `delay` ——
     * 语义一样（等一会儿），但 `delay` 不占线程，`Thread.sleep` 会占。
     */
    private suspend fun doChime() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        Log.i(TAG, "整点报时触发：$hour 点")

        // ============================================================
        // 读取用户设置
        // ============================================================
        //
        // 现在是 suspend 环境，不需要 runBlocking 了 ——
        // 直接 withTimeoutOrNull 挂起等待即可，不阻塞任何线程。
        val settings = try {
            withTimeoutOrNull(2000) {
                val repo = SettingsRepository(applicationContext)
                repo.settings.first()
            }
        } catch (e: Exception) {
            Log.w(TAG, "读设置失败，用默认值", e)
            null
        }

        // 开关关闭 → 不报
        if (settings != null && !settings.hourlyChimeEnabled) {
            // ============================================================
            // 自愈兜底（2026-12-16 新增）
            // ============================================================
            //
            // 正常情况下，用户一关开关，SettingsViewModel 就已经把闹钟
            // 取消掉了，根本轮不到这里执行。
            //
            // 但如果出现下面这些情况，闹钟会"漏网"：
            //   - 用户在**旧版本**关的（那时关闭不取消闹钟）
            //   - 某个注册路径漏了判断
            //   - 系统/备份恢复了旧的闹钟
            //
            // 所以这里再兜一道：既然已经确认是关的，
            // 就顺手把闹钟删掉，下次系统压根不会唤醒本服务。
            //
            // 这是**幂等**的，重复调用无副作用。
            Log.i(TAG, "整点报时已关闭 → 顺手取消闹钟（自愈）")
            AlarmScheduler.cancelHourlyChime(applicationContext)
            return
        }

        // 不在时间段内 → 不报
        val startHour = settings?.chimeStartHour ?: DEFAULT_START_HOUR
        val endHour = settings?.chimeEndHour ?: DEFAULT_END_HOUR
        if (!isInChimeRange(hour, startHour, endHour)) {
            Log.i(TAG, "当前 $hour 点不在报时范围（$startHour~$endHour），跳过")
            return
        }

        // ⚠️ 用 ::voiceAssistant.isInitialized 而不是 == null：
        //    Hilt 注入的是**非空**的 lateinit 类型，Kotlin 编译器认为
        //    它永远不可能为 null（写成 == null 只会得到一条"条件恒假"警告）。
        //    用 isInitialized 检查"是否真的注入完成"才准确。
        if (!::voiceAssistant.isInitialized) {
            Log.w(TAG, "voiceAssistant 未注入，跳过本次报时")
            return
        }
        val tts = voiceAssistant

        // 等 TTS 初始化（冷启动时可能需要几百毫秒）
        // ⚠️ 用 delay 而不是 Thread.sleep
        var waited = 0
        while (!tts.isReady() && waited < TTS_WAIT_MS) {
            delay(POLL_INTERVAL_MS.toLong())
            waited += POLL_INTERVAL_MS
        }

        if (!tts.isReady()) {
            Log.w(TAG, "TTS 未就绪，跳过本次报时")
            return
        }

        tts.speak(buildChimeText(hour))

        // 给 TTS 留出念完的时间再停服务
        // ⚠️ 同样用 delay 而不是 Thread.sleep
        delay(SPEAK_HOLD_MS.toLong())
    }

    /**
     * 判断当前小时是否在报时范围内。
     *
     * ⚠️ 要处理"跨零点"的情况：
     *    如果用户设置 22 点 ~ 6 点（晚上报），startHour > endHour，
     *    这时范围是 [22, 23] ∪ [0, 6]，不能简单用 in 判断。
     *
     * 例如：start=22, end=6
     *   hour=23 → 23 >= 22 ✓ 应该报
     *   hour=3  → 3 <= 6   ✓ 应该报
     *   hour=12 → 都不满足  ✗ 不该报
     */
    private fun isInChimeRange(hour: Int, startHour: Int, endHour: Int): Boolean {
        return if (startHour <= endHour) {
            // 正常范围，如 6~21
            hour in startHour..endHour
        } else {
            // 跨零点，如 22~6
            hour >= startHour || hour <= endHour
        }
    }

    /**
     * 生成报时文案。
     *
     * 【设计原则】
     *
     * 1. 用 12 小时制 + "上午/下午" —— 老人更习惯
     *    不说"14 点"，说"下午两点"
     *
     * 2. 整点特殊处理
     *    12 点 → "中午十二点"（不是"下午十二点"）
     *    0 点  → "半夜十二点"（不是"上午零点"）
     *
     * 3. 深夜不报时（见 shouldChime）
     */
    private fun buildChimeText(hour24: Int): String {
        val (period, hour12) = when (hour24) {
            0 -> "半夜" to 12
            1, 2, 3, 4, 5 -> "凌晨" to hour24
            6, 7, 8, 9, 10, 11 -> "上午" to hour24
            12 -> "中午" to 12
            13, 14, 15, 16, 17 -> "下午" to (hour24 - 12)
            else -> "晚上" to (hour24 - 12)
        }
        val hourText = SpeechUtils.numberToChinese(hour12)
        return "现在${period}${hourText}点。"
    }

    override fun onDestroy() {
        // 先取消协程：否则协程可能在服务销毁后还去调 speak()
        scope.cancel()

        // ============================================================
        // 🔴 2026-12-16：这里**不再** shutdown TTS
        // ============================================================
        //
        // 【以前为什么写 shutdown】
        //
        // 以前 `voiceAssistant` 是本服务**手动 new 出来的私有实例**：
        //
        //     private var voiceAssistant: VoiceAssistant? = null
        //     onCreate() { voiceAssistant = VoiceAssistant(this) }
        //
        // 私有的东西，服务死了就该关掉 —— 那时候 shutdown() 是对的。
        //
        // 【为什么现在必须删掉】
        //
        // 现在改成了 Hilt 单例（`@Inject`），它是**全进程共用**的：
        //     - 桌面卡片的点击播报
        //     - 定点播报（TimeWeatherSpeakService）
        //     - 设置页的"试听"按钮
        // 用的都是这**同一个**实例。
        //
        // 如果这里还 shutdown()，后果就是：
        //
        //     整点报时念完 → 服务销毁 → **全局 TTS 引擎被关掉**
        //     → 之后奶奶点任何卡片的喇叭都没声音
        //     → 直到 App 进程被杀重启才恢复
        //
        // 也就是说：**每小时整点，都会把整个 App 的语音弄哑一次。**
        //
        // 【正确做法】
        //
        // 什么都不做。单例的生命周期由 Hilt 容器管理，
        // 不需要（也不允许）由某个 Service 来关闭。
        //
        // 参考正确范例：`TimeWeatherSpeakService.onDestroy` 里
        // 也没有 shutdown，只 cancel 自己的 scope。
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "HourlyChime"

        /** 默认报时起始（6 点，符合农村早起作息） */
        private const val DEFAULT_START_HOUR = 6

        /** 默认报时结束（21 点，之后不报避免吵醒） */
        private const val DEFAULT_END_HOUR = 21

        /** 等 TTS 初始化就绪的最长时间（毫秒） */
        private const val TTS_WAIT_MS = 3000

        /** 轮询 TTS 就绪状态的间隔（毫秒） */
        private const val POLL_INTERVAL_MS = 100

        /**
         * 念完之后保留服务的时间（毫秒）。
         *
         * 为什么需要：`speak()` 是**异步**的，调用后立刻返回。
         * 如果马上 `stopSelf()`，服务销毁时会带走 TTS，
         * 话可能只念了一半就断了。
         */
        private const val SPEAK_HOLD_MS = 3000

        /**
         * 判断当前小时是否应该报时。
         *
         * 【为什么深夜不报】
         *
         * 晚上 10 点到早上 6 点是睡眠时间。
         * 半夜突然说话会把人吵醒 —— 这比不报时糟糕得多。
         *
         * 用户如果确实需要夜间报时（比如起夜看时间），
         * 可以在设置里改这个范围。
         */
        fun shouldChime(hour24: Int): Boolean {
            return hour24 in 6..21
        }

        /**
         * 启动一次报时（供 AlarmManager 的 PendingIntent 调用）。
         */
        fun start(context: Context) {
            try {
                val intent = Intent(context, HourlyChimeService::class.java)
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "启动整点报时失败", e)
            }
        }
    }
}
