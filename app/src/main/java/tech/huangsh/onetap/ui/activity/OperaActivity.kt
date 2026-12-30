package tech.huangsh.onetap.ui.activity

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.huangsh.onetap.data.model.Opera
import tech.huangsh.onetap.ui.screens.opera.OperaListScreen
import tech.huangsh.onetap.ui.screens.opera.OperaPlayerScreen
import tech.huangsh.onetap.ui.theme.OneTapTheme
import tech.huangsh.onetap.viewmodel.OperaViewModel

/**
 * 戏曲界面：列表 + 播放器。
 *
 * ============ 为什么用独立 Activity，不用 Compose Navigation ============
 *
 * 1. **返回键行为可控**：独立 Activity 的 onBackPressed 语义清晰，
 *    不会和主桌面的"返回键不退出"逻辑打架。
 *
 * 2. **播放器生命周期干净**：离开戏曲页 = Activity 销毁 = 播放器释放。
 *    如果用 Compose Navigation，播放器可能在后台还活着，继续耗电。
 *
 * 3. **沉浸式全屏**：播放视频时隐藏状态栏，独立 Activity 更容易控制。
 */
class OperaActivity : ComponentActivity() {

    companion object {
        private const val TAG = "OperaActivity"
    }

    private val viewModel: OperaViewModel by viewModels()

    /**
     * 进入戏曲页：隐藏悬浮回家按钮。
     *
     * ============ 为什么必须隐藏 ============
     *
     * 戏曲卡片右侧有一个 76dp 的喇叭按钮，位置在屏幕右边缘。
     * 悬浮房子按钮默认也在屏幕右边缘。
     *
     * 两者会**物理重叠** —— 奶奶想点喇叭听戏曲名字，
     * 结果点到了房子，直接跳回桌面。她会以为"戏曲坏了"。
     *
     * ⚠️ 2026-12-14 变更：悬浮按钮现在**默认就是隐藏的**，
     *    只在抖音里才显示。所以这里显式隐藏只是为了双保险
     *    （万一从抖音直接跳到戏曲页，按钮还亮着）。
     */
    override fun onResume() {
        super.onResume()
        tech.huangsh.onetap.service.FloatingHomeService.setVisible(false)
    }

    /**
     * 离开戏曲页。
     *
     * ⚠️ 2026-12-14 变更：**不再调用 setVisible(true)**
     *
     * 原来这里写的是"恢复显示"，但现在的规则是
     * "只有抖音里才显示"，离开戏曲页通常回到桌面，
     * 桌面不该有按钮。所以这里保持隐藏即可。
     *
     * 如果用户是从抖音 → 戏曲页，退出时会回到桌面，
     * MainActivity.onResume 也会再隐藏一次，双保险。
     */
    override fun onPause() {
        super.onPause()
        tech.huangsh.onetap.service.FloatingHomeService.setVisible(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            OneTapTheme {
                val operas by viewModel.operas.collectAsStateWithLifecycle()
                val thumbnails by viewModel.thumbnails.collectAsStateWithLifecycle()
                val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
                val hasScanned by viewModel.hasScanned.collectAsStateWithLifecycle()

                // 当前正在播放的戏曲；null 表示显示列表
                var playingOpera by remember { mutableStateOf<Opera?>(null) }
                // 进入播放器时的起始位置（断点续播）
                var startPosition by remember { mutableStateOf(0L) }

                // 首次进入自动扫描
                LaunchedEffect(Unit) {
                    viewModel.scan()
                }

                val current = playingOpera
                if (current != null) {
                    // ===== 播放界面 =====
                    OperaPlayerScreen(
                        opera = current,
                        startPositionMs = startPosition,
                        onProgressChanged = { pos, dur ->
                            viewModel.saveProgress(current.id, pos, dur)
                        },
                        onPlaybackEnded = {
                            // ===== 播完自动下一集 =====
                            //
                            // 逻辑：
                            //   1. 找下一个（优先同剧名的下一集）
                            //   2. 找到了就自动播
                            //   3. 没有就回列表
                            //
                            // 为什么要"自动"：
                            //   戏曲常常连台（上集/下集/第X场），
                            //   奶奶播完一集就放下了，如果还要她再点一下，
                            //   她可能就不知道要点了。
                            val next = viewModel.findNextOpera(current)
                            if (next != null) {
                                Log.i(TAG, "播完自动下一集：${current.title} -> ${next.title}")
                                viewModel.speakOperaInfo(next)  // 先念名字，让她知道换了
                                startPosition = 0L              // 下一集从头播
                                playingOpera = next
                            } else {
                                Log.i(TAG, "没有下一集了，回列表")
                                playingOpera = null
                                viewModel.scan()
                            }
                        },
                        onBack = {
                            playingOpera = null
                            // 返回列表时刷新一下，让进度显示更新
                            viewModel.scan()
                        }
                    )
                } else {
                    // ===== 列表界面 =====
                    OperaListScreen(
                        operas = operas,
                        thumbnails = thumbnails,
                        isScanning = isScanning,
                        hasScanned = hasScanned,
                        operaDirPath = viewModel.operaDirPath,
                        onOperaClick = { opera ->
                            // 断点续播：读上次位置
                            startPosition = opera.lastPositionMs
                            playingOpera = opera
                        },
                        onSpeakerClick = { opera ->
                            // 点喇叭：只播报，不播放
                            viewModel.speakOperaInfo(opera)
                        },
                        onRefresh = { viewModel.scan() },
                        onBack = { finish() }
                    )
                }
            }
        }
    }
}
