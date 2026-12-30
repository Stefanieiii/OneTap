package tech.huangsh.onetap.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import tech.huangsh.onetap.ui.activity.MainActivity
import tech.huangsh.onetap.ui.widget.HomeIconView

/**
 * 悬浮「回家」按钮：永远浮在所有 App 上面，点一下回桌面。
 *
 * ============ 为什么需要这个东西 ============
 *
 * 实测发现：**抖音极速版会吃掉 Home 键**。
 *
 *   adb shell input keyevent KEYCODE_HOME
 *   → mCurrentFocus 仍是 com.ss.android.ugc.aweme.lite
 *
 * 也就是说，奶奶在抖音里按底部那个 ◯ 按钮，**抖音根本不理会**。
 * 她被"困"在抖音里，只能靠我们给她一条出路。
 *
 * ============ 为什么悬浮窗能解决 ============
 *
 * 系统 Home 键是一条**按键事件**，要经过当前前台 App 才到系统。
 * 抖音作为前台 App，可以选择消费掉它（它确实这么做了）。
 *
 * 悬浮窗（TYPE_APPLICATION_OVERLAY）是**系统级图层**，
 * 它在所有普通 App 之上，**抖音的窗口碰不到它**。
 *
 * 电路类比：
 *   Home 键 = 一条信号线，经过抖音这个"中间设备"，它可以选择不转发。
 *   悬浮窗   = 直接焊在总线上的独立开关，绕过了所有中间设备。
 *
 * ============ 位置设计（关键）============
 *
 * 抖音底部是：[首页] [赚钱/福袋] [消息] [我]
 * 系统导航栏是：[☰] [◯] [<]
 *
 * 「赚钱」按钮和 ◯ 只差约 50 像素 —— 奶奶想按 ◯，手一偏就点到福袋。
 *
 * 所以悬浮按钮**放在屏幕右侧中部**：
 *   - 远离底部导航栏，不会和福袋撞
 *   - 右手拇指容易够到
 *   - 半透明，不挡视频内容
 */
class FloatingHomeService : Service() {

    private var windowManager: WindowManager? = null
    private var floatingView: View? = null

    private lateinit var params: WindowManager.LayoutParams

    /**
     * 显示/隐藏悬浮按钮。
     *
     * 用 View 的 visibility 而不是 removeView/addView：
     *   - 性能更好（不用重建窗口）
     *   - 位置保持不变（removeView 后 addView 会回到初始位置）
     */
    private fun setButtonVisible(visible: Boolean) {
        val view = floatingView ?: return
        view.visibility = if (visible) View.VISIBLE else View.GONE
        Log.i(TAG, "悬浮按钮${if (visible) "显示" else "隐藏"}")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "悬浮回家按钮服务启动")

        // 挂上静态引用，供外部（戏曲页 / 主页）控制显隐
        instance = this

        // ⚠️ 用 startForegroundService 启动的服务，必须在 5 秒内调用 startForeground，
        //    否则系统会抛 ANR/Crash（ForegroundServiceDidNotStartInTimeException）。
        //    悬浮窗服务本身不需要常驻通知，但为了满足系统要求必须挂一个。
        //    好在它是跟 KeepAliveService 共存的，通知会合并显示。
        startForegroundCompat()

        createFloatingButton()

