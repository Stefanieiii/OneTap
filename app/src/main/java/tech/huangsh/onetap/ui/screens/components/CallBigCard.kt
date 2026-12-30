package tech.huangsh.onetap.ui.screens.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Videocam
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.huangsh.onetap.R

/**
 * 通话类型（与 CallContactListScreen 里的保持一致）。
 */
enum class CallCardType {
    VIDEO,
    PHONE,

    /**
     * 打开微信本体（不是通话列表）。
     *
     * ============ 为什么需要这张卡 ============
     *
     * 用户 2026-12-14 的实际场景：
     *   "我奶奶可能遇到一些人想视频通话（因为我是不常在家的），
     *    可以把手机给对方认字的人来添加微信，
     *    这样后续会比较方便，而不是每次加新的人都要让我来弄"
     *
     * 也就是说：**家属不在场时，需要让旁人能操作微信加好友**。
     *
     * 所以这张卡不做任何自动化，就是老老实实打开微信 App 首页，
     * 让对方自己完成"加好友"这个动作。加完之后，
     * 家人再在「设置 → 联系人管理」里把这个新好友配上（勾选通话方式）。
     *
     * ⚠️ 注意：这张卡**不能**替代「打视频电话」卡片。
     *    - 微信卡 = 加好友 / 看消息（给认字的人用）
     *    - 打视频电话卡 = 直接视频（给奶奶用，一步到位）
     */
    WECHAT,

    /**
     * 联系人管理（2026-12-14 新增）。
     *
     * ============ 为什么放到主页 ============
     *
     * 用户的要求：
     *   "我觉得可以把联系人管理卡片和对应功能移植到主界面，
     *    放到微信下方，戏曲上方，规格和其他的一致"
     *
     * 原来的入口在「设置 → 联系人管理」，要两步。
     * 但这个功能**家属用得比奶奶多**（加人、改头像、调顺序）。
     * 家属不常在，每次都要翻设置很麻烦。
     *
     * 放到主页后：
     *   - 家属一眼能看到
     *   - 奶奶也能看到（虽然她不用，但知道"这是家里人弄的"）
     *
     * ============ 为什么用紫色 ============
     *
     * 前三张卡已经用了蓝（视频）、绿（电话）、微信绿（微信）。
     * 第四张需要一个不冲突的颜色，同时要够醒目。
     *
     * 紫色在老人认知里比较中性，且和蓝绿区分度高。
     * （不用红色 —— 红色在老人认知里是"警告/危险"）
     */
    CONTACTS
}

/**
 * 主页「打视频电话」/「打电话」大卡片。
 *
 * ============ 设计来源 ============
 *
 * 用户 2026-12-14 的判断：
 *   "微信中联系人就是用来打视频电话的，通讯录中的就来打普通电话"
 *
 * 原来的设计是点联系人后弹底部菜单选「视频/语音/电话」，
 * 奶奶要做三步决策。现在拆成两个独立入口，**一步到位**。
 *
 * ============ 视觉设计 ============
 *
 * 和抖音卡、看戏卡完全一致的布局：
 *   图标 96dp + 标题 22sp + 副标题 15sp + 喇叭 76dp
 *
 * 这样主页上四张卡片看起来是"一家的"，奶奶学一次就懂所有卡片。
 *
 * @param type 视频 或 电话
 * @param subtitle 副标题
 * @param showSpeaker 是否显示喇叭
 * @param onSpeakerClick 点喇叭：只播报
 * @param onClick 点主体：播报 + 打开列表
 */
@Composable
fun CallBigCard(
    type: CallCardType,
    subtitle: String? = null,
    showSpeaker: Boolean = true,
    onSpeakerClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = when (type) {
        CallCardType.VIDEO -> "打视频电话"
        CallCardType.PHONE -> "打电话"
        CallCardType.WECHAT -> "微信"
        CallCardType.CONTACTS -> "联系人管理"
    }

    // 视频用蓝色（和主色一致），电话用绿色，微信用微信绿，联系人用紫色
    //
    // 为什么电话用绿色：
    //   老人对"绿色电话"有天然认知（老式座机、手机拨号键都是绿的）。
    //   四张卡片颜色不同，她远远看一眼就能区分。
    val accentColor = when (type) {
        CallCardType.VIDEO -> MaterialTheme.colorScheme.primary
        CallCardType.PHONE -> Color(0xFF43A047)
        CallCardType.WECHAT -> Color(0xFF07C160)   // 微信官方绿
        CallCardType.CONTACTS -> Color(0xFF7E57C2) // 紫色（中性、和蓝绿区分度高）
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
            // ===== 区域 A：主体 —— 播报 + 打开 =====
            //
            // ⚠️ 尺寸必须和 BigAppCard / OperaBigCard 完全一致：
            //    图标 96dp、喇叭 76dp、padding 20/18/18/8
            //
            //    之前这里用了 84dp/68dp，导致主页四张卡片大小不一，
            //    看起来"不是一个系列"。（2026-12-14 修正）
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onClick() }
                    .padding(start = 20.dp, top = 18.dp, bottom = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 图标
                //
                // 微信用真实图标（从微信 APK 里提取的 mipmap/ic_wechat.png），
                // 其他两个用 Material 矢量图标 —— 因为没有现成的"视频通话"实拍图。
                //
                // 为什么微信用真图：
                //   微信的绿色双气泡是强识别符号，奶奶在别的手机上见过无数次。
                //   用 Material 的 chat 图标反而认不出来。
                if (type == CallCardType.WECHAT) {
                    Image(
                        painter = painterResource(R.mipmap.ic_wechat),
                        contentDescription = null,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(accentColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (type) {
                                CallCardType.VIDEO -> Icons.Default.Videocam
                                CallCardType.PHONE -> Icons.Default.Call
                                CallCardType.CONTACTS -> Icons.Default.Contacts
                                CallCardType.WECHAT -> Icons.Default.Call  // 不会走到
                            },
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = accentColor
                        )
                    }
                }

                Spacer(Modifier.width(18.dp))

                Column {
                    Text(
                        text = title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                        .background(accentColor.copy(alpha = 0.15f))
                        .clickable { onSpeakerClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "听一听这是什么",
                        modifier = Modifier.size(46.dp),
                        tint = accentColor
                    )
                }
            }
        }
    }
}
