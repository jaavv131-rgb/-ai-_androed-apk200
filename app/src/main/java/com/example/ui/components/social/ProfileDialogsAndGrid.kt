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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import com.example.data.remote.PostVisibility
import com.example.data.remote.SocialAnalyticsSummary
import com.example.data.remote.SocialCommentDto
import com.example.data.remote.SocialPostDto
import com.example.data.remote.SocialReelDto

enum class ProfileGridMode { POSTS, REELS }

@Composable
fun ProfileMediaGrid(
    posts: List<SocialPostDto>,
    reels: List<SocialReelDto>,
    mode: ProfileGridMode,
    localPinnedPostId: String?,
    onPostClick: (SocialPostDto) -> Unit,
    onReelClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (mode == ProfileGridMode.POSTS) {
        if (posts.isEmpty()) {
            Text(
                text = "لا توجد منشورات بعد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = modifier.fillMaxWidth().padding(vertical = 28.dp)
            )
            return
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = modifier.fillMaxWidth()) {
            posts.chunked(3).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                    rowItems.forEach { post ->
                        val isPinned = post.pinned || post.id == localPinnedPostId
                        val thumbBmp = rememberDecodedBase64Bitmap(post.mediaBase64List.firstOrNull())
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.surfaceContainerHigh,
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        )
                                    )
                                )
                                .border(
                                    width = if (isPinned) 1.dp else 0.5.dp,
                                    color = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { onPostClick(post) }
                                .testTag("grid_post_${post.id}")
                        ) {
                            if (thumbBmp != null) {
                                Image(
                                    bitmap = thumbBmp.asImageBitmap(),
                                    contentDescription = post.text.ifBlank { "منشور" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = post.text.ifBlank { "منشور" },
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.align(Alignment.Center).padding(6.dp)
                                )
                            }
                            if (isPinned) {
                                Icon(
                                    Icons.Outlined.PushPin,
                                    contentDescription = "مثبّت",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .padding(2.dp)
                                )
                            }
                            if (post.mediaBase64List.size > 1) {
                                Icon(
                                    Icons.Outlined.Collections,
                                    contentDescription = "ألبوم",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(16.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.52f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Icon(Icons.Outlined.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                                Text("${post.viewsCount}", color = Color.White, fontSize = 9.sp)
                            }
                        }
                    }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    } else {
        if (reels.isEmpty()) {
            Text(
                text = "لا توجد مقاطع ريلز بعد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = modifier.fillMaxWidth().padding(vertical = 28.dp)
            )
            return
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = modifier.fillMaxWidth()) {
            reels.chunked(3).forEachIndexed { rowIdx, rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                    rowItems.forEachIndexed { colIdx, reel ->
                        val globalIdx = rowIdx * 3 + colIdx
                        val thumbBmp = rememberDecodedBase64Bitmap(reel.thumbnailBase64)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(0.65f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFF064E3B), Color(0xFF090D16))))
                                .clickable { onReelClick(globalIdx) }
                                .testTag("grid_reel_${reel.id}")
                        ) {
                            if (thumbBmp != null) {
                                Image(
                                    bitmap = thumbBmp.asImageBitmap(),
                                    contentDescription = reel.caption.ifBlank { "ريل" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = reel.caption.ifBlank { "ريل" },
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.align(Alignment.Center).padding(6.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.58f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                Text("${reel.viewsCount}", color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun PostDetailDialog(
    post: SocialPostDto,
    isMine: Boolean,
    isLiked: Boolean,
    isSaved: Boolean,
    isPinned: Boolean,
    canPin: Boolean,
    canLike: Boolean,
    canComment: Boolean,
    canSave: Boolean,
    comments: List<SocialCommentDto>,
    onLike: () -> Unit,
    onAddComment: (text: String, parentCommentId: String) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onPin: () -> Unit,
    onEdit: (String) -> Unit,
    onDelete: () -> Unit,
    onReport: (String) -> Unit,
    onOpenAuthor: () -> Unit,
    onHashtagClick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showComments by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clickable(enabled = !isMine, onClick = onOpenAuthor)
            ) {
                Text(post.authorName.ifBlank { "مستخدم" }, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (post.authorVerified) VerifiedBlueBadgeIcon(sizeDp = 16)
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState())
            ) {
                if (post.mediaBase64List.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(post.mediaBase64List) { b64 ->
                            val bmp = rememberDecodedBase64Bitmap(b64)
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "صورة المنشور",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(220.dp).clip(RoundedCornerShape(10.dp))
                                )
                            }
                        }
                    }
                }
                if (post.text.isNotBlank()) {
                    AnnotatedSocialText(
                        text = post.text,
                        onHashtagClick = { tag -> onDismiss(); onHashtagClick(tag) }
                    )
                }
                if (post.linkUrl.isNotBlank()) {
                    Text(
                        text = post.linkUrl,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clickable { openExternalUrlSafe(context, post.linkUrl) }
                    )
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    ) {
                        Text("مشاهدات: ${post.viewsCount}", fontSize = 11.sp)
                        Text("إعجابات: ${post.likesCount}", fontSize = 11.sp)
                        Text("تعليقات: ${post.commentsCount}", fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    if (canLike) {
                        IconButton(onClick = onLike) {
                            Icon(
                                if (isLiked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "إعجاب",
                                tint = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (canComment) {
                        IconButton(onClick = { showComments = true }) {
                            Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = "تعليقات")
                        }
                    }
                    IconButton(onClick = onShare) { Icon(Icons.Outlined.Share, contentDescription = "مشاركة") }
                    if (canSave) {
                        IconButton(onClick = onSave) {
                            Icon(if (isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, contentDescription = "حفظ")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (canPin) {
                        IconButton(onClick = onPin) {
                            Icon(Icons.Outlined.PushPin, contentDescription = if (isPinned) "إلغاء التثبيت" else "تثبيت")
                        }
                    }
                    if (post.editHistory.isNotEmpty()) {
                        IconButton(onClick = { showHistory = !showHistory }) {
                            Icon(Icons.Outlined.History, contentDescription = "سجل التعديلات")
                        }
                    }
                    if (isMine) {
                        IconButton(onClick = { showEdit = true }) { Icon(Icons.Outlined.Edit, contentDescription = "تعديل") }
                        IconButton(onClick = { onDelete(); onDismiss() }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        IconButton(onClick = { showReport = true }) { Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ") }
                    }
                }
                if (showHistory && post.editHistory.isNotEmpty()) {
                    HorizontalDivider()
                    post.editHistory.forEachIndexed { idx, old ->
                        Text("نسخة ${idx + 1}: $old", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )

    if (showComments) {
        NestedCommentsDialog(
            title = "التعليقات",
            comments = comments,
            onSend = onAddComment,
            onDismiss = { showComments = false }
        )
    }
    if (showEdit) {
        var buf by remember { mutableStateOf(post.text) }
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text("تعديل المنشور") },
            text = { OutlinedTextField(value = buf, onValueChange = { buf = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { onEdit(buf); showEdit = false; onDismiss() }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showEdit = false }) { Text("إلغاء") } }
        )
    }
    if (showReport) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReport = false },
            title = { Text("الإبلاغ عن منشور") },
            text = { OutlinedTextField(value = reason, onValueChange = { reason = it }, placeholder = { Text("سبب البلاغ…") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { onReport(reason); showReport = false }) { Text("إرسال") }
            },
            dismissButton = { TextButton(onClick = { showReport = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
fun EditProfileDialog(
    initialName: String,
    initialBio: String,
    initialLinks: List<String>,
    initialPrivate: Boolean,
    canEditBio: Boolean,
    canTogglePrivate: Boolean,
    onSave: (name: String, bio: String, links: List<String>, isPrivate: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var bio by remember { mutableStateOf(initialBio) }
    var linksText by remember { mutableStateOf(initialLinks.joinToString("\n")) }
    var isPrivate by remember { mutableStateOf(initialPrivate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل الملف الشخصي") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()).testTag("edit_profile_dialog")
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("الاسم المعروض") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    enabled = canEditBio,
                    label = { Text("النبذة التعريفية") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = linksText,
                    onValueChange = { linksText = it },
                    label = { Text("الروابط (رابط في كل سطر)") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("حساب خاص", modifier = Modifier.weight(1f))
                    Switch(checked = isPrivate, enabled = canTogglePrivate, onCheckedChange = { isPrivate = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val links = linksText.lines().map { it.trim() }.filter { it.isNotBlank() }.take(8)
                    onSave(name.trim(), bio.trim(), links, isPrivate)
                    onDismiss()
                },
                enabled = name.isNotBlank()
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun ProfileAnalyticsDialog(
    summary: SocialAnalyticsSummary,
    isVerified: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isVerified) "إحصاءات الحساب الموثّق" else "ملخص إحصاءات الحساب") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val rows = listOf(
                    "المنشورات" to summary.totalPosts.toString(),
                    "مقاطع الريلز" to summary.totalReels.toString(),
                    "القصص" to summary.totalStories.toString(),
                    "إجمالي المشاهدات" to summary.totalViews.toString(),
                    "إجمالي الإعجابات" to summary.totalLikes.toString(),
                    "إجمالي التعليقات" to summary.totalComments.toString(),
                    "المتابعون" to summary.followersCount.toString(),
                    "يتابع" to summary.followingCount.toString()
                )
                rows.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { (label, value) ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                                    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
fun SimplePostComposerDialog(
    isVerified: Boolean,
    canAlbums: Boolean,
    canSchedule: Boolean,
    canPin: Boolean,
    canLink: Boolean,
    onPublish: (text: String, visibility: PostVisibility, bitmaps: List<Bitmap>, pinned: Boolean, linkUrl: String, scheduledAtMs: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf(PostVisibility.PUBLIC) }
    var bitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var pinned by remember { mutableStateOf(false) }
    var linkUrl by remember { mutableStateOf("") }
    var scheduleOffsetHours by remember { mutableLongStateOf(0L) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)) { uris ->
        val limit = if (canAlbums) 3 else 1
        val decoded = uris.take(limit).mapNotNull { decodeUriToBitmap(context, it) }
        if (decoded.isNotEmpty()) bitmaps = decoded
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء منشور جديد") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("اكتب منشورك (#وسم @إشارة)…") },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("profile_post_composer_input")
                )
                if (bitmaps.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(bitmaps) { bmp ->
                            Image(bmp.asImageBitmap(), contentDescription = "صورة مرفقة", contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)))
                        }
                    }
                    TextButton(onClick = { bitmaps = emptyList() }) { Text("إزالة الصور") }
                }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (canAlbums) "إضافة صور (حتى 3)" else "إضافة صورة")
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    PostVisibility.entries.forEach { vis ->
                        FilterChip(selected = visibility == vis, onClick = { visibility = vis }, label = { Text(vis.labelAr) })
                    }
                    if (isVerified && canPin) {
                        FilterChip(selected = pinned, onClick = { pinned = !pinned }, label = { Text("تثبيت") })
                    }
                }
                if (canSchedule) {
                    Text("جدولة النشر:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        listOf(0L to "الآن", 1L to "+1 ساعة", 6L to "+6 ساعات", 24L to "+24 ساعة").forEach { (hrs, lbl) ->
                            FilterChip(selected = scheduleOffsetHours == hrs, onClick = { scheduleOffsetHours = hrs }, label = { Text(lbl) })
                        }
                    }
                }
                if (canLink) {
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        label = { Text("رابط اختياري") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val scheduledMs = if (scheduleOffsetHours > 0L) System.currentTimeMillis() + scheduleOffsetHours * 3_600_000L else 0L
                    onPublish(text, visibility, bitmaps, pinned && isVerified, linkUrl, scheduledMs)
                    onDismiss()
                },
                enabled = text.isNotBlank() || bitmaps.isNotEmpty()
            ) { Text("نشر") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
