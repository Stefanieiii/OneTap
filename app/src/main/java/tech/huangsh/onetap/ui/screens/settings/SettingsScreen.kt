package tech.huangsh.onetap.ui.screens.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import tech.huangsh.onetap.R
import tech.huangsh.onetap.data.model.Settings
import tech.huangsh.onetap.ui.activity.MainActivity
import tech.huangsh.onetap.ui.activity.AppManagementActivity
import tech.huangsh.onetap.ui.activity.ContactManagementActivity
import tech.huangsh.onetap.ui.activity.DisplaySettingsActivity
import tech.huangsh.onetap.ui.screens.components.CommonTopBar
import tech.huangsh.onetap.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    settingsViewModel: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by settingsViewModel.settings.collectAsState(initial = Settings())
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 顶部栏 - 使用统一的样式
        CommonTopBar(
            title = stringResource(R.string.settings),
            onBack = onBack
        )

        // 设置列表 - 与首页保持一致的白色卡片风格
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // ⚠️ 必须可滚动（2026-12-14 修正）
                //
                // 设置项越来越多：
                //   联系人管理 / 常用APP / 显示设置
                //   点卡片时说话 / 整点报时 / 打完电话自动回桌面
                //   重新检查手机设置 / 默认桌面状态 / 退出桌面
                //
                // 加起来远超一屏高度。不加滚动的话，
                // 最下面的「打完电话自动回桌面」会被截断，
                // 用户看不到也点不到（实测确认）。
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsItem(
                icon = Icons.Default.People,
                title = stringResource(R.string.contact_management),
                onClick = {
                    val intent = Intent(context, ContactManagementActivity::class.java)
                    context.startActivity(intent)
                }
            )

            SettingsItem(
                icon = Icons.Default.Apps,
                title = stringResource(R.string.app_settings),
                onClick = {
                    val intent = Intent(context, AppManagementActivity::class.java)
                    context.startActivity(intent)
                }
            )
            
            // 显示设置
            SettingsItem(
                icon = Icons.Default.DisplaySettings,
                title = stringResource(R.string.display_settings),
                onClick = {
                    val intent = Intent(context, DisplaySettingsActivity::class.java)
                    context.startActivity(intent)
                }
            )

            // ===== 卡片播报（给不识字的长辈用）=====
            // 这是"要不要念名字"的总开关。
            // 关掉后卡片不显示喇叭图标，点了直接进 App（回到原来的行为）。
            AnnounceSettingsSection(settingsViewModel, settings)

            // ===== 整点报时（2026-12-14 新增）=====
            HourlyChimeSettingsSection(settingsViewModel, settings)

            // ===== 通话结束回桌面（2026-12-14 新增）=====
            CallEndHomeSettingsSection(settingsViewModel, settings)

            // ===== 开屏回主界面（2026-12-14 新增）=====
            ScreenOnHomeSettingsSection()

            // ===== 重新检查手机设置（2026-12-14 新增）=====
            //
            // 🔴 2026-12-16 修正：改为「强制显示引导页」而不是「清除标记」
            //
            // 【原来的做法】
            //   把 setup_done 设成 false → 重启 Activity → 引导页出现
            //
            // 【问题】
            //   这会把"已设置"状态永久抹掉。如果用户（奶奶）误触这个按钮，
            //   或者点了没走完就关机，下次开机会一直卡在引导页。
            //
            // 【现在的做法】
            //   不动任何持久标记，只传一个"本次强制显示"的临时 flag。
            //   Activity 重建时读到 flag → 显示引导页；
            //   flag 是一次性的，走完/退出后自动消失。
            //
            //   这样引导页就永远不会自己冒出来了。
            SettingsItem(
                icon = Icons.Default.Warning,
                title = stringResource(R.string.settings_recheck_phone),
                onClick = {
                    // 用一次性的 Intent extra 通知 MainActivity 本次显示引导页。
                    // 💡 不能清 ever_setup_done，那个一旦清了就再也回不去。
                    val intent = android.content.Intent(context, MainActivity::class.java).apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra(MainActivity.EXTRA_FORCE_SETUP, true)
                    }
                    context.startActivity(intent)
                }
            )

            // 桌面启动器设置
            if (settings.showExitLauncher) {
                LauncherSettingsSection(settingsViewModel)
            }
        }
    }
}

