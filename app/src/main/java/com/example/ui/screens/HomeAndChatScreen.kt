package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.annotation.SuppressLint
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.ShamModelTier
import com.example.data.local.MessageEntity
import com.example.sync.OfflineSyncManager
import com.example.ui.components.AnimatedBrandWatermark
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.components.SyncStatusBanner
import com.example.ui.components.SyrianIndependenceFlag
import com.example.ui.components.WatermarkVariant
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.LocalShamTypographyPrefs
import com.example.ui.theme.ShamAiBubbleBorder
import com.example.ui.theme.ShamAiBubbleDark
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamUserBubbleBorder
import com.example.ui.theme.ShamUserBubbleGreen
import com.example.ui.theme.ShamWarning
import com.example.utils.DocumentProcessor
import com.example.utils.MediaStudioProcessor
import com.example.utils.PhoneControlHelper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.example.utils.GuestSessionPolicy
import com.example.viewmodel.ChatSendState
import com.example.viewmodel.MainAppViewModel
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission")
@Composable
fun HomeAndChatScreen(
    viewModel: MainAppViewModel,
    onNavigate: (String) -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    syncManager: OfflineSyncManager? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val sendState by viewModel.chatSendState.collectAsStateWithLifecycle()
    val pendingBitmaps by viewModel.pendingBitmaps.collectAsStateWithLifecycle()
    val pendingDocName by viewModel.pendingDocName.collectAsStateWithLifecycle()
    val chatGeneratedBitmap by viewModel.generatedImageInChat.collectAsStateWithLifecycle()
    val isGeneratingChatImage by viewModel.isGeneratingChatImage.collectAsStateWithLifecycle()
    val guestRemaining by viewModel.guestRemainingMessages.collectAsStateWithLifecycle()
    val guestLimitNotice by viewModel.guestLimitNotice.collectAsStateWithLifecycle()
    val guestLockPrompt by viewModel.guestLockPrompt.collectAsStateWithLifecycle()
    val isSendBusy = sendState is ChatSendState.Loading ||
        sendState is ChatSendState.Searching ||
        sendState is ChatSendState.Streaming
    val isOnline = remember(messages.size, sendState) { viewModel.isOnline() }
    val selectedTier = ShamModelTier.fromKey(settings.selectedModelKey)
    val isLocalOnly = settings.preferOfflineLocalMode
    val waSupportUrl = stringResource(R.string.support_whatsapp_url)

    val inputText by viewModel.composerText.collectAsStateWithLifecycle()
    val forceSearch by viewModel.forceWebSearch.collectAsStateWithLifecycle()
    var editingMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var editBuffer by remember { mutableStateOf("") }
    var showImageGenDialog by remember { mutableStateOf(false) }
    var imagePromptBuffer by remember { mutableStateOf("") }
    var isListeningMic by remember { mutableStateOf(false) }
    var showModelMenu by remember { mutableStateOf(false) }
    var showFontPickerDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    var attachmentError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = MediaStudioProcessor.loadScaledBitmap(context, uri)
                if (bmp != null) {
                    attachmentError = null
                    viewModel.addBitmapAttachment(bmp)
                } else {
                    attachmentError = "تعذر تحميل الصورة المختارة."
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaStudioProcessor.extractVideoFrames(context, uri, 3)
                    .onSuccess { frames ->
                        attachmentError = null
                        viewModel.setDocumentAttachment("لقطات فيديو للتحليل", "تم استخراج ${frames.size} لقطات من الفيديو.", frames)
                    }
                    .onFailure {
                        attachmentError = it.localizedMessage ?: "تعذر تحليل الفيديو المختار."
                    }
            }
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                DocumentProcessor.readDocumentFromUri(context, uri)
                    .onSuccess { parsed ->
                        attachmentError = null
                        viewModel.setDocumentAttachment(parsed.fileName, parsed.extractedText, parsed.pdfPreviewBitmaps.take(3))
                    }
                    .onFailure {
                        attachmentError = it.localizedMessage ?: "تعذر قراءة الملف المختار."
                    }
            }
        }
    }

    val speechRecognizer = remember {
        runCatching {
            if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
        }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { speechRecognizer?.destroy() } }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && speechRecognizer != null) {
            runCatching {
                startQuickDictation(speechRecognizer, { isListeningMic = true }, { spoken ->
                    isListeningMic = false
                    if (spoken.isNotBlank()) viewModel.updateComposerText("$inputText $spoken".trim())
                }, { isListeningMic = false })
            }.onFailure { isListeningMic = false }
        }
    }

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    LaunchedEffect(messages.size, sendState is ChatSendState.Streaming, sendState is ChatSendState.Error, isImeVisible) {
        if (messages.isNotEmpty()) {
            runCatching {
                val targetIndex = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(messages.lastIndex)
                listState.animateScrollToItem(targetIndex.coerceIn(0, messages.size))
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
        ) {
            // Minimal Top Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // Brand + Active Model Dropdown (Start / Right in RTL)
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showModelMenu = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("top_model_selector")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_sham_logo_src_1796970706098),
                            contentDescription = "شعار Sham AI",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .border(1.dp, ShamEmerald.copy(alpha = 0.8f), CircleShape)
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Sham AI",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ShamSilverBright,
                                    maxLines = 1
                                )
                                SyrianIndependenceFlag(modifier = Modifier.size(width = 22.dp, height = 14.dp))
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = "اختر النموذج",
                                    tint = ShamEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = when {
                                    isLocalOnly -> "Sham Local • وضع محلي مفعّل"
                                    isOnline -> selectedTier.displayName
                                    else -> "${selectedTier.displayName} • وضع محلي"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (!isLocalOnly && isOnline) ShamEmerald else ShamWarning,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showModelMenu,
                        onDismissRequest = { showModelMenu = false },
                        modifier = Modifier
                            .background(ShamSurfaceElevated)
                            .testTag("model_dropdown_menu")
                    ) {
                        ShamModelTier.entries.forEach { tier ->
                            val isSelected = !isLocalOnly && tier == selectedTier
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.widthIn(min = 210.dp)
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = tier.displayName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (isSelected) ShamEmerald else ShamSilverBright
                                            )
                                            Text(
                                                text = tier.arabicDescription,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ShamSilverMuted,
                                                maxLines = 2
                                            )
                                            Text(
                                                text = tier.capabilitiesSummary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ShamBlue,
                                                maxLines = 2
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                Icons.Outlined.CheckCircle,
                                                contentDescription = "النموذج المحدد",
                                                tint = ShamEmerald,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    viewModel.setModelTier(tier)
                                    showModelMenu = false
                                },
                                modifier = Modifier.testTag("model_option_${tier.key.lowercase()}")
                            )
                        }
                        HorizontalDivider(color = ShamEmerald.copy(alpha = 0.25f))
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.widthIn(min = 210.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Sham Local (بدون إنترنت)",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isLocalOnly) ShamEmerald else ShamSilverBright
                                        )
                                        Text(
                                            text = "تلخيص محلي، حسابات، وفحص أكواد وبيانات الهاتف دون شبكة",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ShamBlue,
                                            maxLines = 2
                                        )
                                    }
                                    if (isLocalOnly) {
                                        Icon(
                                            Icons.Outlined.CheckCircle,
                                            contentDescription = "الوضع المحلي مفعّل",
                                            tint = ShamEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            onClick = {
                                viewModel.setPreferOfflineLocalMode(true)
                                showModelMenu = false
                            },
                            modifier = Modifier.testTag("model_option_local_only")
                        )
                    }
                }

                // End / Top-Left Action Icons in RTL: Agents, Fonts, WhatsApp Support, New Chat
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!isOnline) {
                        Icon(
                            Icons.Outlined.WifiOff,
                            contentDescription = "الوضع المحلي",
                            tint = ShamWarning,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onNavigate("agents") },
                        modifier = Modifier
                            .size(width = 42.dp, height = 38.dp)
                            .testTag("open_agents_hub_button")
                    ) {
                        ShamUnifiedIcon(
                            icon = Icons.Outlined.Apps,
                            contentDescription = "الوكلاء والمزايا",
                            boxSize = 30.dp,
                            tint = ShamEmerald
                        )
                    }
                    IconButton(
                        onClick = { showFontPickerDialog = true },
                        modifier = Modifier
                            .size(width = 42.dp, height = 38.dp)
                            .testTag("open_font_picker_button")
                    ) {
                        ShamUnifiedIcon(
                            icon = Icons.Outlined.FontDownload,
                            contentDescription = "تغيير الخطوط",
                            boxSize = 30.dp,
                            tint = ShamEmerald
                        )
                    }
                    IconButton(
                        onClick = { PhoneControlHelper.openWhatsAppChat(context, waSupportUrl) },
                        modifier = Modifier
                            .size(width = 42.dp, height = 38.dp)
                            .testTag("top_whatsapp_support_button")
                    ) {
                        ShamUnifiedIcon(
                            icon = Icons.Outlined.SupportAgent,
                            contentDescription = "الدعم الفني واتساب",
                            boxSize = 30.dp,
                            tint = ShamEmerald
                        )
                    }
                    IconButton(
                        onClick = { viewModel.startNewConversation() },
                        modifier = Modifier
                            .size(width = 42.dp, height = 38.dp)
                            .testTag("new_chat_button")
                    ) {
                        ShamUnifiedIcon(
                            icon = Icons.Outlined.Add,
                            contentDescription = "محادثة جديدة",
                            boxSize = 30.dp,
                            tint = ShamEmerald
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = ShamSurfaceElevated)
            SyncStatusBanner(
                syncManager = syncManager,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )

            // Main Chat Content or Clean Welcome State (Responsive bubble max width)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val bubbleMaxWidth = remember(maxWidth) {
                    if (maxWidth >= 600.dp) (maxWidth * 0.68f).coerceAtMost(560.dp)
                    else (maxWidth * 0.78f).coerceAtLeast(190.dp)
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("chat_list")
                ) {
                    if (messages.isEmpty() && sendState is ChatSendState.Idle) {
                        item {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 28.dp, bottom = 12.dp, start = 12.dp, end = 12.dp)
                            ) {
                                AnimatedBrandWatermark(
                                    variant = WatermarkVariant.AI_LOADING,
                                    size = 76.dp,
                                    showLabel = true,
                                    testTagName = "chat_welcome_watermark"
                                )
                                Text(
                                    text = "كيف يمكنني مساعدتك اليوم؟",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = ShamSilverBright,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "تعمل الآن على ${selectedTier.displayName} — اسأل باللهجة السورية أو الفصحى أو الإنجليزية.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ShamSilverMuted,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    AssistChip(
                                        onClick = { viewModel.updateComposerText("شلونك شام؟ ساعدني بتنظيم يومي") },
                                        label = { Text("دردشة سريعة", maxLines = 1) },
                                        colors = AssistChipDefaults.assistChipColors(labelColor = ShamSilverBright)
                                    )
                                    AssistChip(
                                        onClick = { onNavigate("sham_chat") },
                                        label = { Text("دردشة Sham Chat", maxLines = 1) },
                                        colors = AssistChipDefaults.assistChipColors(labelColor = ShamEmerald)
                                    )
                                    AssistChip(
                                        onClick = { showImageGenDialog = true },
                                        label = { Text("توليد صورة", maxLines = 1) },
                                        colors = AssistChipDefaults.assistChipColors(labelColor = ShamBlue)
                                    )
                                }
                            }
                        }
                    }

                    items(messages, key = { it.id }) { msg ->
                        ChatMessageItem(
                            message = msg,
                            maxBubbleWidth = bubbleMaxWidth,
                            onCopy = {
                                runCatching {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Sham AI", msg.content))
                                }
                            },
                            onShare = {
                                runCatching {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, msg.content)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "مشاركة"))
                                }
                            },
                            onEditUserMessage = {
                                editingMessage = msg
                                editBuffer = msg.content
                            },
                            onRegenerate = {
                                viewModel.regenerateLastResponse(msg.conversationId)
                            },
                            onOpenSourceUrl = onOpenUrlInBrowser
                        )
                    }

                    // Live Streaming / Searching / Error indicator (always positioned on physical right for Sham AI)
                    item {
                        val liveShape = AbsoluteRoundedCornerShape(
                            topLeft = 18.dp,
                            topRight = 18.dp,
                            bottomLeft = 18.dp,
                            bottomRight = 4.dp
                        )
                        when (val st = sendState) {
                            is ChatSendState.Loading -> {
                                Column(
                                    horizontalAlignment = AbsoluteAlignment.Right,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .wrapContentWidth()
                                                .widthIn(max = bubbleMaxWidth)
                                                .clip(liveShape)
                                                .background(ShamAiBubbleDark)
                                                .border(1.dp, ShamAiBubbleBorder.copy(alpha = 0.30f), liveShape)
                                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            AnimatedBrandWatermark(
                                                variant = WatermarkVariant.AI_LOADING,
                                                size = 24.dp,
                                                showLabel = false,
                                                playEntrance = false,
                                                testTagName = "chat_loading_watermark"
                                            )
                                            Text("شام AI يكتب…", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                                        }
                                    }
                                }
                            }
                            is ChatSendState.Searching -> {
                                Column(
                                    horizontalAlignment = AbsoluteAlignment.Right,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .wrapContentWidth()
                                                .widthIn(max = bubbleMaxWidth)
                                                .clip(liveShape)
                                                .background(ShamAiBubbleDark)
                                                .border(1.dp, ShamAiBubbleBorder.copy(alpha = 0.35f), liveShape)
                                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            AnimatedBrandWatermark(
                                                variant = WatermarkVariant.AI_LOADING,
                                                size = 24.dp,
                                                showLabel = false,
                                                playEntrance = false,
                                                testTagName = "chat_searching_watermark"
                                            )
                                            Text("جارٍ البحث عن: ${st.query}", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                                        }
                                    }
                                }
                            }
                            is ChatSendState.Streaming -> {
                                val streamingArabic = st.text.any {
                                    it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF'
                                }
                                Column(
                                    horizontalAlignment = AbsoluteAlignment.Right,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .wrapContentWidth()
                                                .widthIn(min = 72.dp, max = bubbleMaxWidth)
                                                .clip(liveShape)
                                                .background(ShamAiBubbleDark)
                                                .border(1.dp, ShamAiBubbleBorder.copy(alpha = 0.32f), liveShape)
                                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(ShamEmerald)
                                                )
                                                Text(selectedTier.displayName, style = MaterialTheme.typography.labelMedium, color = ShamEmerald)
                                            }
                                            Text(
                                                text = st.text,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    textDirection = if (streamingArabic) TextDirection.Rtl else TextDirection.ContentOrRtl
                                                ),
                                                color = ShamSilverBright
                                            )
                                            if (st.sources.isNotEmpty()) {
                                                Text(
                                                    "مصادر (${st.sources.size}): ${st.sources.joinToString(" • ") { it.title }}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = ShamBlue
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            is ChatSendState.Error -> {
                                ShamGlassCard(modifier = Modifier.testTag("chat_error_card")) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "تعذر إتمام الطلب: ${st.message}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(
                                                onClick = { viewModel.retryLastFailedSend() },
                                                modifier = Modifier.testTag("chat_retry_button")
                                            ) {
                                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = ShamEmerald)
                                                Spacer(Modifier.width(4.dp))
                                                Text("إعادة المحاولة", color = ShamEmerald)
                                            }
                                            if (!st.failedPrompt.isNullOrBlank()) {
                                                TextButton(
                                                    onClick = { viewModel.updateComposerText(st.failedPrompt) },
                                                    modifier = Modifier.testTag("chat_restore_prompt_button")
                                                ) {
                                                    Text("إرجاع النص للمربع", color = ShamBlue)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            ChatSendState.Idle -> Unit
                        }
                    }

                    if (isGeneratingChatImage || chatGeneratedBitmap != null) {
                        item {
                            ShamGlassCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (isGeneratingChatImage) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            AnimatedBrandWatermark(
                                                variant = WatermarkVariant.AI_LOADING,
                                                size = 34.dp,
                                                showLabel = false,
                                                playEntrance = false,
                                                testTagName = "chat_image_loading_watermark"
                                            )
                                            Text("جارٍ إنشاء الصورة بالذكاء الاصطناعي (قد يستغرق 30-60 ثانية)…")
                                        }
                                    }
                                    chatGeneratedBitmap?.let { bmp ->
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "صورة مولدة في المحادثة",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(240.dp)
                                                .clip(RoundedCornerShape(14.dp)),
                                            contentScale = ContentScale.Fit
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        val file = MediaStudioProcessor.saveBitmapToFile(context, bmp)
                                                        DocumentProcessor.shareFile(context, file, "image/png")
                                                    }
                                                },
                                                modifier = Modifier.testTag("chat_generated_image_share_btn")
                                            ) {
                                                Text("حفظ ومشاركة")
                                            }
                                            TextButton(
                                                onClick = {
                                                    viewModel.attachGeneratedImageForReEdit(bmp)
                                                    showImageGenDialog = true
                                                },
                                                modifier = Modifier.testTag("chat_generated_image_reedit_btn")
                                            ) {
                                                Text("إعادة تعديل")
                                            }
                                            TextButton(onClick = { viewModel.clearGeneratedChatImage() }) {
                                                Text("إخفاء")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (messages.isNotEmpty() || sendState !is ChatSendState.Idle) {
                    AnimatedBrandWatermark(
                        variant = WatermarkVariant.CORNER_BADGE,
                        size = 20.dp,
                        showLabel = true,
                        opacity = 0.56f,
                        playEntrance = true,
                        testTagName = "chat_corner_watermark",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Guest Rate Limit / Feature Lock Banner
            val activeGuestNotice = guestLimitNotice ?: guestLockPrompt
            AnimatedVisibility(visible = activeGuestNotice != null) {
                activeGuestNotice?.let { notice ->
                    ShamGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("guest_notice_banner")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamWarning
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.dismissGuestNotices()
                                        onNavigate("auth_portal")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                    modifier = Modifier.testTag("guest_notice_sign_in_btn")
                                ) {
                                    Text(stringResource(R.string.guest_sign_in_google_cta), maxLines = 1)
                                }
                                TextButton(onClick = { viewModel.dismissGuestNotices() }) {
                                    Text("إغلاق", color = ShamSilverMuted)
                                }
                            }
                        }
                    }
                }
            }

            // Attachment Preview & Error Bar
            AnimatedVisibility(visible = pendingBitmaps.isNotEmpty() || pendingDocName != null || attachmentError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ShamSurfaceElevated)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    attachmentError?.let { err ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                            IconButton(onClick = { attachmentError = null }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = "إغلاق التنبيه", tint = ShamSilverMuted)
                            }
                        }
                    }
                    if (pendingBitmaps.isNotEmpty() || pendingDocName != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (pendingBitmaps.isNotEmpty()) {
                                Text("صور مرفقة: ${pendingBitmaps.size}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                            }
                            pendingDocName?.let {
                                Text("ملف: $it", style = MaterialTheme.typography.bodySmall, color = ShamBlue, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            } ?: Spacer(Modifier.weight(1f))
                            IconButton(onClick = { viewModel.clearAttachments() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = "إزالة المرفقات", tint = ShamSilverMuted)
                            }
                        }
                    }
                }
            }

            // Clean Chat Composer Bar pinned at the bottom above keyboard
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ShamSurfaceDark)
                    .border(1.dp, ShamEmerald.copy(alpha = 0.35f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("chat_composer_box")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.size(40.dp).testTag("home_attach_image_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Image,
                            contentDescription = "إرفاق صورة",
                            tint = ShamEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.size(40.dp).testTag("home_attach_video_btn")
                    ) {
                        Icon(
                            Icons.Outlined.VideoLibrary,
                            contentDescription = "تحليل فيديو",
                            tint = ShamEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            docPicker.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.size(40.dp).testTag("home_attach_doc_btn")
                    ) {
                        Icon(
                            Icons.Outlined.AttachFile,
                            contentDescription = "إرفاق مستند",
                            tint = ShamEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { showImageGenDialog = true },
                        modifier = Modifier.size(40.dp).testTag("home_generate_image_btn")
                    ) {
                        Icon(
                            Icons.Outlined.AutoFixHigh,
                            contentDescription = "توليد صورة",
                            tint = ShamEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    FilterChip(
                        selected = forceSearch,
                        onClick = { viewModel.setForceWebSearch(!forceSearch) },
                        label = { Text("بحث ويب", style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Public,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ShamEmerald.copy(alpha = 0.18f),
                            selectedLabelColor = ShamEmerald,
                            selectedLeadingIconColor = ShamEmerald
                        ),
                        modifier = Modifier.testTag("home_web_search_chip")
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { viewModel.updateComposerText(it) },
                        placeholder = {
                            Text(
                                text = "اسأل شام AI أي شيء…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Default
                        ),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ShamEmerald,
                            unfocusedBorderColor = ShamBlue.copy(alpha = 0.4f),
                            focusedTextColor = ShamSilverBright,
                            unfocusedTextColor = ShamSilverBright
                        ),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field")
                    )

                    IconButton(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                if (speechRecognizer != null) {
                                    startQuickDictation(speechRecognizer, { isListeningMic = true }, { spoken ->
                                        isListeningMic = false
                                        if (spoken.isNotBlank()) viewModel.updateComposerText("$inputText $spoken".trim())
                                    }, { isListeningMic = false })
                                }
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (isListeningMic) ShamEmerald else ShamSurfaceElevated)
                            .testTag("chat_mic_button")
                    ) {
                        Icon(
                            Icons.Outlined.Mic,
                            contentDescription = "إملاء صوتي",
                            tint = if (isListeningMic) ShamObsidian else ShamEmerald
                        )
                    }

                    IconButton(
                        onClick = {
                            if (isSendBusy) return@IconButton
                            val toSend = inputText.trim()
                            if (toSend.isBlank() && pendingBitmaps.isEmpty() && pendingDocName == null) return@IconButton
                            runCatching {
                                focusManager.clearFocus(force = false)
                                keyboardController?.hide()
                            }
                            viewModel.sendMessage(toSend, forceWebSearch = forceSearch)
                        },
                        enabled = !isSendBusy,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (isSendBusy) ShamSurfaceElevated else ShamEmerald)
                            .testTag("chat_send_button")
                    ) {
                        if (isSendBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = ShamEmerald,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "إرسال", tint = ShamObsidian)
                        }
                    }
                }
            }
        }
    }

    if (showFontPickerDialog) {
        val currentFont = settings.typography.selectedFont
        AlertDialog(
            onDismissRequest = { showFontPickerDialog = false },
            containerColor = ShamSurfaceDark,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("الخطوط العربية", color = ShamSilverBright, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "اختر الخط للمعاينة والتطبيق الفوري على كامل التطبيق والمحادثات",
                        color = ShamSilverMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("font_picker_dialog")
                ) {
                    ArabicFontOption.entries.forEach { font ->
                        val selected = font == currentFont && settings.typography.applyToAllText
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) ShamEmerald.copy(alpha = 0.14f) else ShamSurfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) ShamEmerald else ShamBlue.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    viewModel.setFontOption(font)
                                }
                                .padding(10.dp)
                                .testTag("font_quick_option_${font.key.lowercase()}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = font.arabicName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = font.toFontFamily()),
                                    color = if (selected) ShamEmerald else ShamSilverBright
                                )
                                if (selected) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = "مُفعّل", tint = ShamEmerald, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(
                                text = font.styleSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamSilverMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = font.samplePreview,
                                fontFamily = font.toFontFamily(),
                                fontWeight = FontWeight.Normal,
                                fontSize = 16.sp,
                                lineHeight = (16f * font.recommendedLineMultiplier).sp,
                                color = ShamSilverBright
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { viewModel.restoreDefaultFont() },
                        modifier = Modifier.testTag("font_picker_restore_default")
                    ) {
                        Text("الافتراضي", color = ShamWarning)
                    }
                    TextButton(onClick = { showFontPickerDialog = false }) {
                        Text("تم", color = ShamEmerald)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showFontPickerDialog = false
                    onNavigate("fonts_appearance")
                }) {
                    Text("تخصيص متقدم", color = ShamBlue)
                }
            }
        )
    }

    if (editingMessage != null) {
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("تعديل الرسالة وإعادة الإرسال") },
            text = {
                OutlinedTextField(
                    value = editBuffer,
                    onValueChange = { editBuffer = it },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = editingMessage ?: return@TextButton
                    editingMessage = null
                    viewModel.editAndResendMessage(target, editBuffer)
                }) { Text("إرسال", color = ShamEmerald) }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text("إلغاء") }
            }
        )
    }

    if (showImageGenDialog) {
        AlertDialog(
            onDismissRequest = { showImageGenDialog = false },
            title = {
                Text(if (pendingBitmaps.isNotEmpty()) "تعديل الصورة المرفقة بالذكاء الاصطناعي" else "توليد صورة داخل المحادثة")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (pendingBitmaps.isNotEmpty()) {
                            "يعمل عبر الإنترنت فقط. سيتم استخدام أول صورة مرفقة كمرجع للتعديل."
                        } else {
                            "يعمل عبر الإنترنت فقط. يمكنك إرفاق صورة أولاً لتعديلها. (توليد الفيديو بالذكاء الاصطناعي غير مدعوم حالياً في هذه النسخة.)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                    OutlinedTextField(
                        value = imagePromptBuffer,
                        onValueChange = { imagePromptBuffer = it },
                        placeholder = {
                            Text(if (pendingBitmaps.isNotEmpty()) "صف التعديل المطلوب على الصورة…" else "صف الصورة التي تريد إنشاءها…")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = imagePromptBuffer
                    imagePromptBuffer = ""
                    showImageGenDialog = false
                    viewModel.generateImageInsideChat(p)
                }) { Text("إنشاء", color = ShamEmerald) }
            },
            dismissButton = {
                TextButton(onClick = { showImageGenDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun ChatMessageItem(
    message: MessageEntity,
    maxBubbleWidth: Dp,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onEditUserMessage: () -> Unit,
    onRegenerate: () -> Unit,
    onOpenSourceUrl: (String) -> Unit
) {
    val isUser = message.role == "user"
    val typoPrefs = LocalShamTypographyPrefs.current
    val containsArabic = remember(message.content) {
        message.content.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' }
    }
    val textStyle = (if (typoPrefs.applyThuluthToChats) {
        MaterialTheme.typography.bodyLarge.copy(fontFamily = ArabicFontOption.THULUTH.toFontFamily())
    } else {
        MaterialTheme.typography.bodyLarge
    }).copy(
        textDirection = if (containsArabic) TextDirection.Rtl else TextDirection.ContentOrRtl
    )

    val plainSources = message.sourcesText

    val userBubbleShape = remember {
        AbsoluteRoundedCornerShape(
            topLeft = 18.dp,
            topRight = 18.dp,
            bottomLeft = 4.dp,
            bottomRight = 18.dp
        )
    }
    val aiBubbleShape = remember {
        AbsoluteRoundedCornerShape(
            topLeft = 18.dp,
            topRight = 18.dp,
            bottomLeft = 18.dp,
            bottomRight = 4.dp
        )
    }

    if (isUser) {
        // User messages ALWAYS sit on the physical LEFT edge regardless of Arabic/English content
        Column(
            horizontalAlignment = AbsoluteAlignment.Left,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .testTag("user_message_row")
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(
                        Icons.Outlined.Person,
                        contentDescription = null,
                        tint = ShamEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "أنت",
                        style = MaterialTheme.typography.labelMedium,
                        color = ShamSilverMuted
                    )
                }

                Column(
                    modifier = Modifier
                        .testTag("user_message_bubble")
                        .wrapContentWidth()
                        .widthIn(min = 52.dp, max = maxBubbleWidth)
                        .clip(userBubbleShape)
                        .background(ShamUserBubbleGreen)
                        .border(
                            width = 1.dp,
                            color = ShamUserBubbleBorder.copy(alpha = 0.55f),
                            shape = userBubbleShape
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (!message.attachmentSummary.isNullOrBlank()) {
                        Text(
                            text = message.attachmentSummary,
                            style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Rtl),
                            color = ShamBlue,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Text(
                        text = message.content,
                        style = textStyle,
                        color = ShamSilverBright
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("user_copy_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ", tint = ShamSilverMuted, modifier = Modifier.size(14.dp))
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("user_share_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "مشاركة", tint = ShamSilverMuted, modifier = Modifier.size(14.dp))
                    }
                    IconButton(
                        onClick = onEditUserMessage,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("user_edit_button")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "تعديل", tint = ShamSilverMuted, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    } else {
        // Sham AI replies ALWAYS sit on the physical RIGHT edge regardless of Arabic/English content
        Column(
            horizontalAlignment = AbsoluteAlignment.Right,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .testTag("ai_message_item")
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = ShamEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = message.modelUsed,
                        style = MaterialTheme.typography.labelMedium,
                        color = ShamEmerald
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .testTag("ai_message_bubble")
                        .wrapContentWidth()
                        .widthIn(min = 72.dp, max = maxBubbleWidth)
                        .clip(aiBubbleShape)
                        .background(ShamAiBubbleDark)
                        .border(
                            width = 1.dp,
                            color = ShamAiBubbleBorder.copy(alpha = 0.32f),
                            shape = aiBubbleShape
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = message.content,
                        style = textStyle,
                        color = ShamSilverBright
                    )

                    if (!plainSources.isNullOrBlank()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text("المصادر:", style = MaterialTheme.typography.labelMedium, color = ShamBlue)
                            plainSources.lines().forEach { line ->
                                val parts = line.split(" | ").map { it.trim() }.filter { it.isNotEmpty() }
                                val badge = if (parts.size >= 3) parts[0] else ""
                                val title = when {
                                    parts.size >= 3 -> parts[1]
                                    parts.size >= 1 -> parts[0]
                                    else -> ""
                                }
                                val url = if (parts.size >= 2) parts.last() else ""
                                if (url.startsWith("http", ignoreCase = true) && title.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .clickable { onOpenSourceUrl(url) }
                                            .padding(vertical = 2.dp)
                                            .testTag("chat_source_link")
                                    ) {
                                        if (badge.isNotBlank()) {
                                            Text(
                                                text = "[$badge]",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ShamEmerald
                                            )
                                        }
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrRtl),
                                            color = ShamBlue
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("ai_copy_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ", tint = ShamSilverMuted, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("ai_share_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "مشاركة", tint = ShamSilverMuted, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = onRegenerate,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("ai_regenerate_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "إعادة توليد", tint = ShamEmerald, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

private fun startQuickDictation(
    recognizer: SpeechRecognizer,
    onStart: () -> Unit,
    onResult: (String) -> Unit,
    onError: () -> Unit
) {
    recognizer.setRecognitionListener(object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = onStart()
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) = onError()
        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            onResult(text)
        }
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    })
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SY")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar")
    }
    recognizer.startListening(intent)
}
