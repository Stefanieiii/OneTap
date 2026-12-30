package tech.huangsh.onetap.viewmodel

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tech.huangsh.onetap.data.model.ContrastMode
import tech.huangsh.onetap.data.model.FontSize
import tech.huangsh.onetap.data.model.ThemeMode
import tech.huangsh.onetap.data.repository.SettingsRepository
import tech.huangsh.onetap.utils.LauncherUtils
import tech.huangsh.onetap.utils.VoiceAssistant
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    @ApplicationContext private val context: Context,
    private val voiceAssistant: VoiceAssistant
) : ViewModel() {
    
    val settings = settingsRepository.settings
    
    private val _isLauncherMode = MutableStateFlow(false)
    val isLauncherMode: StateFlow<Boolean> = _isLauncherMode

    private val _isDefaultLauncher = MutableStateFlow(false)
    val isDefaultLauncher: StateFlow<Boolean> = _isDefaultLauncher

    init {
        checkLauncherMode()
        checkDefaultLauncherStatus()
    }
    
    /**
     * 检查是否是默认桌面
     */
    private fun checkLauncherMode() {
        viewModelScope.launch {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            _isLauncherMode.value = am.isLowRamDevice // Simplified check
        }
    }
    
    /**
     * 检查默认启动器状态
     */
    private fun checkDefaultLauncherStatus() {
        viewModelScope.launch {
            val isDefault = LauncherUtils.isDefaultLauncher(context)
            _isDefaultLauncher.value = isDefault
            settingsRepository.updateIsDefaultLauncher(isDefault)
        }
    }
    
    /**
     * 更新语音辅助开关
     */
    fun updateVoiceAssistantEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateVoiceEnabled(enabled)
        }
    }
    
    /**
     * 更新语音反馈开关
     */
    fun updateVoiceFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateVoiceEnabled(enabled)
        }
    }
    
    /**
     * 更新语音速度
     */
    fun updateVoiceSpeed(speed: Float) {
        viewModelScope.launch {
            settingsRepository.updateVoiceSpeed(speed)
        }
    }
    
    /**
     * 更新语音音量
     */
    fun updateVoiceVolume(volume: Float) {
        viewModelScope.launch {
            settingsRepository.updateVoiceVolume(volume)
        }
    }
    
    /**
     * 更新字体大小
     */
    fun updateFontSize(size: FontSize) {
        viewModelScope.launch {
            settingsRepository.updateFontSize(size)
        }
    }
    
    /**
     * 更新对比度
     */
    fun updateContrastMode(highContrast: Boolean) {
        viewModelScope.launch {
            val mode = if (highContrast) ContrastMode.HIGH else ContrastMode.NORMAL
            settingsRepository.updateContrastMode(mode)
        }
    }
    
    /**
     * 更新主题模式
     */
    fun updateThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.updateThemeMode(themeMode)
        }
    }
    
    /**
     * 更新开机自启动
     */
    fun updateAutoStartEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAutoStartEnabled(enabled)
        }
    }
    
    /**
     * 测试语音
     */
    fun testVoice() {
        voiceAssistant.speak("您好，我是一键通，很高兴为您服务！")
    }
    
    /**
     * 退出到系统桌面
     */
    fun exitToSystemDesktop() {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
    
    /**
     * 退出桌面启动器模式
     */
    fun exitLauncherMode() {
        LauncherUtils.exitLauncherMode(context)
    }
    
    /**
     * 打开默认应用设置
     */
    fun openDefaultAppSettings() {
        LauncherUtils.openDefaultAppSettings(context)
    }
    
    /**
     * 触发默认桌面选择器
     */
    fun triggerDefaultLauncherChooser() {
        LauncherUtils.triggerDefaultLauncherChooser(context)
    }
    
    /**
     * 重置为系统默认桌面
     */
    fun resetToSystemLauncher() {
        LauncherUtils.resetToSystemLauncher(context)
    }
    
    /**
     * 更新桌面启动器相关设置
     */
    fun updateShowExitLauncher(show: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateShowExitLauncher(show)
        }
    }
    
    fun updateLauncherExitConfirmation(needConfirmation: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateLauncherExitConfirmation(needConfirmation)
        }
    }

    // ===== 卡片播报（给不识字的长辈用）=====

    fun updateAnnounceOnTap(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAnnounceOnTap(enabled)
        }
    }

    // ===== 整点报时（2026-12-14 新增）=====

    fun updateHourlyChimeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateHourlyChimeEnabled(enabled)

            // ============================================================
            // 🔴 2026-12-16 修改：关掉时**真的取消闹钟**，不再空跑
            // ============================================================
            //
            // 【以前的做法】
            //
            // 不管开还是关，都调 scheduleHourlyChime() 把闹钟重新注册一遍。
            // 理由写在旧注释里："保持闹钟一直在，让 Service 每次读设置判断，
            // 逻辑更简单。"
            //
            // 这个理由本身成立，但代价是：
            //   用户关掉后，闹钟**依然每小时触发一次** →
            //   系统拉起 HourlyChimeService → 读设置 → 发现关闭 → 跳过
            //   → 每小时白跑 ≈ 80ms
            //
            // 纯浪费。用户明确说"关了"，那就该真的关掉。
            //
            // 【现在的做法】
            //
            // 开 → 注册闹钟
            // 关 → 取消闹钟（系统压根不会唤醒 Service）
            //
            // ⚠️ 配套改动：OneTapApp.onCreate 也必须按设置判断，
            //    否则用户关掉后一重启 App，闹钟又被注册回来了。
            //    两边都用 AlarmScheduler.syncHourlyChime() 保持一致。
            tech.huangsh.onetap.utils.AlarmScheduler.syncHourlyChime(context, enabled)

            android.util.Log.i(
                "SettingsViewModel",
                "整点报时开关 → $enabled，闹钟已${if (enabled) "注册" else "取消"}"
            )
        }
    }

    // ===== 通话结束回桌面（2026-12-14 新增）=====

    /**
     * 更新"通话结束回桌面"开关。
     *
     * ⚠️ 这个开关只是**记录意愿**，真正生效还需要用户在系统设置里
     *    开启无障碍服务。UI 层会提示这一点。
     */
    fun updateCallEndHomeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateCallEndHomeEnabled(enabled)
        }
    }

    /**
     * 检查无障碍服务是否已开启（供 UI 提示用）。
     */
    fun isCallEndHomeServiceEnabled(): Boolean {
        return tech.huangsh.onetap.service.CallEndHomeService.isEnabled(context)
    }

    /**
     * 打开系统无障碍设置页。
     */
    fun openAccessibilitySettings() {
        tech.huangsh.onetap.service.CallEndHomeService.openAccessibilitySettings(context)
    }

    fun updateChimeHours(startHour: Int, endHour: Int) {
        viewModelScope.launch {
            settingsRepository.updateChimeHours(startHour, endHour)
            // 时间段变了，闹钟本身不用重注册（每小时都会触发），
            // Service 下次触发时会读到新设置
        }
    }

    fun updateAnnounceDelayMs(delayMs: Int) {
        viewModelScope.launch {
            settingsRepository.updateAnnounceDelayMs(delayMs)
        }
    }

    fun updateAnnounceOnLongPress(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAnnounceOnLongPress(enabled)
        }
    }
    
    /**
     * 刷新默认启动器状态
     */
    fun refreshDefaultLauncherStatus() {
        checkDefaultLauncherStatus()
    }
    
    /**
     * 朗读界面元素
     */
    suspend fun speakElement(elementName: String) {
        if (settings.first().voiceFeedbackEnabled) {
            voiceAssistant.speak(elementName)
        }
    }

    override fun onCleared() {
        super.onCleared()
        // VoiceAssistant 已改为单例，生命周期由 Hilt 管理，此处不再 shutdown
    }
}