package com.example.ui.components.social

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.ProfileHighlightDto
import com.example.data.remote.SocialStoryDto
import kotlinx.coroutines.delay

@Composable
fun StoriesRingRow(
    stories: List<SocialStoryDto>,
    currentUserId: String?,
    myAvatarBase64: String?,
    canCreate: Boolean,
    onCreateStory: () -> Unit,
    onOpenAuthorStories: (List<SocialStoryDto>) -> Unit,
    modifier: Modifier = Modifier
) {
    val grouped = remember(stories) {
        stories.groupBy { it.authorId }.values.map { list ->
            list.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
        }
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().testTag("stories_ring_row")
    ) {
        if (canCreate) {
            item(key = "add_story") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onCreateStory)
                        .testTag("story_add_ring_btn")
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        ProfileAvatarWithFrame(avatarBase64 = myAvatarBase64, displayName = "قصتك", size = 60.dp)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "إضافة قصة", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("قصتك", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        items(grouped, key = { it.first().authorId }) { authorStories ->
            val first = authorStories.first()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .minimumInteractiveComponentSize()
                    .clickable { onOpenAuthorStories(authorStories) }
                    .testTag("story_ring_${first.authorId}")
            ) {
                ProfileAvatarWithFrame(
                    avatarBase64 = first.authorAvatarBase64,
                    displayName = first.authorName,
                    size = 60.dp,
                    hasActiveStory = true
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (first.authorId == currentUserId) "قصصي" else first.authorName.ifBlank { "مستخدم" },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun HighlightsRingRow(
    highlights: List<ProfileHighlightDto>,
    isOwnProfile: Boolean,
    canCreate: Boolean,
    onCreateHighlight: () -> Unit,
    onOpenHighlight: (ProfileHighlightDto) -> Unit,
    modifier: Modifier = Modifier
) {
    if (highlights.isEmpty() && !(isOwnProfile && canCreate)) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().testTag("highlights_ring_row")
    ) {
        if (isOwnProfile && canCreate) {
            item(key = "add_hl") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(64.dp)
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onCreateHighlight)
                        .testTag("highlight_add_btn")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "هايلايت جديد")
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("جديد", fontSize = 11.sp, maxLines = 1)
                }
            }
        }
        items(highlights, key = { it.id }) { hl ->
            val accent = Color(hl.accentHex)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(64.dp)
                    .minimumInteractiveComponentSize()
                    .clickable { onOpenHighlight(hl) }
                    .testTag("highlight_item_${hl.id}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .border(2.dp, accent, CircleShape)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.2f))
                ) {
                    Text(hl.coverEmoji.ifBlank { "✦" }, fontSize = 22.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(hl.title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun StoryCreatorDialog(
    onPublish: (caption: String, bitmap: Bitmap?, bgHex: Long, musicLabel: String, stickers: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var caption by remember { mutableStateOf("") }
    var musicLabel by remember { mutableStateOf("") }
    var bgHex by remember { mutableLongStateOf(0xFF064E3BL) }
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedStickers by remember { mutableStateOf<Set<String>>(emptySet()) }

    val bgOptions = listOf(0xFF064E3BL to "زمردي", 0xFF1E3A8AL to "أزرق", 0xFF7C2D12L to "دافئ", 0xFF581C87L to "بنفسجي", 0xFF831843L to "وردي")
    val stickerOptions = listOf("🔥", "✨", "❤️", "🎬", "📍", "🎵", "🌟", "💬")

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedBitmap = decodeUriToBitmap(context, uri)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 580.dp)
                .testTag("story_creator_dialog")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            ) {
                Text("إنشاء قصة (24 ساعة)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.verticalGradient(listOf(Color(bgHex), Color(0xFF090D16))))
                    ) {
                        pickedBitmap?.let { bmp ->
                            Image(bmp.asImageBitmap(), contentDescription = "معاينة القصة", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
                            if (selectedStickers.isNotEmpty()) {
                                Text(selectedStickers.joinToString(" "), fontSize = 22.sp)
                            }
                            Text(
                                text = caption.ifBlank { "معاينة قصتك في Sham AI" },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            if (musicLabel.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text("♪ $musicLabel", color = Color(0xFF6EE7B7), fontSize = 11.sp)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (pickedBitmap == null) "اختيار صورة من المعرض" else "تغيير الصورة")
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        bgOptions.forEach { (hex, label) ->
                            FilterChip(selected = bgHex == hex, onClick = { bgHex = hex }, label = { Text(label) })
                        }
                    }
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("نص القصة") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("story_caption_input")
                    )
                    OutlinedTextField(
                        value = musicLabel,
                        onValueChange = { musicLabel = it },
                        label = { Text("عنوان موسيقى / صوت (اختياري)") },
                        leadingIcon = { Icon(Icons.Outlined.MusicNote, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        stickerOptions.forEach { st ->
                            val active = st in selectedStickers
                            FilterChip(
                                selected = active,
                                onClick = { selectedStickers = if (active) selectedStickers - st else selectedStickers + st },
                                label = { Text(st) }
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                    Button(
                        onClick = {
                            onPublish(caption, pickedBitmap, bgHex, musicLabel, selectedStickers.toList())
                            onDismiss()
                        },
                        enabled = caption.isNotBlank() || pickedBitmap != null,
                        modifier = Modifier.testTag("story_publish_btn")
                    ) { Text("نشر القصة") }
                }
            }
        }
    }
}

@Composable
fun StoryViewerDialog(
    stories: List<SocialStoryDto>,
    currentUserId: String?,
    onViewed: (String) -> Unit,
    onReact: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onReport: (SocialStoryDto) -> Unit,
    onDismiss: () -> Unit
) {
    if (stories.isEmpty()) {
        onDismiss(); return
    }
    var index by remember { mutableIntStateOf(0) }
    val current = stories.getOrNull(index) ?: stories.first()
    val bmp = rememberDecodedBase64Bitmap(current.mediaBase64)

    LaunchedEffect(current.id) {
        onViewed(current.id)
        delay(5500L)
        if (index < stories.lastIndex) index++ else onDismiss()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(current.backgroundHex), Color(0xFF05080F))))
                .testTag("story_viewer_dialog")
        ) {
            if (bmp != null) {
                Image(bmp.asImageBitmap(), contentDescription = current.caption, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            // Tap left / right zones
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxSize().clickable { if (index > 0) index-- else onDismiss() })
                Box(Modifier.weight(1f).fillMaxSize().clickable { if (index < stories.lastIndex) index++ else onDismiss() })
            }
            // Top progress & header
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    stories.indices.forEach { i ->
                        LinearProgressIndicator(
                            progress = { if (i <= index) 1f else 0.2f },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.weight(1f).height(3.dp).clip(CircleShape)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatarWithFrame(avatarBase64 = current.authorAvatarBase64, displayName = current.authorName, size = 38.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(current.authorName.ifBlank { "مستخدم" }, color = Color.White, fontWeight = FontWeight.Bold)
                            if (current.authorVerified) VerifiedBlueBadgeIcon(sizeDp = 15)
                        }
                        if (current.musicLabel.isNotBlank()) {
                            Text("♪ ${current.musicLabel}", color = Color(0xFF6EE7B7), fontSize = 11.sp)
                        }
                    }
                    if (current.authorId == currentUserId) {
                        IconButton(onClick = { onDelete(current.id); onDismiss() }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف القصة", tint = Color(0xFFFCA5A5))
                        }
                    } else {
                        IconButton(onClick = { onReport(current) }) {
                            Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ عن القصة", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = Color.White)
                    }
                }
            }
            // Center stickers & caption
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp)
            ) {
                if (current.stickers.isNotEmpty()) {
                    Text(current.stickers.joinToString(" "), fontSize = 34.sp)
                    Spacer(Modifier.height(8.dp))
                }
                if (current.caption.isNotBlank()) {
                    Surface(color = Color.Black.copy(alpha = 0.52f), shape = RoundedCornerShape(14.dp)) {
                        Text(
                            text = current.caption,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
            // Bottom reactions & viewer count
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("${current.viewerIds.size}", color = Color.White, fontSize = 12.sp)
                    if (current.reactions.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(current.reactions.values.take(4).joinToString("") + " ${current.reactions.size}", color = Color.White, fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf("❤️", "🔥", "😂", "👏", "😮").forEach { emoji ->
                        IconButton(onClick = { onReact(current.id, emoji) }) {
                            Text(emoji, fontSize = 20.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateHighlightDialog(
    myStories: List<SocialStoryDto>,
    onCreate: (title: String, emoji: String, accentHex: Long, storyIds: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("✦") }
    var accentHex by remember { mutableLongStateOf(0xFF10B981L) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val emojis = listOf("✦", "🎬", "📸", "🌍", "⭐", "🎵", "💼", "🔥")
    val accents = listOf(0xFF10B981L to "زمردي", 0xFF38BDF8L to "أزرق", 0xFFF59E0BL to "ذهبي", 0xFFEC4899L to "وردي")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء هايلايت جديد") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("اسم الهايلايت (مثل: أعمالي)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("highlight_title_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    emojis.forEach { e -> FilterChip(selected = emoji == e, onClick = { emoji = e }, label = { Text(e) }) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    accents.forEach { (h, l) -> FilterChip(selected = accentHex == h, onClick = { accentHex = h }, label = { Text(l) }) }
                }
                if (myStories.isNotEmpty()) {
                    Text("اختر قصصاً لإضافتها:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    myStories.take(15).forEach { st ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = st.id in selectedIds,
                                onCheckedChange = { checked ->
                                    selectedIds = if (checked) selectedIds + st.id else selectedIds - st.id
                                }
                            )
                            Text(st.caption.ifBlank { "قصة بصورة" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, emoji, accentHex, selectedIds.toList()); onDismiss() },
                enabled = title.isNotBlank()
            ) { Text("إنشاء") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
