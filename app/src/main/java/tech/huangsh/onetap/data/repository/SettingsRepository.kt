package tech.huangsh.onetap.data.repository

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import tech.huangsh.onetap.data.model.ContrastMode
import tech.huangsh.onetap.data.model.FontSize
import tech.huangsh.onetap.data.model.Settings
import tech.huangsh.onetap.data.model.ThemeMode
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 扩展DataStore
 */
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * 设置数据仓库
 */
class SettingsRepository(private val context: Context) {
    private val dataStore = context.dataStore

    // 键定义
    companion object {
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val FONT_SIZE = stringPreferencesKey("font_size")
        val CONTRAST_MODE = stringPreferencesKey("contrast_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAUNCHER_MODE = booleanPreferencesKey("launcher_mode")
        val FLOATING_BALL_ENABLED = booleanPreferencesKey("floating_ball_enabled")
        val AUTO_START_ENABLED = booleanPreferencesKey("auto_start_enabled")
        val PASSWORD = stringPreferencesKey("password")
        val IS_DEFAULT_LAUNCHER = booleanPreferencesKey("is_default_launcher")
        val SHOW_EXIT_LAUNCHER = booleanPreferencesKey("show_exit_launcher")
        val LAUNCHER_EXIT_CONFIRMATION = booleanPreferencesKey("launcher_exit_confirmation")

        // 卡片播报（给不识字的长辈用）
        val ANNOUNCE_ON_TAP = booleanPreferencesKey("announce_on_tap")
        val ANNOUNCE_DELAY_MS = intPreferencesKey("announce_delay_ms")
        val ANNOUNCE_ON_LONG_PRESS = booleanPreferencesKey("announce_on_long_press")

    // ===== 整点报时（2026-12-14 新增）=====
    val HOURLY_CHIME_ENABLED = booleanPreferencesKey("hourly_chime_enabled")
    val CHIME_START_HOUR = intPreferencesKey("chime_start_hour")
    val CHIME_END_HOUR = intPreferencesKey("chime_end_hour")

    // ===== 通话结束回桌面（2026-12-14 新增）=====
    val CALL_END_HOME_ENABLED = booleanPreferencesKey("call_end_home_enabled")
    }

    // 语音设置
    val voiceEnabled: Flow<Boolean> = dataStore.data.map { it[VOICE_ENABLED] ?: true }
    val voiceSpeed: Flow<Float> = dataStore.data.map { it[VOICE_SPEED] ?: 1.0f }
    val voiceVolume: Flow<Float> = dataStore.data.map { it[VOICE_VOLUME] ?: 0.8f }

    // 显示设置
    val fontSize: Flow<FontSize> = dataStore.data.map { 
        FontSize.valueOf(it[FONT_SIZE] ?: FontSize.MEDIUM.name) 
    }
    val contrastMode: Flow<ContrastMode> = dataStore.data.map { 
        ContrastMode.valueOf(it[CONTRAST_MODE] ?: ContrastMode.NORMAL.name) 
    }
    val themeMode: Flow<ThemeMode> = dataStore.data.map { 
        ThemeMode.valueOf(it[THEME_MODE] ?: ThemeMode.BLUE.name) 
    }

    // 系统设置
    val launcherMode: Flow<Boolean> = dataStore.data.map { it[LAUNCHER_MODE] ?: true }

    /**
     * 悬浮「回家」按钮开关。
     *
     * ============================================================
     * ⚠️ 2026-12-16 说明：**当前没有任何界面在用这个开关**
     * ============================================================
     *
     * 【为什么留着】
     *
     * 悬浮按钮目前是**全自动**的，不需要用户拨开关：
     *   - 进抖音 → 自动显示（抖音吃掉 Home 键，需要它救命）
     *   - 回到桌面 → 自动隐藏
     *   - 进戏曲页 → 自动隐藏（避免挡住喇叭）
     * 逻辑见 `FloatingHomeService` + `ForegroundAppDetector`。
     *
     * 所以设置页里没有对应 UI，这个字段是**历史遗留**。
     * 之所以没删：将来如果家属想"彻底关掉悬浮按钮"，
     * 加个开关直接用这里就行，数据层是完整的。
     *
     * ============================================================
     * 🔴 踩坑警告：DataStore("settings") ≠ SharedPreferences("settings")
     * ============================================================
     *
     * 这个值存在 **DataStore**（文件 `files/datastore/settings.preferences_pb`）。
     *
     * 而 `shared_prefs/settings.xml` 是**另一个完全不同的东西** ——
     * 只是名字碰巧也叫 "settings"。
     *
     * 曾经 `SettingsViewModel.loadFloatingBallSetting()` 就踩了这个坑：
     *
     *     context.getSharedPreferences("settings", MODE_PRIVATE)
     *         .getBoolean("floating_ball_enabled", false)   // ← 读错介质！
     *
     * 那个 XML 全项目没人写，所以永远返回默认 `false`。
     * 幸好当时没有任何界面消费它，否则会出现
     * "悬浮球开关永远显示关闭、点了也打不开"。
     *
     * 那段错误代码已于 2026-12-16 删除。
     * **要读这个值，请走 DataStore，不要用 getSharedPreferences("settings")。**
     */
    val floatingBallEnabled: Flow<Boolean> = dataStore.data.map { it[FLOATING_BALL_ENABLED] ?: true }
    val autoStartEnabled: Flow<Boolean> = dataStore.data.map { it[AUTO_START_ENABLED] ?: true }
    val password: Flow<String> = dataStore.data.map { it[PASSWORD] ?: "123456" }
    
    // 桌面启动器设置
    val isDefaultLauncher: Flow<Boolean> = dataStore.data.map { it[IS_DEFAULT_LAUNCHER] ?: false }
    val showExitLauncher: Flow<Boolean> = dataStore.data.map { it[SHOW_EXIT_LAUNCHER] ?: true }
    val launcherExitConfirmation: Flow<Boolean> = dataStore.data.map { it[LAUNCHER_EXIT_CONFIRMATION] ?: true }

    // 获取所有设置
    val settings: Flow<Settings> = dataStore.data.map { preferences ->
        Settings(
            voiceEnabled = preferences[VOICE_ENABLED] ?: true,
            voiceSpeed = preferences[VOICE_SPEED] ?: 1.0f,
            voiceVolume = preferences[VOICE_VOLUME] ?: 0.8f,
            fontSize = FontSize.valueOf(preferences[FONT_SIZE] ?: FontSize.MEDIUM.name),
            contrastMode = ContrastMode.valueOf(preferences[CONTRAST_MODE] ?: ContrastMode.NORMAL.name),
            themeMode = ThemeMode.valueOf(preferences[THEME_MODE] ?: ThemeMode.BLUE.name),
            launcherMode = preferences[LAUNCHER_MODE] ?: true,
            floatingBallEnabled = preferences[FLOATING_BALL_ENABLED] ?: true,
            autoStartEnabled = preferences[AUTO_START_ENABLED] ?: true,
            password = preferences[PASSWORD] ?: "123456",
            isDefaultLauncher = preferences[IS_DEFAULT_LAUNCHER] ?: false,
            showExitLauncher = preferences[SHOW_EXIT_LAUNCHER] ?: true,
            launcherExitConfirmation = preferences[LAUNCHER_EXIT_CONFIRMATION] ?: true,
            announceOnTap = preferences[ANNOUNCE_ON_TAP] ?: true,
            announceDelayMs = preferences[ANNOUNCE_DELAY_MS] ?: 1200,
            announceOnLongPress = preferences[ANNOUNCE_ON_LONG_PRESS] ?: true,
            hourlyChimeEnabled = preferences[HOURLY_CHIME_ENABLED] ?: true,
            chimeStartHour = preferences[CHIME_START_HOUR] ?: 6,
            chimeEndHour = preferences[CHIME_END_HOUR] ?: 21,
            callEndHomeEnabled = preferences[CALL_END_HOME_ENABLED] ?: false
        )
    }

    // 更新设置
    suspend fun updateVoiceEnabled(enabled: Boolean) {
        dataStore.edit { it[VOICE_ENABLED] = enabled }
    }

    suspend fun updateVoiceSpeed(speed: Float) {
        dataStore.edit { it[VOICE_SPEED] = speed }
    }

    suspend fun updateVoiceVolume(volume: Float) {
        dataStore.edit { it[VOICE_VOLUME] = volume }
    }

    suspend fun updateFontSize(size: FontSize) {
        dataStore.edit { it[FONT_SIZE] = size.name }
    }

    suspend fun updateContrastMode(mode: ContrastMode) {
        dataStore.edit { it[CONTRAST_MODE] = mode.name }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun updateLauncherMode(enabled: Boolean) {
        dataStore.edit { it[LAUNCHER_MODE] = enabled }
    }

    suspend fun updateFloatingBallEnabled(enabled: Boolean) {
        dataStore.edit { it[FLOATING_BALL_ENABLED] = enabled }
    }

    suspend fun updateAutoStartEnabled(enabled: Boolean) {
        dataStore.edit { it[AUTO_START_ENABLED] = enabled }
    }

    suspend fun updatePassword(newPassword: String) {
        dataStore.edit { it[PASSWORD] = newPassword }
    }

    suspend fun updateIsDefaultLauncher(isDefault: Boolean) {
        dataStore.edit { it[IS_DEFAULT_LAUNCHER] = isDefault }
    }

    suspend fun updateShowExitLauncher(show: Boolean) {
        dataStore.edit { it[SHOW_EXIT_LAUNCHER] = show }
    }

    suspend fun updateLauncherExitConfirmation(needConfirmation: Boolean) {
        dataStore.edit { it[LAUNCHER_EXIT_CONFIRMATION] = needConfirmation }
    }

    // ===== 卡片播报设置 =====

    suspend fun updateAnnounceOnTap(enabled: Boolean) {
        dataStore.edit { it[ANNOUNCE_ON_TAP] = enabled }
    }

    suspend fun updateAnnounceDelayMs(delayMs: Int) {
        dataStore.edit { it[ANNOUNCE_DELAY_MS] = delayMs }
    }

    suspend fun updateAnnounceOnLongPress(enabled: Boolean) {
        dataStore.edit { it[ANNOUNCE_ON_LONG_PRESS] = enabled }
    }

    // ===== 整点报时设置（2026-12-14 新增）=====

    suspend fun updateHourlyChimeEnabled(enabled: Boolean) {
        dataStore.edit { it[HOURLY_CHIME_ENABLED] = enabled }
    }

    suspend fun updateCallEndHomeEnabled(enabled: Boolean) {
        dataStore.edit { it[CALL_END_HOME_ENABLED] = enabled }
    }

    suspend fun updateChimeHours(startHour: Int, endHour: Int) {
        dataStore.edit {
            it[CHIME_START_HOUR] = startHour.coerceIn(0, 23)
            it[CHIME_END_HOUR] = endHour.coerceIn(0, 23)
        }
    }

    /**
     * 验证密码
     */
    suspend fun verifyPassword(inputPassword: String): Boolean {
        return password.map { it == inputPassword }.first()
    }

    /**
     * 格式化时间显示
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun formatTimeForDisplay(time: String): String {
        return try {
            val localTime = LocalTime.parse(time, DateTimeFormatter.ISO_LOCAL_TIME)
            localTime.format(DateTimeFormatter.ofPattern("HH:mm"))
        } catch (e: Exception) {
            time
        }
    }
}