package tech.huangsh.onetap.ui.screens.contact

import android.Manifest
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import tech.huangsh.onetap.R
import tech.huangsh.onetap.data.model.Contact
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.OnPermissionCallback
import tech.huangsh.onetap.utils.rememberCameraAppIcon
import tech.huangsh.onetap.utils.rememberGalleryAppIcon
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailScreen(
    contact: Contact?,
    isEditMode: Boolean,
    onBack: () -> Unit,
    onSave: (Contact) -> Unit,
    onDelete: (Contact) -> Unit,
    onImageSelected: (Uri) -> Unit
) {
    var name by remember { mutableStateOf(contact?.name ?: "") }
    var phone by remember { mutableStateOf(contact?.phone ?: "") }
    var wechatNickname by remember { mutableStateOf(contact?.wechatNickname ?: "") }
    var hasVideoCall by remember { mutableStateOf(contact?.hasVideoCall ?: false) }
    // ⚠️ hasVoiceCall 不再由 UI 控制（2026-12-14）
    //    主页没有"微信语音"入口，勾了也没用，所以这里不暴露给用户。
    //    保存时保留原值，避免把老数据清掉。
    var hasPhoneCall by remember { mutableStateOf(contact?.hasPhoneCall ?: false) }
    var avatarUri by remember { mutableStateOf(contact?.avatarUri) }

    // ============================================================
    // 保存校验（2026-12-14 新增）
    // ============================================================
    //
    // 校验规则：
    //   1. 名字不能空
    //   2. 至少勾一个入口（打视频电话 / 打电话）
    //   3. 勾了「打视频电话」→ 必须填微信昵称
    //   4. 勾了「打电话」    → 必须填手机号
    //
    // 为什么要有 3 和 4：
    //   没有微信昵称就没法发起视频通话，没有手机号就没法拨号。
    //   允许保存的话，奶奶在列表里点下去毫无反应，她会以为"坏了"。
    //   宁可在编辑时拦住，也不要让她在使用时遇到哑火的按钮。
    val canSave = name.isNotBlank() &&
            (hasVideoCall || hasPhoneCall) &&
            (!hasVideoCall || wechatNickname.isNotBlank()) &&
            (!hasPhoneCall || phone.isNotBlank())
    
    // 当contact对象更新时，更新avatarUri状态
    LaunchedEffect(contact?.avatarUri) {
        avatarUri = contact?.avatarUri
    }

    val context = LocalContext.current

    // 协程作用域：用于拍照后的图片方向修正（IO 线程做，避免卡界面）
    val scope = rememberCoroutineScope()
    
    // 头像选择底部弹出框状态
    var showAvatarPickerBottomSheet by remember { mutableStateOf(false) }
    
    // 临时相机拍照文件
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    
    // 相册选择启动器
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            // 立即更新本地avatarUri状态，用于预览
            avatarUri = it.toString()
            Log.d("ContactDetailScreen", "Selected avatar URI: $avatarUri")
            // 通知Activity处理图片复制
            onImageSelected(it)
        }
    }

    // 相机拍照启动器
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success && tempCameraUri != null) {
            // ============================================================
            // 🔴 拍照后必须修正旋转方向（2026-12-14 修复的 bug）
            // ============================================================
            //
            // 【现象】拍完照设置头像，存进去是顺时针转 90° 的（人脸躺着）
            //
            // 【根因】手机相机传感器方向固定，拍出来的像素数据永远是"横着"的。
            //        相机会在文件里写一个 EXIF Orientation 标记，
            //        告诉看图软件"要转 90° 再显示"。
            //        相册 App 会读这个标记自动转，所以你看是正的；
            //        但我们直接 decodeFile 显示原始像素，就躺着了。
            //
            // 【解决】拍照成功后立刻读 EXIF、按标记旋转、覆盖原文件。
            //        这样后续所有读取都是正的，不用每次都转。
            //
            // 【类比】就像示波器数据里带了个"探头衰减倍数"标记，
            //        显示时要乘上去才是真实电压。少了这步，波形幅度就是错的。
            val uri = tempCameraUri!!
            Log.d("ContactDetailScreen", "Camera photo taken: $uri")

            // 在 IO 线程做旋转（读文件 + 解码 + 重编码，几百毫秒）
            scope.launch {
                try {
                    // content:// → 临时文件 → 修正方向
                    val fixedPath = withContext(Dispatchers.IO) {
                        tech.huangsh.onetap.utils.ImageOrientationFixer.fixUri(context, uri)
                    }

                    if (fixedPath != null) {
                        // 用修正后的文件路径替换原来的 URI
                        avatarUri = "file://$fixedPath"
                        onImageSelected(Uri.parse("file://$fixedPath"))
                    } else {
                        // 修正失败就退回原图（至少能显示，只是可能是歪的）
                        avatarUri = uri.toString()
                        onImageSelected(uri)
                    }
                } catch (e: Exception) {
                    Log.e("ContactDetailScreen", "修正图片方向失败", e)
                    avatarUri = uri.toString()
                    onImageSelected(uri)
                }
            }
        }
    }
    

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (contact == null) stringResource(R.string.add_contact)
                        else if (isEditMode) stringResource(R.string.edit_contact)
                        else stringResource(R.string.contact_detail),
                        fontSize = 20.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                actions = {
                    if (contact != null && isEditMode) {
                        IconButton(onClick = { onDelete(contact) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.delete)
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(20.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // 头像选择
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier.size(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            // 头像容器，可点击
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(enabled = isEditMode) {
                                        showAvatarPickerBottomSheet = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (avatarUri != null) {
                                    AsyncImage(
                                        model = avatarUri,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(50.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            if (isEditMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                        .clickable {
                                            showAvatarPickerBottomSheet = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (isEditMode) {
                            Text(
                                text = if (avatarUri == null) stringResource(R.string.tap_to_add_avatar) else stringResource(R.string.tap_to_change_avatar),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 姓名
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.contact_name)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = isEditMode || contact == null
                    )
                }

                // 手机号
                item {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(stringResource(R.string.phone_number)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = isEditMode || contact == null
                    )
                }

                // 微信昵称
                item {
                    OutlinedTextField(
                        value = wechatNickname,
                        onValueChange = { wechatNickname = it },
                        label = { Text(stringResource(R.string.wechat_nickname)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = isEditMode || contact == null
                    )
                }

                // ============================================================
                // 这个人出现在哪些卡片里？
                // ============================================================
                //
                // 【2026-12-14 改造说明】
                //
                // 原来这里是三个并列复选框：「微信视频 / 微信语音 / 电话拨打」。
                //
                // 问题：
                //   1. 主页拆成「打视频电话」「打电话」两张独立卡片后，
                //      「微信语音」**没有任何出口** —— 勾了也找不到人
                //   2. 三个复选框是"这个联系人支持哪些方式"，
                //      但新设计是"这个人出现在哪个列表"，语义对不上
                //
                // 现在改成：复选框直接对应主页卡片，一一对应。
                //   ☑ 打视频电话 → 出现在「打视频电话」列表
                //   ☑ 打电话     → 出现在「打电话」列表
                //   两个都勾 → 两个列表里都有她（这是允许的）
                //
                // hasVoiceCall 字段保留在数据库里不删（避免数据迁移），
                // 只是 UI 不再暴露。以后想加语音入口，这里加回来即可。
                if (isEditMode || contact == null) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.contact_card_visibility_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = stringResource(R.string.contact_card_visibility_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // ===== 打视频电话 =====
                            CallOptionRow(
                                checked = hasVideoCall,
                                onCheckedChange = { hasVideoCall = it },
                                title = stringResource(R.string.contact_video_call_title),
                                subtitle = stringResource(R.string.contact_video_call_option_desc),
                                warning = if (hasVideoCall && wechatNickname.isBlank()) {
                                    stringResource(R.string.contact_need_wechat_nickname)
                                } else null
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // ===== 打电话 =====
                            CallOptionRow(
                                checked = hasPhoneCall,
                                onCheckedChange = { hasPhoneCall = it },
                                title = stringResource(R.string.contact_phone_call),
                                subtitle = stringResource(R.string.contact_phone_call_option_desc),
                                warning = if (hasPhoneCall && phone.isBlank()) {
                                    stringResource(R.string.contact_need_phone)
                                } else null
                            )

                            // ===== 提示：一个都没勾 =====
                            if (!hasVideoCall && !hasPhoneCall) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.contact_pick_one_warning),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // 保存和取消按钮
                if (isEditMode || contact == null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.cancel))
                            }

                            Button(
                                onClick = {
                                    if (canSave) {
                                        val newContact = Contact(
                                            id = contact?.id ?: 0,
                                            name = name,
                                            phone = if (phone.isNotBlank()) phone else null,
                                            wechatNickname = wechatNickname.ifBlank { null },
                                            avatarUri = avatarUri,
                                            hasVideoCall = hasVideoCall,
                                            // ⚠️ hasVoiceCall 保留原值，UI 不再暴露
                                            //    （主页没有语音入口，勾了也没用）
                                            hasVoiceCall = contact?.hasVoiceCall ?: false,
                                            hasPhoneCall = hasPhoneCall,
                                            order = contact?.order ?: 0
                                        )
                                        onSave(newContact)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = canSave
                            ) {
                                Text(stringResource(R.string.save))
                            }
                        }
                    }
                }
            }
        }
    }
    
    // 头像选择底部弹出框
    if (showAvatarPickerBottomSheet) {
        AvatarPickerBottomSheet(
            onDismiss = { showAvatarPickerBottomSheet = false },
            onGalleryClick = {
                showAvatarPickerBottomSheet = false
                imagePickerLauncher.launch("image/*")
            },
            onCameraClick = {
                showAvatarPickerBottomSheet = false
                // 使用XXPermissions请求相机权限并启动相机
                XXPermissions.with(context as androidx.activity.ComponentActivity)
                    .permission(Manifest.permission.CAMERA)
                    .request(object : OnPermissionCallback {
                        override fun onGranted(permissions: MutableList<String>, allGranted: Boolean) {
                            if (allGranted) {
                                // 已有权限，直接启动相机
                                val photoFile = File(context.externalCacheDir, "temp_avatar_${System.currentTimeMillis()}.jpg")
                                tempCameraUri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    photoFile
                                )
                                cameraLauncher.launch(tempCameraUri!!)
                            }
                        }
                        
                        override fun onDenied(permissions: MutableList<String>, doNotAskAgain: Boolean) {
                            if (doNotAskAgain) {
                                // 权限被永久拒绝，引导用户到设置页面
                                XXPermissions.startPermissionActivity(context, permissions)
                            }
                        }
                    })
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarPickerBottomSheet(
    onDismiss: () -> Unit,
    onGalleryClick: () -> Unit,
    onCameraClick: () -> Unit
) {
    // 获取系统应用图标
    val galleryIcon = rememberGalleryAppIcon()
    val cameraIcon = rememberCameraAppIcon()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = stringResource(R.string.contact_pick_avatar),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(bottom = 24.dp)
            )
            
            // 图标选择行
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // 相册图标
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clickable { onGalleryClick() },
                    contentAlignment = Alignment.Center
                ) {
                    if (galleryIcon != null) {
                        // 使用系统相册应用的真实图标
                        Image(
                            bitmap = galleryIcon.toBitmap(128, 128).asImageBitmap(),
                            contentDescription = stringResource(R.string.contact_pick_from_gallery),
                            modifier = Modifier.size(64.dp)
                        )
                    } else {
                        // 降级使用Material图标
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = stringResource(R.string.contact_pick_from_gallery),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }
                
                // 相机图标
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clickable { onCameraClick() },
                    contentAlignment = Alignment.Center
                ) {
                    if (cameraIcon != null) {
                        // 使用系统相机应用的真实图标
                        Image(
                            bitmap = cameraIcon.toBitmap(128, 128).asImageBitmap(),
                            contentDescription = stringResource(R.string.contact_take_photo),
                            modifier = Modifier.size(64.dp)
                        )
                    } else {
                        // 降级使用Material图标
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = stringResource(R.string.contact_take_photo),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

/**
 * 单个通话方式选项（复选框 + 标题 + 副标题 + 缺数据警告）。
 *
 * ============ 为什么做成整行可点 ============
 *
 * 老人手指粗，单独点一个 20dp 的复选框很难对准。
 * 整行可点后，只要点到这一行的任何地方都能切换，容错率高得多。
 *
 * ============ 警告提示的作用 ============
 *
 * 勾了「打视频电话」但微信昵称是空的 → 立刻在这一行下面提示
 * "请先填上面的「微信昵称」"，不用等她点保存才发现保存不了。
 *
 * 这是"就地反馈"原则：错误在哪出现，就在哪提示。
 */
@Composable
private fun CallOptionRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    subtitle: String,
    warning: String? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange
            )

            Spacer(modifier = Modifier.width(4.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 缺数据警告
        if (warning != null) {
            Text(
                text = "⚠️ $warning",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 48.dp, bottom = 4.dp)
            )
        }
    }
}