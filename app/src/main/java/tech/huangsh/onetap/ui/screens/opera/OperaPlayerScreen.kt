package tech.huangsh.onetap.ui.screens.opera

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import tech.huangsh.onetap.R
import tech.huangsh.onetap.data.model.Opera

/**
 * 戏曲播放界面。
 *
 * ============ 适老化设计要点 ============
 *
 * 1. **按钮极大**：播放/暂停 96dp（约 22mm），退/进 10 秒 72dp
 *    —— 奶奶手指抖、看不清，小按钮她按不准
 *
 * 2. **按钮极少**：只有 4 个（后退10秒 / 播放暂停 / 前进10秒 / 返回）
 *    —— 每多一个按钮，她就多一分困惑
 *
 * 3. **进度用大色块**：不用细线进度条，用一条粗的、颜色对比强的
 *    —— 细线她看不见
 *
 * 4. **自动续播**：进来直接接着上次的位置放，不需要她操作
 *
 * 5. **不自动隐藏控件**：普通播放器几秒后隐藏，她再点一下才出来
 *    —— 对她来说"按钮消失了"等于"坏了"
 *
 * ============ 为什么用 ExoPlayer 而不是 MediaPlayer ============
 *
 * - ExoPlayer 支持更多格式（mkv、flac、ape 等老戏曲常见格式）
 * - 断点续播、倍速、字幕都原生支持
 * - Google 官方维护，MediaPlayer 已停止演进
 */
@OptIn(UnstableApi::class)
@Composable
fun OperaPlayerScreen(
    opera: Opera,
    startPositionMs: Long = 0L,
    onProgressChanged: (positionMs: Long, durationMs: Long) -> Unit,
    onPlaybackEnded: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // ===== 创建播放器 =====
    val exoPlayer = remember(opera.filePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(opera.filePath))
            // 从上次的位置开始（断点续播）
            if (startPositionMs > 0) {
                seekTo(startPositionMs)
            }
            prepare()
            playWhenReady = true  // 自动开始播，她不用再点一下
        }
    }

    // ===== 播放状态 =====
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableStateOf(startPositionMs) }
    var durationMs by remember { mutableStateOf(0L) }

    // 是否已经处理过"播完"事件
    //
    // 为什么需要这个标记：
    //   ExoPlayer 的 STATE_ENDED 在某些情况下会重复回调。
    //   如果每次都执行"自动下一集"，就会连续跳过好几集。
    //   这个标记保证一集只触发一次。
    //
    // 注意要用 remember(opera.filePath)：换一集时要重置成 false，
    // 否则下一集播完就不会触发了。
    var playedEnd by remember(opera.filePath) { mutableStateOf(false) }

    // 监听播放状态
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
                if (state == Player.STATE_ENDED) {
                    // 播完了：通知进度（会被判定为"看完"并清零）
                    onProgressChanged(exoPlayer.duration, exoPlayer.duration)

                    // ===== 播完自动下一集 =====
                    //
                    // ⚠️ 这里有个坑：STATE_ENDED 可能**连续触发多次**
                    //    （ExoPlayer 内部状态机在某些机型上会重复回调）。
                    //    如果不加保护，就会连续跳好几集，直接跳到最后一集。
                    //
                    //    用 playedEnd 标记保证只触发一次。
                    if (!playedEnd) {
                        playedEnd = true
                        onPlaybackEnded()
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            // 退出时保存进度（最后一次）
            onProgressChanged(
                exoPlayer.currentPosition,
                exoPlayer.duration.coerceAtLeast(0L)
            )
            exoPlayer.release()
        }
    }

    // ===== 定期保存进度（每 5 秒）=====
    LaunchedEffect(exoPlayer) {
        while (true) {
            delay(5000)
            if (exoPlayer.isPlaying) {
                val pos = exoPlayer.currentPosition
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                positionMs = pos
                durationMs = dur
                onProgressChanged(pos, dur)
            }
        }
    }

    // ===== 位置更新（界面显示用，每 500ms）=====
    LaunchedEffect(exoPlayer) {
        while (true) {
            if (exoPlayer.isPlaying) {
                positionMs = exoPlayer.currentPosition
            }
            delay(500)
        }
    }

    // ===== 生命周期：切到后台时暂停，回来时恢复 =====
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    // 保存进度并暂停（避免后台继续放，费电还吵）
                    onProgressChanged(
                        exoPlayer.currentPosition,
                        exoPlayer.duration.coerceAtLeast(0L)
                    )
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    // 回到前台不自动播 —— 让她自己按，避免突然出声吓到
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // ===== 界面 =====
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 视频画面
        if (opera.isVideo) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false          // 用我们自己的大按钮，不用系统控件
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // 纯音频：显示一个大的戏字
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.opera_player_title),
                    fontSize = 160.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF2196F3).copy(alpha = 0.3f)
                )
            }
        }

        // ===== 顶部：返回 + 标题 =====
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 返回按钮（大）
            FilledIconButton(
                onClick = onBack,
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color.White.copy(alpha = 0.25f)
                )
            ) {
                Text(
                    text = "←",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(Modifier.width(16.dp))

            Text(
                text = opera.title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }

        // ===== 底部：控制区 =====
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // 进度条（粗，看得清）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                val progress = if (durationMs > 0) {
                    (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                } else 0f

                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF2196F3))
                )
            }

            Spacer(Modifier.height(8.dp))

            // 时间文字（大）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime(positionMs),
                    fontSize = 18.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formatTime(durationMs),
                    fontSize = 18.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }

            Spacer(Modifier.height(16.dp))

            // ===== 三个大按钮 =====
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 后退 10 秒
                FilledIconButton(
                    onClick = {
                        val target = (exoPlayer.currentPosition - 10_000)
                            .coerceAtLeast(0)
                        exoPlayer.seekTo(target)
                        positionMs = target
                    },
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.2f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Replay10,
                        contentDescription = stringResource(R.string.opera_player_rewind_desc),
                        modifier = Modifier.size(40.dp),
                        tint = Color.White
                    )
                }

                // 播放 / 暂停（最大，96dp）
                FilledIconButton(
                    onClick = {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            exoPlayer.play()
                        }
                    },
                    modifier = Modifier.size(96.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color(0xFF2196F3)
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) stringResource(R.string.opera_player_pause) else stringResource(R.string.opera_player_play),
                        modifier = Modifier.size(56.dp),
                        tint = Color.White
                    )
                }

                // 前进 10 秒
                FilledIconButton(
                    onClick = {
                        val target = (exoPlayer.currentPosition + 10_000)
                            .coerceAtMost(durationMs.coerceAtLeast(0))
                        exoPlayer.seekTo(target)
                        positionMs = target
                    },
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.2f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Forward10,
                        contentDescription = stringResource(R.string.opera_player_forward_desc),
                        modifier = Modifier.size(40.dp),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

/**
 * 毫秒格式化成 "时:分:秒" 或 "分:秒"。
 * 老人看不懂"1:23:45"，但能看懂"1小时23分"更好 —— 不过这里先保持简洁。
 */
private fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%02d:%02d", m, s)
    }
}
