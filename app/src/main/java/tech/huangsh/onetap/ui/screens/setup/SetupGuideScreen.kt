package tech.huangsh.onetap.ui.screens.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.huangsh.onetap.R
import tech.huangsh.onetap.utils.PermissionChecker

/**
 * 首次启动引导页（2026-12-14 新增，A2 任务）。
 *
 * ============================================================
 * 【为什么需要这个页面】
 * ============================================================
 *
 * 用户 2026-12-14 选择做 A2「首次启动权限门禁」，
 * 目标是"避免漏配（自启动/无障碍/省电）"。
 *
 * ============================================================
 * 【为什么"漏配"比崩溃更麻烦】
 * ============================================================
 *
 * 崩溃会立刻暴露，用户知道"坏了"。
 * 但漏配的表现是**功能时好时坏**：
 *
 *   漏了省电白名单 → 早上闹钟不响（她以为手机坏了）
 *   漏了悬浮窗   → 抖音里出不来回家按钮（她被困在抖音）
 *   漏了默认桌面 → 按 Home 回到系统桌面（她以为 App 没了）
 *
 * 这些都不是"报错"，而是"悄悄不工作"。
 * 家属不在场时，奶奶完全无法自己排查。
 *
 * 所以必须在**首次启动时一次性配好**。
 *
 * ============================================================
 * 【💡 类比：开机自检】
 * ============================================================
 *
 * 就像示波器开机自检各通道、探头、校准状态。
 * 有问题就在屏幕上列出来，让你逐个处理，
 * 而不是等你测了半天发现数据全是错的。
 *
 * ============================================================
 * 【设计要点】
 * ============================================================
 *
 * 1. **列出所有项，不是一次只问一个** —— 用户能看到全貌
 * 2. **每项说清"为什么需要"** —— 不是干巴巴的权限名
 * 3. **点一下直接跳转** —— 不用自己去设置里翻
 * 4. **可以跳过** —— 但必需项未完成时给明确警告
 * 5. **随时可重新进入** —— 设置页留入口
 *
 * @param onFinish 全部处理完（或用户坚持跳过）后的回调
 * @param allowSkip 是否允许跳过（首次启动时允许，设置页重新进入时不允许）
 */
@Composable
fun SetupGuideScreen(
    onFinish: () -> Unit,
    allowSkip: Boolean = true
) {
    val context = LocalContext.current
    var checks by remember { mutableStateOf(PermissionChecker.checkAll(context)) }
    var showSkipWarning by remember { mutableStateOf(false) }

    // 每次从系统设置返回时重新检查
    //
    // ⚠️ 用 LaunchedEffect(Unit) 不够 —— 那只在首次组合时执行一次。
    //    用户去设置里开完权限回来，需要重新读状态。
    //    这里用 Lifecycle 观察 ON_RESUME。
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                checks = PermissionChecker.checkAll(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requiredDone = checks.filter { it.required }.all { it.satisfied }
    val doneCount = checks.count { it.satisfied }
    val totalCount = checks.size

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // ⚠️ 必须避开系统栏（2026-12-14 修正）
                //
                // MainActivity 调用了 enableEdgeToEdge()，内容会延伸到
                // 状态栏和导航栏下方。
                //
                // 不加这个 padding 的话：
                //   - 顶部标题会被状态栏挡住
                //   - 底部"完成"按钮会被导航栏挡住（实测确认）
                //
                // 用 WindowInsets.safeDrawing 一次性避开所有系统栏
                // （状态栏 + 导航栏 + 刘海 + 输入法）。
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            // ===== 标题 =====
            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.setup_title),
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.setup_subtitle),
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                lineHeight = 26.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            // ===== 进度 =====
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { doneCount.toFloat() / totalCount },
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "$doneCount / $totalCount",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ===== 检查项列表 =====
            checks.forEach { item ->
                SetupCheckCard(
                    item = item,
                    onActionClick = {
                        if (item.id == "autostart") {
                            // 自启动无法检测，只能让用户确认
                            PermissionChecker.markAutoStartConfirmed(context)
                            checks = PermissionChecker.checkAll(context)
                        } else {
                            PermissionChecker.openSettingFor(context, item.id)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ===== 完成按钮 =====
            Button(
                onClick = {
                    if (requiredDone) {
                        onFinish()
                    } else {
                        showSkipWarning = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (requiredDone) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    }
                )
            ) {
                Text(
                    text = if (requiredDone) stringResource(R.string.setup_finish) else stringResource(R.string.setup_incomplete),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // ===== 跳过按钮 =====
            if (allowSkip) {
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    onClick = { showSkipWarning = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.setup_skip),
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    // ===== 跳过警告对话框 =====
    if (showSkipWarning) {
        val missing = checks.filter { it.required && !it.satisfied }
        AlertDialog(
            onDismissRequest = { showSkipWarning = false },
            title = {
                Text(
                    text = if (missing.isEmpty()) stringResource(R.string.setup_confirm_done) else stringResource(R.string.setup_missing_count, missing.size),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    if (missing.isEmpty()) {
                        Text(
                            text = stringResource(R.string.setup_all_required_done),
                            fontSize = 17.sp
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.setup_missing_warning),
                            fontSize = 17.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        missing.forEach { item ->
                            Text(
                                text = "• ${item.title}",
                                fontSize = 17.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showSkipWarning = false
                    onFinish()
                }) {
                    Text(stringResource(R.string.setup_continue_anyway), fontSize = 17.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSkipWarning = false }) {
                    Text(stringResource(R.string.setup_go_back), fontSize = 17.sp)
                }
            }
        )
    }
}

/**
 * 单项检查卡片。
 */
@Composable
private fun SetupCheckCard(
    item: PermissionChecker.CheckItem,
    onActionClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.satisfied) {
                Color(0xFFE8F5E9)   // 浅绿：已完成
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 状态图标
            Icon(
                imageVector = if (item.satisfied) {
                    Icons.Default.CheckCircle
                } else {
                    Icons.Default.Warning
                },
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = if (item.satisfied) Color(0xFF43A047) else Color(0xFFF57C00)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!item.required) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.setup_optional),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.description,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    lineHeight = 22.sp
                )

                if (!item.satisfied) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onActionClick,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(item.actionHint, fontSize = 17.sp)
                    }
                }
            }
        }
    }
}