@Composable
fun SettingsItem(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    trailing: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
    }
) {
    // ============================================================
    // 设置项尺寸统一（2026-12-14）
    // ============================================================
    //
    // 【用户要求】
    //   "设置里面的卡片大小搞成一样大（不用很大主要是我看）"
    //
    // 【改了什么】
    //   原来是 padding 24dp + headlineSmall（约 24sp）+ 图标 48dp，
    //   整张卡很高，一屏放不下几个。
    //
    //   现在改成 padding 14dp + 20sp + 图标 40dp，
    //   高度从约 96dp 降到约 68dp，一屏能多显示 3~4 项。
    //
    // 【为什么用 20sp 而不是更小】
    //   设置页是**家属看的**，不是奶奶看的，所以不需要 30sp 那种大字。
    //   但也不该太小 —— 家属也可能年纪不小（比如叔叔阿姨来帮忙）。
    //   20sp 是"正常手机能轻松看清"的下限。
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 图标背景 - 使用与首页一致的蓝色主题
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            // 标题
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )

            // 尾部内容
            trailing()
        }
    }
}

@Composable
fun LauncherSettingsSection(settingsViewModel: SettingsViewModel) {
    val context = LocalContext.current
    val settings by settingsViewModel.settings.collectAsState(initial = Settings())
    val isDefaultLauncher by settingsViewModel.isDefaultLauncher.collectAsState()
    var showExitDialog by remember { mutableStateOf(false) }
    
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 默认桌面状态
        SettingsItemWithDescription(
            icon = Icons.Default.Home,
            title = stringResource(R.string.default_launcher_status),
            description = if (isDefaultLauncher) {
                stringResource(R.string.is_default_launcher)
            } else {
                stringResource(R.string.not_default_launcher) + "\n" + stringResource(R.string.set_as_default_launcher)
            },
            descriptionColor = if (isDefaultLauncher) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            onClick = {
                if (!isDefaultLauncher) {
                    // 先尝试简单方法
                    settingsViewModel.triggerDefaultLauncherChooser()
                } else {
                    // 如果已经是默认桌面，刷新状态
                    settingsViewModel.refreshDefaultLauncherStatus()
                }
            }
        )
        
        // 如果不是默认桌面，提供备用设置方法
        if (!isDefaultLauncher) {
            SettingsItemWithDescription(
                icon = Icons.Default.DisplaySettings,
                title = stringResource(R.string.open_launcher_settings),
                description = stringResource(R.string.settings_open_launcher_fallback),
                onClick = {
                    settingsViewModel.openDefaultAppSettings()
                }
            )
        }
        
        // 退出桌面启动器
        if (isDefaultLauncher) {
            SettingsItemWithDescription(
                icon = Icons.AutoMirrored.Filled.ExitToApp,
                title = stringResource(R.string.exit_launcher_mode),
                description = stringResource(R.string.exit_launcher_mode_desc),
                onClick = {
                    if (settings.launcherExitConfirmation) {
                        showExitDialog = true
                    } else {
                        settingsViewModel.exitLauncherMode()
                    }
                }
            )
        }
    }
    
    // 退出确认对话框
    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.exit_launcher_dialog_title),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.exit_launcher_dialog_message),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitDialog = false
                        settingsViewModel.exitLauncherMode()
                    }
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExitDialog = false }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
fun SettingsItemWithDescription(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    descriptionColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit = {},
    trailing: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
    }
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 图标背景 - 使用与首页一致的蓝色主题
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.width(20.dp))

            // 标题和描述
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = descriptionColor,
                    lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // 尾部内容
            trailing()
        }
    }
}
/**
 * 卡片播报设置区块（给不识字的长辈用）。
 *
 * 为什么放在设置里而不是首页：
 *   首页要尽量干净，只留"能按的东西"。开关是给家属调的，不是给长辈用的。
 */
