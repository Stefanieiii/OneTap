package tech.huangsh.onetap.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import tech.huangsh.onetap.data.model.Contact
import tech.huangsh.onetap.data.repository.ContactRepository
import tech.huangsh.onetap.utils.VoiceAssistant
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ContactViewModel @Inject constructor(
    private val contactRepository: ContactRepository,
    private val voiceAssistant: VoiceAssistant
) : ViewModel() {

    companion object {
        private const val TAG = "ContactVM"
    }

    // 联系人列表
    val contacts = contactRepository.allContacts

    // 对话框状态
    var showAddContactDialog by mutableStateOf(false)

    var showEditContactDialog by mutableStateOf(false)

    var showDeleteDialog by mutableStateOf(false)

    var editingContact by mutableStateOf<Contact?>(null)

    var deletingContact by mutableStateOf<Contact?>(null)

    // 系统联系人列表
    private val _systemContacts = MutableStateFlow<List<Contact>>(emptyList())
    val systemContacts = _systemContacts.asStateFlow()

    /**
     * 添加联系人
     */
    fun addContact(contact: Contact) {
        viewModelScope.launch {
            android.util.Log.d("ContactViewModel", "Adding contact: ${contact.name}, avatarUri: ${contact.avatarUri}")
            contactRepository.insertContact(contact)
        }
    }

    /**
     * 更新联系人
     */
    fun updateContact(contact: Contact) {
        viewModelScope.launch {
            android.util.Log.d("ContactViewModel", "Updating contact: ${contact.name}, avatarUri: ${contact.avatarUri}")
            contactRepository.updateContact(contact)
        }
    }

    /**
     * 删除联系人
     */
    fun deleteContact(contact: Contact) {
        viewModelScope.launch {
            contactRepository.deleteContact(contact)
        }
    }

    /**
     * 编辑联系人
     */
    fun editContact(contact: Contact) {
        editingContact = contact
        showEditContactDialog = true
    }

    /**
     * 显示删除确认
     */
    fun showDeleteConfirmation(contact: Contact) {
        deletingContact = contact
        showDeleteDialog = true
    }

    /**
     * 移动联系人位置
     */
    fun moveContact(contactId: Long, direction: Int) {
        viewModelScope.launch {
            val contacts = contactRepository.allContacts.first()
            val currentIndex = contacts.indexOfFirst { it.id == contactId }
            if (currentIndex != -1) {
                val newIndex = currentIndex + direction
                if (newIndex >= 0 && newIndex < contacts.size) {
                    contactRepository.moveContact(contactId, currentIndex, newIndex)
                }
            }
        }
    }

    /**
     * 移动联系人到指定位置
     */
    fun moveContactToPosition(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            val contacts = contactRepository.allContacts.first()
            if (fromIndex >= 0 && fromIndex < contacts.size && toIndex >= 0 && toIndex < contacts.size) {
                val contactId = contacts[fromIndex].id
                contactRepository.moveContact(contactId, fromIndex, toIndex)
            }
        }
    }

    /**
     * 加载系统联系人
     */
    fun loadSystemContacts() {
        viewModelScope.launch {
            _systemContacts.value = contactRepository.getSystemContacts()
        }
    }

    // ============================================================
    // 通话（视频 / 普通电话）
    // ============================================================

    /**
     * 发起微信视频通话。
     */
    fun startWeChatVideoCall(wechatNickname: String?) {
        contactRepository.startWeChatVideoCall(wechatNickname)
    }

    /**
     * 发起微信语音通话（暂未在 UI 暴露，保留能力）。
     */
    fun startWeChatVoiceCall(wechatNickname: String?) {
        contactRepository.startWeChatVoiceCall(wechatNickname)
    }

    // ============================================================
    // 播报（点喇叭时调用）
    // ============================================================

    /**
     * 播报联系人信息。
     *
     * 播报文案设计（适老化）：
     *   - 只念名字 + 一句话说明能干什么
     *   - 不念电话号码（老人记不住，也不需要）
     *   - 用"视频"/"打电话"这种她熟悉的词
     *
     * 例：
     *   视频列表："大姐。点一下就能视频。"
     *   电话列表："大姐。点一下就能打电话。"
     *
     * @param contact 联系人
     * @param isVideo true=视频列表，false=电话列表
     */
    fun speakContactInfo(contact: Contact, isVideo: Boolean) {
        val action = if (isVideo) "视频" else "打电话"
        val text = "${contact.name}。点一下就能$action。"

        viewModelScope.launch {
            // TTS 初始化是异步的，等它就绪（最多 3 秒）
            var waited = 0
            while (!voiceAssistant.isReady() && waited < 3000) {
                delay(100)
                waited += 100
            }
            if (voiceAssistant.isReady()) {
                voiceAssistant.speak(text)
            } else {
                android.util.Log.w(TAG, "TTS 未就绪，无法播报")
            }
        }
    }

    /**
     * 播报主页「打视频电话」/「打电话」卡片（点喇叭时调用）。
     */
    fun speakCallCardInfo(isVideo: Boolean) {
        val text = if (isVideo) {
            "打视频电话。点一下这里，就能看到人。"
        } else {
            "打电话。点一下这里，就能听到声音。"
        }

        viewModelScope.launch {
            var waited = 0
            while (!voiceAssistant.isReady() && waited < 3000) {
                delay(100)
                waited += 100
            }
            if (voiceAssistant.isReady()) {
                voiceAssistant.speak(text)
            }
        }
    }
}