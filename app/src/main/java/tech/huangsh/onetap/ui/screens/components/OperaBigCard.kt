package tech.huangsh.onetap.ui.screens.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.huangsh.onetap.R

/**
 * 「看戏」大卡片。
 *
 * ============ 为什么需要专用组件 ============
 *
 * `BigAppCard` 是给**系统已安装的 App** 用的，它需要 AppInfo（图标、包名）。
 *
 * 但「看戏」不是 App，它是我自己写的一个功能入口，没有系统图标。
 * 硬套 BigAppCard 会导致图标为空、点击逻辑也绕。
 *
 * 所以单独做一个，视觉风格和 BigAppCard 保持一致：
 *   图标区 96dp + 标题 22sp + 喇叭 76dp
 * 这样主页上两张卡片看起来是"一家的"，奶奶不会困惑。
 *
 * @param subtitle 副标题
 * @param showSpeaker 是否显示喇叭
 * @param onSpeakerClick 点喇叭：只播报
 * @param onClick 点主体：播报 + 打开
 */
@Composable
fun OperaBigCard(
    subtitle: String? = null,
    showSpeaker: Boolean = true,
    onSpeakerClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            // ===== 区域 A：主体 —— 播报 + 打开 =====
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onClick() }
                    .padding(start = 20.dp, top = 18.dp, bottom = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 图标：真实京剧脸谱图片（红色关羽脸）
                //
                // 演进过程（记录一下，避免以后又走弯路）：
                //   1. Material 的 Masks   → 西方悲喜剧面具，不是中国脸谱
                //   2. Material 的 Theaters→ 胶片，像"看电影"
                //   3. 自绘几何脸谱 v1~v6  → 怎么画都像猫脸/机器人
                //   4. 最终：用真实脸谱图片 ✅
                //
                // 教训：脸谱的辨识度来自**复杂的色彩分区和笔触**，
                // 用几何图形简化到 56dp 必然丢失特征。
                // 这种"有文化符号含义"的图标，直接用真实图片最可靠。
                //
                // 注意：图片本身已去白底（透明 PNG），所以**不要再加背景色**。
                // 之前加了 0.10f 的浅蓝底，结果在白色卡片上形成一个明显的方块，
                // 看起来像贴纸。去掉后图标边缘和卡片融为一体，干净很多。
                Box(
                    modifier = Modifier.size(96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.mipmap.ic_opera_mask),
                        contentDescription = null,
                        modifier = Modifier.size(88.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                Spacer(Modifier.width(18.dp))

                Column {
                    Text(
                        text = stringResource(R.string.opera_big_card_title),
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

            // ===== 区域 B：喇叭 —— 只播报 =====
            if (showSpeaker && onSpeakerClick != null) {
                Box(
                    modifier = Modifier
                        .padding(end = 20.dp, start = 4.dp)
                        .size(76.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        .clickable { onSpeakerClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = stringResource(R.string.opera_big_card_speaker_desc),
                        modifier = Modifier.size(46.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
