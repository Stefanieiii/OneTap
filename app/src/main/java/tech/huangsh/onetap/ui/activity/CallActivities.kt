package tech.huangsh.onetap.ui.activity

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import tech.huangsh.onetap.data.model.Contact
import tech.huangsh.onetap.ui.screens.contact.CallContactListScreen
import tech.huangsh.onetap.ui.screens.contact.CallType
import tech.huangsh.onetap.ui.theme.OneTapTheme
import tech.huangsh.onetap.viewmodel.ContactViewModel

/**
 * 「打视频电话」界面。
 *
 * ============ 为什么单独一个 Activity ============
 *
 * 和戏曲页同样的理由：
 *   1. 返回键行为可控
 *   2. 生命周期干净
 *   3. 不污染主页的 Compose 树
 *
 * ============ 🔴 必须加 @AndroidEntryPoint（踩过的坑）============
 *
 * ContactViewModel 是 @HiltViewModel，它的构造参数
 * （ContactRepository、VoiceAssistant）要靠 Hilt 注入。
 *
 * 如果 Activity 上没有 @AndroidEntryPoint，Hilt 不会为它生成
 * 注入代码，`by viewModels()` 拿 ViewModel 时就会抛异常，
 * 表现为：**点卡片 → 黑屏一下 → 直接退回桌面**（无任何提示）。
 *
 * 对比：OperaActivity 也没有这个注解却能正常工作，
 * 因为 OperaViewModel 是 AndroidViewModel，自己在内部 new 了依赖，
 * 不走 Hilt 注入流程。两个 ViewModel 的类型不同，不能照抄。
 *
 * ============ 与「打电话」的区别 ============
 *
 * 只在于：
 *   - 列表筛选条件（hasVideoCall vs hasPhoneCall）
 *   - 点击后的行为（微信视频 vs 系统拨号）
 *   - 文案
 *
 * 其余 UI 完全共用 CallContactListScreen。
 */
@AndroidEntryPoint
class VideoCallActivity : ComponentActivity() {

    companion object {
        private const val TAG = "VideoCallActivity"
    }

    private val viewModel: ContactViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        // 隐藏悬浮回家按钮，避免挡住卡片右侧的喇叭
        tech.huangsh.onetap.service.FloatingHomeService.setVisible(false)
    }

    override fun onPause() {
        super.onPause()
        // 2026-12-14：不再恢复显示（悬浮按钮只该在抖音里出现）
        tech.huangsh.onetap.service.FloatingHomeService.setVisible(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            OneTapTheme {
                val contacts by viewModel.contacts.collectAsStateWithLifecycle(
                    initialValue = emptyList()
                )

                // 只显示勾选了「视频电话」的联系人
                val videoContacts = remember(contacts) {
                    contacts.filter { it.hasVideoCall }
                        .sortedBy { it.order }
                }

                CallContactListScreen(
                    contacts = videoContacts,
                    callType = CallType.VIDEO,
                    onCall = { contact ->
                        Log.i(TAG, "发起视频通话：${contact.name}")
                        viewModel.startWeChatVideoCall(contact.wechatNickname)
                    },
                    onSpeakerClick = { contact ->
                        viewModel.speakContactInfo(contact, isVideo = true)
                    },
                    onBack = { finish() }
                )
            }
        }
    }
}

/**
 * 「打电话」界面。
 *
 * 与 VideoCallActivity 的唯一差别：
 *   - 筛选 hasPhoneCall
 *   - 点击后走系统拨号（ACTION_DIAL，不需要 CALL_PHONE 权限）
 *
 * ⚠️ 同样必须加 @AndroidEntryPoint，原因见 VideoCallActivity 的注释。
 */
@AndroidEntryPoint
class PhoneCallActivity : ComponentActivity() {

    companion object {
        private const val TAG = "PhoneCallActivity"
    }

    private val viewModel: ContactViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        tech.huangsh.onetap.service.FloatingHomeService.setVisible(false)
    }

    override fun onPause() {
        super.onPause()
        // 2026-12-14：不再恢复显示（悬浮按钮只该在抖音里出现）
        tech.huangsh.onetap.service.FloatingHomeService.setVisible(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            OneTapTheme {
                val contacts by viewModel.contacts.collectAsStateWithLifecycle(
                    initialValue = emptyList()
                )

                // 只显示勾选了「普通电话」的联系人
                val phoneContacts = remember(contacts) {
                    contacts.filter { it.hasPhoneCall }
                        .sortedBy { it.order }
                }

                CallContactListScreen(
                    contacts = phoneContacts,
                    callType = CallType.PHONE,
                    onCall = { contact ->
                        Log.i(TAG, "发起普通电话：${contact.name} -> ${contact.phone}")
                        dialPhone(contact)
                    },
                    onSpeakerClick = { contact ->
                        viewModel.speakContactInfo(contact, isVideo = false)
                    },
                    onBack = { finish() }
                )
            }
        }
    }

    /**
     * 拨打电话。
     *
     * ============ 用 ACTION_DIAL 而不是 ACTION_CALL ============
     *
     * ACTION_CALL：直接拨出去，需要 CALL_PHONE 运行时权限。
     * ACTION_DIAL：只打开拨号盘并填好号码，**用户再点一下拨出**，不需要权限。
     *
     * 为什么选 ACTION_DIAL：
     *   1. 不需要申请敏感权限（这台 MIUI 上 `pm grant` 还被封了）
     *   2. 更安全 —— 奶奶不会因为误触就真的拨出去
     *   3. 拨号盘界面她熟悉（和普通手机一样）
     *
     * 代价：多一次点击。但相比"申请不到权限导致功能不可用"，这个代价值得。
     */
    private fun dialPhone(contact: Contact) {
        val phone = contact.phone
        if (phone.isNullOrBlank()) {
            Log.w(TAG, "${contact.name} 没有电话号码")
            return
        }

        try {
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$phone")
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "拨号失败", e)
        }
    }
}
