package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiStreamEvent
import com.example.ai.ShamCommandPlan
import com.example.ai.ShamModelTier
import com.example.data.local.AuditLogEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.ShamSettingsState
import com.example.data.remote.WebSearchResult
import com.example.di.ShamContainer
import com.example.ui.theme.ArabicFontOption
import com.example.utils.GuestRateCheckResult
import com.example.utils.GuestSessionPolicy
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface ChatSendState {
    data object Idle : ChatSendState
    data object Loading : ChatSendState
    data class Searching(val query: String) : ChatSendState
    data class Streaming(val text: String, val sources: List<WebSearchResult>) : ChatSendState
    data class Error(
        val message: String,
        val failedPrompt: String? = null,
        val forceWebSearch: Boolean = false
    ) : ChatSendState
}

class MainAppViewModel(
    private val container: ShamContainer,
    private val currentUserId: String?
) : ViewModel() {

    private val dao = container.dao
    private val settingsStore = container.settingsStore
    private val aiRepo = container.aiRepository
    private val syncRepo get() = container.firestoreSyncRepository

    val isGuestMode: Boolean get() = currentUserId == null

    val settings: StateFlow<ShamSettingsState> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ShamSettingsState())

    val guestRemainingMessages: StateFlow<Int> = settings
        .map { (GuestSessionPolicy.MAX_MESSAGES_PER_SESSION - it.guestSessionMessageCount).coerceAtLeast(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GuestSessionPolicy.MAX_MESSAGES_PER_SESSION)

    private val _guestSessionId = MutableStateFlow<String?>(null)

    private val _guestLimitNotice = MutableStateFlow<String?>(null)
    val guestLimitNotice: StateFlow<String?> = _guestLimitNotice.asStateFlow()

    private val _guestLockPrompt = MutableStateFlow<String?>(null)
    val guestLockPrompt: StateFlow<String?> = _guestLockPrompt.asStateFlow()

    private val _pendingGuestMigrationCount = MutableStateFlow(0)
    val pendingGuestMigrationCount: StateFlow<Int> = _pendingGuestMigrationCount.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val conversations: StateFlow<List<ConversationEntity>> = combine(
        _searchQuery,
        _guestSessionId
    ) { q, gid -> q to gid }
        .flatMapLatest { (q, gid) ->
            val scopeKey = if (currentUserId != null) {
                "uid:$currentUserId"
            } else {
                gid?.let { "guest:$it" }
            }
            if (scopeKey == null) {
                flowOf(emptyList())
            } else if (q.isBlank()) {
                dao.observeConversationsForScope(scopeKey)
            } else {
                dao.searchConversationsForScope(scopeKey, q)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<MessageEntity>> = _activeConversationId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else dao.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _chatSendState = MutableStateFlow<ChatSendState>(ChatSendState.Idle)
    val chatSendState: StateFlow<ChatSendState> = _chatSendState.asStateFlow()

    private val draftsByConversation = mutableMapOf<String, String>()
    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _forceWebSearch = MutableStateFlow(false)
    val forceWebSearch: StateFlow<Boolean> = _forceWebSearch.asStateFlow()

    private val _pendingBitmaps = MutableStateFlow<List<Bitmap>>(emptyList())
    val pendingBitmaps: StateFlow<List<Bitmap>> = _pendingBitmaps.asStateFlow()

    private val _pendingDocName = MutableStateFlow<String?>(null)
    val pendingDocName: StateFlow<String?> = _pendingDocName.asStateFlow()
    private var pendingDocText: String? = null

    private val _generatedImageInChat = MutableStateFlow<Bitmap?>(null)
    val generatedImageInChat: StateFlow<Bitmap?> = _generatedImageInChat.asStateFlow()

    private val _isGeneratingChatImage = MutableStateFlow(false)
    val isGeneratingChatImage: StateFlow<Boolean> = _isGeneratingChatImage.asStateFlow()

    // Sham Command State
    private val _commandPlan = MutableStateFlow<ShamCommandPlan?>(null)
    val commandPlan: StateFlow<ShamCommandPlan?> = _commandPlan.asStateFlow()

    private val _isCommandBusy = MutableStateFlow(false)
    val isCommandBusy: StateFlow<Boolean> = _isCommandBusy.asStateFlow()

    private val _commandError = MutableStateFlow<String?>(null)
    val commandError: StateFlow<String?> = _commandError.asStateFlow()

    // Sham Vision State
    private val _visionAnalysis = MutableStateFlow("")
    val visionAnalysis: StateFlow<String> = _visionAnalysis.asStateFlow()

    private val _isVisionAnalyzing = MutableStateFlow(false)
    val isVisionAnalyzing: StateFlow<Boolean> = _isVisionAnalyzing.asStateFlow()

    val auditLogs: StateFlow<List<AuditLogEntity>> = dao.observeAuditLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private var streamJob: Job? = null

    val deviceOfflineCapability = container.localOfflineEngine.inspectDeviceCapability()

    init {
        viewModelScope.launch {
            val gid = settingsStore.ensureGuestSessionId()
            _guestSessionId.value = gid
            if (currentUserId != null) {
                dao.claimLegacyConversationsForUser("uid:$currentUserId")
                _pendingGuestMigrationCount.value = dao.countConversationsForScope("guest:$gid")
            }
        }
    }

    fun isOnline(): Boolean = container.webSearchService.isOnline()

    fun dismissGuestNotices() {
        _guestLimitNotice.value = null
        _guestLockPrompt.value = null
    }

    fun promptGuestFeatureLock(featureArabicName: String) {
        if (currentUserId != null) return
        _guestLockPrompt.value = "ميزة «$featureArabicName» متاحة فقط بعد تسجيل الدخول بحساب Google."
    }

    private fun requireSignedInOrLock(featureArabicName: String): Boolean {
        if (currentUserId != null) return true
        promptGuestFeatureLock(featureArabicName)
        return false
    }

    private suspend fun activeScopeKey(): String {
        if (currentUserId != null) return "uid:$currentUserId"
        val gid = _guestSessionId.value ?: settingsStore.ensureGuestSessionId().also {
            _guestSessionId.value = it
        }
        return "guest:$gid"
    }

    private fun currentDraftKey(): String = _activeConversationId.value ?: "__new__"

    fun updateComposerText(text: String) {
        _composerText.value = text
        draftsByConversation[currentDraftKey()] = text
    }

    fun setForceWebSearch(enabled: Boolean) {
        if (enabled && !requireSignedInOrLock("البحث المباشر في الويب")) {
            _forceWebSearch.value = false
            return
        }
        _forceWebSearch.value = enabled
    }

    fun selectConversation(id: String?) {
        draftsByConversation[currentDraftKey()] = _composerText.value
        _activeConversationId.value = id
        _composerText.value = draftsByConversation[id ?: "__new__"].orEmpty()
        _chatSendState.value = ChatSendState.Idle
    }

    fun startNewConversation() {
        draftsByConversation[currentDraftKey()] = _composerText.value
        _activeConversationId.value = null
        _composerText.value = draftsByConversation["__new__"].orEmpty()
        _chatSendState.value = ChatSendState.Idle
        clearAttachments()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun addBitmapAttachment(bitmap: Bitmap) {
        if (!requireSignedInOrLock("تحليل الصور والوسائط")) return
        _pendingBitmaps.value = (_pendingBitmaps.value + bitmap).take(4)
    }

    fun setDocumentAttachment(name: String, text: String, extraBitmaps: List<Bitmap> = emptyList()) {
        if (!requireSignedInOrLock("تحليل المستندات والملفات")) return
        _pendingDocName.value = name
        pendingDocText = text
        if (extraBitmaps.isNotEmpty()) {
            _pendingBitmaps.value = (_pendingBitmaps.value + extraBitmaps).take(4)
        }
    }

    fun clearAttachments() {
        _pendingBitmaps.value = emptyList()
        _pendingDocName.value = null
        pendingDocText = null
    }

    fun isSendingBusy(): Boolean {
        val st = _chatSendState.value
        return streamJob?.isActive == true &&
            (st is ChatSendState.Loading || st is ChatSendState.Searching || st is ChatSendState.Streaming)
    }

    private suspend fun checkGuestSendPermitted(
        hasAttachments: Boolean,
        forceWebSearch: Boolean
    ): Boolean {
        if (currentUserId != null) return true
        if (hasAttachments || forceWebSearch) {
            clearAttachments()
            _forceWebSearch.value = false
            promptGuestFeatureLock(
                if (hasAttachments) "إرفاق الصور والملفات" else "البحث المباشر في الويب"
            )
            return false
        }
        val currentSettings = settingsStore.settingsFlow.first()
        val now = System.currentTimeMillis()
        val timestamps = GuestSessionPolicy.parseTimestampsCsv(currentSettings.guestMessageTimestampsCsv)
        return when (val check = GuestSessionPolicy.evaluate(now, timestamps, currentSettings.guestSessionMessageCount)) {
            is GuestRateCheckResult.Allowed -> {
                _guestLimitNotice.value = null
                true
            }
            is GuestRateCheckResult.RateLimited -> {
                _guestLimitNotice.value = check.message
                false
            }
        }
    }

    fun sendMessage(
        rawText: String,
        forceWebSearch: Boolean = _forceWebSearch.value
    ) {
        if (isSendingBusy()) return
        val text = rawText.trim()
        val hasAttachments = _pendingBitmaps.value.isNotEmpty() || !pendingDocText.isNullOrBlank()
        if (text.isBlank() && !hasAttachments) return

        val effectiveText = text.ifBlank { "تحليل المرفقات المرسلة" }
        _chatSendState.value = ChatSendState.Loading
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            try {
                if (!checkGuestSendPermitted(hasAttachments, forceWebSearch)) {
                    _chatSendState.value = ChatSendState.Idle
                    return@launch
                }

                val previousDraftKey = currentDraftKey()
                _composerText.value = ""
                draftsByConversation.remove(previousDraftKey)

                if (currentUserId == null) {
                    settingsStore.recordGuestTextMessageSent(System.currentTimeMillis())
                }

                val scopeKey = activeScopeKey()
                val tier = ShamModelTier.fromKey(settingsStore.settingsFlow.first().selectedModelKey)
                val convId = _activeConversationId.value ?: UUID.randomUUID().toString().also {
                    _activeConversationId.value = it
                }
                draftsByConversation.remove(convId)

                val existingMessages = dao.getMessagesOnce(convId)
                val historyPairs = existingMessages.map { it.role to it.content }

                val attachSummary = if (currentUserId != null) {
                    buildList {
                        if (_pendingBitmaps.value.isNotEmpty()) add("${_pendingBitmaps.value.size} صورة/إطار")
                        _pendingDocName.value?.let { add("ملف: $it") }
                    }.joinToString(" • ").takeIf { it.isNotBlank() }
                } else {
                    null
                }

                val existingConv = dao.getConversationOnce(convId)
                val convTitle = if (existingMessages.isEmpty()) {
                    effectiveText.take(48)
                } else {
                    existingConv?.title ?: effectiveText.take(48)
                }

                val userMsg = MessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "user",
                    content = effectiveText,
                    modelUsed = tier.displayName,
                    attachmentSummary = attachSummary,
                    sourcesText = null
                )

                val convBeforeAi = ConversationEntity(
                    id = convId,
                    title = convTitle,
                    modelTier = tier.key,
                    lastPreview = userMsg.content.take(100),
                    messageCount = existingMessages.size + 1,
                    syncedToCloud = false,
                    ownerScopeKey = scopeKey,
                    createdAt = existingConv?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )

                // Parent ConversationEntity MUST be saved before child MessageEntity (ForeignKey)
                dao.saveMessageWithConversation(convBeforeAi, userMsg)

                val bitmapsSnapshot = if (currentUserId != null) _pendingBitmaps.value else emptyList()
                val docTextSnapshot = if (currentUserId != null) pendingDocText else null
                clearAttachments()

                streamReplyIntoConversation(
                    convId = convId,
                    scopeKey = scopeKey,
                    convTitle = convTitle,
                    createdAt = convBeforeAi.createdAt,
                    tier = tier,
                    historyPairs = historyPairs,
                    userPrompt = userMsg.content,
                    attachedBitmaps = bitmapsSnapshot,
                    attachedDocumentText = docTextSnapshot,
                    forceWebSearch = if (currentUserId != null) forceWebSearch else false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainAppViewModel", "sendMessage failed cleanly", e)
                _chatSendState.value = ChatSendState.Error(
                    message = e.localizedMessage ?: "تعذر إرسال الرسالة. يرجى المحاولة مرة أخرى.",
                    failedPrompt = effectiveText,
                    forceWebSearch = if (currentUserId != null) forceWebSearch else false
                )
            }
        }
    }

    fun retryLastFailedSend() {
        if (isSendingBusy()) return
        val errState = _chatSendState.value as? ChatSendState.Error
        val convId = _activeConversationId.value
        val allowedWebSearch = if (currentUserId != null) (errState?.forceWebSearch ?: false) else false
        if (convId == null) {
            errState?.failedPrompt?.let { sendMessage(it, allowedWebSearch) }
            return
        }

        _chatSendState.value = ChatSendState.Loading
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            try {
                if (currentUserId == null) {
                    val currentSettings = settingsStore.settingsFlow.first()
                    val timestamps = GuestSessionPolicy.parseTimestampsCsv(currentSettings.guestMessageTimestampsCsv)
                    val check = GuestSessionPolicy.evaluate(
                        System.currentTimeMillis(),
                        timestamps,
                        currentSettings.guestSessionMessageCount
                    )
                    if (check is GuestRateCheckResult.RateLimited) {
                        _guestLimitNotice.value = check.message
                        _chatSendState.value = ChatSendState.Idle
                        return@launch
                    }
                    settingsStore.recordGuestTextMessageSent(System.currentTimeMillis())
                }

                val scopeKey = activeScopeKey()
                val msgs = dao.getMessagesOnce(convId)
                val lastUser = msgs.lastOrNull { it.role == "user" }
                if (lastUser == null) {
                    val fallbackPrompt = errState?.failedPrompt
                    if (!fallbackPrompt.isNullOrBlank()) {
                        _chatSendState.value = ChatSendState.Idle
                        sendMessage(fallbackPrompt, allowedWebSearch)
                    } else {
                        _chatSendState.value = ChatSendState.Idle
                    }
                    return@launch
                }
                val tier = ShamModelTier.fromKey(settingsStore.settingsFlow.first().selectedModelKey)
                val existingConv = dao.getConversationOnce(convId)
                val convTitle = existingConv?.title ?: lastUser.content.take(48)
                val historyBeforeLastUser = msgs
                    .takeWhile { it.id != lastUser.id }
                    .map { it.role to it.content }

                streamReplyIntoConversation(
                    convId = convId,
                    scopeKey = existingConv?.ownerScopeKey?.takeIf { it.isNotBlank() } ?: scopeKey,
                    convTitle = convTitle,
                    createdAt = existingConv?.createdAt ?: System.currentTimeMillis(),
                    tier = tier,
                    historyPairs = historyBeforeLastUser,
                    userPrompt = lastUser.content,
                    attachedBitmaps = emptyList(),
                    attachedDocumentText = null,
                    forceWebSearch = allowedWebSearch
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainAppViewModel", "retryLastFailedSend failed", e)
                _chatSendState.value = ChatSendState.Error(
                    message = e.localizedMessage ?: "فشلت إعادة المحاولة.",
                    failedPrompt = errState?.failedPrompt,
                    forceWebSearch = allowedWebSearch
                )
            }
        }
    }

    private suspend fun streamReplyIntoConversation(
        convId: String,
        scopeKey: String,
        convTitle: String,
        createdAt: Long,
        tier: ShamModelTier,
        historyPairs: List<Pair<String, String>>,
        userPrompt: String,
        attachedBitmaps: List<Bitmap>,
        attachedDocumentText: String?,
        forceWebSearch: Boolean
    ) {
        aiRepo.streamChatReply(
            tier = tier,
            historyPairs = historyPairs,
            userMessage = userPrompt,
            attachedBitmaps = attachedBitmaps,
            attachedDocumentText = attachedDocumentText,
            forceWebSearch = forceWebSearch
        ).collect { event ->
            when (event) {
                is AiStreamEvent.Loading -> _chatSendState.value = ChatSendState.Loading
                is AiStreamEvent.SearchingWeb -> _chatSendState.value = ChatSendState.Searching(event.query)
                is AiStreamEvent.Chunk -> _chatSendState.value = ChatSendState.Streaming(event.accumulatedText, event.sources)
                is AiStreamEvent.Completed -> {
                    val sourcesSummary = event.sources.takeIf { it.isNotEmpty() }?.joinToString("\n") {
                        "${it.title} | ${it.url}"
                    }
                    val replyMsg = MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = "model",
                        content = event.finalText,
                        modelUsed = if (event.usedOffline) "محرك شام المحلي" else tier.displayName,
                        sourcesText = sourcesSummary
                    )
                    val updatedCount = dao.getMessagesOnce(convId).size + 1
                    val convEntity = ConversationEntity(
                        id = convId,
                        title = convTitle,
                        modelTier = tier.key,
                        lastPreview = event.finalText.take(110),
                        messageCount = updatedCount,
                        syncedToCloud = false,
                        ownerScopeKey = scopeKey,
                        createdAt = createdAt,
                        updatedAt = System.currentTimeMillis()
                    )
                    dao.saveMessageWithConversation(convEntity, replyMsg)
                    if (currentUserId != null && isOnline()) {
                        runCatching {
                            syncRepo.syncConversation(convEntity, dao.getMessagesOnce(convId)).onSuccess {
                                dao.markConversationSynced(convEntity.id, true)
                            }
                        }
                    }
                    _chatSendState.value = ChatSendState.Idle
                }
                is AiStreamEvent.Error -> {
                    _chatSendState.value = ChatSendState.Error(
                        message = event.message,
                        failedPrompt = userPrompt,
                        forceWebSearch = forceWebSearch
                    )
                }
            }
        }
    }

    fun editAndResendMessage(message: MessageEntity, newText: String) {
        viewModelScope.launch {
            try {
                if (!checkGuestSendPermitted(hasAttachments = false, forceWebSearch = false)) {
                    return@launch
                }
                streamJob?.cancel()
                _chatSendState.value = ChatSendState.Idle
                dao.deleteMessagesAfter(message.conversationId, message.createdAt - 1)
                sendMessage(newText)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainAppViewModel", "editAndResendMessage failed", e)
                _chatSendState.value = ChatSendState.Error(e.localizedMessage ?: "تعذر تعديل وإعادة إرسال الرسالة.", newText)
            }
        }
    }

    fun regenerateLastResponse(conversationId: String) {
        viewModelScope.launch {
            try {
                if (!checkGuestSendPermitted(hasAttachments = false, forceWebSearch = false)) {
                    return@launch
                }
                streamJob?.cancel()
                _chatSendState.value = ChatSendState.Idle
                val msgs = dao.getMessagesOnce(conversationId)
                val lastUser = msgs.lastOrNull { it.role == "user" } ?: return@launch
                dao.deleteMessagesAfter(conversationId, lastUser.createdAt - 1)
                sendMessage(lastUser.content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainAppViewModel", "regenerateLastResponse failed", e)
                _chatSendState.value = ChatSendState.Error(e.localizedMessage ?: "تعذر إعادة توليد الإجابة.")
            }
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            runCatching {
                dao.deleteConversation(id)
                if (_activeConversationId.value == id) {
                    _activeConversationId.value = null
                }
            }
        }
    }

    fun deleteGuestSessionAndChats() {
        viewModelScope.launch {
            streamJob?.cancel()
            val oldGid = _guestSessionId.value ?: settingsStore.ensureGuestSessionId()
            dao.deleteConversationsByScope("guest:$oldGid")
            val nextGid = settingsStore.resetAndRotateGuestSession()
            _guestSessionId.value = nextGid
            _activeConversationId.value = null
            _composerText.value = ""
            draftsByConversation.clear()
            _chatSendState.value = ChatSendState.Idle
            _guestLimitNotice.value = null
            _guestLockPrompt.value = null
            clearAttachments()
            logAudit("privacy", "إنهاء وحذف جلسة الزائر", "تم مسح جميع محادثات جلسة الزائر الحالية.")
        }
    }

    fun migrateGuestChatsToUser() {
        val uid = currentUserId ?: return
        viewModelScope.launch {
            val gid = _guestSessionId.value ?: settingsStore.ensureGuestSessionId()
            val guestScope = "guest:$gid"
            val userScope = "uid:$uid"
            dao.reassignConversationScope(guestScope, userScope)
            val nextGid = settingsStore.resetAndRotateGuestSession()
            _guestSessionId.value = nextGid
            _pendingGuestMigrationCount.value = 0
            logAudit("privacy", "ترحيل محادثات الزائر", "تم نقل محادثات الزائر وحفظها في حساب Google.")
            if (isOnline()) {
                runCatching {
                    dao.observeConversationsForScope(userScope).first().filter { !it.syncedToCloud }.forEach { conv ->
                        val msgs = dao.getMessagesOnce(conv.id)
                        syncRepo.syncConversation(conv, msgs).onSuccess {
                            dao.markConversationSynced(conv.id, true)
                        }
                    }
                }
            }
        }
    }

    fun discardGuestChats() {
        viewModelScope.launch {
            val gid = _guestSessionId.value ?: settingsStore.ensureGuestSessionId()
            dao.deleteConversationsByScope("guest:$gid")
            val nextGid = settingsStore.resetAndRotateGuestSession()
            _guestSessionId.value = nextGid
            _pendingGuestMigrationCount.value = 0
            logAudit("privacy", "تجاهل محادثات الزائر", "تم حذف محادثات جلسة الزائر السابقة بعد تسجيل الدخول.")
        }
    }

    fun generateImageInsideChat(prompt: String) {
        if (!requireSignedInOrLock("توليد الصور بالذكاء الاصطناعي")) return
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _isGeneratingChatImage.value = true
            try {
                val res = aiRepo.generateOrEditImage(prompt)
                res.onSuccess { bmp ->
                    _generatedImageInChat.value = bmp
                }.onFailure { err ->
                    _chatSendState.value = ChatSendState.Error(err.localizedMessage ?: "تعذر توليد الصورة.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _chatSendState.value = ChatSendState.Error(e.localizedMessage ?: "تعذر توليد الصورة.")
            } finally {
                _isGeneratingChatImage.value = false
            }
        }
    }

    fun clearGeneratedChatImage() {
        _generatedImageInChat.value = null
    }

    // Typography & Preferences
    fun setFontOption(font: ArabicFontOption) {
        viewModelScope.launch {
            settingsStore.setFontOption(font)
            syncSettingsIfSignedIn()
        }
    }

    fun setApplyFontToAll(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setApplyFontToAll(enabled)
            syncSettingsIfSignedIn()
        }
    }

    fun setApplyThuluthToChats(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setApplyThuluthToChats(enabled)
            syncSettingsIfSignedIn()
        }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch {
            settingsStore.setFontScale(scale)
            syncSettingsIfSignedIn()
        }
    }

    fun setFontWeightLevel(weight: Int) {
        viewModelScope.launch {
            settingsStore.setFontWeightLevel(weight)
            syncSettingsIfSignedIn()
        }
    }

    fun restoreDefaultFont() {
        viewModelScope.launch {
            settingsStore.restoreDefaultFont()
            syncSettingsIfSignedIn()
        }
    }

    fun setModelTier(tier: ShamModelTier) {
        viewModelScope.launch {
            settingsStore.setSelectedModel(tier.key)
            syncSettingsIfSignedIn()
        }
    }

    fun setMerchantMode(enabled: Boolean) {
        if (enabled && !requireSignedInOrLock("وضع التجار")) return
        viewModelScope.launch {
            settingsStore.setMerchantModeEnabled(enabled)
            syncSettingsIfSignedIn()
        }
    }

    fun setGuestAccepted(accepted: Boolean) {
        viewModelScope.launch {
            settingsStore.setGuestModeAccepted(accepted)
        }
    }

    fun setVoiceBackground(enabled: Boolean) {
        if (enabled && !requireSignedInOrLock("المساعد الصوتي")) return
        viewModelScope.launch {
            settingsStore.setVoiceBackgroundEnabled(enabled)
            logAudit("privacy", "المساعد الصوتي في الخلفية", if (enabled) "تم التفعيل بموافقة المستخدم" else "تم الإيقاف")
        }
    }

    // Sham Vision Screen Analysis
    fun analyzeScreenBitmap(bitmap: Bitmap, taskPrompt: String) {
        if (!requireSignedInOrLock("مشاركة وتحليل الشاشة")) return
        viewModelScope.launch {
            _isVisionAnalyzing.value = true
            try {
                logAudit("privacy", "تحليل شاشة Sham Vision", "طلب المستخدم تحليل لقطة الشاشة: $taskPrompt")
                val prompt = """
                    أنت Sham Vision (الرؤية الذكية للشاشة).
                    المطلوب من المستخدم: $taskPrompt
                    قم بقراءة النصوص والعناصر الظاهرة على شاشة الهاتف بدقة، واشرح للمستخدم الخطوات التالية بوضوح وبالعربية.
                """.trimIndent()
                aiRepo.generateSingleShot(ShamModelTier.SHAM_PRO, prompt, listOf(bitmap))
                    .onSuccess { _visionAnalysis.value = it }
                    .onFailure { _visionAnalysis.value = "تعذر تحليل الشاشة: ${it.localizedMessage}" }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _visionAnalysis.value = "تعذر تحليل الشاشة: ${e.localizedMessage}"
            } finally {
                _isVisionAnalyzing.value = false
            }
        }
    }

    // Sham Command Multi-Agent Orchestrator
    fun createCommandPlan(goal: String) {
        if (!requireSignedInOrLock("Sham Command")) return
        if (goal.isBlank()) return
        viewModelScope.launch {
            _isCommandBusy.value = true
            _commandError.value = null
            try {
                aiRepo.planShamCommand(goal)
                    .onSuccess { plan ->
                        _commandPlan.value = plan
                        logAudit("command", "إنشاء خطة Sham Command", "الهدف: ${plan.goalSummary} (${plan.steps.size} خطوات)")
                    }
                    .onFailure { err ->
                        _commandError.value = err.localizedMessage ?: "فشل إنشاء الخطة."
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _commandError.value = e.localizedMessage ?: "فشل إنشاء الخطة."
            } finally {
                _isCommandBusy.value = false
            }
        }
    }

    fun executeCommandStep(stepIndex: Int, userApprovedExternal: Boolean = false) {
        if (!requireSignedInOrLock("Sham Command")) return
        val currentPlan = _commandPlan.value ?: return
        val step = currentPlan.steps.firstOrNull { it.stepIndex == stepIndex } ?: return
        if (step.requiresExternalApproval && !userApprovedExternal) {
            _commandError.value = "تتطلب هذه الخطوة موافقتك الصريحة قبل التنفيذ."
            return
        }
        viewModelScope.launch {
            _isCommandBusy.value = true
            _commandError.value = null
            try {
                updateStepStatus(stepIndex, "جارٍ التنفيذ…", step.output)
                val prevContext = currentPlan.steps
                    .filter { it.stepIndex < stepIndex && it.output.isNotBlank() }
                    .joinToString("\n") { "${it.agentArabicTitle}: ${it.output}" }
                aiRepo.executeCommandStep(currentPlan.goalSummary, step, prevContext)
                    .onSuccess { resultText ->
                        updateStepStatus(stepIndex, "مكتمل", resultText)
                        logAudit("command", "تنفيذ ${step.agentArabicTitle}", step.taskDescription)
                    }
                    .onFailure { err ->
                        updateStepStatus(stepIndex, "فشل", err.localizedMessage ?: "خطأ غير متوقع")
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateStepStatus(stepIndex, "فشل", e.localizedMessage ?: "خطأ غير متوقع")
            } finally {
                _isCommandBusy.value = false
            }
        }
    }

    private fun updateStepStatus(stepIndex: Int, status: String, output: String) {
        val plan = _commandPlan.value ?: return
        _commandPlan.value = plan.copy(
            steps = plan.steps.map {
                if (it.stepIndex == stepIndex) it.copy(status = status, output = output) else it
            }
        )
    }

    fun logAudit(category: String, title: String, details: String) {
        viewModelScope.launch {
            runCatching {
                dao.insertAuditLog(
                    AuditLogEntity(
                        id = UUID.randomUUID().toString(),
                        category = category,
                        actionTitle = title,
                        details = details
                    )
                )
            }
        }
    }

    fun syncNow() {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
        val uid = currentUserId
        if (user == null || uid == null) {
            _syncMessage.value = "سجّل الدخول بحساب Google لتفعيل المزامنة السحابية."
            return
        }
        viewModelScope.launch {
            _syncMessage.value = "جارٍ المزامنة السحابية…"
            try {
                val st = settingsStore.settingsFlow.first()
                syncRepo.syncUserProfile(user.displayName ?: "مستخدم شام", user.email, st)
                dao.observeConversationsForScope("uid:$uid").first().forEach { conv ->
                    val msgs = dao.getMessagesOnce(conv.id)
                    syncRepo.syncConversation(conv, msgs).onSuccess {
                        dao.markConversationSynced(conv.id, true)
                    }
                }
                dao.observeNotes().first().forEach { note ->
                    syncRepo.syncNote(note).onSuccess {
                        dao.upsertNote(note.copy(syncedToCloud = true))
                    }
                }
                settingsStore.setLastSyncTimestamp(System.currentTimeMillis())
                _syncMessage.value = "تمت المزامنة السحابية بنجاح."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _syncMessage.value = "تعذر إتمام المزامنة: ${e.localizedMessage}"
            }
        }
    }

    private suspend fun syncSettingsIfSignedIn() {
        if (currentUserId == null || !isOnline()) return
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return
        runCatching {
            val st = settingsStore.settingsFlow.first()
            syncRepo.syncUserProfile(user.displayName ?: "مستخدم شام", user.email, st)
        }
    }

    fun wipeAllLocalData() {
        viewModelScope.launch {
            if (currentUserId == null) {
                val oldGid = _guestSessionId.value ?: settingsStore.ensureGuestSessionId()
                dao.deleteConversationsByScope("guest:$oldGid")
                _guestSessionId.value = settingsStore.resetAndRotateGuestSession()
            } else {
                dao.wipeConversations()
            }
            dao.wipeNotes()
            dao.wipeReminders()
            dao.wipeExpenses()
            dao.wipePasswords()
            dao.wipeClipboard()
            dao.clearHistory()
            dao.clearAuditLogs()
            _activeConversationId.value = null
            logAudit("privacy", "حذف جميع البيانات المحلية", "تم مسح السجل والملاحظات وكلمات المرور بناءً على طلب المستخدم.")
        }
    }
}
