package tech.huangsh.onetap.ui.screens.contact

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import android.graphics.BitmapFactory
import tech.huangsh.onetap.R
import tech.huangsh.onetap.data.model.Contact

/**
 * 通话类型。
 *
 * ============ 为什么要分两种 ============
 *
 * 用户（2026-12-14）的判断：
 *   "微信中联系人就是用来打视频电话的，通讯录中的就来打普通电话"
 *
 * 这个判断是对的。奶奶实际只有两种场景：
 *   - 「我要跟大姐视频」→ 微信视频通话
 *   - 「我要给大姐打电话」→ 普通电话
 *
 * 原来的设计是：点联系人 → 弹底部菜单 → 选「视频/语音/电话」。
 * 奶奶每次都要做三步决策（点谁 → 用哪种方式 → 确认），
 * 容易懵、容易点错。
 *
 * 现在拆成两个独立入口，**把「选人」和「选方式」合并成一步**，
 * 决策从 3 步降到 1 步。
 */
enum class CallType {
    /** 微信视频通话 */
    VIDEO,

    /** 普通电话 */
    PHONE
}

/**
 * 联系人列表页（视频 / 电话共用）。
 *
 * ============ 布局与戏曲卡片一致 ============
 *
 *   ┌────────────────────────────────────────────┐
 *   │ ┌────────┐  大姐                 ┌───────┐ │
 *   │ │ 头像   │                      │  🔊   │ │
 *   │ │ 96dp   │  点一下就能视频       │ 76dp  │ │
 *   │ └────────┘                      └───────┘ │
 *   └────────────────────────────────────────────┘
 *        ↑ 区域A：播报+通话          ↑ 区域B：只播报
 *
 * 奶奶学一次就懂：所有卡片长得一样，操作方式一样。
 *
 * @param contacts 要显示的联系人（已按 callType 过滤好）
 * @param callType 通话类型，决定文案和点击行为
 * @param onCall 点主体：发起通话
 * @param onSpeakerClick 点喇叭：只播报
 * @param onBack 返回
 */
@Composable
fun CallContactListScreen(
    contacts: List<Contact>,
    callType: CallType,
    onCall: (Contact) -> Unit,
    onSpeakerClick: (Contact) -> Unit,
    onBack: () -> Unit
) {
    val title = when (callType) {
        CallType.VIDEO -> stringResource(R.string.contact_video_call_title)
        CallType.PHONE -> stringResource(R.string.contact_phone_call)
    }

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
                text = title,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
        }

        // ===== 内容区 =====
        if (contacts.isEmpty()) {
            EmptyCallHint(callType)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(contacts, key = { it.id }) { contact ->
                    CallContactCard(
                        contact = contact,
                        callType = callType,
                        onClick = { onCall(contact) },
                        onSpeakerClick = { onSpeakerClick(contact) }
                    )
                }
            }
        }
    }
}

/**
 * 单个联系人卡片。
 *
 * 布局与戏曲卡片、主页大卡片完全一致：
 * 左边主体（播报+通话），右边喇叭（只播报）。
 * 两个区域是**并列的兄弟节点**，物理不重叠。
 */
@Composable
private fun CallContactCard(
    contact: Contact,
    callType: CallType,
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
            // ===== 区域 A：主体 —— 播报 + 通话 =====
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onClick() }
                    .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 头像
                ContactAvatar(
                    name = contact.name,
                    avatarUri = contact.avatarUri,
                    size = 96
                )

                Spacer(Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    // 姓名（大）
                    Text(
                        text = contact.name,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(6.dp))

                    // 提示语
                    Text(
                        text = when (callType) {
                            CallType.VIDEO -> stringResource(R.string.call_hint_video)
                            CallType.PHONE -> stringResource(R.string.call_hint_phone)
                        },
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // ===== 区域 B：喇叭 —— 只播报，不打电话 =====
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
                    contentDescription = stringResource(R.string.call_speaker_desc),
                    modifier = Modifier.size(46.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * 联系人头像。
 *
 * ============ 三种情况 ============
 *
 * 1. 有头像图片 → 显示图片
 * 2. 没头像 → **自动生成色块头像**（姓名首字 + 固定颜色）
 * 3. 连名字都没有 → 灰色人像图标
 *
 * ============ 为什么自动生成色块，而不是显示灰色人像 ============
 *
 * 奶奶不认字，但如果所有联系人都显示同一个灰色人像，
 * 她**完全无法区分**谁是谁 —— 等于没有头像。
 *
 * 色块头像至少给了两个识别线索：
 *   - 颜色（大姐是红的，二姐是蓝的）
 *   - 首字（虽然她不认字，但家人可以教她"红色的那个"）
 *
 * 颜色由姓名 hash 决定，**同一个人永远是同一个颜色**。
 */
@Composable
fun ContactAvatar(
    name: String,
    avatarUri: String?,
    size: Int
) {
    val sizeDp = size.dp

    // 1. 优先显示真实头像
    if (!avatarUri.isNullOrBlank()) {
        val bitmap = remember(avatarUri) {
            runCatching {
                BitmapFactory.decodeFile(avatarUri)
            }.getOrNull()
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .size(sizeDp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
            return
        }
    }

    // 2. 自动生成色块头像
    if (name.isNotBlank()) {
        val bgColor = remember(name) { colorForName(name) }
        val initial = remember(name) { name.take(1) }

        Box(
            modifier = Modifier
                .size(sizeDp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                fontSize = (size * 0.45f).sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        return
    }

    // 3. 兜底：灰色人像
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            modifier = Modifier.size((size * 0.6f).dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
        )
    }
}

/**
 * 根据姓名生成固定颜色。
 *
 * 用 hash 取模选色，保证：
 *   - 同一个人永远同一个颜色（hash 稳定）
 *   - 不同人大概率不同颜色
 *
 * 色板选了 8 个**高对比度、对老人友好**的颜色
 * （避免浅色、避免相近色）。
 */
private fun colorForName(name: String): Color {
    val palette = listOf(
        Color(0xFFE53935),  // 红
        Color(0xFF1E88E5),  // 蓝
        Color(0xFF43A047),  // 绿
        Color(0xFFFB8C00),  // 橙
        Color(0xFF8E24AA),  // 紫
        Color(0xFF00897B),  // 青
        Color(0xFFD81B60),  // 玫红
        Color(0xFF3949AB),  // 靛蓝
    )
    val index = (name.hashCode() and 0x7FFFFFFF) % palette.size
    return palette[index]
}

/**
 * 空列表引导。
 */
@Composable
private fun EmptyCallHint(callType: CallType) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                modifier = Modifier.size(96.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            )

            Spacer(Modifier.height(24.dp))

            Text(
                text = when (callType) {
                    CallType.VIDEO -> stringResource(R.string.call_empty_video)
                    CallType.PHONE -> stringResource(R.string.call_empty_phone)
                },
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.call_empty_add_hint),
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
