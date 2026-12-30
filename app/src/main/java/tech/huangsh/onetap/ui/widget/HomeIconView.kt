package tech.huangsh.onetap.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * 悬浮「回家」按钮的自绘图标。
 *
 * ============ 为什么自己画，不用系统图标 ============
 *
 * 系统 `android.R.drawable` 里没有合适的"房子"图标：
 *   - ic_menu_revert 是返回箭头（试过，语义完全不对 —— 她看到箭头以为是"后退"）
 *   - ic_menu_myplaces 是星星
 *   - 其他都是文件夹、搜索之类的
 *
 * 而"房子"是这个按钮唯一正确的语义：
 *   **在全世界所有设备上，"房子"都表示"回到主页"**。
 *   奶奶不认识字，但认识房子 —— 这是最不需要学习成本的符号。
 *
 * 所以直接用 Canvas 画一个：圆形背景 + 房子轮廓。
 * 好处是：任意分辨率都清晰、颜色可控、不依赖任何资源文件。
 */
class HomeIconView(context: Context) : View(context) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F2FFFFFF")  // 半透明白底，在视频上也能看清
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#33000000")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val housePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2196F3")     // 主题蓝
        style = Paint.Style.FILL
    }

    private val houseStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2196F3")
        style = Paint.Style.STROKE
        strokeWidth = 0f
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) / 2f

        // ===== 圆形背景 =====
        canvas.drawCircle(cx, cy, radius - 1f, bgPaint)
        canvas.drawCircle(cx, cy, radius - 1f, borderPaint)

        // ===== 房子图形 =====
        // 占圆形内部约 55% 的宽度，留足边距
        val houseW = radius * 1.1f
        val houseH = radius * 1.0f
        val left = cx - houseW / 2f
        val right = cx + houseW / 2f
        val roofTop = cy - houseH / 2f
        val roofBottom = cy - houseH * 0.1f
        val bodyBottom = cy + houseH / 2f

        // 屋顶（三角形）
        val roof = Path().apply {
            moveTo(cx, roofTop)                  // 顶点
            lineTo(right + houseW * 0.08f, roofBottom)  // 右下（稍微外扩，形成屋檐）
            lineTo(left - houseW * 0.08f, roofBottom)   // 左下
            close()
        }
        canvas.drawPath(roof, housePaint)

        // 墙体（矩形）
        val bodyLeft = left + houseW * 0.1f
        val bodyRight = right - houseW * 0.1f
        val bodyRect = RectF(bodyLeft, roofBottom - 1f, bodyRight, bodyBottom)
        canvas.drawRect(bodyRect, housePaint)

        // 门（挖空，用背景色画一个圆角矩形）
        val doorW = houseW * 0.26f
        val doorH = houseH * 0.34f
        val doorRect = RectF(
            cx - doorW / 2f,
            bodyBottom - doorH,
            cx + doorW / 2f,
            bodyBottom
        )
        val doorRadius = doorW * 0.35f
        canvas.drawRoundRect(doorRect, doorRadius, doorRadius, bgPaint)
    }
}
