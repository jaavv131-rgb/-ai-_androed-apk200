package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SyncDisabled
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.local.SyncedContactEntity
import com.example.data.remote.ChatDirectoryProfileDto
import com.example.data.remote.ShamSearchMode
import com.example.data.remote.UserContactDto
import com.example.data.remote.UserProfileDto
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning
import com.example.utils.DeviceContactsHelper

@Composable
fun ShamPeerAvatar(
    displayName: String,
    photoUrl: String? = null,
    sizeDp: Int = 42
) {
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "ش"
    if (!photoUrl.isNullOrBlank()) {
        AsyncImage(
            model = photoUrl,
            contentDescription = displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(1.dp, ShamEmerald.copy(alpha = 0.4f), CircleShape)
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(ShamEmerald.copy(alpha = 0.18f))
                .border(1.dp, ShamEmerald.copy(alpha = 0.4f), CircleShape)
        ) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                color = ShamEmerald,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun UnverifiedPhoneEditorCard(
    userProfile: UserProfileDto?,
    directoryProfile: ChatDirectoryProfileDto?,
    isBusy: Boolean,
    onSavePhone: (countryCode: String, rawLocalPhone: String, searchableByPhone: Boolean) -> Unit,
    onDeletePhone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPhone = userProfile?.phoneNumber.orEmpty()
    val isVerified = userProfile?.phoneVerified == true
    var selectedCountry by remember(userProfile?.phoneCountryCode) {
        mutableStateOf(userProfile?.phoneCountryCode?.takeIf { it.isNotBlank() } ?: "+963")
    }
    var phoneInput by remember(currentPhone) {
        mutableStateOf(
            if (currentPhone.startsWith(selectedCountry)) {
                currentPhone.removePrefix(selectedCountry)
            } else {
                currentPhone
            }
        )
    }
    var searchableByPhone by remember(directoryProfile?.searchableByPhone) {
        mutableStateOf(directoryProfile?.searchableByPhone ?: false)
    }
    var countryMenuExpanded by remember { mutableStateOf(false) }

    ShamGlassCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Phone, contentDescription = null, tint = ShamEmerald)
                Text(
                    "رقم الهاتف الاختياري",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamSilverBright,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (isVerified) ShamEmerald.copy(alpha = 0.18f) else ShamWarning.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("phone_verification_badge")
                ) {
                    Text(
                        text = if (isVerified) "موثّق" else "غير موثّق",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isVerified) ShamEmerald else ShamWarning,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (currentPhone.isNotBlank()) {
                Text(
                    "الرقم المسجل حالياً: $currentPhone (${if (isVerified) "موثّق" else "غير موثّق"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamEmerald
                )
            }
            Text(
                "رقم الهاتف اختياري للعرض والبحث فقط ولا يُستخدم لتسجيل الدخول أو استعادة الحساب.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    OutlinedButton(
                        onClick = { countryMenuExpanded = true },
                        modifier = Modifier.testTag("phone_country_picker_btn")
                    ) {
                        Text(selectedCountry, color = ShamEmerald)
                    }
                    DropdownMenu(
                        expanded = countryMenuExpanded,
                        onDismissRequest = { countryMenuExpanded = false }
                    ) {
                        DeviceContactsHelper.COUNTRY_CODES.forEach { cc ->
                            DropdownMenuItem(
                                text = { Text(cc.labelAr) },
                                onClick = {
                                    selectedCountry = cc.code
                                    countryMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text("رقم الهاتف بدون رمز الدولة") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f).testTag("phone_number_input")
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "السماح بالبحث عني عبر الرقم",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverBright,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = searchableByPhone,
                    onCheckedChange = { searchableByPhone = it },
                    modifier = Modifier.testTag("phone_searchable_switch")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onSavePhone(selectedCountry, phoneInput, searchableByPhone) },
                    enabled = !isBusy && phoneInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.weight(1f).testTag("save_phone_button")
                ) {
                    Text(if (currentPhone.isBlank()) "إضافة الرقم" else "تحديث الرقم")
                }
                if (currentPhone.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            phoneInput = ""
                            searchableByPhone = false
                            onDeletePhone()
                        },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("delete_phone_button")
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = "حذف الرقم", tint = ShamWarning, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("حذف", color = ShamWarning)
                    }
                }
            }
        }
    }
}

