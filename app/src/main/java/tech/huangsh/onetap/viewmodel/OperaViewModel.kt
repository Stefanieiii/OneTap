package tech.huangsh.onetap.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.huangsh.onetap.data.model.Opera
import tech.huangsh.onetap.data.repository.OperaProgressRepository
import tech.huangsh.onetap.data.repository.OperaRepository
import tech.huangsh.onetap.utils.OperaThumbnailLoader
import tech.huangsh.onetap.utils.VoiceAssistant

/**
 * 戏曲列表 ViewModel。
 *
 * 负责：扫描文件、读取播放进度、合并成带进度的列表、
 *      加载剧照缩略图、播报卡片信息。
 */
class OperaViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "OperaVM"
    }

    private val operaRepository = OperaRepository(application)
    private val progressRepository = OperaProgressRepository(application)
    private val thumbnailLoader = OperaThumbnailLoader(application)

    // ============================================================
    // 语音播报
    // ============================================================
    //
    // 这里**没有**用 Hilt 注入 VoiceAssistant，而是自己 new 一个。
    //
    // 原因：OperaViewModel 是 AndroidViewModel（通过 viewModels() 创建），
    //      不走 Hilt 的注入流程。如果要用 Hilt 注入，需要把 Activity
    //      改成 @AndroidEntryPoint 并把 ViewModel 改成 @HiltViewModel，
    //      改动面太大。
    //
    // 而 VoiceAssistant 本身是轻量的（就是包了个 TextToSpeech），
    // 单独 new 一个完全可以。代价是：如果主界面同时在播报，
    // 两个 TTS 实例会打架（同时说话）。
    //
    // 但这个场景几乎不会发生 —— 进戏曲页时主界面已经不在前台了。
    private val voiceAssistant: VoiceAssistant by lazy {
        VoiceAssistant(application)
    }

    /** 戏曲列表（带播放进度） */
    private val _operas = MutableStateFlow<List<Opera>>(emptyList())
    val operas: StateFlow<List<Opera>> = _operas.asStateFlow()

    /** 是否正在扫描 */
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    /** 是否扫描过（用于区分"还没扫"和"扫了但没文件"） */
    private val _hasScanned = MutableStateFlow(false)
    val hasScanned: StateFlow<Boolean> = _hasScanned.asStateFlow()

    /**
     * 剧照缓存：operaId -> Bitmap。
     *
     * 用 StateFlow 是为了让 Compose 在图片加载完后自动重组。
     * 每加载完一张就更新一次，UI 逐张显示（不会等全部加载完）。
     */
    private val _thumbnails = MutableStateFlow<Map<Long, Bitmap>>(emptyMap())
    val thumbnails: StateFlow<Map<Long, Bitmap>> = _thumbnails.asStateFlow()

    /** 戏曲目录路径（用于提示用户往哪放文件） */
    val operaDirPath: String = operaRepository.getOperaDirPath()

    init {
        // 确保目录存在，用户第一次进来就能看到"戏曲"文件夹
        operaRepository.ensureOperaDir()
    }

    /**
     * 扫描戏曲文件。
     *
     * 流程：
     *   1. 扫文件（IO 线程，可能慢）
     *   2. 读进度（DataStore）
     *   3. 合并成带进度的列表
     *   4. 后台加载剧照（不阻塞列表显示）
     */
    fun scan() {
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val files = withContext(Dispatchers.IO) {
                    operaRepository.scanAll()
                }

                // 批量读取进度和时间戳，一次性填进去
                val positions = progressRepository.getAllPositions()
                val times = progressRepository.getAllLastPlayedTimes()

                val merged = files.map { opera ->
                    opera.copy(
                        lastPositionMs = positions[opera.id] ?: 0L,
                        lastPlayedAt = times[opera.id] ?: 0L
                    )
                }

                // 按"最近播放"排序，最近看的在最前面
                _operas.value = merged.sortedWith(
                    compareByDescending<Opera> { it.lastPlayedAt }
                        .thenBy { it.title }
                )

                _hasScanned.value = true
                Log.i(TAG, "扫描完成：${merged.size} 个戏曲")

                // 列表显示后，再慢慢加载剧照（不阻塞）
                loadThumbnails(merged)
            } catch (e: Exception) {
                Log.e(TAG, "扫描失败", e)
                _hasScanned.value = true
            } finally {
                _isScanning.value = false
            }
        }
    }

    /**
     * 后台逐张加载剧照。
     *
     * 为什么逐张而不是并发：
     *   抽帧是 CPU + IO 密集型操作，同时抽 20 个会让手机卡死。
     *   逐张加载虽然慢，但列表能一直保持流畅。
     *
     * 为什么加载一张就更新一次：
     *   奶奶看到第一张剧照就知道"哦这是戏曲列表"，
     *   不用等全部加载完。
     */
    private fun loadThumbnails(operas: List<Opera>) {
        viewModelScope.launch(Dispatchers.IO) {
            for (opera in operas) {
                // 只给视频加载剧照，纯音频跳过
                if (!opera.isVideo) continue

                // 已经加载过就跳过
                if (_thumbnails.value.containsKey(opera.id)) continue

                val bmp = thumbnailLoader.load(opera.filePath, opera.id)
                if (bmp != null) {
                    _thumbnails.value = _thumbnails.value + (opera.id to bmp)
                }
            }
            Log.i(TAG, "剧照加载完成：${_thumbnails.value.size} 张")
        }
    }

    /**
     * 播报某张卡片的信息（点喇叭时调用）。
     *
     * 播报内容设计（适老化）：
     *   - 剧名 + 进度状态
     *   - 用"听"而不是"看"（戏曲多数是听）
     *   - 不要念时长（老人对"1小时23分"没概念）
     *
     * 例：
     *   "朝阳沟 上集。上次听到 23分，点一下接着听。"
     *   "花木兰。还没听过，点一下就能听。"
     *   "七品芝麻官。听完了，点一下重头听。"
     */
    fun speakOperaInfo(opera: Opera) {
        val text = buildOperaAnnouncement(opera)
        Log.i(TAG, "播报：$text")

        viewModelScope.launch {
            // TTS 初始化是异步的，等它就绪（最多 3 秒）
            var waited = 0
            while (!voiceAssistant.isReady() && waited < 3000) {
                kotlinx.coroutines.delay(100)
                waited += 100
            }
            if (voiceAssistant.isReady()) {
                voiceAssistant.speak(text)
            } else {
                Log.w(TAG, "TTS 未就绪，无法播报")
            }
        }
    }

    /**
     * 构造播报文案。
     *
     * 注意：剧名里常有"上集/下集/第X场"，
     * 直接念出来对老人是噪音，所以做了简化。
     */
    private fun buildOperaAnnouncement(opera: Opera): String {
        val sb = StringBuilder()

        // 剧名：去掉常见的"上集/下集/第X集"后缀，只念主标题
        val mainTitle = opera.title
            .replace(Regex("""[\s_\-]*[上下]集?$"""), "")
            .replace(Regex("""[\s_\-]*第[一二三四五六七八九十\d]+[集场折]"""), "")
            .trim()
            .ifBlank { opera.title }

        sb.append(mainTitle).append("。")

        // 进度状态
        when {
            opera.isFinished -> sb.append("听完了，点一下重头听。")
            opera.hasProgress -> {
                val t = formatProgressTime(opera.lastPositionMs)
                sb.append("上次听到").append(t).append("，点一下接着听。")
            }
            else -> sb.append("还没听过，点一下就能听。")
        }

        return sb.toString()
    }

    /**
     * 保存播放进度。
     *
     * 由播放界面定期调用（每 5 秒一次 + 退出时一次）。
     */
    fun saveProgress(operaId: Long, positionMs: Long, durationMs: Long) {
        viewModelScope.launch {
            progressRepository.savePosition(operaId, positionMs, durationMs)
        }
    }

    /**
     * 读取某个戏曲的播放进度（进播放器时调用，决定从哪开始）。
     */
    suspend fun getProgress(operaId: Long): Long {
        return progressRepository.getPosition(operaId)
    }

    /**
     * 找下一个要播的戏曲（播完自动下一集用）。
     *
     * 规则：
     *   1. 优先找**同剧名**的下一集（"朝阳沟 上集" → "朝阳沟 下集"）
     *   2. 没有同剧名的，就按列表顺序取下一个
     *   3. 已经是最后一个了，返回 null
     *
     * @param current 当前播放的戏曲
     * @return 下一个；没有了返回 null
     */
    fun findNextOpera(current: Opera): Opera? {
        val list = _operas.value
        if (list.isEmpty()) return null

        // 提取主标题（去掉"上集/下集/第X集"）
        fun mainTitle(t: String): String = t
            .replace(Regex("""[\s_\-]*[上下]集?$"""), "")
            .replace(Regex("""[\s_\-]*第[一二三四五六七八九十\d]+[集场折]"""), "")
            .trim()

        val currentMain = mainTitle(current.title)
        val currentIndex = list.indexOfFirst { it.id == current.id }
        if (currentIndex < 0) return null

        // 1. 找同剧名的下一个（且不是自己）
        val sameSeries = list.filter {
            it.id != current.id && mainTitle(it.title) == currentMain
        }
        if (sameSeries.isNotEmpty()) {
            // 优先选"还没听完"或"排在当前后面"的
            val unplayed = sameSeries.firstOrNull { !it.isFinished && !it.hasProgress }
            if (unplayed != null) return unplayed

            val next = sameSeries.firstOrNull { !it.isFinished }
            if (next != null) return next
        }

        // 2. 列表里的下一个
        if (currentIndex + 1 < list.size) {
            return list[currentIndex + 1]
        }

        return null
    }

    /**
     * 退出戏曲页时的清理。
     *
     * ============================================================
     * 🔴 2026-12-16 修复：不能对全局单例调 shutdown()
     * ============================================================
     *
     * 【以前的写法（有 bug）】
     *
     *     override fun onCleared() {
     *         super.onCleared()
     *         runCatching { voiceAssistant.shutdown() }   // ← 关的是全局引擎
     *     }
     *
     * 写这句的**意图**是"离开戏曲页了，别让朗读继续念"—— 意图是对的，
     * 但 `shutdown()` 干的事情比"停止朗读"重得多：
     * 它会把整个 TTS 引擎**销毁**。
     *
     * 【为什么这是 bug】
     *
     * `VoiceAssistant` 是 Hilt 的 `@Singleton` —— **全进程只有一个**。
     * 桌面卡片的点击播报、定点播报、设置页试听，用的都是它。
     *
     * 所以实际发生的是：
     *
     *     奶奶进戏曲页听戏
     *       → 退出戏曲页（Activity 销毁 → ViewModel.onCleared）
     *       → 全局 TTS 引擎被 shutdown
     *       → 回到桌面，点任何卡片的喇叭 → **没声音了**
     *       → 直到 App 进程被杀重启才恢复
     *
     * 对一个"不识字、靠听"的老人来说，这等于**语音功能整个废掉**。
     *
     * 【正确做法】
     *
     * 用 `stop()` —— 它只停止**当前正在念的**内容，引擎保持可用：
     *
     *     tts?.stop()       // ← stop() 的实现，引擎不受影响
     *
     * 这才是"离开页面时别念了"该有的语义。
     *
     * ⚠️ 以后再想关 TTS 之前，先问一句：
     *    "这个 VoiceAssistant 是我的，还是大家共用的？"
     *    单例就只能 stop()，永远不要 shutdown()。
     */
    override fun onCleared() {
        super.onCleared()
        runCatching { voiceAssistant.stop() }
    }
}

/** 把毫秒格式化成"X分Y秒"，老人更容易理解 */
internal fun formatProgressTime(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    return when {
        h > 0 -> "${h}小时${m}分"
        m > 0 -> "${m}分"
        else -> "几秒"
    }
}
