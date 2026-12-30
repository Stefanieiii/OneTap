package tech.huangsh.onetap.ui.screens.home

import android.Manifest
import android.content.Intent
import android.widget.Toast
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.OnPermissionCallback
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.huangsh.onetap.R
import tech.huangsh.onetap.data.model.AppInfo
import tech.huangsh.onetap.ui.activity.ContactManagementActivity
import tech.huangsh.onetap.ui.activity.PhoneCallActivity
import tech.huangsh.onetap.ui.activity.SettingsActivity
import tech.huangsh.onetap.ui.activity.VideoCallActivity
import tech.huangsh.onetap.ui.screens.components.BatteryIndicator
import tech.huangsh.onetap.ui.screens.components.BigAppCard
import tech.huangsh.onetap.ui.screens.components.CallBigCard
import tech.huangsh.onetap.ui.screens.components.CallCardType
import tech.huangsh.onetap.ui.screens.components.ContactActionBottomSheet
import tech.huangsh.onetap.ui.screens.components.ContactItem
import tech.huangsh.onetap.ui.screens.components.OperaBigCard
import tech.huangsh.onetap.ui.theme.OneTapTheme
import tech.huangsh.onetap.utils.ImageUtils
import tech.huangsh.onetap.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val contacts by viewModel.contacts.collectAsState()
    val apps by viewModel.apps.collectAsState()
    val currentTime by viewModel.currentTime.collectAsState() // 时间
    val currentDate by viewModel.currentDate.collectAsState() // 日期
    val currentWeek by viewModel.currentWeek.collectAsState() // 星期
    val currentLunarDate by viewModel.currentLunarDate.collectAsState() // 农历日期
    val weatherInfo by viewModel.weatherInfo.collectAsState() // 天气
    val batteryLevel by viewModel.batteryLevel.collectAsState() // 电量
    val isCharging by viewModel.isCharging.collectAsState() // 充电状态
    val showBottomSheet by viewModel.showBottomSheet.collectAsState()
    val selectedContact by viewModel.selectedContact.collectAsState()

    // 卡片播报开关（给不识字的长辈用）
    val announceOnTap by viewModel.announceOnTapState.collectAsState()
    // 注：长按教学已于 2026-12-14 移除（用户要求），
    //     MainViewModel 里的 announceOnLongPressState 保留但不再使用
    
    // 使用XXPermissions申请电话权限并拨打电话
    fun requestPhonePermissionAndCall(phoneNumber: String) {
        XXPermissions.with(context as androidx.activity.ComponentActivity)
            .permission(Manifest.permission.CALL_PHONE)
            .request(object : OnPermissionCallback {
                override fun onGranted(permissions: MutableList<String>, allGranted: Boolean) {
                    if (allGranted) {
                        // 权限已授予，执行打电话
                        val intent = viewModel.makePhoneCall(phoneNumber)
                        intent?.let { context.startActivity(it) }
                    }
                }
                
                override fun onDenied(permissions: MutableList<String>, doNotAskAgain: Boolean) {
                    // 权限被拒绝，显示提示
                    if (doNotAskAgain) {
                        Toast.makeText(context, "请在设置中开启电话权限才能拨打电话", Toast.LENGTH_LONG).show()
                        // 可以引导用户到设置页面
                        XXPermissions.startPermissionActivity(context, permissions)
                    } else {
                        Toast.makeText(context, "需要电话权限才能拨打电话", Toast.LENGTH_SHORT).show()
                    }
                }
            })
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        // 滚动状态需要被下面的"往上推"提示读取，
        // 所以提到 Column 外面声明
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                // ⚠️ 必须可滚动（2026-12-14）
                //
                // 主页现在有 5 张卡片：抖音 / 看戏 / 打视频电话 / 打电话 / 微信。
                // 5 张卡（每张约 130dp）+ 顶部天气卡（约 160dp）已经超过一屏高度。
                //
                // 不加 verticalScroll 的话，最下面的微信卡会被直接裁掉，
                // 用户看不到也点不到 —— 表现为"加了卡片但没显示"。
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 顶部时间 + 天气 + 设置按钮
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.speakTimeAndWeather() }
                ) {
                    Box(
                        modifier = Modifier.padding(16.dp).fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.Start
                        ) {
                            // 时间 + 电量 同一行：时间靠左，电量靠右
                            // 右侧留出 56dp 给设置齿轮让位，避免电池被齿轮盖住
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 56.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    currentTime,
                                    fontSize = 50.sp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )

                                // 分段电池：老人一眼看格子，不用读数字
                                BatteryIndicator(
                                    level = batteryLevel,
                                    isCharging = isCharging
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("$currentDate $currentWeek", color = MaterialTheme.colorScheme.onPrimary)
                            // 天气：拿不到真实数据时显示"暂无"，不编假温度
                            val weatherText = if (weatherInfo?.isValid == true) {
                                "${weatherInfo?.weatherIcon ?: ""} ${weatherInfo?.weather ?: ""} ${weatherInfo?.temperature ?: ""}°C"
                            } else {
                                stringResource(R.string.home_weather_unavailable)
                            }
                            Text(
                                "$currentLunarDate  $weatherText",
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }

                        IconButton(
                            onClick = {
                                val intent = Intent(context, SettingsActivity::class.java)
                                context.startActivity(intent)
                            },
                            modifier = Modifier.size(50.dp).align(Alignment.TopEnd)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings), modifier = Modifier.size(50.dp), tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }

                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ===== 抖音大卡片（H4：点一下直达推荐流）=====
            // 放在最上面：奶奶最高频的需求就是看视频，应该在视线第一落点
            // 排除出下方小格子，避免同一个 App 出现两次让她困惑"点哪个"
            val douyinApp = apps.firstOrNull {
                it.packageName == "com.ss.android.ugc.aweme.lite" ||
                it.packageName == "com.ss.android.ugc.aweme"
            }
            if (douyinApp != null) {
                BigAppCard(
                    app = douyinApp,
                    subtitle = if (announceOnTap) stringResource(R.string.home_subtitle_tap_to_watch) else null,
                    showSpeaker = announceOnTap,
                    // 点喇叭：只播报，不打开（让她先确认这是什么）
                    onSpeakerClick = if (announceOnTap) {
                        { viewModel.speakAppName("抖音极速版。点一下这里，就能看小视频。") }
                    } else null,
                    // 点主体：播报 + 打开
                    onClick = {
                        viewModel.launchAppWithAnnounce(
                            packageName = douyinApp.packageName,
                            announceText = "抖音，看视频",
                            onLaunch = { intent ->
                                // ============================================================
                                // 🔴 进抖音前显示悬浮回家按钮（2026-12-14）
                                // ============================================================
                                //
                                // 为什么只对抖音显示：
                                //   抖音会吃掉 Home 键，奶奶想回桌面按 Home 没反应，
                                //   会以为手机坏了。悬浮按钮是"救命"的。
                                //
                                //   其他 App（微信/相机/设置）不吃 Home 键，
                                //   按 Home 就能回桌面，悬浮按钮纯属碍事 + 容易误触。
                                //
                                // 隐藏时机：MainActivity.onResume 里（回到桌面就藏）
                                tech.huangsh.onetap.service.FloatingHomeService.setVisible(true)
                                context.startActivity(intent)
                            }
                        )
                    }
                    // ⚠️ 2026-12-14 用户要求去掉长按教学
                    //
                    // 理由：
                    //   1. 喇叭按钮已经承担"只播报"功能，长按是重复的
                    //   2. 奶奶手指抖，长按容易误触发
                    //   3. 实测用不上
                    //
                    // 保留 BigAppCard 的 onLongPress 参数（传 null），
                    // 以后想恢复只需在这里加回来。
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // ===== 打视频电话 大卡片 =====
            //
            // 【卡片顺序（2026-12-14 用户调整）】
            //   1. 抖音极速版   ← 最高频
            //   2. 打视频电话   ← 第二高频（想见人）
            //   3. 打电话       ← 第三高频（听声音）
            //   4. 看戏         ← 次高频（自己听戏）
            //   5. 微信         ← 旁人帮她加好友时用
            //
            // 用户 2026-12-14 的判断：
            //   "微信中联系人就是用来打视频电话的，通讯录中的就来打普通电话"
            //
            // 原来：点联系人 → 弹底部菜单 → 选视频/语音/电话（三步决策）
            // 现在：直接点「打视频电话」→ 选人 → 通话（一步决策）
            //
            // 这样拆开后奶奶不会搞错"我到底该选哪个按钮"。
            CallBigCard(
                type = CallCardType.VIDEO,
                subtitle = if (announceOnTap) stringResource(R.string.home_subtitle_tap_to_see_person) else null,
                showSpeaker = announceOnTap,
                onSpeakerClick = if (announceOnTap) {
                    { viewModel.speakAppName("打视频电话。点一下这里，就能看到人。") }
                } else null,
                onClick = {
                    // ============================================================
                    // 🚫 断网拦截（2026-12-14 新增）
                    // ============================================================
                    //
                    // 没网时点"打视频电话"，微信会打开并提示"网络不可用"。
                    // 年轻人看得懂，奶奶只觉得"点了没反应，坏了"。
                    //
                    // 所以先在跳转前检查，没网就**不跳转**，
                    // 直接用语音告诉她原因和怎么办。
                    if (!tech.huangsh.onetap.utils.NetworkUtils.isNetworkAvailable(context)) {
                        viewModel.speakAlert(
                            tech.huangsh.onetap.utils.NetworkUtils.getNetworkErrorMessage()
                        )
                        return@CallBigCard
                    }
                    viewModel.launchOperaWithAnnounce(
                        onLaunch = {
                            context.startActivity(
                                Intent(context, VideoCallActivity::class.java)
                            )
                        },
                        announceText = "打视频电话"
                    )
                }
            )
            Spacer(modifier = Modifier.height(16.dp))

            // ===== 打电话 大卡片 =====
            CallBigCard(
                type = CallCardType.PHONE,
                // 副标题 5 个字以内（2026-12-14）
                //
                // 原来写"点一下听到声音"（6 字），字号从 15sp 提到 18sp 后
                // 宽度不够，被截断成"点一下听到…"。
                //
                // 统一成 5 字，和其他卡片对齐：
                //   点一下就能看 / 点一下见到人 / 点一下听声 / 点一下就能听
                subtitle = if (announceOnTap) stringResource(R.string.home_subtitle_tap_to_hear) else null,
                showSpeaker = announceOnTap,
                onSpeakerClick = if (announceOnTap) {
                    { viewModel.speakAppName("打电话。点一下这里，就能听到声音。") }
                } else null,
                onClick = {
                    // ============================================================
                    // 🚫 无 SIM 卡拦截（2026-12-14 新增）
                    // ============================================================
                    //
                    // 没插卡时点"打电话"，拨号盘会打开并提示"无 SIM 卡"。
                    // 奶奶看不懂，只会觉得"打不出去"。
                    //
                    // 所以先检查，无卡就不跳转，直接语音说明。
                    if (!tech.huangsh.onetap.utils.NetworkUtils.hasSimCard(context)) {
                        viewModel.speakAlert(
                            tech.huangsh.onetap.utils.NetworkUtils.getSimErrorMessage()
                        )
                        return@CallBigCard
                    }
                    viewModel.launchOperaWithAnnounce(
                        onLaunch = {
                            context.startActivity(
                                Intent(context, PhoneCallActivity::class.java)
                            )
                        },
                        announceText = "打电话"
                    )
                }
            )
            Spacer(modifier = Modifier.height(16.dp))

            // ===== 微信 大卡片 =====
            //
            // 【卡片顺序（2026-12-14 第三次调整）】
            //   1. 抖音极速版   ← 最高频，后续娱乐主要靠它
            //   2. 打视频电话
            //   3. 打电话
            //   4. 微信         ← 旁人帮她加好友
            //   5. 联系人管理   ← 家属维护联系人（新增）
            //   6. 看戏         ← 奶奶自己听戏
            //
            // 【为什么微信要前移】
            //   用户判断："后续娱乐可以主要用抖音"
            //   微信是**旁人操作**的入口（家属不在家时别人帮她加好友），
            //   越靠前越容易被发现；而看戏是奶奶自己用，位置稍后也能找到。
            //
            // 【为什么需要这张卡】—— 用户 2026-12-14 的真实场景
            //
            //   "我奶奶可能遇到一些人想视频通话（因为我是不常在家的），
            //    可以把手机给对方认字的人来添加微信，这样后续会比较方便，
            //    而不是每次加新的人都要让我来弄"
            //
            // 也就是说：**家属不在场时，需要让旁人能操作微信加好友**。
            //
            // 这张卡不做任何自动化，就是老老实实打开微信首页，
            // 让对方自己完成"加好友"。加完之后，家人再在
            // 「设置 → 联系人管理」里把这个新好友配上通话方式。
            //
            // ⚠️ 这张卡**不能**替代「打视频电话」卡片：
            //    - 微信卡    = 加好友 / 看消息（给认字的人用）
            //    - 打视频电话 = 直接视频（给奶奶用，一步到位）
            CallBigCard(
                type = CallCardType.WECHAT,
                subtitle = if (announceOnTap) stringResource(R.string.home_subtitle_add_friend) else null,
                showSpeaker = announceOnTap,
                onSpeakerClick = if (announceOnTap) {
                    { viewModel.speakAppName("微信。点一下这里，就能打开微信。") }
                } else null,
                onClick = {
                    viewModel.launchAppWithAnnounce(
                        packageName = "com.tencent.mm",
                        announceText = "微信",
                        onLaunch = { intent -> context.startActivity(intent) }
                    )
                }
            )
            Spacer(modifier = Modifier.height(16.dp))

            // ===== 联系人管理 大卡片（2026-12-14 新增）=====
            //
            // 【为什么从设置页搬到主页】
            //
            // 用户的要求：
            //   "可以把联系人管理卡片和对应功能移植到主界面，
            //    放到微信下方，戏曲上方，规格和其他的一致"
            //
            // 理由：
            //   这个功能**家属用得比奶奶多**（加人、改头像、调顺序）。
            //   原来藏在「设置 → 联系人管理」两步，家属每次都要翻设置。
            //
            //   放到主页后家属一眼能看到，奶奶也能看到
            //   （虽然她不用，但知道"这是家里人弄的"）。
            //
            // 【为什么保留设置页的入口】
            //
            // 主页有这张卡，设置页那个入口**不删**。
            // 理由：家属从设置页操作时，改完联系人可能还想改别的，
            //      返回设置页比返回主页再进设置更顺。
            //      多一个入口不影响，少一个反而别扭。
            CallBigCard(
                type = CallCardType.CONTACTS,
                subtitle = if (announceOnTap) stringResource(R.string.home_subtitle_for_family) else null,
                showSpeaker = announceOnTap,
                onSpeakerClick = if (announceOnTap) {
                    { viewModel.speakAppName("联系人管理。这个是家里人用的，可以添加和修改联系人。") }
                } else null,
                onClick = {
                    context.startActivity(
                        Intent(context, ContactManagementActivity::class.java)
                    )
                }
            )
            Spacer(modifier = Modifier.height(16.dp))

            // ===== 看戏大卡片（H2：本地戏曲）=====
            // 排在最后：娱乐主要用抖音了，戏曲作为补充
            // 卡片风格与上面几张完全一致（图标96dp + 喇叭76dp）
            OperaBigCard(
                subtitle = if (announceOnTap) stringResource(R.string.home_subtitle_tap_to_listen) else null,
                showSpeaker = announceOnTap,
                onSpeakerClick = if (announceOnTap) {
                    { viewModel.speakAppName("看戏。点一下这里，就能听戏曲。") }
                } else null,
                onClick = {
                    viewModel.launchOperaWithAnnounce(
                        onLaunch = {
                            val intent = android.content.Intent(
                                context,
                                tech.huangsh.onetap.ui.activity.OperaActivity::class.java
                            )
                            context.startActivity(intent)
                        }
                    )
                }
            )
            Spacer(modifier = Modifier.height(16.dp))

            // ===== 其他常用 App（小格子）=====
            //
            // 排除规则（2026-12-14 用户确认）：
            //   1. 抖音：已在上方大卡片展示，重复了
            //   2. 微信：已在上方大卡片展示（加好友用），这里不重复
            //
            // 为什么微信不做成小格子，而是做大卡片：
            //   微信是"别人来帮她加好友"的入口，需要显眼、好点，
            //   小格子 60dp 太小了，旁人手忙脚乱时容易点错。
            val normalApps = apps.filter {
                it.packageName != "com.ss.android.ugc.aweme.lite" &&
                it.packageName != "com.ss.android.ugc.aweme" &&
                it.packageName != "com.tencent.mm"
            }
            if (normalApps.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        normalApps.take(5).forEach {
                            AppCard(it, onClick = { packageName ->
                                val intent = viewModel.launchApp(packageName)
                                intent?.let { app -> context.startActivity(app) }
                            })
                        }
                    }

                }

                Spacer(modifier = Modifier.height(24.dp))
            }

            // ============================================================
            // 底部"还有更多"提示（2026-12-14）
            // ============================================================
            //
            // 主页 5 张卡片超出屏幕 434px，需要上滑才能看到微信卡。
            //
            // 但奶奶**不知道要滑** —— 她看到底部那张卡被切了一半，
            // 可能以为是"坏了"，不会想到"往上推一下"。
            //
            // 这个提示就是告诉她："下面还有，往上推"。
            //
            // ⚠️ 只在"还没滚到底"时显示（2026-12-14 修正）
            //
            //    一开始无条件显示，结果滚到最底部（微信卡下面）还在提示
            //    "往上推，还有"，但下面已经没有了 —— 会误导她一直推。
            //
            //    正确逻辑：只有当 scrollState 还能继续往下滚时才显示。
            Spacer(modifier = Modifier.height(8.dp))

            if (scrollState.canScrollForward) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.home_scroll_hint),
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ============================================================
            // 旧的联系人网格 + 底部菜单已于 2026-12-14 移除
            // ============================================================
            //
            // 【为什么删掉】
            //
            // 原来的设计：主页底部一个联系人网格，点某个人 → 弹底部菜单
            // → 选「视频通话 / 语音通话 / 普通电话」。
            //
            // 问题：奶奶每次打电话要做**三步决策**（点谁 → 用哪种方式 → 确认）。
            // 而她实际只有两种场景：
            //   「我要跟大姐视频」  → 微信视频
            //   「我要给大姐打电话」→ 普通电话
            //
            // 【新设计】
            //
            // 主页拆成两张独立大卡片：「打视频电话」和「打电话」。
            // 点进去各自是独立的联系人列表，点谁就直接发起对应类型的通话。
            // **决策从三步降到一步。**
            //
            // 新界面见：
            //   ui/screens/contact/CallContactListScreen.kt
            //   ui/activity/CallActivities.kt
            //
            // 原来的 ContactItem / ContactActionBottomSheet 组件保留，
            // 联系人管理页（设置 → 联系人管理）仍在用。
        }
    }
}