        // ============================================================
        // 🔴 启动时默认隐藏（2026-12-14 用户要求）
        // ============================================================
        //
        // 【为什么改成默认隐藏】
        //
        // 用户判断："这个悬浮按钮只对抖音有存在的价值，其他 app 不会误触，
        //          正常在桌面和其他页面就不显示，只有在抖音极速版中显示"
        //
        // 这个判断是对的：
        //   - 抖音会吃掉 Home 键 → 需要悬浮按钮救命
        //   - 微信/相机/设置不吃 Home 键 → 按 Home 就能回桌面，按钮纯属碍事
        //
        // 所以改成：**默认隐藏，只有进抖音时才显示**。
        //
        // 显示时机：
        //   - 主页点「抖音极速版」卡片 → setVisible(true)
        //   - 回到桌面（MainActivity.onResume）→ setVisible(false)
        //
        // 这个方案不依赖无障碍/使用统计权限，覆盖 99% 的实际场景。
        setButtonVisible(false)
    }

    /**
     * 满足前台服务要求的最小通知。
     * 优先级最低、静默、不显示时间，尽量不打扰。
     */
    private fun startForegroundCompat() {
        try {
            val channelId = "onetap_floating_home"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                if (nm.getNotificationChannel(channelId) == null) {
                    val channel = android.app.NotificationChannel(
                        channelId,
                        "悬浮回家按钮",
                        android.app.NotificationManager.IMPORTANCE_MIN
                    ).apply {
                        setShowBadge(false)
                        enableLights(false)
                        enableVibration(false)
                        setSound(null, null)
                    }
                    nm.createNotificationChannel(channel)
                }
            }

            val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                android.app.Notification.Builder(this, channelId)
            } else {
                @Suppress("DEPRECATION")
                android.app.Notification.Builder(this)
            }.apply {
                setContentTitle("回家按钮")
                setContentText("点悬浮按钮可随时回到桌面")
                setSmallIcon(android.R.drawable.ic_menu_revert)
                setOngoing(true)
                setShowWhen(false)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    @Suppress("DEPRECATION")
                    setPriority(android.app.Notification.PRIORITY_MIN)
                }
            }.build()

            startForeground(FLOATING_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.e(TAG, "进入前台状态失败（悬浮窗仍会尝试显示）", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    private fun createFloatingButton() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (windowManager == null) {
            Log.e(TAG, "拿不到 WindowManager，悬浮按钮无法创建")
            return
        }

        // 自绘"房子"图标：房子是全人类通用的"回家"符号，
        // 比任何文字或箭头都更不需要学习
        val button = HomeIconView(this).apply {
            contentDescription = "回到桌面"
        }

        // Android 8.0+ 必须用 TYPE_APPLICATION_OVERLAY
        // 低版本用 TYPE_PHONE
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val size = (64 * resources.displayMetrics.density).toInt()

        params = WindowManager.LayoutParams(
            size,
            size,
            windowType,
            // 不抢焦点（否则会挡住输入法）
            //
            // ⚠️ 注意：这里**不能**加 FLAG_LAYOUT_NO_LIMITS。
            //    那个标志允许窗口画到屏幕外（包括状态栏和导航栏区域），
            //    一旦加上，配合拖动就能把按钮拖出可视区域，再也找不回来。
            //    去掉它之后，系统会自动把窗口限制在屏幕内。
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // ============================================================
            // 初始位置：用户亲手拖定的位置（v7 · 最终）
            // ============================================================
            //
            // 【位置演进史 —— 这段很值得记，避免以后反复调】
            //
            //  v1: 0.55  → 挡住「看戏」卡片的喇叭按钮 ❌
            //  v2: 0.72  → 不挡喇叭了，但压在微信卡上 ⚠️
            //  v3: 0.18  → 压住天气卡的「晴 15°C」文字 ⚠️
            //  v4: 0.245 → 压住抖音卡的喇叭按钮 ❌
            //  v5: 0.72  → 微信卡右侧（用户说要删微信卡）⚠️
            //  v6: 0.613 → 看戏卡和微信卡缝隙（还是不对）
            //  v7: 0.2104 + 贴右边缘 11px → ✅ 用户亲手拖定，认可
            //
            // 【关键教训】
            //
            // 我调了 6 次都不对，最后是**用户自己拖到位**的。
            // 说明这个"该放哪"的问题，靠我量截图 + 算坐标是低效的：
            //   - 我量到的是"当前布局"的空隙
            //   - 但用户想要的是"视觉上的舒适位置"
            //   - 这两者不是一回事
            //
            // 正确做法应该是：先让用户拖，再读系统坐标固化。
            // 这次就是这么解决的。
            //
            // 【用户拖定的实际坐标（本机实测）】
            //   mAttrs = (893, 448)
            //   mFrame = [893, 528][1069, 704]
            //   按钮尺寸 176×176
            //   右边距 = 1080 - (893 + 176) = 11px
            //
            // 【坐标系换算（踩过两次的坑）】
            //
            // 1. params.y **不含状态栏**，mFrame 和截图**含状态栏**（差 80px）
            //    StatusBar mFrame = [0,0][1080,80]
            //
            // 2. displayMetrics.heightPixels **不含导航栏**
            //    物理 2340，但 heightPixels = 2129（差 211 虚拟导航栏）
            //
            // 【最终参数 · v7（2026-12-14 用户亲手拖定，已确认不再改动）】
            //
            // ⚠️ 用户明确要求：**按钮圆心不要再动了**。
            //    后续如果主页布局变化，也不许自动调整这个位置。
            //
            // 用户拖定的实际坐标（本机实测）：
            //   mAttrs = (893, 448)
            //   mFrame = [893, 528][1069, 704]
            //   按钮尺寸 176×176
            //   右边距 = 1080 - (893 + 176) = 11px
            //
            // y = 2129 × 0.2104 = 448
            //   → 截图顶部 528，圆心 616，占整屏 26.3%
            // x = 1080 - 176 - 11 = 893（贴右边缘，右边距 11px）
            val screenWidth = resources.displayMetrics.widthPixels
            val screenHeight = resources.displayMetrics.heightPixels
            x = screenWidth - size - dp(4)
            y = (screenHeight * 0.2104f).toInt()
        }

        // ===== 点击：回桌面 =====
        button.setOnClickListener {
            Log.i(TAG, "点了悬浮回家按钮")
            goHome()
        }

        // ===== 拖动：可以挪位置 =====
        // 万一挡住了她想看的东西，能自己拖开
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        button.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    // 移动超过 10 像素才算拖动，避免轻微抖动误判
                    if (!isDragging && (Math.abs(dx) > 10 || Math.abs(dy) > 10)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        // 🔒 关键：把坐标夹在屏幕内，防止拖出可视区域
                        params.x = clampX(initialX + dx.toInt())
                        params.y = clampY(initialY + dy.toInt())
                        try {
                            windowManager?.updateViewLayout(button, params)
                        } catch (e: Exception) {
                            Log.e(TAG, "拖动更新位置失败", e)
                        }
                    }
                    isDragging
                }
                MotionEvent.ACTION_UP -> {
                    // 拖动过就不算点击，避免"想挪位置却回了桌面"
                    isDragging
                }
                else -> false
            }
        }

        try {
            // 🔒 添加前先把初始位置夹紧一次：
            // 万一屏幕分辨率变了（比如换了横屏/分屏），初始坐标可能越界。
            params.x = clampX(params.x)
            params.y = clampY(params.y)

            windowManager?.addView(button, params)
            floatingView = button
            Log.i(TAG, "悬浮回家按钮已显示 x=${params.x} y=${params.y}")
        } catch (e: Exception) {
            // 最常见原因：没有悬浮窗权限
            Log.e(TAG, "添加悬浮窗失败（可能没有 SYSTEM_ALERT_WINDOW 权限）", e)
        }
    }

    /**
     * 回桌面。
     *
     * 注意：这里**不能**用 KEYCODE_HOME 模拟按键 ——
     * 那正是被抖音吃掉的那条路。
     *
     * 正确做法：直接发一个 HOME 类别的 Intent，
     * 让系统把桌面 Activity 拉到前台。这条路径不经过抖音。
     */
    private fun goHome() {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
            Log.i(TAG, "已发送回桌面 Intent")
        } catch (e: Exception) {
            Log.e(TAG, "回桌面失败，改用显式启动", e)
            // 兜底：直接启动我们自己的桌面
            try {
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                )
            } catch (e2: Exception) {
                Log.e(TAG, "兜底回桌面也失败了", e2)
            }
        }
    }

    /**
     * 把 X 坐标夹在屏幕水平范围内。
     *
     * ============ 为什么必须夹紧 ============
     *
     * 拖动时如果只做 `x = 起始x + 位移`，手指划多远就移多远，
     * 窗口会跑到屏幕外面 —— **用户再也看不到、也点不到它了**。
     *
     * 而悬浮窗一旦完全移出屏幕，唯一的补救方式是：
     *   - 杀掉服务重启（普通用户不会）
     *   - 进设置重置（她更不会）
     *
     * 所以这是**必须**的防护，不是可选优化。
     *
     * 边界计算：
     *   左边最小 = 0 + 一点边距（避免贴死左边缘）
     *   右边最大 = 屏幕宽 - 按钮宽 - 一点边距
     */
    private fun clampX(x: Int): Int {
        val screenWidth = resources.displayMetrics.widthPixels
        val margin = dp(4)
        val maxX = screenWidth - params.width - margin
        return x.coerceIn(margin, maxX.coerceAtLeast(margin))
    }

    /**
     * 把 Y 坐标夹在屏幕垂直范围内。
     *
     * ============ 边界为什么要用"实际可用区域" ============
     *
     * 最初我用 `resources.displayMetrics.heightPixels`（物理高度 2340px）
     * 减去状态栏和导航栏高度。但实测发现 MIUI 的状态栏比标准安卓高得多：
     *
     *   wm size      → 1080x2340   （物理尺寸）
     *   dumpsys window displays → app=1080x2130  （实际可用）
     *
     * 也就是说状态栏占了 **210px**，而不是我估算的 66px。
     *
     * 如果按 66px 算，按钮就可能被塞到状态栏底下 —— 被遮住一半。
     *
     * 所以这里改用 **WindowManager 的 currentWindowMetrics**（API 30+）
     * 或 `getRealMetrics` 与 `displayMetrics` 的差值来算实际可用区域，
     * 拿不到时再退回估算。
     *
     * 稳妥起见，最终边界取"估算值"和"实际可用值"里**更保守**的那个。
     */
    private fun clampY(y: Int): Int {
        val physicalHeight = resources.displayMetrics.heightPixels

        // 估算：物理高度 - 状态栏 - 导航栏
        val statusBarHeight = getStatusBarHeight()
        val navBarHeight = getNavBarHeight()
        val margin = dp(4)

        val estimatedMinY = statusBarHeight + margin
        val estimatedMaxY = physicalHeight - navBarHeight - params.height - margin

        // 实际可用区域（更可靠）
        val usable = getUsableScreenSize()
        val actualMinY = usable.second.first + margin
        val actualMaxY = usable.second.second - params.height - margin

        // 取更保守（更靠内）的边界
        val minY = maxOf(estimatedMinY, actualMinY)
        val maxY = minOf(estimatedMaxY, actualMaxY)

        return y.coerceIn(minY, maxY.coerceAtLeast(minY))
    }

    /**
     * 获取实际可用屏幕区域。
     *
     * @return Pair(宽度范围, 高度范围)，均为像素。
     *         拿不到时返回整个物理屏幕。
     */
    private fun getUsableScreenSize(): Pair<Pair<Int, Int>, Pair<Int, Int>> {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wm = windowManager
                if (wm != null) {
                    val bounds = wm.currentWindowMetrics.bounds
                    return Pair(
                        Pair(bounds.left, bounds.right),
                        Pair(bounds.top, bounds.bottom)
                    )
                }
            }
            // API 30 以下：物理尺寸减去系统装饰
            val w = resources.displayMetrics.widthPixels
            val h = resources.displayMetrics.heightPixels
            Pair(Pair(0, w), Pair(0, h))
        } catch (e: Exception) {
            Log.e(TAG, "获取可用屏幕区域失败，回退到物理尺寸", e)
            val w = resources.displayMetrics.widthPixels
            val h = resources.displayMetrics.heightPixels
            Pair(Pair(0, w), Pair(0, h))
        }
    }

    /** 取状态栏高度（像素）。拿不到就用 24dp 估算。 */
    private fun getStatusBarHeight(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dp(24)
    }

    /** 取导航栏高度（像素）。拿不到就用 48dp 估算。 */
    private fun getNavBarHeight(): Int {
        val resId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else dp(48)
    }

    /** dp 转像素 */
    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        super.onDestroy()
        floatingView?.let {
            try {
                windowManager?.removeView(it)
            } catch (e: Exception) {
                Log.e(TAG, "移除悬浮窗失败", e)
            }
        }
        floatingView = null
        instance = null
        Log.i(TAG, "悬浮回家按钮服务销毁")
    }

    companion object {
        private const val TAG = "FloatingHome"
        private const val FLOATING_NOTIFICATION_ID = 1002

        /**
         * 当前存活的实例。
         *
         * ============ 为什么需要这个 ============
         *
         * 戏曲页（OperaActivity）需要临时隐藏悬浮按钮，
         * 但 Activity 拿不到 Service 的实例 —— 它们是完全独立的组件。
         *
         * 用静态引用是最简单的桥接方式：
         *   Service 创建时把自己挂上去（onCreate）
         *   Service 销毁时摘下来（onDestroy）
         *   外部通过 setVisible(false) 控制
         *
         * ⚠️ 为什么不会内存泄漏：
         *    这里持有的是 Service 引用，不是 Activity。
         *    Service 是系统组件，生命周期由系统管理，
         *    onDestroy 里会置 null。
         */
        @Volatile
        private var instance: FloatingHomeService? = null

        /**
         * 显示/隐藏悬浮按钮（供戏曲页调用）。
         *
         * 戏曲页进入时隐藏（避免挡住卡片右侧的喇叭），退出时恢复。
         */
        fun setVisible(visible: Boolean) {
            val svc = instance ?: run {
                Log.w(TAG, "服务未运行，无法控制显隐")
                return
            }
            svc.setButtonVisible(visible)
        }

        fun start(context: Context) {
            try {
                val intent = Intent(context, FloatingHomeService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "启动悬浮回家按钮服务失败", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, FloatingHomeService::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "停止悬浮回家按钮服务失败", e)
            }
        }
    }
}
