package tech.huangsh.onetap.utils

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceAssistant @Inject constructor(
    @ApplicationContext private val context: Context
) : TextToSpeech.OnInitListener {
    
    private val TAG = "VoiceAssistant"
    private var tts: TextToSpeech? = null
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking

    /** TTS 是否已初始化成功（初始化是异步的，speak 前应判断） */
    @Volatile
    private var ready = false

    /** 中文是否受支持 */
    @Volatile
    private var chineseSupported = false

    init {
        Log.i(TAG, "VoiceAssistant 初始化：开始创建 TextToSpeech")
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        // ============================================================
        // 🔴 2026-12-16 加日志：排查"点喇叭不出声"
        // ============================================================
        //
        // 现象：联系人管理卡片点小喇叭没声音。
        //
        // 需要确认到底卡在哪一步：
        //   1. onInit 没被调用        → 系统 TTS 服务有问题
        //   2. onInit 返回 FAILED     → 引擎初始化失败
        //   3. 中文不支持             → setLanguage 返回 MISSING_DATA
        //   4. 都 OK 但没声音          → 音量/音频路由问题
        //
        // 所以这里每一步都打日志。
        Log.i(TAG, "onInit 回调：status=$status (SUCCESS=${TextToSpeech.SUCCESS})")

        if (status == TextToSpeech.SUCCESS) {
            ready = true
            val result = tts?.setLanguage(Locale.CHINA)
            chineseSupported = result == TextToSpeech.LANG_AVAILABLE
            Log.i(TAG, "setLanguage(zh-CN) 返回：result=$result " +
                    "(LANG_AVAILABLE=${TextToSpeech.LANG_AVAILABLE}, " +
                    "LANG_MISSING_DATA=${TextToSpeech.LANG_MISSING_DATA}, " +
                    "LANG_NOT_SUPPORTED=${TextToSpeech.LANG_NOT_SUPPORTED}) " +
                    "→ chineseSupported=$chineseSupported")
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e(TAG, "Chinese language not supported")
            }
            
            // Set utterance progress listener
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }
                
                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }
                
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }
            })
        }
    }
    
    fun speak(text: String) {
        Log.i(TAG, "speak 被调用：text=\"$text\", tts=${tts != null}, " +
                "ready=$ready, chineseSupported=$chineseSupported, " +
                "isReady()=${isReady()}")

        if (tts == null) {
            Log.e(TAG, "speak 失败：tts 为 null")
            return
        }
        if (!isReady()) {
            Log.e(TAG, "speak 失败：TTS 未就绪（ready=$ready, chineseSupported=$chineseSupported）")
            return
        }

        // ============================================================
        // 🔴 2026-12-16：播报前确保媒体音量不是静音
        // ============================================================
        //
        // 【为什么需要】
        //
        // 实测这台手机 volume_music_speaker = 2（最大可能 15），
        // 近乎静音。日志显示是抖音调低的：
        //   setStreamVolume(stream:STREAM_MUSIC index:2) from com.ss.android.ugc.aweme.lite
        //
        // 抖音这类短视频 App 为了"不打扰"，会主动压低媒体音量。
        // 奶奶看完抖音回到桌面，音量还是 2 —— 这时候点喇叭
        // 什么都听不见，以为坏了。
        //
        // 【做法】
        //
        // 播报前把媒体音量提到至少 8（约 53%）。
        // 只提高不降低：如果用户自己开得更大，保持不动。
        //
        // ⚠️ 需要 MODIFY_AUDIO_SETTINGS 权限（普通权限，Manifest 声明即可，
        //    Android 6.0+ 自动授予，不需运行时申请）。
        if (tts?.isSpeaking == true) {
            tts?.stop()
        }

        ensureAudibleVolume()

        val utteranceId = System.currentTimeMillis().toString()
        val ret = tts?.speak(
            text,
            TextToSpeech.QUEUE_ADD,
            null,
            utteranceId
        )
        Log.i(TAG, "tts.speak() 返回 $ret (SUCCESS=${TextToSpeech.SUCCESS}), utteranceId=$utteranceId")
    }

    /**
     * 保证媒体音量足够大（播报听得见）。
     *
     * 只提高不降低 —— 用户自己调得更大就尊重用户。
     */
    private fun ensureAudibleVolume() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE)
                    as? android.media.AudioManager ?: return

            val stream = android.media.AudioManager.STREAM_MUSIC
            val current = am.getStreamVolume(stream)
            val max = am.getStreamMaxVolume(stream)
            // 目标：至少 8，且不超过最大值
            val target = minOf(8, max)

            if (current < target) {
                am.setStreamVolume(stream, target, 0)
                Log.i(TAG, "媒体音量过低($current/$max)，已提升到 $target")
            } else {
                Log.i(TAG, "媒体音量 $current/$max，无需调整")
            }
        } catch (e: Exception) {
            Log.w(TAG, "调整音量失败（不影响播报）：${e.message}")
        }
    }
    
    fun stop() {
        tts?.stop()
    }
    
    fun setSpeechRate(rate: Float) {
        tts?.setSpeechRate(rate)
    }
    
    fun setPitch(pitch: Float) {
        tts?.setPitch(pitch)
    }
    
    fun shutdown() {
        tts?.shutdown()
    }
    
    fun isAvailable(): Boolean {
        return tts != null
    }

    /** 是否已初始化且支持中文（speak 前建议先判断） */
    fun isReady(): Boolean = ready && chineseSupported
}