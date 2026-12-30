package tech.huangsh.onetap.ui.activity

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import tech.huangsh.onetap.data.model.Settings
import tech.huangsh.onetap.ui.screens.home.HomeScreen
import tech.huangsh.onetap.ui.theme.OneTapTheme
import tech.huangsh.onetap.utils.LauncherUtils
import tech.huangsh.onetap.viewmodel.MainViewModel
import tech.huangsh.onetap.viewmodel.SettingsViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    /**
     * 本次是否强制显示设置引导页（设置页「重新检查手机设置」触发）。
     *
     * ⚠️ 只在内存里，不持久化。所以：
     *   - 点到就显示
     *   - Activity 销毁后重新打开 → 恢复 false
     *   - **永远不会导致开机卡在引导页**
     */
    private val forceSetupState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val t0 = android.os.SystemClock.uptimeMillis()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 初次创建时读一次性 flag（设置页「重新检查」带进来的）
        forceSetupState.value = intent?.getBooleanExtra(EXTRA_FORCE_SETUP, false) ?: false
        val t1 = android.os.SystemClock.uptimeMillis()

        // 检查并更新默认启动器状态
        updateLauncherStatus()

        // 返回键兜底：作为桌面，返回键不能退出
        setupBackPressGuard()

        // ⚡ 启动保活前台服务：
        // 让进程常驻内存，这样按 Home 回桌面是热启动（0ms），而不是 3.6 秒冷启动。
        // 放在 setContent 之前调用，让它在首帧渲染前就开始保护进程。
        tech.huangsh.onetap.service.KeepAliveService.start(this)

        // 🏠 启动悬浮「回家」按钮：
        // 实测抖音极速版会吃掉 KEYCODE_HOME，奶奶按底部 ◯ 出不来。
        // 悬浮窗在系统层，抖音的窗口碰不到它，所以这条路绕得过去。
        tech.huangsh.onetap.service.FloatingHomeService.start(this)

        setContent {
            val settings by settingsViewModel.settings.collectAsState(initial = Settings())

            // 把播报设置同步给 ViewModel（卡片点击时要用）
            androidx.compose.runtime.LaunchedEffect(
                settings.announceOnTap,
                settings.announceDelayMs,
                settings.announceOnLongPress
            ) {
                viewModel.updateAnnounceSettings(
                    onTap = settings.announceOnTap,
                    delayMs = settings.announceDelayMs,
                    onLongPress = settings.announceOnLongPress
                )
            }

            OneTapTheme(
                darkTheme = false,
                highContrast = settings.highContrast,
                fontSize = settings.fontSize,
                themeMode = settings.themeMode
            ) {
                // ============================================================
                // 首次启动引导（2026-12-14 新增，A2 任务）
                // ============================================================
                //
                // 【为什么放在这里而不是单独的 Activity】
                //
                // 放这里的好处：
                //   1. 不用改 Manifest（少一个 exported 声明，更安全）
                //   2. 引导完成后直接切到主页，没有 Activity 跳转动画
                //   3. 主题已经应用，样式一致
                //
                // ============================================================
                // 🔴 2026-12-16 重大修正：改为「一次性」，绝不重复拦截
                // ============================================================
                //
                // 【用户报障】
                //
                //   「我今天拿到手机发现它关机了，我开机后发现
                //     它停留在权限确定页，这些我觉得在我第一次
                //     设置好之后，后面就不要出现这个页面了」
                //
                // 【根因：设计缺陷，不是代码 bug】
                //
                // 原设计：setup_done 只是个布尔值。
                //   - 设为 true → 以后都不显示
                //   - 一旦被清零 → 重新显示引导页
                //
                // 但 setup_done **被清零的路径太多**：
                //   1. 设置里点「重新检查手机设置」（SettingsScreen:138）
                //   2. SharedPreferences 的 apply() 是**异步写盘**，
                //      写完前进程被杀 → 丢失（关机/低内存都可能）
                //   3. 清除数据 / 重装
                //
                // 结果：奶奶开机 → 看到一堆她看不懂的权限页
                //      → 不会操作 → 卡住 → 以为手机坏了
                //
                // 这是**老人都市传说中的最坏情况**：
                // 一气之下把 App 删了。
                //
                // 【修正方案：两道锁】
                //
                //   第一道（主）：setup_done 用 **commit()** 同步写盘，
                //                  保证写完才返回，不会丢。
                //
                //   第二道（兜底）：加一个 "ever_setup_done" 永久标记，
                //                  一旦写过就**永不消除**（连设置页
                //                  的「重新检查」也不清它）。
                //
                //                  只有当 ever_setup_done 不存在时
                //                  （= 真的从没设置过）才显示引导页。
                //
                // 这样即使 setup_done 被清零，ever_setup_done 还在，
                // 引导页也不会自己弹出来。用户想手动检查，
                // 走设置页的「重新检查手机设置」入口。
                //
                // ⚠️ 判断要在 setContent 内部用 remember 做，
                //    不能用 Activity 的字段 —— 因为 Activity 重建时字段会重新初始化。
                val prefs = remember {
                    getSharedPreferences("onetap_setup", MODE_PRIVATE)
                }

                // 🔑 关键：读永久标记，不是读 setup_done
                var setupDone by remember {
                    mutableStateOf(
                        // ============================================================
                        // 老用户自动迁移（2026-12-16）
                        // ============================================================
                        //
                        // 这次改版之前，判断用的是 setup_done。
                        // 已经设置过的老用户手机上有两种痕迹：
                        //   - setup_done = true          （正常走完过）
                        //   - autostart_confirmed = true  （点过"我已开启"）
                        //
                        // 只要有一个成立，就说明"这个人已经设置过了"，
                        // 应该直接补上 ever_setup_done，不再让他走一遍。
                        //
                        // ⚠️ 为什么要做这个迁移：
                        //    你手机上现在是 setup_done=false + autostart_confirmed=true
                        //    （引导页被打断过，没走完）
                        //    如果不迁移，新版本装上后又会弹引导页 —— 
                        //    这正是你要抱怨的那件事。
                        prefs.getBoolean(KEY_EVER_SETUP_DONE, false) ||
                        migrateIfAlreadySetUp(prefs)
                    )
                }

                // 一次性强制显示（设置页点「重新检查手机设置」时传进来）
                //
                // ⚠️ 用 Activity 级 state 而不是 remember(intent)：
                //    singleTask 模式下再次启动是 onNewIntent，
                //    remember 不会因此重新计算，必须由 Activity 主动推状态。
                val forceSetup by forceSetupState

                if (!setupDone || forceSetup) {
                    tech.huangsh.onetap.ui.screens.setup.SetupGuideScreen(
                        onFinish = {
                            // ⚠️ 用 commit() 而不是 apply()
                            //
                            // apply() 是异步写盘：把修改放进内存立刻返回，
                            // 后台线程再写文件。如果这中间进程被系统杀掉
                            // （关机、低内存），修改就丢了。
                            //
                            // commit() 是同步写盘：写完才返回，
                            // 保证落盘成功。代价是阻塞几毫秒 ——
                            // 这个场景完全可以接受。
                            prefs.edit()
                                .putBoolean(KEY_EVER_SETUP_DONE, true)
                                .commit()
                            setupDone = true
                            // 清掉一次性 flag，避免引导页反复出现
                            forceSetupState.value = false
                        },
                        allowSkip = true
                    )
                } else {
                    HomeScreen(viewModel)
                }
            }
        }
        val t2 = android.os.SystemClock.uptimeMillis()

        android.util.Log.i(
            "OneTapStartup",
            "MainActivity.onCreate：super ${t1 - t0}ms, setContent ${t2 - t1}ms, " +
                    "距进程启动 ${t2 - tech.huangsh.onetap.OneTapApp.PROCESS_START}ms"
        )
    }
    
    override fun onResume() {
        super.onResume()
        // 每次恢复时检查启动器状态
        updateLauncherStatus()

        // ============================================================
        // 🔴 回到桌面 → 隐藏悬浮回家按钮（2026-12-14）
        // ============================================================
        //
        // 悬浮按钮只在抖音里需要（抖音吃掉 Home 键，奶奶按 Home 回不来）。
        // 其他任何情况（桌面、微信、相机、戏曲页）都不该显示：
        //   - 没用：按 Home 就能回桌面
        //   - 碍事：挡住界面内容
        //   - 危险：容易误触
        //
        // 这里在 onResume 里隐藏，覆盖所有"回到桌面"的路径：
        //   - 悬浮按钮点击
        //   - 系统 Home 键
        //   - 最近任务切回来
        //   - 其他 App 退出
        tech.huangsh.onetap.service.FloatingHomeService.setVisible(false)
    }

    /**
     * singleTask 模式下，如果 Activity 已存在，
     * 再次启动不会走 onCreate，而是走这里。
     *
     * 设置页点「重新检查手机设置」时会带上 EXTRA_FORCE_SETUP，
     * 但要能生效，必须让 Compose 那边知道有新 Intent 了。
     */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // 把新 Intent 设为当前 Intent
        setIntent(intent)
        // singleTask 复用实例时，主动推状态给 Compose
        forceSetupState.value = intent?.getBooleanExtra(EXTRA_FORCE_SETUP, false) ?: false
    }
    
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // 只处理 Home 键；返回键交给 onBackPressedDispatcher（见 setupBackPressGuard）
        return when (keyCode) {
            KeyEvent.KEYCODE_HOME -> {
                // 如果是默认启动器，不做任何处理，保持在当前界面
                if (LauncherUtils.isDefaultLauncher(this)) {
                    true
                } else {
                    super.onKeyDown(keyCode, event)
                }
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    /**
     * 返回键兜底：在主页按返回键时**什么都不做**，绝不退出。
     *
     * 为什么这样写（而不是在 onKeyDown 里拦 KEYCODE_BACK）：
     *
     *   Android 的返回键走 OnBackPressedDispatcher 这条链，优先级是：
     *     1. Compose 的 BackHandler（底部弹窗等会注册）
     *     2. 这里注册的兜底 callback
     *     3. 默认行为 = finish()（退出 Activity）
     *
     *   如果在 onKeyDown 里直接 return true 吃掉事件，第 1 步就被跳过了，
     *   结果是：弹窗打开时按返回键关不掉 —— 对奶奶来说是"卡住了"。
     *
     *   用 dispatcher 注册兜底，既保证弹窗能关，又保证没弹窗时不退出。
     */
    private fun setupBackPressGuard() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // 能走到这里，说明没有 Compose BackHandler 消费这个事件（没有弹窗）
                // 作为桌面，返回键不应该退出，也不应该回系统桌面 —— 什么都不做
                // 注意：绝对不要调 finish()，否则奶奶会看到"桌面没了"
            }
        })
    }
    
    /**
     * 更新启动器状态
     */
    private fun updateLauncherStatus() {
        lifecycleScope.launch {
            settingsViewModel.refreshDefaultLauncherStatus()
        }
    }

    /**
     * 老用户自动迁移：判断"这个人已经设置过了"。
     *
     * ============================================================
     * 【为什么需要这个】
     * ============================================================
     *
     * 老版本只用 setup_done 一个标记。有些情况下它会残留为 false：
     *   - 引导页走完但写入被中断（apply 异步丢盘）
     *   - 曾点过「重新检查手机设置」后中途退出
     *
     * 但这些用户往往有 autostart_confirmed = true
     * （点过"我已开启，不再提醒"那个按钮）。
     *
     * 这个痕迹足以说明"他设置过"，不应该再烦他一次。
     *
     * ============================================================
     * 【⚠️ 只读不改，副作用只在确认成立时才写】
     * ============================================================
     *
     * 这个方法有副作用（会写 ever_setup_done），但只在
     * 确认"已设置过"时才写。全新安装（两个值都没有）不会被误判。
     *
     * @return true = 已设置过（调用方应该直接进主页）
     */
    private fun migrateIfAlreadySetUp(
        prefs: android.content.SharedPreferences
    ): Boolean {
        // 两个旧痕迹：任一成立就算"设置过"
        val alreadySetUp =
            prefs.getBoolean("setup_done", false) ||
            prefs.getBoolean("autostart_confirmed", false)

        if (!alreadySetUp) return false

        // 补上永久标记，用 commit() 保证落盘
        prefs.edit()
            .putBoolean(KEY_EVER_SETUP_DONE, true)
            .commit()

        android.util.Log.i(
            "OneTapSetup",
            "检测到老用户已设置过（setup_done=${prefs.getBoolean("setup_done", false)}, " +
                    "autostart_confirmed=${prefs.getBoolean("autostart_confirmed", false)}），" +
                    "已自动迁移为 ever_setup_done=true，不再显示引导页"
        )
        return true
    }

    companion object {
        /**
         * 🔑 "永久已设置"标记（2026-12-16 新增）。
         *
         * ============================================================
         * 【为什么要它 —— 原来的 setup_done 不够用】
         * ============================================================
         *
         * 老设计只用一个 setup_done 布尔值控制是否显示引导页。
         * 问题：它被清零的路径太多 ——
         *   1. 设置页「重新检查手机设置」会主动清零
         *   2. apply() 异步写盘，关机/低内存时可能丢
         *   3. 清除数据 / 重装
         *
         * 一旦清零，奶奶开机就看到一堆看不懂的权限页，
         * 不会操作 → 卡住 → 以为手机坏了。
         *
         * ============================================================
         * 【新设计：两个 key 分工】
         * ============================================================
         *
         *   setup_done（旧的，保留兼容）
         *     → 只在设置页「重新检查」里用，表示"这次要重新走一遍"
         *
         *   ever_setup_done（新的，本常量）
         *     → 只要设置过一次就永远是 true
         *     → **任何地方都不许把它设回 false**
         *     → 只有清除 App 数据 / 重装才会消失
         *
         * MainActivity 现在读 ever_setup_done 决定显示哪个界面，
         * 所以引导页**只会出现一次**（真·首次安装）。
         *
         * 想手动检查权限 → 走设置页的「重新检查手机设置」入口。
         */
        private const val KEY_EVER_SETUP_DONE = "ever_setup_done"

        /**
         * 一次性 flag：设置页点「重新检查手机设置」时传进来，
         * 让 MainActivity 这次显示引导页。
         *
         * ⚠️ 是一次性的：只影响本次启动，不写任何持久存储。
         *    所以即使奶奶点了这个按钮又中途退出，
         *    下次开机也**不会**卡在引导页。
         */
        const val EXTRA_FORCE_SETUP = "force_setup"
    }
}