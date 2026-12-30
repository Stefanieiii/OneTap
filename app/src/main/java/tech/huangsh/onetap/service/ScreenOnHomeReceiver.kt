package tech.huangsh.onetap.service

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.util.Log
import tech.huangsh.onetap.ui.activity.MainActivity

/**
 * 开屏回主界面。
 *
 * ============================================================
 * 【用户的需求 —— 2026-12-14】
 * ============================================================
 *
 * 用户原话：
 *   "老人一般都有习惯，就是无论在什么页面，按了侧边息屏后，
 *    下次再开屏我希望都能显示在主界面，
 *    这样也能处理一些误触的情况，
 *    因为可能到一些不懂的界面默认反应就是息屏"
 *
 * ============================================================
 * 【这个需求非常关键，是整个项目里最重要的一条】
 * ============================================================
 *
 * 用户说的"默认反应就是息屏"，道出了一个**老人面对陌生界面的本能**：
 *
 *   奶奶不小心进了某个不认识的页面
 *     ↓
 *   她不知道怎么退出来
 *     ↓
 *   她的本能反应：按侧边电源键把屏幕关掉
 *     ↓
 *   再按一次打开 —— 希望能"重新开始"
 *
 * 但如果开屏后还停在那个陌生页面，她会：
 *   - 反复息屏开屏好几次（无效）
 *   - 最后可能把手机放下，觉得"坏了"
 *   - 或者乱点，进入更深的页面
 *
 * **"息屏开屏 = 回到起点"** 是老人心里默认的操作模型。
 * 这个功能就是把这个直觉变成现实。
 *
 * ============================================================
 * 【💡 类比：这就像仪器的"复位键"】
 * ============================================================
 *
 * 仪器面板上有个 RESET 按钮，按一下不管在什么菜单，
 * 都回到初始状态。老人不知道菜单怎么退，但知道"关一下再开"。
 *
 * 我们把这个"关一下再开"变成真正的复位。
 *
 * ============================================================
 * 【技术实现】
 * ============================================================
 *
 * 监听两个广播：
 *
 *   1. ACTION_SCREEN_ON     —— 屏幕亮起（按电源键后立刻）
 *   2. ACTION_USER_PRESENT  —— 用户解锁（划开锁屏后）
 *
 * 为什么两个都要：
 *   - 本机**没有设锁屏密码**，按电源键后直接就是桌面，
 *     这时 ACTION_USER_PRESENT 可能不触发
 *   - 只监听 SCREEN_ON 又可能在"刚亮屏还没解锁"时抢焦点
 *
 * 所以：两个都监听，但加**去重**逻辑，避免重复启动。
 *
 * ⚠️ Android 10+ 限制了后台启动 Activity，但：
 *    - 本机是 Android 9，限制较松
 *    - 我们持有**前台服务**（KeepAliveService），属于允许的场景
 *    - 且我们是**默认 Launcher**，启动自己不受限制
 *
 * ============================================================
 * 【用户可以在设置里关闭】
 * ============================================================
 *
 * 有些场景下这个功能不合适：
 *   - 奶奶正在看戏曲，息屏后回来应该继续看
 *   - 正在视频通话中息屏（虽然通话不会息屏）
 *
 * 所以设置里提供开关，默认开启。
 */
class ScreenOnHomeReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ScreenOnHome"

        /** 去重时间窗：2 秒内只处理一次 */
        private const val DEDUP_MS = 2000L

        /** 上次处理时间 */
        @Volatile
        private var lastHandledTime = 0L

        /**
         * 注册广播接收器。
         *
         * ⚠️ 必须在 Application 或常驻 Service 里注册，
         *    不能在 Activity 里注册 —— Activity 会销毁，
         *    而我们需要"任何时候息屏开屏都生效"。
         */
        fun register(context: Context) {
            try {
                val receiver = ScreenOnHomeReceiver()
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    context.registerReceiver(receiver, filter)
                }
                Log.i(TAG, "开屏回主界面：广播已注册")
            } catch (e: Exception) {
                Log.e(TAG, "注册开屏广播失败", e)
            }
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return

        val action = intent.action
        Log.d(TAG, "收到广播: $action")

        // 去重：SCREEN_ON 和 USER_PRESENT 可能连续触发
        val now = System.currentTimeMillis()
        if (now - lastHandledTime < DEDUP_MS) {
            Log.d(TAG, "去重，跳过")
            return
        }

        // 检查用户是否关闭了这个功能
        val prefs = context.getSharedPreferences("onetap_setup", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("screen_on_home_enabled", true)
        if (!enabled) {
            Log.d(TAG, "功能已关闭，跳过")
            return
        }

        // 检查屏幕确实亮了、且已解锁
        if (!isScreenOnAndUnlocked(context)) {
            Log.d(TAG, "屏幕未亮或未解锁，跳过")
            return
        }

        lastHandledTime = now

        // ============================================================
        // 直接启动主界面（不做"是否已在桌面"判断）
        // ============================================================
        //
        // 【⚠️ 2026-12-14 重大教训：不要画蛇添足】
        //
        // 第一版加了个"如果已经在桌面就跳过"的优化，
        // 用 ActivityManager.getRunningTasks 判断。
        //
        // 结果：这个 API 在 Android 5.0+ 已废弃，
        //       **永远返回调用方自己的包名**，
        //       导致"已在桌面"永远为真 → 功能彻底失效。
        //
        // 实测：进抖音息屏开屏，没有回桌面。用户报障确认。
        //
        // 【为什么"总是启动"反而更好】
        //
        // 因为 launchHome() 用了 FLAG_ACTIVITY_SINGLE_TOP：
        //   - 如果 MainActivity 已在栈顶 → 复用，不重建，**不闪屏**
        //   - 如果 MainActivity 在栈里但被盖住 → CLEAR_TOP 清掉上层，回到桌面
        //   - 如果 MainActivity 不在栈里 → 新建
        //
        // 三种情况都是正确行为，且都不会闪屏。
        //
        // **所以那个"优化"完全是多余的，只带来了 bug。**
        //
        // 💡 教训：不要为了"优化"引入不可靠的 API 依赖。
        //    宁可多一次无害的调用，也不要一个会失败的判断。
        launchHome(context)
    }

    /**
     * 检查屏幕是否亮着且已解锁。
     *
     * 【为什么必须检查】
     *
     * 如果屏幕还锁着就启动 Activity，会有两个问题：
     *   1. Activity 在锁屏后面启动，用户看不到
     *   2. 可能触发系统安全限制（后台启动 Activity 被拦）
     *
     * 所以必须等到"亮屏 + 解锁"才动作。
     */
    private fun isScreenOnAndUnlocked(context: Context): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

            // ⚠️ isScreenInteractive 是 API 30 才有的，
            //    本机是 Android 9（API 28），必须用旧 API isInteractive
            val screenOn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.isInteractive
            } else {
                @Suppress("DEPRECATION")
                pm.isScreenOn
            }
            val unlocked = !km.isKeyguardLocked

            Log.d(TAG, "screenOn=$screenOn unlocked=$unlocked")
            screenOn && unlocked
        } catch (e: Exception) {
            Log.e(TAG, "检查屏幕状态失败", e)
            false
        }
    }

    /**
     * 启动主界面。
     *
     * 【Intent 标志说明】
     *
     * FLAG_ACTIVITY_NEW_TASK
     *   从非 Activity 上下文启动 Activity 必须加这个
     *
     * FLAG_ACTIVITY_CLEAR_TOP
     *   如果 MainActivity 已在栈里，清掉它上面的所有 Activity
     *   （比如设置页、联系人页），回到干净的桌面
     *
     * FLAG_ACTIVITY_SINGLE_TOP
     *   如果 MainActivity 已经在栈顶，不重建，直接复用
     *   （避免闪一下白屏）
     *
     * FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
     *   重置任务栈状态
     */
    /**
     * 启动主界面。
     *
     * ============================================================
     * 【2026-12-14 优化：用 moveTaskToFront 而不是 startActivity】
     * ============================================================
     *
     * 【问题】
     *
     * 实测时序（抖音在前台时开屏）：
     *   49.333  收到 USER_PRESENT
     *   49.361  系统 START MainActivity
     *   49.896  ⚠️ 抖音 pause timeout（卡 535ms）
     *   50.172  桌面才可见
     *
     * 总共 940ms，用户能看到"第一眼还是抖音"。
     *
     * 【根因】
     *
     * 抖音的 Activity 不响应 pause 请求（onPause 里做了耗时操作），
     * 系统必须等它超时才继续。这 535ms 是抖音造成的。
     *
     * ============================================================
     * 【方案：ActivityManager.moveTaskToFront()】
     * ============================================================
     *
     * 这是**直接操作任务栈**的 API，绕过 Activity 启动流程：
     *
     *   startActivity 路径：
     *     START Activity → 等当前 Activity onPause → 切换 → 显示
     *     （要等抖音 535ms）
     *
     *   moveTaskToFront 路径：
     *     直接告诉 WindowManager "把任务 t123 移到最前"
     *     → 立刻开始窗口切换，**不等抖音响应**
     *
     * 为什么快：
     *   moveTaskToFront 是系统级的任务栈操作，
     *   它只是改变窗口的 Z 序，不需要目标应用配合。
     *
     * 【为什么不需要无障碍服务】
     *
     * 因为我们只移动**自己的任务**（getAppTasks 只能拿到自己的），
     * 只需要 REORDER_TASKS 权限（普通权限，Manifest 声明即可）。
     *
     * 【降级策略】
     *
     * 如果 getAppTasks 返回空（任务不存在，比如进程刚被拉起），
     * 退回用 startActivity 正常启动。
     */
    private fun launchHome(context: Context) {
        try {
            // ============================================================
            // 第一步：把自己的任务移到最前
            // ============================================================
            //
            // 这一步对付**外部应用**（抖音、微信等）非常有效：
            // 它们在自己的任务栈里，moveTaskToFront 只改 Z 序，
            // 不需要抖音响应 pause，实测 55ms 就切换完成。
            //
            // ⚠️ 但它对付**自己应用内的页面**无效：
            //    OperaActivity / VideoCallActivity / ContactManagementActivity
            //    和 MainActivity 在**同一个任务栈**里，
            //    moveTaskToFront 只把整个任务移到最前，
            //    **栈内顺序不变** —— 移上来后栈顶还是那个子页面。
            //
            // 这就是用户实测反馈的现象：
            //    「联系人管理、打视频电话、看戏，这几个都不适用」
            //    而抖音、微信是外部应用，所以能生效。
            val am = context.getSystemService(Context.ACTIVITY_SERVICE)
                    as? android.app.ActivityManager

            var movedTask = false
            if (am != null) {
                val myTask = am.appTasks?.firstOrNull()
                if (myTask != null) {
                    myTask.moveToFront()
                    movedTask = true
                    Log.i(TAG, "moveTaskToFront 成功")
                }
            }

            // ============================================================
            // 第二步：启动 MainActivity（带 CLEAR_TOP）
            // ============================================================
            //
            // 【为什么第一步成功了还要第二步】
            //
            // 因为第一步只保证"我们的任务在最前"，
            // 不保证"MainActivity 在栈顶"。
            //
            // 这一步用 CLEAR_TOP 清掉 MainActivity 之上的所有页面：
            //   栈: [MainActivity, OperaActivity]  →  [MainActivity]
            //
            // 【为什么不会慢】
            //
            // 三种情况的实际开销：
            //
            //   1. MainActivity 已在栈顶（外部应用场景）
            //      → SINGLE_TOP 命中，只走 onNewIntent，不重建，~0ms
            //
            //   2. MainActivity 被自己的子页面盖住（本 bug 场景）
            //      → CLEAR_TOP finish 掉子页面。这是我们自己的 Activity，
            //        onPause 里没有耗时操作，响应很快
            //
            //   3. MainActivity 不在栈里（进程刚被拉起）
            //      → 新建，正常启动
            //
            // ⚠️ 关键是：第 2 步不会再等抖音 pause，
            //    因为第一步 moveTaskToFront 已经把抖音移走了。
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                )
            }
            context.startActivity(intent)
            Log.i(TAG, "开屏回主界面：已启动 MainActivity（moveTaskToFront=$movedTask）")
        } catch (e: Exception) {
            Log.e(TAG, "启动主界面失败", e)
        }
    }
}
