package tech.huangsh.onetap.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import tech.huangsh.onetap.data.remote.WeatherService
import tech.huangsh.onetap.utils.DateUtils
import tech.huangsh.onetap.utils.SpeechUtils
import tech.huangsh.onetap.utils.VoiceAssistant
import java.util.Calendar
import javax.inject.Inject

/**
 * 定点播报服务：被 AlarmManager 在设定时间拉起，念一遍时间+天气后自行停止。
 *
 * 注意：TTS 初始化是异步的，服务拉起后要等它 ready 再 speak。
 */
@AndroidEntryPoint
class TimeWeatherSpeakService : Service() {

    companion object {
        private const val TAG = "TimeWeatherSpeak"
        /** 轮询等待 TTS 就绪的总时长（毫秒） */
        private const val MAX_WAIT_MS = 8000L
        private const val POLL_INTERVAL_MS = 200L
    }

    @Inject
    lateinit var voiceAssistant: VoiceAssistant

    @Inject
    lateinit var weatherService: WeatherService

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scope.launch {
            // 等 TTS 就绪
            val deadline = System.currentTimeMillis() + MAX_WAIT_MS
            while (!voiceAssistant.isReady() && System.currentTimeMillis() < deadline) {
                kotlinx.coroutines.delay(POLL_INTERVAL_MS)
            }
            speakNow()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private suspend fun speakNow() {
        try {
            // 拉取最新天气（断网时 WeatherService 内部会降级返回默认值，不会抛异常）
            val weather = weatherService.getWeatherInfo()
            val now = Calendar.getInstance()
            val timeText = SpeechUtils.formatTime(
                now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE)
            )
            val weekText = DateUtils.getWeekDay(now.time)
            // 农历月日，如"腊月十四"（老一辈习惯听阴历）
            val lunarText = DateUtils.getLunarMonthDay(now.time)
            // 只有拿到真实天气才念；断网时跳过天气句
            val weatherText = if (weather.isValid) {
                "，" + weather.weather + "，" +
                        SpeechUtils.formatTemperature(weather.temperature)
            } else {
                ""
            }
            val text = "现在是" + timeText + "，今天" + lunarText +
                    "，" + weekText + weatherText + "。"
            voiceAssistant.speak(text)
        } catch (e: Exception) {
            Log.e(TAG, "定点播报失败", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
