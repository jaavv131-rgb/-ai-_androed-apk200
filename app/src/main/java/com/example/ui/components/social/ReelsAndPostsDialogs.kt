package com.example.ui.components.social

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoLibrary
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.SocialCommentDto
import com.example.data.remote.SocialReelDto
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald

fun openExternalUrlSafe(context: Context, rawUrl: String) {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) return
    val normalized = if (trimmed.startsWith("https://", true) || trimmed.startsWith("http://", true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
    val uri = runCatching { Uri.parse(normalized) }.getOrNull() ?: return
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}

fun sharePlainText(context: Context, text: String, chooserTitle: String) {
    if (text.isBlank()) return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, chooserTitle)) }
}

private fun extractVideoFrameAndDuration(context: Context, uri: Uri): Pair<Bitmap?, Long> {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        frame to duration
    } catch (_: Throwable) {
        null to 0L
    } finally {
        runCatching { retriever.release() }
    }
}

@Composable
fun ReelCreatorDialog(
    onPublish: (
        caption: String,
        thumbBmp: Bitmap?,
        videoLocalUri: String,
        durationMs: Long,
        musicLabel: String,
        effectLabel: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var caption by remember { mutableStateOf("") }
    var musicLabel by remember { mutableStateOf("") }
    var selectedEffect by remember { mutableStateOf("بدون") }
    var pickedThumb by remember { mutableStateOf<Bitmap?>(null) }
    var pickedVideoUri by remember { mutableStateOf("") }
    var pickedDurationMs by remember { mutableLongStateOf(0L) }

    val effectOptions = listOf("بدون", "توهج نيون", "سينمائي", "جليتش RGB", "تأثير 3D")

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        if (mime.startsWith("video/")) {
            val (frame, duration) = extractVideoFrameAndDuration(context, uri)
            pickedThumb = frame
            pickedVideoUri = uri.toString()
            pickedDurationMs = duration
        } else {
            pickedThumb = decodeUriToBitmap(context, uri)
            pickedVideoUri = ""
            pickedDurationMs = 0L
        }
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
                .heightIn(max = 600.dp)
                .testTag("reel_creator_dialog")
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            ) {
                Text("إنشاء ريل جديد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
                            .height(170.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF064E3B), Color(0xFF090D16))))
                    ) {
                        val bmp = pickedThumb
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "معاينة غلاف الريل",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.VideoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                                Spacer(Modifier.height(6.dp))
                                Text("اختر فيديو أو صورة غلاف", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (pickedDurationMs > 0L) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                            ) {
                                Text(
                                    text = formatDurationSec(pickedDurationMs),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        modifier = Modifier.fillMaxWidth().testTag("reel_pick_media_btn")
                    ) {
                        Icon(Icons.Outlined.VideoLibrary, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (pickedThumb == null) "اختيار فيديو أو صورة" else "تغيير الوسائط")
                    }

                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("وصف الريل (#وسوم @إشارات)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("reel_caption_input")
                    )

                    OutlinedTextField(
                        value = musicLabel,
                        onValueChange = { musicLabel = it },
                        label = { Text("الصوت / الموسيقى (اختياري)") },
                        leadingIcon = { Icon(Icons.Outlined.MusicNote, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("المؤثر المرافق:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    ) {
                        effectOptions.forEach { eff ->
                            FilterChip(
                                selected = selectedEffect == eff,
                                onClick = { selectedEffect = eff },
                                label = { Text(eff) }
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "ملاحظة: يتم مزامنة الصورة المصغّرة والبيانات والوسوم سحابياً، بينما يُشغَّل الفيديو المحلي مباشرة على جهازك. بث ملفات MP4 الكاملة بين الأجهزة يتطلب تفعيل Firebase Storage في لوحة Firebase.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                    Button(
                        onClick = {
                            val effectVal = if (selectedEffect == "بدون") "" else selectedEffect
                            onPublish(caption, pickedThumb, pickedVideoUri, pickedDurationMs, musicLabel, effectVal)
                            onDismiss()
                        },
                        enabled = caption.isNotBlank() || pickedThumb != null,
                        modifier = Modifier.testTag("reel_publish_btn")
                    ) { Text("نشر الريل") }
                }
            }
        }
    }
}

@Composable
fun ReelsViewerDialog(
    reels: List<SocialReelDto>,
    initialIndex: Int,
    currentUserId: String?,
    likedReelIds: Set<String>,
    comments: List<SocialCommentDto>,
    canLike: Boolean,
    canComment: Boolean,
    onPageChanged: (SocialReelDto) -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenComments: (String?) -> Unit,
    onAddComment: (reelId: String, text: String, parentCommentId: String) -> Unit,
    onShare: (SocialReelDto) -> Unit,
    onDelete: (String) -> Unit,
    onReport: (SocialReelDto) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (reels.isEmpty()) {
        onDismiss()
        return
    }
    val safeInitial = initialIndex.coerceIn(0, reels.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { reels.size })
    var commentsReel by remember { mutableStateOf<SocialReelDto?>(null) }

    LaunchedEffect(pagerState.currentPage, reels.size) {
        reels.getOrNull(pagerState.currentPage)?.let(onPageChanged)
    }

    Dialog(onDismissRequest = {
        onOpenComments(null)
        onDismiss()
    }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("reels_viewer_dialog")) {
            VerticalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val reel = reels[page]
                val thumbBmp = rememberDecodedBase64Bitmap(reel.thumbnailBase64)
                val isLiked = reel.id in likedReelIds
                val canPlayLocal = reel.authorId == currentUserId && reel.videoLocalUri.isNotBlank() && page == pagerState.currentPage
                var videoFailed by remember(reel.id) { mutableStateOf(false) }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (canPlayLocal && !videoFailed) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setOnErrorListener { _, _, _ ->
                                        videoFailed = true
                                        true
                                    }
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                    runCatching { setVideoURI(Uri.parse(reel.videoLocalUri)) }
                                        .onFailure { videoFailed = true }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (thumbBmp != null) {
                        Image(
                            bitmap = thumbBmp.asImageBitmap(),
                            contentDescription = reel.caption.ifBlank { "ريل" },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(listOf(Color(0xFF064E3B), Color(0xFF090D16))))
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.35f),
                                    0.45f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.82f)
                                )
                            )
                    )

                    // Side action rail
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 10.dp, bottom = 28.dp)
                    ) {
                        if (canLike) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = { onToggleLike(reel.id) }) {
                                    Icon(
                                        imageVector = if (isLiked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = "إعجاب بالريل",
                                        tint = if (isLiked) Color(0xFFF43F5E) else Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text("${reel.likesCount + if (isLiked) 1 else 0}", color = Color.White, fontSize = 11.sp)
                            }
                        }
                        if (canComment) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = {
                                    commentsReel = reel
                                    onOpenComments(reel.id)
                                }) {
                                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = "تعليقات الريل", tint = Color.White, modifier = Modifier.size(26.dp))
                                }
                                Text("${reel.commentsCount}", color = Color.White, fontSize = 11.sp)
                            }
                        }
                        IconButton(onClick = { onShare(reel) }) {
                            Icon(Icons.Outlined.Share, contentDescription = "مشاركة الريل", tint = Color.White, modifier = Modifier.size(25.dp))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.Visibility, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                            Text("${reel.viewsCount}", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                        }
                        if (reel.authorId == currentUserId) {
                            IconButton(onClick = {
                                onDelete(reel.id)
                                if (reels.size <= 1) onDismiss()
                            }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الريل", tint = Color(0xFFFCA5A5))
                            }
                        } else {
                            IconButton(onClick = { onReport(reel) }) {
                                Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ عن الريل", tint = Color.White)
                            }
                        }
                    }

                    // Bottom caption & author info
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(0.78f)
                            .padding(start = 14.dp, bottom = 28.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.clickable {
                                if (reel.authorId.isNotBlank() && reel.authorId != currentUserId) {
                                    onOpenComments(null)
                                    onDismiss()
                                    onOpenAuthor(reel.authorId)
                                }
                            }
                        ) {
                            ProfileAvatarWithFrame(avatarBase64 = reel.authorAvatarBase64, displayName = reel.authorName, size = 38.dp)
                            Text(reel.authorName.ifBlank { "مستخدم" }, color = Color.White, fontWeight = FontWeight.Bold)
                            if (reel.authorVerified) VerifiedBlueBadgeIcon(sizeDp = 15)
                        }
                        if (reel.caption.isNotBlank()) {
                            AnnotatedSocialText(
                                text = reel.caption,
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color.White)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (reel.musicLabel.isNotBlank()) {
                                Surface(color = Color.Black.copy(alpha = 0.55f), shape = RoundedCornerShape(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(reel.musicLabel, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (reel.effectLabel.isNotBlank()) {
                                Surface(color = Color.Black.copy(alpha = 0.55f), shape = RoundedCornerShape(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, tint = ShamBlue, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(reel.effectLabel, color = Color.White, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                        if (!canPlayLocal && reel.durationMs > 0L) {
                            Text(
                                text = "معاينة الريل (${formatDurationSec(reel.durationMs)}) — البث الكامل يتطلب Firebase Storage",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = {
                    onOpenComments(null)
                    onDismiss()
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "إغلاق الريلز", tint = Color.White)
            }
        }
    }

    commentsReel?.let { active ->
        NestedCommentsDialog(
            title = "تعليقات الريل",
            comments = comments,
            onSend = { txt, parentId -> onAddComment(active.id, txt, parentId) },
            onDismiss = {
                commentsReel = null
                onOpenComments(null)
            }
        )
    }
}

@Composable
fun NestedCommentsDialog(
    title: String,
    comments: List<SocialCommentDto>,
    onSend: (text: String, parentCommentId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<SocialCommentDto?>(null) }

    val topLevel = remember(comments) { comments.filter { it.parentCommentId.isBlank() } }
    val repliesByParent = remember(comments) {
        comments.filter { it.parentCommentId.isNotBlank() }.groupBy { it.parentCommentId }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())
            ) {
                if (comments.isEmpty()) {
                    Text("لا توجد تعليقات بعد.", style = MaterialTheme.typography.bodySmall)
                } else {
                    topLevel.take(30).forEach { c ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(c.authorName.ifBlank { "مستخدم" }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                if (c.authorVerified) VerifiedBlueBadgeIcon(sizeDp = 13)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { replyTarget = c }) {
                                    Icon(Icons.AutoMirrored.Outlined.Reply, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("رد", fontSize = 11.sp)
                                }
                            }
                            Text(c.text, style = MaterialTheme.typography.bodySmall)
                            repliesByParent[c.id].orEmpty().forEach { r ->
                                Column(
                                    modifier = Modifier
                                        .padding(start = 18.dp, top = 4.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(r.authorName.ifBlank { "مستخدم" }, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        if (r.authorVerified) VerifiedBlueBadgeIcon(sizeDp = 12)
                                    }
                                    Text(r.text, style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
                replyTarget?.let { target ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("الرد على ${target.authorName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { replyTarget = null }) { Text("إلغاء", fontSize = 11.sp) }
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(if (replyTarget == null) "اكتب تعليقاً…" else "اكتب رداً…") },
                    modifier = Modifier.fillMaxWidth().testTag("nested_comment_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = draft.trim()
                    if (trimmed.isNotEmpty()) {
                        onSend(trimmed, replyTarget?.id.orEmpty())
                        draft = ""
                        replyTarget = null
                    }
                }
            ) { Text("إرسال") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

fun formatDurationSec(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return if (mins > 0L) "$mins:${secs.toString().padStart(2, '0')}" else "${secs}ث"
}
