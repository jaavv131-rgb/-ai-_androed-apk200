package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.ChatDirectoryProfileDto
import com.example.data.remote.ShamChatMessageDto
import com.example.data.remote.ShamChatThreadDto
import com.example.data.remote.ShamMapsRepository
import com.example.data.remote.ShamStatusDto
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.example.ui.components.AccountStatusCard
import com.example.ui.components.ContactsAndSearchTabContent
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.components.ShamPeerAvatar
import com.example.ui.components.ShamPrivacyAndBlocksDialog
import com.example.ui.components.ShamStatusComposerDialog
import com.example.ui.components.ShamStatusViewerDialog
import com.example.ui.components.ShamStatusesSection
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.components.decodeBase64Bitmap
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.ShamCommunityViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ShamChatScreen(
    viewModel: ShamCommunityViewModel,
    onOpenSupport: () -> Unit,
    onOpenReport: (targetType: String, targetId: String) -> Unit,
    onOpenLocationInMaps: (lat: Double, lng: Double, label: String) -> Unit = { _, _, _ -> },
    onOpenMapsPicker: () -> Unit = {},
    onAuthSuccess: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uid = viewModel.currentUserId
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val blocks by viewModel.blocks.collectAsStateWithLifecycle()
    val myUserProfile by viewModel.myUserProfile.collectAsStateWithLifecycle()
    val myProfile by viewModel.myProfile.collectAsStateWithLifecycle()
    val savedContacts by viewModel.savedContacts.collectAsStateWithLifecycle()
    val syncedContacts by viewModel.syncedContacts.collectAsStateWithLifecycle()
    val hideNotificationPreview by viewModel.hideNotificationPreview.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchMode by viewModel.searchMode.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearchingUsers by viewModel.isSearchingUsers.collectAsStateWithLifecycle()
    val searchError by viewModel.searchError.collectAsStateWithLifecycle()

    val activeChatId by viewModel.activeChatId.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val activePeerProfile by viewModel.activePeerProfile.collectAsStateWithLifecycle()
    val pendingMedia by viewModel.pendingMedia.collectAsStateWithLifecycle()
    val myStatuses by viewModel.myStatuses.collectAsStateWithLifecycle()
    val sharedStatuses by viewModel.sharedStatuses.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val myBanRecord by viewModel.myBanRecord.collectAsStateWithLifecycle()
    val activeAnnouncements by viewModel.activeAnnouncements.collectAsStateWithLifecycle()
    val pendingSharedLocation by viewModel.pendingSharedLocation.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = المحادثات, 1 = الحالة, 2 = جهات الاتصال
    var showNewDirectDialog by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var chatSearchQuery by remember { mutableStateOf("") }

    var showTextStatusComposer by remember { mutableStateOf(false) }
    var pendingStatusMedia by remember { mutableStateOf<Pair<Uri, Boolean>?>(null) }
    var viewingStatus by remember { mutableStateOf<ShamStatusDto?>(null) }

    if (activeChatId != null) {
        BackHandler { viewModel.closeActiveChat() }
    }

    if (uid == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("sham_chat_back")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
                }
                Text("Sham Chat — المراسلة الفورية", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
            }
            AccountStatusCard(
                userEmail = null,
                displayName = null,
                isSignedIn = false,
                onSyncNow = {},
                onSignOut = {},
                onAuthSuccess = onAuthSuccess
            )
        }
        return
    }

    val activeChat = chats.firstOrNull { it.id == activeChatId }
    if (activeChat != null) {
        ShamChatThreadView(
            uid = uid,
            chat = activeChat,
            peerProfile = activePeerProfile,
            messages = activeMessages,
            allChats = chats,
            pendingMedia = pendingMedia,
            isBlocked = activeChat.chatType == "direct" &&
                blocks.any { b -> b.blockedUid in activeChat.participantIds },
            isAccountBanned = myBanRecord != null,
            banReason = myBanRecord?.reason,
            statusBanner = statusBanner,
            onClearBanner = viewModel::clearBanner,
            onBack = viewModel::closeActiveChat,
            onSend = viewModel::sendMessage,
            onSendLocation = { lat, lng, label -> viewModel.sendLocationMessage(lat, lng, label) },
            onOpenLocationInMaps = onOpenLocationInMaps,
            onOpenMapsPicker = onOpenMapsPicker,
            onEdit = viewModel::editMessage,
            onDeleteForEveryone = viewModel::deleteMessageForEveryone,
            onReact = viewModel::toggleReaction,
            onForward = viewModel::forwardMessageToChat,
            onPrepareImage = viewModel::prepareImageAttachment,
            onPrepareVideo = viewModel::prepareVideoAttachment,
            onPrepareFile = viewModel::prepareFileAttachment,
            onClearMedia = viewModel::clearPendingMedia,
            onTogglePin = { viewModel.togglePin(activeChat) },
            onToggleArchive = { viewModel.toggleArchive(activeChat) },
            onBlockPeer = { peerId, peerName -> viewModel.blockUserSilently(peerId, peerName) },
            onReportTarget = onOpenReport,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("sham_chat_back")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Column(Modifier.weight(1f)) {
                Text("Sham Chat", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("مراسلة نصية ووسائط وحالات 24 ساعة بخصوصية كاملة", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
            }
            IconButton(onClick = { showNewDirectDialog = true }, modifier = Modifier.testTag("new_direct_chat_btn")) {
                ShamUnifiedIcon(Icons.Outlined.AddComment, "محادثة جديدة", iconSize = 20.dp)
            }
            IconButton(onClick = { showNewGroupDialog = true }, modifier = Modifier.testTag("new_group_chat_btn")) {
                ShamUnifiedIcon(Icons.Outlined.GroupAdd, "مجموعة جديدة", iconSize = 20.dp)
            }
            IconButton(onClick = { showPrivacyDialog = true }, modifier = Modifier.testTag("chat_privacy_btn")) {
                ShamUnifiedIcon(Icons.Outlined.Security, "الخصوصية والبحث والحظر", iconSize = 20.dp)
            }
            IconButton(onClick = onOpenSupport, modifier = Modifier.testTag("chat_support_btn")) {
                ShamUnifiedIcon(Icons.Outlined.Flag, "الدعم والبلاغات", iconSize = 20.dp)
            }
        }

        myBanRecord?.let { ban ->
            ShamGlassCard(modifier = Modifier.padding(vertical = 6.dp).testTag("sham_chat_banned_banner")) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("حسابك مقيّد حالياً في Sham Chat", style = MaterialTheme.typography.titleSmall, color = ShamWarning)
                    Text("السبب: ${ban.reason}", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                }
            }
        }

        activeAnnouncements.firstOrNull()?.let { ann ->
            ShamGlassCard(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Campaign, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ann.title, style = MaterialTheme.typography.labelLarge, color = ShamEmerald)
                        Text(ann.body, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright, maxLines = 2)
                    }
                }
            }
        }

        pendingSharedLocation?.let { staged ->
            ShamGlassCard(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = ShamBlue)
                    Column(Modifier.weight(1f)) {
                        Text("موقع جاهز للإرسال: ${staged.label}", style = MaterialTheme.typography.labelLarge, color = ShamBlue)
                        Text("اضغط على أي محادثة بالأسفل لإرساله إليها.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                    IconButton(onClick = viewModel::clearStagedLocation) {
                        Icon(Icons.Outlined.Close, contentDescription = "إلغاء", tint = ShamSilverMuted)
                    }
                }
            }
        }

        statusBanner?.let { banner ->
            ShamGlassCard(modifier = Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(banner, style = MaterialTheme.typography.bodySmall, color = ShamEmerald, modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::clearBanner) {
                        Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = ShamSilverMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("المحادثات (${chats.size})") },
                modifier = Modifier.testTag("tab_sham_chats")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("الحالة") },
                modifier = Modifier.testTag("tab_sham_status")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("جهات الاتصال") },
                modifier = Modifier.testTag("tab_sham_contacts")
            )
        }

        Spacer(Modifier.height(10.dp))

        when (selectedTab) {
            0 -> {
                OutlinedTextField(
                    value = chatSearchQuery,
                    onValueChange = { chatSearchQuery = it },
                    label = { Text("بحث في المحادثات...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ShamEmerald) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sham_chat_search_input")
                )
                Spacer(Modifier.height(8.dp))

                val blockedUids = blocks.map { it.blockedUid }.toSet()
                val filtered = chats.filter { chat ->
                    val isArchived = uid in chat.archivedBy
                    val matchesArchive = if (showArchived) isArchived else !isArchived
                    val peerUid = if (chat.chatType == "direct") chat.participantIds.firstOrNull { it != uid } else null
                    val notBlocked = peerUid == null || peerUid !in blockedUids
                    val q = chatSearchQuery.trim()
                    val matchesQuery = q.isBlank() ||
                        chatDisplayTitle(chat, uid).contains(q, ignoreCase = true) ||
                        chat.lastMessageText.contains(q, ignoreCase = true)
                    matchesArchive && notBlocked && matchesQuery
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (showArchived) "المحادثات المؤرشفة" else "المحادثات النشطة",
                        style = MaterialTheme.typography.labelLarge,
                        color = ShamSilverMuted
                    )
                    TextButton(onClick = { showArchived = !showArchived }) {
                        Icon(Icons.Outlined.Archive, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (showArchived) "عرض النشطة" else "الأرشيف")
                    }
                }

                if (filtered.isEmpty()) {
                    ShamGlassCard(modifier = Modifier.padding(top = 12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("لا توجد محادثات مطابقة بعد", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                            Text(
                                "ابحث عن أصدقائك من تبويب «جهات الاتصال» أو اضغط «محادثة جديدة» لبدء المراسلة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamSilverMuted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { selectedTab = 2 },
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
                                ) { Text("تصفح جهات الاتصال") }
                                OutlinedButton(onClick = { showNewDirectDialog = true }) { Text("محادثة بالبريد") }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize().testTag("sham_chats_list")
                    ) {
                        items(filtered, key = { it.id }) { chat ->
                            val title = chatDisplayTitle(chat, uid)
                            val isPinned = uid in chat.pinnedBy
                            ShamGlassCard(
                                onClick = {
                                    val staged = pendingSharedLocation
                                    viewModel.openChat(chat.id)
                                    if (staged != null) {
                                        viewModel.sendLocationMessage(
                                            staged.latitude,
                                            staged.longitude,
                                            staged.label,
                                            targetChatId = chat.id
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("sham_chat_item_${chat.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (chat.chatType == "group") {
                                        ShamGlowIconBox(icon = Icons.Outlined.GroupAdd, contentDescription = title, boxSize = 44.dp)
                                    } else {
                                        ShamPeerAvatar(displayName = title, sizeDp = 44)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                title,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = ShamSilverBright,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isPinned) {
                                                Icon(Icons.Outlined.PushPin, contentDescription = "مثبتة", tint = ShamEmerald, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        Text(
                                            chat.lastMessageText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ShamSilverMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        formatChatTime(chat.updatedAt?.toDate()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ShamSilverMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                ShamStatusesSection(
                    uid = uid,
                    myStatuses = myStatuses,
                    sharedStatuses = sharedStatuses.filter { st -> blocks.none { it.blockedUid == st.ownerId } },
                    isBusy = isBusy,
                    onOpenTextStatusComposer = { showTextStatusComposer = true },
                    onOpenMediaComposer = { uri, isVideo -> pendingStatusMedia = uri to isVideo },
                    onViewStatus = { st ->
                        viewingStatus = st
                        if (st.ownerId != uid) viewModel.markStatusViewed(st.id)
                    },
                    onDeleteStatus = viewModel::deleteStatus,
                    onReportStatus = { st -> onOpenReport("status", st.id) }
                )
            }

            else -> {
                ContactsAndSearchTabContent(
                    uid = uid,
                    userProfile = myUserProfile,
                    myProfile = myProfile,
                    savedContacts = savedContacts,
                    syncedContacts = syncedContacts,
                    searchQuery = searchQuery,
                    searchMode = searchMode,
                    searchResults = searchResults,
                    isSearching = isSearchingUsers,
                    searchError = searchError,
                    isBusy = isBusy,
                    onSearchQueryChange = viewModel::onUserSearchQueryChanged,
                    onSearchModeChange = viewModel::onSearchModeChanged,
                    onSearchSubmit = { viewModel.performUserSearch() },
                    onStartChatWithPeer = viewModel::startChatWithUser,
                    onAddContact = viewModel::addContactToDirectory,
                    onStartChatWithSaved = viewModel::startChatWithSavedContact,
                    onRemoveSavedContact = viewModel::removeSavedContact,
                    onSyncContacts = viewModel::syncContactsWithDevice,
                    onDisableContactsSyncAndDelete = viewModel::disableContactsSyncAndDelete,
                    onSavePhone = viewModel::saveMyPhone,
                    onDeletePhone = viewModel::deleteMyPhone,
                    onPermissionDeniedBanner = viewModel::showBanner,
                    onReportPeer = { peer -> onOpenReport("user", peer.userId) },
                    onReportSavedContact = { contact -> onOpenReport("user", contact.contactUid) }
                )
            }
        }
    }

    if (showNewDirectDialog) {
        var emailInput by remember { mutableStateOf("") }
        val contactPairs = viewModel.availableContactPairs()
        AlertDialog(
            onDismissRequest = { showNewDirectDialog = false },
            title = { Text("محادثة جديدة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (contactPairs.isNotEmpty()) {
                        Text("اختر من جهات اتصالك:", style = MaterialTheme.typography.labelLarge, color = ShamEmerald)
                        contactPairs.take(8).forEach { (cUid, cName) ->
                            OutlinedButton(
                                onClick = {
                                    showNewDirectDialog = false
                                    viewModel.startChatWithSavedContact(cUid, cName)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(cName)
                            }
                        }
                        HorizontalDivider()
                    }
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("أو أدخل البريد الإلكتروني للمستلم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_chat_email_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewDirectDialog = false
                        viewModel.startDirectChatByEmail(emailInput)
                    },
                    enabled = emailInput.contains("@")
                ) { Text("بدء بالبريد") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDirectDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (showNewGroupDialog) {
        var groupTitle by remember { mutableStateOf("") }
        var memberEmails by remember { mutableStateOf("") }
        val contactPairs = viewModel.availableContactPairs()
        val chosenMembers = remember { mutableStateListOf<Pair<String, String>>() }
        AlertDialog(
            onDismissRequest = { showNewGroupDialog = false },
            title = { Text("إنشاء مجموعة Sham Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it },
                        label = { Text("اسم المجموعة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (contactPairs.isNotEmpty()) {
                        Text("اختر أعضاء من جهات الاتصال:", style = MaterialTheme.typography.labelLarge, color = ShamEmerald)
                        contactPairs.forEach { entry ->
                            val isSelected = chosenMembers.any { it.first == entry.first }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (isSelected) chosenMembers.removeAll { it.first == entry.first } else chosenMembers.add(entry)
                                }
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (!isSelected) chosenMembers.add(entry)
                                        } else {
                                            chosenMembers.removeAll { it.first == entry.first }
                                        }
                                    }
                                )
                                Text(entry.second, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = memberEmails,
                        onValueChange = { memberEmails = it },
                        label = { Text("أو بريد أعضاء إضافيين (افصل بفاصلة ,)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showNewGroupDialog = false
                    viewModel.createGroupChatWithMembers(groupTitle, chosenMembers.toList(), memberEmails)
                }) { Text("إنشاء") }
            },
            dismissButton = {
                TextButton(onClick = { showNewGroupDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (showPrivacyDialog) {
        ShamPrivacyAndBlocksDialog(
            profile = myProfile,
            hideNotificationPreview = hideNotificationPreview,
            blocks = blocks.map { it.blockedUid to it.blockedName },
            onSaveProfileInfo = viewModel::updateMyProfileInfo,
            onSavePrivacy = viewModel::updatePrivacy,
            onPickAvatar = viewModel::updateAvatarFromUri,
            onUnblock = viewModel::unblockUser,
            onDismiss = { showPrivacyDialog = false }
        )
    }

    if (showTextStatusComposer) {
        ShamStatusComposerDialog(
            initialIsMedia = false,
            isVideo = false,
            contactPairs = viewModel.availableContactPairs(),
            onPublish = { caption, audienceMode, customUids ->
                showTextStatusComposer = false
                viewModel.publishTextStatus(caption, audienceMode, customUids)
            },
            onDismiss = { showTextStatusComposer = false }
        )
    }

    pendingStatusMedia?.let { (mediaUri, isVideo) ->
        ShamStatusComposerDialog(
            initialIsMedia = true,
            isVideo = isVideo,
            contactPairs = viewModel.availableContactPairs(),
            onPublish = { caption, audienceMode, customUids ->
                pendingStatusMedia = null
                viewModel.publishMediaStatus(mediaUri, isVideo, caption, audienceMode, customUids)
            },
            onDismiss = { pendingStatusMedia = null }
        )
    }

    viewingStatus?.let { st ->
        ShamStatusViewerDialog(
            status = st,
            isMine = st.ownerId == uid,
            onSendPrivateReply = { reply ->
                viewModel.replyToStatusPrivately(st, reply)
                viewingStatus = null
            },
            onDelete = {
                viewModel.deleteStatus(st.id)
                viewingStatus = null
            },
            onReport = {
                onOpenReport("status", st.id)
                viewingStatus = null
            },
            onDismiss = { viewingStatus = null }
        )
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun ShamChatThreadView(
    uid: String,
    chat: ShamChatThreadDto,
    peerProfile: ChatDirectoryProfileDto?,
    messages: List<ShamChatMessageDto>,
    allChats: List<ShamChatThreadDto>,
    pendingMedia: com.example.viewmodel.PendingChatMedia?,
    isBlocked: Boolean,
    isAccountBanned: Boolean,
    banReason: String?,
    statusBanner: String?,
    onClearBanner: () -> Unit,
    onBack: () -> Unit,
    onSend: (String, ShamChatMessageDto?) -> Unit,
    onSendLocation: (Double, Double, String) -> Unit,
    onOpenLocationInMaps: (Double, Double, String) -> Unit,
    onOpenMapsPicker: () -> Unit,
    onEdit: (String, String) -> Unit,
    onDeleteForEveryone: (String) -> Unit,
    onReact: (ShamChatMessageDto, String) -> Unit,
    onForward: (String, ShamChatMessageDto) -> Unit,
    onPrepareImage: (Uri, String) -> Unit,
    onPrepareVideo: (Uri, String) -> Unit,
    onPrepareFile: (Uri) -> Unit,
    onClearMedia: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onBlockPeer: (String, String) -> Unit,
    onReportTarget: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ShamChatMessageDto?>(null) }
    var editingMessage by remember { mutableStateOf<ShamChatMessageDto?>(null) }
    var selectedMessageForMenu by remember { mutableStateOf<ShamChatMessageDto?>(null) }
    var forwardMessage by remember { mutableStateOf<ShamChatMessageDto?>(null) }
    var confirmBlockPeer by remember { mutableStateOf(false) }
    var showLocationChooser by remember { mutableStateOf(false) }

    val dispatchCurrentGpsLocation: () -> Unit = {
        runCatching {
            val client = LocationServices.getFusedLocationProviderClient(context)
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        onSendLocation(loc.latitude, loc.longitude, "موقعي الحالي")
                    } else {
                        client.lastLocation.addOnSuccessListener { last ->
                            if (last != null) {
                                onSendLocation(last.latitude, last.longitude, "موقعي الحالي")
                            }
                        }
                    }
                }
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            dispatchCurrentGpsLocation()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPrepareImage(uri, "صورة مرفقة")
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPrepareVideo(uri, "فيديو مرفق")
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPrepareFile(uri)
    }

    val title = chatDisplayTitle(chat, uid)
    val peerUid = if (chat.chatType == "direct") chat.participantIds.firstOrNull { it != uid } else null
    val lastSeenLabel = when {
        chat.chatType == "group" -> "${chat.participantIds.size} أعضاء"
        peerProfile == null || peerProfile.lastSeenVisibility == "nobody" -> "محادثة خاصة"
        else -> "آخر ظهور: ${formatChatTime(peerProfile.lastSeenAt?.toDate())}"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(lastSeenLabel, style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
            }
            IconButton(onClick = { searchOpen = !searchOpen }) {
                ShamUnifiedIcon(Icons.Outlined.Search, "بحث داخل المحادثة", iconSize = 18.dp)
            }
            IconButton(onClick = onTogglePin) {
                ShamUnifiedIcon(Icons.Outlined.PushPin, "تثبيت", iconSize = 18.dp, selected = uid in chat.pinnedBy)
            }
            IconButton(onClick = onToggleArchive) {
                ShamUnifiedIcon(Icons.Outlined.Archive, "أرشفة", iconSize = 18.dp, selected = uid in chat.archivedBy)
            }
            if (peerUid != null) {
                IconButton(onClick = { confirmBlockPeer = true }) {
                    ShamUnifiedIcon(Icons.Outlined.Block, "حظر", iconSize = 18.dp, tint = ShamWarning)
                }
            }
            IconButton(onClick = { onReportTarget("chat", chat.id) }) {
                ShamUnifiedIcon(Icons.Outlined.Flag, "إبلاغ", iconSize = 18.dp, tint = ShamWarning)
            }
        }

        if (searchOpen) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("ابحث داخل رسائل المحادثة") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
        }

        statusBanner?.let { banner ->
            Text(
                banner,
                style = MaterialTheme.typography.bodySmall,
                color = ShamEmerald,
                modifier = Modifier.clickable(onClick = onClearBanner).padding(4.dp)
            )
        }

        val displayed = messages.filter { msg ->
            searchQuery.isBlank() || msg.text.contains(searchQuery, ignoreCase = true)
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            items(displayed, key = { it.id }) { msg ->
                val isMine = msg.senderId == uid
                Row(
                    horizontalArrangement = if (isMine) Arrangement.Start else Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = if (isMine) Color(0xFF0A3A2B) else ShamSurfaceElevated,
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isMine) ShamEmerald.copy(alpha = 0.45f) else ShamBlue.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .widthIn(max = 310.dp)
                            .clickable { selectedMessageForMenu = msg }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!isMine && chat.chatType == "group") {
                                Text(msg.senderName, style = MaterialTheme.typography.labelSmall, color = ShamEmerald, fontWeight = FontWeight.Bold)
                            }
                            if (!msg.forwardedFrom.isNullOrBlank()) {
                                Text("معاد توجيهها من ${msg.forwardedFrom}", style = MaterialTheme.typography.labelSmall, color = ShamBlue)
                            }
                            if (!msg.replyToPreview.isNullOrBlank()) {
                                Surface(
                                    color = ShamObsidian.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        msg.replyToPreview,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ShamSilverMuted,
                                        maxLines = 2,
                                        modifier = Modifier.padding(6.dp)
                                    )
                                }
                            }
                            if (!msg.mediaData.isNullOrBlank() && !msg.deletedForEveryone) {
                                val bmp = remember(msg.mediaData) { decodeBase64Bitmap(msg.mediaData) }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = msg.mediaName ?: "مرفق",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                            }
                            val locCoords = if (msg.messageType == "location" && !msg.deletedForEveryone) {
                                ShamMapsRepository.parseLocationCoordinates(msg.mediaName ?: msg.text)
                            } else null
                            if (locCoords != null) {
                                Surface(
                                    color = ShamObsidian.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sham_chat_location_bubble_${msg.id}")
                                        .clickable {
                                            val label = msg.text.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: "موقع مشترك"
                                            onOpenLocationInMaps(locCoords.first, locCoords.second, label)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        Icon(Icons.Outlined.Map, contentDescription = "موقع على الخريطة", tint = ShamEmerald)
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                msg.text.lineSequence().firstOrNull() ?: "موقع مشترك",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = ShamEmerald
                                            )
                                            Text(
                                                "%.5f, %.5f — اضغط للعرض في خرائط شام".format(locCoords.first, locCoords.second),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ShamBlue
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (msg.deletedForEveryone) ShamSilverMuted else ShamSilverBright
                                )
                            }
                            if (msg.reactions.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    msg.reactions.values.groupingBy { it }.eachCount().forEach { (code, count) ->
                                        Surface(
                                            color = ShamObsidian.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                "${reactionDisplay(code)} $count",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ShamEmerald,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                if (msg.edited && !msg.deletedForEveryone) {
                                    Text("معدّلة", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                                }
                                Text(formatChatTime(msg.createdAt?.toDate()), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                                if (isMine) {
                                    val otherRead = msg.readBy.any { it != uid }
                                    val otherDelivered = msg.deliveredTo.any { it != uid }
                                    Icon(
                                        imageVector = if (otherRead || otherDelivered) Icons.Outlined.DoneAll else Icons.Outlined.Done,
                                        contentDescription = "حالة الرسالة",
                                        tint = if (otherRead) ShamEmerald else ShamSilverMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isAccountBanned) {
            ShamGlassCard {
                Text(
                    "تم تقييد إرسال الرسائل لهذا الحساب${banReason?.let { ": $it" } ?: "."}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamWarning
                )
            }
            return
        }

        if (isBlocked) {
            ShamGlassCard {
                Text("هذا الحساب محظور. لا يمكن إرسال أو استقبال رسائل.", style = MaterialTheme.typography.bodySmall, color = ShamWarning)
            }
            return
        }

        replyTarget?.let { target ->
            ShamGlassCard(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("رد على: ${target.text.take(60)}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald, modifier = Modifier.weight(1f))
                    IconButton(onClick = { replyTarget = null }) {
                        Icon(Icons.Outlined.Close, contentDescription = "إلغاء الرد", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        editingMessage?.let { target ->
            ShamGlassCard(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تعديل الرسالة: ${target.text.take(40)}", style = MaterialTheme.typography.bodySmall, color = ShamBlue, modifier = Modifier.weight(1f))
                    IconButton(onClick = { editingMessage = null; input = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = "إلغاء التعديل", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        pendingMedia?.let { media ->
            ShamGlassCard(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val previewBmp = remember(media.base64Data) { media.base64Data?.let(::decodeBase64Bitmap) }
                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = media.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        ShamUnifiedIcon(Icons.Outlined.AttachFile, media.displayName, iconSize = 20.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("معاينة قبل الإرسال", style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                        Text(media.displayName, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright, maxLines = 1)
                    }
                    IconButton(onClick = onClearMedia) {
                        Icon(Icons.Outlined.Close, contentDescription = "إزالة المرفق", tint = ShamSilverMuted)
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = {
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                ShamUnifiedIcon(Icons.Outlined.Image, "إرفاق صورة", boxSize = 28.dp)
            }
            IconButton(onClick = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }) {
                ShamUnifiedIcon(Icons.Outlined.VideoLibrary, "إرفاق فيديو", boxSize = 28.dp)
            }
            IconButton(onClick = {
                filePicker.launch(arrayOf("*/*"))
            }) {
                ShamUnifiedIcon(Icons.Outlined.AttachFile, "إرفاق ملف", boxSize = 28.dp)
            }
            IconButton(
                onClick = { showLocationChooser = true },
                modifier = Modifier.testTag("sham_chat_location_btn")
            ) {
                ShamUnifiedIcon(Icons.Outlined.LocationOn, "مشاركة موقع", boxSize = 28.dp)
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("اكتب رسالة...") },
                maxLines = 4,
                modifier = Modifier.weight(1f).testTag("sham_chat_message_input")
            )
            IconButton(
                onClick = {
                    val editing = editingMessage
                    if (editing != null) {
                        onEdit(editing.id, input)
                        editingMessage = null
                        input = ""
                    } else {
                        onSend(input, replyTarget)
                        replyTarget = null
                        input = ""
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(ShamEmerald, CircleShape)
                    .testTag("sham_chat_send_btn")
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "إرسال", tint = ShamObsidian)
            }
        }
    }

    selectedMessageForMenu?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMessageForMenu = null },
            title = { Text("خيارات الرسالة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("like", "heart", "laugh", "fire", "thanks").forEach { code ->
                            AssistChip(
                                onClick = {
                                    onReact(msg, code)
                                    selectedMessageForMenu = null
                                },
                                label = { Text(reactionDisplay(code)) }
                            )
                        }
                    }
                    HorizontalDivider()
                    TextButton(onClick = {
                        replyTarget = msg
                        selectedMessageForMenu = null
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.Reply, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("رد على الرسالة")
                    }
                    TextButton(onClick = {
                        forwardMessage = msg
                        selectedMessageForMenu = null
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.Forward, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("إعادة توجيه")
                    }
                    if (msg.senderId == uid && !msg.deletedForEveryone) {
                        TextButton(onClick = {
                            editingMessage = msg
                            input = msg.text
                            selectedMessageForMenu = null
                        }) {
                            Icon(Icons.Outlined.Edit, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("تعديل الرسالة")
                        }
                        TextButton(onClick = {
                            onDeleteForEveryone(msg.id)
                            selectedMessageForMenu = null
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, tint = ShamWarning)
                            Spacer(Modifier.width(6.dp))
                            Text("حذف لدى الجميع", color = ShamWarning)
                        }
                    }
                    TextButton(onClick = {
                        val isMedia = msg.messageType in listOf("image", "video_preview", "file")
                        onReportTarget(if (isMedia) "media" else "message", "${chat.id}/${msg.id}")
                        selectedMessageForMenu = null
                    }) {
                        Icon(Icons.Outlined.Flag, contentDescription = null, tint = ShamWarning)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (msg.messageType in listOf("image", "video_preview", "file")) "إبلاغ عن الوسائط/الملف" else "إبلاغ عن الرسالة",
                            color = ShamWarning
                        )
                    }
                    if (peerUid != null) {
                        TextButton(onClick = {
                            onReportTarget("user", peerUid)
                            selectedMessageForMenu = null
                        }) {
                            Icon(Icons.Outlined.Flag, contentDescription = null, tint = ShamWarning)
                            Spacer(Modifier.width(6.dp))
                            Text("إبلاغ عن المستخدم", color = ShamWarning)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessageForMenu = null }) { Text("إغلاق") }
            }
        )
    }

    forwardMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { forwardMessage = null },
            title = { Text("إعادة التوجيه إلى محادثة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allChats.filter { it.id != chat.id }.take(8).forEach { target ->
                        OutlinedButton(
                            onClick = {
                                onForward(target.id, msg)
                                forwardMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(chatDisplayTitle(target, uid))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardMessage = null }) { Text("إلغاء") }
            }
        )
    }

    if (confirmBlockPeer && peerUid != null) {
        AlertDialog(
            onDismissRequest = { confirmBlockPeer = false },
            title = { Text("حظر $title بصمت؟") },
            text = { Text("لن يتمكن هذا المستخدم من مراسلتك أو رؤية حالاتك، ولن تصله أي إشعارات بالحظر.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmBlockPeer = false
                        onBlockPeer(peerUid, title)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamWarning, contentColor = ShamObsidian)
                ) { Text("تأكيد الحظر") }
            },
            dismissButton = {
                TextButton(onClick = { confirmBlockPeer = false }) { Text("إلغاء") }
            }
        )
    }

    if (showLocationChooser) {
        AlertDialog(
            onDismissRequest = { showLocationChooser = false },
            title = { Text("مشاركة موقع في المحادثة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showLocationChooser = false
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED ||
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                dispatchCurrentGpsLocation()
                            } else {
                                locationPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("sham_chat_send_gps_btn")
                    ) {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("إرسال موقعي الحالي (GPS)")
                    }
                    OutlinedButton(
                        onClick = {
                            showLocationChooser = false
                            onOpenMapsPicker()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("sham_chat_open_maps_picker_btn")
                    ) {
                        Icon(Icons.Outlined.Map, contentDescription = null, tint = ShamBlue)
                        Spacer(Modifier.width(6.dp))
                        Text("اختيار مكان من خرائط شام", color = ShamBlue)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLocationChooser = false }) { Text("إلغاء") }
            }
        )
    }
}

private fun chatDisplayTitle(chat: ShamChatThreadDto, myUid: String): String {
    if (chat.chatType == "group") return chat.title
    val otherUid = chat.participantIds.firstOrNull { it != myUid }
    return (otherUid?.let { chat.participantNames[it] } ?: chat.title).ifBlank { "محادثة" }
}

private fun formatChatTime(date: Date?): String {
    if (date == null) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
}

private fun reactionDisplay(code: String): String = when (code) {
    "like" -> "إعجاب"
    "heart" -> "أحببته"
    "laugh" -> "ضحك"
    "fire" -> "رائع"
    "thanks" -> "شكراً"
    else -> code
}