@Composable
fun ContactsAndSearchTabContent(
    uid: String,
    userProfile: UserProfileDto?,
    myProfile: ChatDirectoryProfileDto?,
    savedContacts: List<UserContactDto>,
    syncedContacts: List<SyncedContactEntity>,
    searchQuery: String,
    searchMode: ShamSearchMode,
    searchResults: List<ChatDirectoryProfileDto>,
    isSearching: Boolean,
    searchError: String?,
    isBusy: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSearchModeChange: (ShamSearchMode) -> Unit,
    onSearchSubmit: () -> Unit,
    onStartChatWithPeer: (ChatDirectoryProfileDto) -> Unit,
    onAddContact: (ChatDirectoryProfileDto) -> Unit,
    onStartChatWithSaved: (uid: String, name: String) -> Unit,
    onRemoveSavedContact: (uid: String) -> Unit,
    onSyncContacts: (countryCode: String) -> Unit,
    onDisableContactsSyncAndDelete: () -> Unit,
    onSavePhone: (countryCode: String, rawLocalPhone: String, searchableByPhone: Boolean) -> Unit,
    onDeletePhone: () -> Unit,
    onPermissionDeniedBanner: (String) -> Unit,
    onReportPeer: (ChatDirectoryProfileDto) -> Unit = {},
    onReportSavedContact: (UserContactDto) -> Unit = {}
) {
    val context = LocalContext.current
    val defaultCountry = userProfile?.phoneCountryCode?.takeIf { it.isNotBlank() } ?: "+963"
    var showContactsDisclosure by remember { mutableStateOf(false) }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSyncContacts(defaultCountry)
        } else {
            onPermissionDeniedBanner("لم يتم منح إذن قراءة جهات الاتصال. يمكنك البحث بالاسم أو البريد أو الرقم يدوياً.")
        }
    }

    val matchedSynced = syncedContacts.filter { !it.matchedUid.isNullOrBlank() && it.matchedUid != uid }
    val unmatchedSynced = syncedContacts.filter { it.matchedUid.isNullOrBlank() }
    val savedUidSet = savedContacts.map { it.contactUid }.toSet()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
        modifier = Modifier.fillMaxSize().testTag("sham_contacts_tab_list")
    ) {
        // 1. User Search Engine Card
        item {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("محرك البحث في Sham Chat", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = { Text("ابحث بالاسم الكامل، البريد الإلكتروني، أو رقم الهاتف") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ShamEmerald) },
                        trailingIcon = {
                            if (isSearching) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ShamEmerald)
                            } else if (searchQuery.length >= 2) {
                                IconButton(onClick = onSearchSubmit) {
                                    Icon(Icons.Outlined.Search, contentDescription = "بحث الآن", tint = ShamEmerald)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sham_user_search_input")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ShamSearchMode.entries) { mode ->
                            FilterChip(
                                selected = searchMode == mode,
                                onClick = { onSearchModeChange(mode) },
                                label = { Text(mode.labelAr) }
                            )
                        }
                    }

                    searchError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = ShamWarning)
                    }

                    if (searchQuery.trim().length >= 2 && !isSearching && searchResults.isEmpty() && searchError == null) {
                        Text(
                            "لا توجد نتائج مطابقة متاحة وفق إعدادات الخصوصية.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverMuted
                        )
                    }

                    searchResults.forEach { peer ->
                        val alreadySaved = peer.userId in savedUidSet
                        Surface(
                            color = ShamSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                ShamPeerAvatar(displayName = peer.displayName, photoUrl = peer.photoUrl, sizeDp = 40)
                                Column(Modifier.weight(1f)) {
                                    Text(peer.displayName, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                                    peer.bio?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                IconButton(
                                    onClick = { onStartChatWithPeer(peer) },
                                    modifier = Modifier.testTag("search_start_chat_${peer.userId}")
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = "بدء محادثة", tint = ShamEmerald)
                                }
                                if (!alreadySaved) {
                                    IconButton(
                                        onClick = { onAddContact(peer) },
                                        modifier = Modifier.testTag("search_add_contact_${peer.userId}")
                                    ) {
                                        Icon(Icons.Outlined.PersonAdd, contentDescription = "إضافة لجهات الاتصال", tint = ShamBlue)
                                    }
                                }
                                IconButton(
                                    onClick = { onReportPeer(peer) },
                                    modifier = Modifier.testTag("search_report_peer_${peer.userId}")
                                ) {
                                    Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ عن الحساب", tint = ShamWarning)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. WhatsApp-style Contacts Sync Controls
        item {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Contacts, contentDescription = null, tint = ShamEmerald)
                        Text("مزامنة جهات اتصال الهاتف (مثل واتساب)", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    }
                    Text(
                        "اعثر على أصدقائك المسجلين في Sham Chat عبر مقارنة بصمة الأرقام (SHA-256) بشكل آمن ودون نشر أرقامك للآخرين.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showContactsDisclosure = true },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.weight(1f).testTag("sync_contacts_button")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (syncedContacts.isEmpty()) "مزامنة جهات الاتصال" else "تحديث القائمة")
                        }
                        if (syncedContacts.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onDisableContactsSyncAndDelete,
                                enabled = !isBusy,
                                modifier = Modifier.testTag("disable_contacts_sync_button")
                            ) {
                                Icon(Icons.Outlined.SyncDisabled, contentDescription = null, tint = ShamWarning, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إيقاف وحذف", color = ShamWarning)
                            }
                        }
                    }
                }
            }
        }

        // 3. Registered Sham Chat Contacts
        item {
            Text(
                "جهات اتصال على Sham Chat (${(savedContacts.size + matchedSynced.size).coerceAtLeast(savedContacts.size)})",
                style = MaterialTheme.typography.titleMedium,
                color = ShamSilverBright
            )
        }
        if (savedContacts.isEmpty() && matchedSynced.isEmpty()) {
            item {
                ShamGlassCard {
                    Text(
                        "لا توجد جهات اتصال محفوظة بعد. ابحث عن أصدقائك بالأعلى أو اضغط على «مزامنة جهات الاتصال».",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
            }
        } else {
            items(savedContacts, key = { "saved_${it.contactUid}" }) { contact ->
                ShamGlassCard(onClick = { onStartChatWithSaved(contact.contactUid, contact.displayName) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShamPeerAvatar(displayName = contact.displayName, photoUrl = contact.photoUrl, sizeDp = 40)
                        Column(Modifier.weight(1f)) {
                            Text(contact.displayName, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                            Text(
                                if (contact.source == "contacts_sync") "جهة اتصال متزامنة" else "جهة اتصال مضافة",
                                style = MaterialTheme.typography.labelSmall,
                                color = ShamEmerald
                            )
                        }
                        IconButton(onClick = { onStartChatWithSaved(contact.contactUid, contact.displayName) }) {
                            Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = "بدء محادثة", tint = ShamEmerald)
                        }
                        IconButton(onClick = { onReportSavedContact(contact) }) {
                            Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ عن جهة الاتصال", tint = ShamWarning)
                        }
                        IconButton(onClick = { onRemoveSavedContact(contact.contactUid) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "حذف جهة الاتصال", tint = ShamSilverMuted)
                        }
                    }
                }
            }
        }

        // 4. Unmatched Device Contacts -> Invite via Share
        if (unmatchedSynced.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("دعوة جهات الاتصال (${unmatchedSynced.size})", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
            }
            items(unmatchedSynced.take(30), key = { "invite_${it.id}" }) { contact ->
                ShamGlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShamPeerAvatar(displayName = contact.displayName, sizeDp = 38)
                        Column(Modifier.weight(1f)) {
                            Text(contact.displayName, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                            Text(contact.normalizedPhone, style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                        }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "أدعوك للتواصل معي عبر Sham Chat في تطبيق Sham AI — مراسلة فورية ذكية وخصوصية عالية."
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "دعوة عبر"))
                            },
                            modifier = Modifier.testTag("invite_contact_${contact.id}")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = ShamBlue)
                            Spacer(Modifier.width(4.dp))
                            Text("دعوة", color = ShamBlue)
                        }
                    }
                }
            }
        }

        // 5. Own Optional Unverified Phone Card
        item {
            UnverifiedPhoneEditorCard(
                userProfile = userProfile,
                directoryProfile = myProfile,
                isBusy = isBusy,
                onSavePhone = onSavePhone,
                onDeletePhone = onDeletePhone
            )
        }
    }

    if (showContactsDisclosure) {
        AlertDialog(
            onDismissRequest = { showContactsDisclosure = false },
            title = { Text("موافقة الخصوصية — مزامنة جهات الاتصال") },
            text = {
                Text(
                    "عند الموافقة، سيقرأ تطبيق Sham AI أرقام جهات الاتصال في هاتفك ويحوّلها محلياً إلى بصمة مشفرة (SHA-256) للتحقق من وجودهم في Sham Chat.\n\n" +
                        "• لا يتم نشر أرقام جهات اتصالك أو مشاركتها مع أي مستخدم آخر.\n" +
                        "• يمكنك إيقاف المزامنة وحذف كافة بيانات المزامنة في أي وقت من هذا التبويب."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showContactsDisclosure = false
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            onSyncContacts(defaultCountry)
                        } else {
                            contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.testTag("contacts_disclosure_confirm_btn")
                ) {
                    Text("موافقة ومتابعة")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showContactsDisclosure = false },
                    modifier = Modifier.testTag("contacts_disclosure_cancel_btn")
                ) {
                    Text("إلغاء")
                }
            },
            modifier = Modifier.testTag("contacts_sync_disclosure_dialog")
        )
    }
}
