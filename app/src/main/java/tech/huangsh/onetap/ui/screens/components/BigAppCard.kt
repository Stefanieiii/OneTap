package tech.huangsh.onetap.ui.screens.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.huangsh.onetap.data.model.AppInfo
import tech.huangsh.onetap.utils.ImageUtils

/**
 * 全宽大卡片：给抖音这类"高频、要大按钮"的功能用。
 *
 * ============ 设计依据（需求 H4 + 适老化 + 文盲用户研究）============
 *
 * 微软研究院针对文盲用户界面的经典研究（Medhi et al., 2007）给出五条原则：
 *   1. 避免文字（数字可以）
 *   2. 用半抽象图形
 *   3. **每个功能单元都要有语音反馈**
 *   4. 帮助功能要一致可得
 *   5. 用全场景视频演示用途
 *
 * ============ 两个点击区域（用户提出的方案）============
 *
 *   ┌──────────────────────────────────────┐
 *   │  [图标]  抖音极速版   │   [🔊]      │
 *   │          点一下就能看 │              │
 *   └──────────────────────────────────────┘
 *          ↑                       ↑
 *      主体区域                  喇叭按钮
 *    播报 + 打开                只播报，不打开
 *
 * **为什么这样分区是对的**
 *
 * 1. **喇叭是"询问"，主体是"执行"** —— 这是两件不同的事，
 *    应该用两个不同的东西承载。
 *
 * 2. **喇叭给了"安全探索"的入口** —— 她不确定这是什么时，
 *    可以只点喇叭听，不会误进 App。降低试错成本。
 *
 * 3. **主体仍然"一点就进"** —— 熟练后直接点大块区域，一步到位。
 *
 * ============ 关键实现：两个兄弟节点，不靠事件冒泡 ============
 *
 * 最初我用"卡片外层 pointerInput + 喇叭内层 clickable"，
 * 依赖 clickable 消费事件后不向上冒泡。
 *
 * **这是不可靠的**：Compose 的手势竞争取决于嵌套顺序、消费时机、
 * 以及父节点用的是 detectTapGestures 还是 clickable。
 * 一旦判断错误，点喇叭会同时触发"播报 + 打开" —— 正是我们要避免的。
 *
 * 所以改成：**主体区域和喇叭是两个并列的节点，各自有独立的 clickable**。
 * 两个节点的点击区域**物理上不重叠**，不存在"谁先收到事件"的问题。
 *
 * 这就像电路里两个独立的开关，各自控制各自的回路，不共用一个节点。
 *
 * @param app 要展示的应用
 * @param subtitle 副标题（如"点一下就能看"），可为 null
 * @param showSpeaker 是否显示喇叭按钮（关闭播报时可隐藏）
 * @param onSpeakerClick 点喇叭：只播报，不打开
 * @param onClick 点主体：播报 + 打开
 * @param onLongPress 长按主体回调（可为 null）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BigAppCard(
    app: AppInfo,
    subtitle: String? = null,
    showSpeaker: Boolean = true,
    onSpeakerClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // ⚡ 性能优化：解码结果用 remember 缓存，避免每次重组重新解码
    val bitmap = remember(app.packageName, app.iconBytes) {
        app.iconBytes?.let { ImageUtils.byteArrayToBitmap(it) }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ============================================================
            // 区域 A：主体（图标 + 文字）—— 播报 + 打开
            // 用 weight(1f) 占满喇叭之外的全部宽度，
            // 所以她点卡片的任何位置（除了喇叭）都会进来。
            // ============================================================
            Row(
                modifier = Modifier
                    .weight(1f)
                    .combinedClickable(
                        onClick = { onClick() },
                        onLongClick = onLongPress
                    )
                    .padding(start = 20.dp, top = 18.dp, bottom = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ===== 大图标（主导视觉：她靠这个认 App）=====
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = app.appName,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = app.appName.take(1),
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.width(18.dp))

                // ===== 名称（辅助信息）=====
                Column {
                    Text(
                        text = app.appName,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                    )
                    if (subtitle != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
            }

            // ============================================================
            // 区域 B：喇叭按钮 —— 只播报，不打开
            // 独立节点，和区域 A 物理分离，不存在事件冲突。
            // ============================================================
            if (showSpeaker && onSpeakerClick != null) {
                Box(
                    modifier = Modifier
                        .padding(end = 20.dp, start = 4.dp)
                        .size(76.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        .combinedClickable(
                            onClick = { onSpeakerClick() },
                            onLongClick = null
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "听一听这是什么",
                        modifier = Modifier.size(46.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