@Composable
fun AppCard(app: AppInfo, onClick: (String) -> Unit) {
    // ⚡ 性能优化（2026-12-14）：图标解码结果用 remember 缓存
    //
    // 原来直接在组合期间调 ImageUtils.byteArrayToBitmap()，没有任何缓存，
    // 结果是：每次重组都重新解码一遍 PNG/JPEG → 主线程卡顿，
    // 实测单帧渲染 4950ms（冷启动 5 秒的元凶）。
    //
    // remember(app.packageName) 的 key 用包名，只有换了 App 才重新解码。
    val iconBitmap = remember(app.packageName, app.iconBytes) {
        app.iconBytes?.let { ImageUtils.byteArrayToBitmap(it) }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick(app.packageName) }
    ) {
        Card(
            shape = RoundedCornerShape(25.dp),
            modifier = Modifier.size(60.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap.asImageBitmap(),
                        contentDescription = app.appName,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Android,
                        contentDescription = app.appName,
                        modifier = Modifier.fillMaxSize(),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(app.appName, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Preview
@Composable
fun contactCardPreview() {
    OneTapTheme {
        val apps = listOf(
            AppInfo(
                packageName = "tech.huangsh.assistant",
                appName = "微信",
                iconBytes = null,
                isEnabled = true,
                order = 1,
                installTime = 1,
                lastUpdateTime = 1,
            )
        )
        apps.forEach { app ->
            AppCard(app) {
            }
        }
    }
}
