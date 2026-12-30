package tech.huangsh.onetap.ui.screens.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 分段式电池指示器（仿老年机）。
 *
 * 设计要点（针对不识字的老人）：
 *   - 用"一节一节的格子"表示电量，不靠数字
 *   - 格子够粗够大，1 米外能数清
 *   - 低电量变红、充电时变绿，用颜色再强化一次
 *
 * @param level 电量百分比 0~100，-1 表示未知
 * @param isCharging 是否在充电
 * @param segmentCount 格子数量（默认 5 格，每格 20%）
 */
@Composable
fun BatteryIndicator(
    level: Int,
    isCharging: Boolean,
    modifier: Modifier = Modifier,
    segmentCount: Int = 5,
    width: androidx.compose.ui.unit.Dp = 96.dp,
    height: androidx.compose.ui.unit.Dp = 44.dp
) {
    // 未知电量：整体画成灰色空壳
    val safeLevel = level.coerceIn(0, 100)
    val filledCount = if (level < 0) 0 else {
        // 向上取整：哪怕只剩 1%，也点亮一格（比"全空"让人安心）
        ((safeLevel * segmentCount) + 99) / 100
    }

    // 颜色策略：
    //   充电中        → 绿色（正在补电，安心）
    //   低电量 ≤40%   → 红色（该充电了，最需要提醒）
    //   正常          → 绿色（电量充足）
    val fillColor = when {
        isCharging -> Color(0xFF4CD964)          // 绿：充电中
        safeLevel <= 40 -> Color(0xFFFF3B30)     // 红：电量偏低，该充电
        else -> Color(0xFF4CD964)                 // 绿：电量充足
    }
    val emptyColor = Color.White.copy(alpha = 0.28f)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 电池外壳
        Row(
            modifier = Modifier
                .width(width)
                .height(height)
                .border(
                    width = 3.dp,
                    color = Color.White,
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(segmentCount) { index ->
                val filled = index < filledCount
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            color = if (filled) fillColor else emptyColor,
                            shape = RoundedCornerShape(3.dp)
                        )
                )
            }
        }

        // 电池正极小凸起
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(height / 3)
                .background(
                    color = Color.White,
                    shape = RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)
                )
        )
    }
}
