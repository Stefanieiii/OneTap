package tech.huangsh.onetap.ui.screens.opera

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.huangsh.onetap.R
import tech.huangsh.onetap.data.model.Opera

/**
 * 戏曲列表界面。
 *
 * ============ 适老化设计 ============
 *
 * 1. **每行很高**（120dp+）：奶奶手指粗、会抖，行高不够容易点错
 * 2. **剧照优先**：她不认字，一张剧照比十个字管用
 * 3. **喇叭按钮大**（76dp）：和主页卡片一致的交互逻辑
 * 4. **进度条醒目**：看过的戏能一眼看出"我上次看到这儿"
 * 5. **空列表有引导**：告诉她文件该放哪，而不是一片空白
 *
 * ============ 卡片布局 ============
 *
 *   ┌──────────────────────────────────────────────┐
 *   │ ┌────────┐  朝阳沟 上集           ┌───────┐ │
 *   │ │        │                        │       │ │
 *   │ │ 剧照   │  ▬▬▬▬▬▬▬▬░░░░░        │  🔊   │ │
 *   │ │ 96dp   │  上次听到 23分          │ 76dp  │ │
 *   │ └────────┘                        └───────┘ │
 *   └──────────────────────────────────────────────┘
 *        ↑ 区域A：播报+播放          ↑ 区域B：只播报
 *
 * 和主页大卡片完全一样的交互逻辑，奶奶学一次就会。
 */
@Composable
fun OperaListScreen(
    operas: List<Opera>,
    thumbnails: Map<Long, Bitmap>,
    isScanning: Boolean,
    hasScanned: Boolean,
    operaDirPath: String,
    onOperaClick: (Opera) -> Unit,
    onSpeakerClick: (Opera) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // ===== 顶部栏 =====
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primary)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 返回
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.2f))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "←",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(Modifier.width(16.dp))

            Text(
                text = stringResource(R.string.opera_list_title),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )

            // 刷新
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.2f))
                    .clickable { onRefresh() },
                contentAlignment = Alignment.Center
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = Color.White,
                        strokeWidth = 3.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.opera_refresh_desc),
                        modifier = Modifier.size(28.dp),
                        tint = Color.White
                    )
                }
            }
        }

        // ===== 内容区 =====
        when {
            // 正在扫描且还没结果
            isScanning && operas.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(56.dp),
                            strokeWidth = 5.dp
                        )
                        Spacer(Modifier.height(20.dp))
                        Text(stringResource(R.string.opera_scanning), fontSize = 22.sp)
                    }
                }
            }

            // 扫过了但一个都没有
            hasScanned && operas.isEmpty() -> {
                EmptyOperaHint(operaDirPath)
            }

            // 有戏曲
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(operas, key = { it.id }) { opera ->
                        OperaCard(
                            opera = opera,
                            thumbnail = thumbnails[opera.id],
                            onClick = { onOperaClick(opera) },
                            onSpeakerClick = { onSpeakerClick(opera) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 单个戏曲卡片。
 *
 * 布局和主页大卡片一致：左边主体（播报+播放），右边喇叭（只播报）。
 * 两个区域是**并列的兄弟节点**，物理不重叠 —— 不靠事件冒泡，
 * 这样奶奶点哪就是哪，不会点错。
 */
@Composable
private fun OperaCard(
    opera: Opera,
    thumbnail: Bitmap?,
    onClick: () -> Unit,
    onSpeakerClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ===== 区域 A：主体 —— 播报 + 播放 =====
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onClick() }
                    .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 剧照 / 图标
                OperaThumb(
                    thumbnail = thumbnail,
                    isVideo = opera.isVideo,
                    size = 96
                )

                Spacer(Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    // 标题（大）
                    Text(
                        text = opera.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(8.dp))

                    // 进度条 + 提示
                    if (opera.hasProgress) {
                        // 进度条（粗）
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(opera.progress)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        Text(
                            text = stringResource(R.string.opera_last_position, formatProgressTime(opera.lastPositionMs)),
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    } else if (opera.isFinished) {
                        Text(
                            text = stringResource(R.string.opera_finished_hint),
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.opera_never_played),
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        )
                    }
                }
            }

            // ===== 区域 B：喇叭 —— 只播报，不播放 =====
            Box(
                modifier = Modifier
                    .padding(end = 16.dp, start = 2.dp)
                    .size(76.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                    .clickable { onSpeakerClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.VolumeUp,
                    contentDescription = stringResource(R.string.opera_speaker_desc),
                    modifier = Modifier.size(46.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * 剧照缩略图。
 *
 * 三种情况：
 *   1. 有剧照 → 显示图片
 *   2. 纯音频 / 还没加载完 → 显示音符图标
 */
@Composable
private fun OperaThumb(
    thumbnail: Bitmap?,
    isVideo: Boolean,
    size: Int
) {
    val sizeDp = size.dp

    if (thumbnail != null) {
        Image(
            bitmap = thumbnail.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(sizeDp)
                .clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isVideo) Icons.Default.PlayCircle else Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * 空列表引导：告诉用户文件该放哪。
 *
 * 这一步很重要 —— 否则她看到空白页会以为"坏了"。
 */
@Composable
private fun EmptyOperaHint(operaDirPath: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(96.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            )

            Spacer(Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.opera_empty_title),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.opera_empty_folder_hint),
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )

            Spacer(Modifier.height(12.dp))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = operaDirPath,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.opera_empty_formats),
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
    }
}

/** 把毫秒格式化成"X分Y秒"，老人更容易理解 */
private fun formatProgressTime(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    return when {
        h > 0 -> "${h}小时${m}分"
        m > 0 -> "${m}分${totalSec % 60}秒"
        else -> "${totalSec}秒"
    }
}
