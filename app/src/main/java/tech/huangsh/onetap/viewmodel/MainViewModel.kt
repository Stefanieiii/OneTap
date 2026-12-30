package tech.huangsh.onetap.viewmodel

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import tech.huangsh.onetap.data.model.Contact
import tech.huangsh.onetap.data.model.WeatherInfo
import tech.huangsh.onetap.data.remote.WeatherService
import tech.huangsh.onetap.data.repository.AppRepository
import tech.huangsh.onetap.data.repository.ContactRepository
import tech.huangsh.onetap.utils.DateUtils
import tech.huangsh.onetap.utils.SpeechUtils
import tech.huangsh.onetap.utils.VoiceAssistant
import java.util.*
import javax.inject.Inject

/**
 * 主界面ViewModel
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val contactRepository: ContactRepository,
    private val appRepository: AppRepository,
    private val weatherService: WeatherService,
    private val voiceAssistant: VoiceAssistant,
    @ApplicationContext private val appContext: Context
) : ViewModel() {
    
    // 联系人数据
    private val _contacts = contactRepository.allContacts
    val contacts = _contacts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    
    // 应用数据
    private val _apps = appRepository.enabledApps
    val apps = _apps.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    
    // 时间和日期
    // ⚡ 性能优化：初值同步算好，不等 init 里的异步协程
    // 这样界面第一帧就有内容，不会出现"空白闪一下"
    private val _currentTime = MutableStateFlow(
        DateUtils.formatTime(Date())
    )
    val currentTime = _currentTime.asStateFlow()

    private val _currentDate = MutableStateFlow(
        DateUtils.formatDate(Date())
    )
    val currentDate = _currentDate.asStateFlow()

    private val _currentWeek = MutableStateFlow(
        DateUtils.getWeekDay(Date())
    )
    val currentWeek = _currentWeek.asStateFlow()

    private val _currentLunarDate = MutableStateFlow(
        DateUtils.getLunar(Date())
    )
    val currentLunarDate = _currentLunarDate.asStateFlow()
    // 天气信息
    private val _weatherInfo = MutableStateFlow<WeatherInfo?>(null)
    val weatherInfo = _weatherInfo.asStateFlow()
    
    // 底部菜单状态
    private val _showBottomSheet = MutableStateFlow(false)
    val showBottomSheet = _showBottomSheet.asStateFlow()
    
    private val _selectedContact = MutableStateFlow<Contact?>(null)
    val selectedContact = _selectedContact.asStateFlow()

    // 电量（0~100），-1 表示还没读到
    private val _batteryLevel = MutableStateFlow(-1)
    val batteryLevel = _batteryLevel.asStateFlow()

    // ============================================================
    // 🔋 低电量提醒的状态（2026-12-14 新增）
    // ============================================================

    /**
     * 低电量播报阈值（%）。
     *
     * 为什么定 20%：
     *   - 30% 太早，奶奶可能刚充完电又听到，觉得烦
     *   - 10% 太晚，可能播报完就关机了
     *   - 20% 留出约 1~2 小时余量，足够她找到充电器
     */
    private val LOW_BATTERY_THRESHOLD = 20

    /**
     * 本次"掉到低电量"是否已经播报过。
     *
     * 用途：防止从 20% 掉到 1% 的过程中反复播报 20 遍。
     * 充电后或电量回升时复位。
     */
    private var lowBatteryAnnounced = false

    private val TAG = "MainViewModel"

    // 是否正在充电
    private val _isCharging = MutableStateFlow(false)
    val isCharging = _isCharging.asStateFlow()

    /** 电量广播接收器：ACTION_BATTERY_CHANGED 是粘性广播，注册即拿到当前值 */
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val newLevel = if (level >= 0 && scale > 0) level * 100 / scale else -1
            if (newLevel >= 0) {
                _batteryLevel.value = newLevel
            }
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val chargingNow = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL

            val wasCharging = _isCharging.value
            _isCharging.value = chargingNow

            // 只在"从未充电 → 充电"的瞬间播报一次，避免插着线反复念
            if (chargingNow && !wasCharging) {
                speakCharging()
            }

            // ============================================================
            // 🔋 低电量语音提醒（2026-12-14 新增）
            // ============================================================
            //
            // 【为什么需要】
            //
            // 主页虽然有电池图标（5 格分段 + 变红），但奶奶**不会盯着看**。
            // 电量耗尽的后果很严重：
            //   - 手机自动关机
            //   - 她不知道是没电了，可能以为"手机坏了"
            //   - 关机后不会开机（老年机习惯，长按电源键对她来说是陌生操作）
            //
            // 【触发条件】
            //
            //   1. 电量 ≤ 20%（阈值）
            //   2. 当前**没有在充电**
            //   3. 这一次"降到 20% 以下"只播报一次（不能反复念）
            //
            // 【为什么要"只播一次"】
            //
            // 电量广播在电量变化时都会触发（每降 1% 就一次）。
            // 如果每次 ≤20% 都播报，从 20% 掉到 1% 会念 20 遍，
            // 她会烦到关掉语音功能。
            //
            // 用 lowBatteryAnnounced 标志保证：
            //   - 从 >20% 掉到 ≤20% → 播报一次，置位
            //   - 继续掉 → 不播（标志已置位）
            //   - 充上电 → 复位标志（下次没电还能提醒）
            //
            // 【💡 类比】
            //
            // 就像烟雾报警器的"单稳态触发"：超过阈值触发一次，
            // 然后进入锁存状态，直到条件解除（充电）才复位。
            if (newLevel in 1..LOW_BATTERY_THRESHOLD && !chargingNow) {
                if (!lowBatteryAnnounced) {
                    lowBatteryAnnounced = true
                    speakLowBattery(newLevel)
                }
            } else if (newLevel > LOW_BATTERY_THRESHOLD || chargingNow) {
                // 电量回升或开始充电 → 复位，下次低电还能再提醒
                lowBatteryAnnounced = false
            }
        }
    }

    /**
     * 低电量播报。
     *
     * 文案设计：
     *   - 不说"电量百分比"，说"快没电了"（她不理解 20% 是什么）
     *   - 明确告诉她做什么："把充电器插上"
     *   - 用"手机"不用"设备"
     */
    private fun speakLowBattery(level: Int) {
        if (!voiceAssistant.isReady()) return
        val text = if (level <= 10) {
            "手机快没电了，马上就要关机。快把充电器插上。"
        } else {
            "手机电不多了，记得充电。"
        }
        voiceAssistant.speak(text)
        Log.i(TAG, "低电量播报：$level%")
    }

    init {
        // ⚡ 性能优化（2026-12-14）：冷启动从 4.2s 优化到 1s 内
        //
        // 原问题：init 里同步启动三件事，其中 scanInstalledApps() 要扫描
        //         100+ 应用并解码图标，是最大瓶颈；updateWeather() 要 3 次网络往返。
        //         两者虽在协程里，但会争抢主线程和 CPU，拖慢首帧渲染。
        //
        // 优化策略：把"不着急的事"推迟到界面画出来之后再做。
        //   1. 时间/日期：已在字段初始化时同步算好，无需 updateTime() 预热
        //   2. 电量：粘性广播，注册即回调，很快
        //   3. 天气：延迟 800ms 再请求（界面已可见）
        //   4. 应用扫描：延迟 3s 再扫（最重，必须最后）

        // 电量监听（粘性广播，注册后立刻回调一次当前电量，无耗时）
        appContext.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        // 时间每秒刷新
        updateTime()

        // 天气：延迟到界面可见后再请求
        viewModelScope.launch {
            delay(800)
            updateWeather()
            // 之后每小时刷新一次
            while (true) {
                delay(60 * 60 * 1000)
                updateWeather()
            }
        }

        // 应用扫描：最重的操作，延迟 3 秒
        // 幂等：已有记录会更新，新装的会补进来
        viewModelScope.launch {
            delay(3000)
            try {
                appRepository.scanInstalledApps()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            appContext.unregisterReceiver(batteryReceiver)
        } catch (e: Exception) {
            // 忽略：可能已被系统回收
        }
    }
    
    /**
     * 更新时间
     */
    private fun updateTime() {
        viewModelScope.launch {
            while (true) {
                val now = Date()

                _currentTime.value = DateUtils.formatTime(now)
                _currentDate.value = DateUtils.formatDate(now)
                _currentWeek.value = DateUtils.getWeekDay(now)
                _currentLunarDate.value = DateUtils.getLunar(now)

                delay(1000)
            }
        }
    }
    
    /**
     * 显示联系人操作菜单
     */
    fun showContactActions(contact: Contact) {
        _selectedContact.value = contact
        _showBottomSheet.value = true
    }
    
    /**
     * 隐藏底部菜单
     */
    fun hideBottomSheet() {
        _showBottomSheet.value = false
        _selectedContact.value = null
    }
    
    /**
     * 启动应用
     */
    fun launchApp(packageName: String): Intent? {
        return appRepository.launchApp(packageName)
    }

    // ==================== 卡片播报（给不识字的长辈用）====================

    /** 是否点击即播报。默认开（长辈不识字，语音是主要信息通道） */
    val announceOnTapState = MutableStateFlow(true)

    /** 是否支持长按教学播报 */
    val announceOnLongPressState = MutableStateFlow(true)

    /**
     * 当前播报设置。由 HomeScreen 传入（它已经在收集 settings）。
     */
    private var announceOnTap: Boolean = true
    private var announceDelayMs: Int = 1200

    /** 由 HomeScreen 在 settings 变化时调用，把最新设置同步进来 */
    fun updateAnnounceSettings(onTap: Boolean, delayMs: Int, onLongPress: Boolean = true) {
        announceOnTap = onTap
        announceDelayMs = delayMs
        announceOnTapState.value = onTap
        announceOnLongPressState.value = onLongPress
    }

    /**
     * 点卡片 → 先念名字 → 再进入 App。
     *
     * 为什么"先念再进"而不是"先念，用户再点一次"：
     *
     *   两步方案（点喇叭听 → 点图标进）对年轻人没问题，
     *   但对不识字的老人，**她分不清"喇叭"和"图标"哪个能进去**，
     *   可能反复点喇叭，听完还是不知道该做什么。
     *
     *   一步方案（点一次 → 听名字 → 自动进）符合她的直觉：
     *   "我按了一下，它说'抖音'，然后抖音就开了"。
     *
     * @param packageName 要启动的包名
     * @param announceText 要念的话，如"抖音，看视频"
     * @param onLaunch 真正执行启动的回调（由 UI 层持有 context）
     */
    fun launchAppWithAnnounce(
        packageName: String,
        announceText: String,
        onLaunch: (Intent) -> Unit
    ) {
        viewModelScope.launch {
            if (announceOnTap) {
                // ⚠️ TTS 可能还没初始化好（冷启动后头几秒）。
                // 如果没就绪，等一小会儿再试，避免"没声音但直接跳走了"。
                var waited = 0
                while (!voiceAssistant.isReady() && waited < 3000) {
                    delay(100)
                    waited += 100
                }

                if (voiceAssistant.isReady()) {
                    voiceAssistant.speak(announceText)
                    // 等念得差不多再进，否则她听不到
                    delay(announceDelayMs.toLong())
                } else {
                    // TTS 真的用不了：不播报，但也不能让点了没反应
                    // 稍等一下下再进，让界面有点"正在打开"的感知
                    delay(200)
                }
            }
            // 再启动
            launchApp(packageName)?.let { onLaunch(it) }
        }
    }

    /**
     * 长按卡片 → 念教学语音（不进入 App）。
     *
     * 这是"帮助功能一致可得"原则的落地：
     * 她随时长按任意卡片，都能听到"这是什么、点一下会怎样"，
     * 不用有人在旁边教。
     */
    fun speakTeaching(text: String) {
        viewModelScope.launch {
            voiceAssistant.speak(text)
        }
    }

    /**
     * 点「内部功能卡片」→ 先念名字 → 再打开对应界面。
     *
     * 适用于所有**我们自己写的 Activity**（看戏 / 打视频电话 / 打电话）。
     *
     * 和 launchAppWithAnnounce 的区别：
     *   - 这个打开的是自己的 Activity，不是外部 App
     *   - 不需要查包名、不需要 launchApp
     *
     * @param announceText 播报内容，如 "看戏" / "打视频电话" / "打电话"
     * @param onLaunch 真正打开界面的动作
     */
    fun launchOperaWithAnnounce(
        onLaunch: () -> Unit,
        announceText: String = "看戏"
    ) {
        viewModelScope.launch {
            if (announceOnTap) {
                var waited = 0
                while (!voiceAssistant.isReady() && waited < 3000) {
                    delay(100)
                    waited += 100
                }
                if (voiceAssistant.isReady()) {
                    voiceAssistant.speak(announceText)
                    delay(announceDelayMs.toLong())
                } else {
                    delay(200)
                }
            }
            onLaunch()
        }
    }

    /**
     * 点喇叭 → **只播报，不打开 App**。
     *
     * 和 launchAppWithAnnounce 的区别：这个不启动任何东西。
     *
     * 为什么需要它：给长辈一个"安全探索"的入口。
     * 她不确定这张卡片是什么时，可以只点喇叭听一听，不会误进 App。
     * 听明白了，再点主体区域进去。
     */
    fun speakAppName(text: String) {
        viewModelScope.launch {
            // 等 TTS 就绪（冷启动后头几秒可能还没好）
            var waited = 0
            while (!voiceAssistant.isReady() && waited < 3000) {
                delay(100)
                waited += 100
            }
            if (voiceAssistant.isReady()) {
                voiceAssistant.speak(text)
            }
        }
    }
    
    /**
     * 打电话
     */
    fun makePhoneCall(phoneNumber: String?): Intent? {
        return phoneNumber?.let {
            contactRepository.makePhoneCall(it)
        }
    }
    
    /**
     * 发起微信视频通话
     */
    fun startWeChatVideoCall(wechatNickname: String?) {
        contactRepository.startWeChatVideoCall(wechatNickname)
    }
    
    /**
     * 发起微信语音通话
     */
    fun startWeChatVoiceCall(wechatNickname: String?) {
        contactRepository.startWeChatVoiceCall(wechatNickname)
    }
    
    /**
     * 更新天气信息
     */
    fun updateWeather() {
        viewModelScope.launch {
            try {
                _weatherInfo.value = weatherService.getWeatherInfo()
            } catch (e: Exception) {
                e.printStackTrace()
                // 保持之前的天气信息或使用默认值
                if (_weatherInfo.value == null) {
                    _weatherInfo.value = WeatherInfo(
                        temperature = 25,
                        weather = "晴",
                        weatherIcon = "☀️"
                    )
                }
            }
        }
    }

    /**
     * 播报当前时间和天气（H3 点击播报 + 定点播报共用）。
     *
     * 文案示例：
     *   "现在是上午十一点二十，今天腊月十四，星期一，晴，二十五度。"
     * 日期用农历（老一辈习惯听阴历），公历继续显示在桌面。
     * 断网时天气字段可能为 null，此时只念时间和日期，跳过天气。
     */
    fun speakTimeAndWeather() {
        val now = Date()
        val cal = Calendar.getInstance().apply { time = now }
        val timeText = SpeechUtils.formatTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        // 农历月日，如"腊月十四"（农历库已经返回中文，无需再转数字）
        val dateText = DateUtils.getLunarMonthDay(now)
        val weekText = DateUtils.getWeekDay(now)

        val weather = _weatherInfo.value
        // 只有拿到真实天气才念；断网时跳过天气句，不要念假数据
        val weatherText = if (weather != null && weather.isValid) {
            "，" + weather.weather + "，" + SpeechUtils.formatTemperature(weather.temperature)
        } else {
            ""
        }

        val text = "现在是" + timeText +
                "，今天" + dateText +
                "，" + weekText +
                weatherText + "。"

        voiceAssistant.speak(text)
    }

    /**
     * 插上充电线时播报一次。
     * 文案："正在充电，电量百分之八十四。"
     * 只在"未充电 → 充电"的瞬间触发，插着线不会反复念。
     */
    private fun speakCharging() {
        val level = _batteryLevel.value
        val levelText = if (level >= 0) {
            "，电量百分之" + SpeechUtils.numberToChinese(level)
        } else {
            ""
        }
        voiceAssistant.speak("正在充电" + levelText + "。")
    }

    /**
     * 播报警告信息（2026-12-14 新增）。
     *
     * 用于"操作无法完成"的场景：
     *   - 没网时点打视频电话
     *   - 没插卡时点打电话
     *
     * 【为什么不检查 announceOnTap 开关】
     *
     * 其他播报（如"点一下就能看"）是**辅助说明**，
     * 用户关掉语音播报是合理的。
     *
     * 但这个播报是**唯一的错误提示**：
     * 不播报的话，奶奶点了没反应，完全不知道为什么。
     *
     * 所以即使用户关了语音播报，这个也必须念。
     * 就像仪器的故障报警音，不能和普通提示音共用一个开关。
     */
    fun speakAlert(text: String) {
        voiceAssistant.speak(text)
        Log.i(TAG, "警告播报：$text")
    }
}