@Composable
fun AnnounceSettingsSection(
    settingsViewModel: SettingsViewModel,
    settings: Settings
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.width(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_announce_on_tap),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.settings_announce_on_tap_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Switch(
                    checked = settings.announceOnTap,
                    onCheckedChange = { enabled ->
                        settingsViewModel.updateAnnounceOnTap(enabled)
                    }
                )
            }

            // ⚠️ 「长按听讲解」开关已于 2026-12-14 移除
            //
            // 原因：
            //   1. 喇叭按钮已经承担"只播报"功能，长按是重复的
            //   2. 奶奶手指抖，长按容易误触发
            //   3. 实测用不上（用户确认）
            //
            // settings.announceOnLongPress 字段仍保留在 Settings 模型里，
            // 不影响已保存的配置，以后想恢复只需加回这段 UI。
        }
    }
}

/**
 * 整点报时设置区块（2026-12-14 新增）。
 *
 * ============================================================
 * 【为什么需要这个设置】
 * ============================================================
 *
 * 整点报时不是所有人都需要：
 *   - 有人觉得吵（尤其家里安静的老人）
 *   - 有人作息不同（比如晚上 10 点还在看电视）
 *   - 有人白天不在家（报时没人听）
 *
 * 所以必须能关，也必须能调时间段。
 *
 * ============================================================
 * 【时间段怎么调】
 * ============================================================
 *
 * 用两个下拉选择框（起始小时 / 结束小时），不用滑块。
 *
 * 为什么不用滑块：
 *   滑块在 0~23 之间拖动，很难精确停在某个整点，
 *   而且看不到当前值。下拉列表一目了然。
 *
 * ⚠️ 支持跨零点：起始 22 点、结束 6 点表示"晚上报"。
 */
@Composable
fun HourlyChimeSettingsSection(
    settingsViewModel: SettingsViewModel,
    settings: Settings
) {
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            // ===== 开关行 =====
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_hourly_chime),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_hourly_chime_desc),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Switch(
                    checked = settings.hourlyChimeEnabled,
                    onCheckedChange = { enabled ->
                        settingsViewModel.updateHourlyChimeEnabled(enabled)
                    }
                )
            }

            // ===== 时间段（开关打开时才显示）=====
            if (settings.hourlyChimeEnabled) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_hourly_chime_only),
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    // 起始小时
                    HourPickerButton(
                        hour = settings.chimeStartHour,
                        onClick = { showStartPicker = true }
                    )

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_hourly_chime_to),
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    // 结束小时
                    HourPickerButton(
                        hour = settings.chimeEndHour,
                        onClick = { showEndPicker = true }
                    )

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_hourly_chime_between),
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 跨零点提示
                if (settings.chimeStartHour > settings.chimeEndHour) {
                    Text(
                        text = stringResource(R.string.settings_hourly_chime_cross_midnight),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.settings_hourly_chime_suggestion),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }

    // ===== 起始小时选择器 =====
    if (showStartPicker) {
        HourPickerDialog(
            title = stringResource(R.string.settings_hourly_chime_start_title),
            currentHour = settings.chimeStartHour,
            onDismiss = { showStartPicker = false },
            onSelect = { hour ->
                settingsViewModel.updateChimeHours(hour, settings.chimeEndHour)
                showStartPicker = false
            }
        )
    }

    // ===== 结束小时选择器 =====
    if (showEndPicker) {
        HourPickerDialog(
            title = stringResource(R.string.settings_hourly_chime_end_title),
            currentHour = settings.chimeEndHour,
            onDismiss = { showEndPicker = false },
            onSelect = { hour ->
                settingsViewModel.updateChimeHours(settings.chimeStartHour, hour)
                showEndPicker = false
            }
        )
    }
}

/**
 * 小时选择按钮（显示 "6点"，点击弹出选择器）。
 */
@Composable
private fun HourPickerButton(hour: Int, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
        ),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = stringResource(R.string.settings_hour_picker_hour, hour),
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

/**
 * 小时选择对话框（0~23 全部列出，可滚动）。
 *
 * 【为什么列出全部 24 小时而不是用时间选择器】
 *
 * 系统的 TimePicker 带分钟选择，但报时只需要整点。
 * 用列表可以直接点，比转盘快，也不会选到"6:37"这种无效值。
 */
@Composable
private fun HourPickerDialog(
    title: String,
    currentHour: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(24) { hour ->
                    val selected = hour == currentHour
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            } else {
                                Color.Transparent
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(hour) }
                    ) {
                        Text(
                            text = stringResource(R.string.settings_hour_dialog_hour, hour),
                            fontSize = 18.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), fontSize = 18.sp)
            }
        }
    )
}

/**
 * 通话结束回桌面设置区块（2026-12-14 新增）。
 *
 * ============================================================
 * 【为什么默认关闭 + 必须提示无障碍】
 * ============================================================
 *
 * 这个功能需要系统无障碍服务才能工作。
 * 但无障碍服务是敏感权限：
 *   - 用户看到"无障碍"三个字会警惕
 *   - MIUI 可能定期自动关闭它
 *   - 误判会导致"奶奶正在看微信，突然被弹回桌面"
 *
 * 所以：
 *   1. 默认关闭
 *   2. 打开开关时明确提示"还需要开启无障碍服务"
 *   3. 提供一键跳转到无障碍设置的按钮
 *
 * ============================================================
 * 【💡 设计原则：不隐瞒代价】
 * ============================================================
 *
 * 与其让用户打开开关后发现"没生效"，不如提前说清楚
 * "这个开关只是记下你的意愿，真正生效要去系统设置开权限"。
 */
@Composable
fun CallEndHomeSettingsSection(
    settingsViewModel: SettingsViewModel,
    settings: Settings
) {
    val context = LocalContext.current
    // 每次进入设置页检查一次服务状态（不轮询，够用）
    val serviceEnabled = remember { mutableStateOf(settingsViewModel.isCallEndHomeServiceEnabled()) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.call_end_home_title),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.call_end_home_subtitle),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Switch(
                    checked = settings.callEndHomeEnabled,
                    onCheckedChange = { enabled ->
                        settingsViewModel.updateCallEndHomeEnabled(enabled)
                        if (enabled) {
                            serviceEnabled.value = settingsViewModel.isCallEndHomeServiceEnabled()
                        }
                    }
                )
            }

            // ===== 无障碍服务提示（开关打开但服务未开时显示）=====
            if (settings.callEndHomeEnabled && !serviceEnabled.value) {
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_call_end_home_need_accessibility),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.settings_call_end_home_accessibility_hint),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                settingsViewModel.openAccessibilitySettings()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(stringResource(R.string.settings_open_accessibility), fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 开屏回主界面设置区块（2026-12-14 新增）。
 *
 * ============================================================
 * 【这是整个项目里最"懂老人"的一个功能】
 * ============================================================
 *
 * 用户的原话：
 *   "老人一般都有习惯，就是无论在什么页面，按了侧边息屏后，
 *    下次再开屏我希望都能显示在主界面，
 *    这样也能处理一些误触的情况，
 *    因为可能到一些不懂的界面默认反应就是息屏"
 *
 * 这句话点出了老人面对陌生界面的**本能反应**：
 *   不知道怎么退出 → 关屏幕 → 再打开 → 希望"重新开始"
 *
 * 这个功能就是把这个直觉变成现实。
 *
 * ============================================================
 * 【💡 类比：仪器的复位键】
 * ============================================================
 *
 * 仪器面板上的 RESET 按钮，按一下不管在什么菜单都回到初始状态。
 * 老人不知道菜单怎么退，但知道"关一下再开"。
 * 我们把"关一下再开"变成真正的复位。
 */
@Composable
fun ScreenOnHomeSettingsSection() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("onetap_setup", android.content.Context.MODE_PRIVATE)
    }
    var enabled by remember {
        mutableStateOf(prefs.getBoolean("screen_on_home_enabled", true))
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_screen_on_home),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_screen_on_home_desc),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { value ->
                        enabled = value
                        prefs.edit().putBoolean("screen_on_home_enabled", value).apply()
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 说明：解释这个功能解决什么问题
            Text(
                text = stringResource(R.string.settings_screen_on_home_tip),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                lineHeight = 20.sp
            )
        }
    }
}