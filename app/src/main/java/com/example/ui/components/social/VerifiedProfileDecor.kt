package com.example.ui.components.social

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import com.example.data.remote.PlatformSettingsDto
import com.example.data.remote.VerifiedPerkKey
import com.example.data.remote.VerifiedProfileConfigDto
import com.example.data.remote.canUseVerifiedPerk
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun rememberDecodedBase64Bitmap(base64: String?): Bitmap? = remember(base64) {
    if (base64.isNullOrBlank()) return@remember null
    runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

fun decodeUriToBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
            decoder.isMutableRequired = true
        }
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
}.getOrNull()

@Composable
fun VerifiedProfileBackdrop(
    isVerified: Boolean,
    settings: PlatformSettingsDto,
    config: VerifiedProfileConfigDto,
    modifier: Modifier = Modifier
) {
    if (!canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_BACKGROUND)) return
    val isAnimated = config.backgroundPreset == "aurora_motion" || config.backgroundPreset == "neon_pulse_motion"
    val phase = if (isAnimated) {
        val inf = rememberInfiniteTransition(label = "vp_bg")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
            label = "vp_bg_p"
        )
        v
    } else 0f

    Canvas(modifier = modifier.fillMaxSize()) {
        when (config.backgroundPreset) {
            "damascus_gold" -> drawRect(Brush.verticalGradient(listOf(Color(0xFF2B1D06), Color(0xFF140E04), Color(0xFF0A0B0E))))
            "midnight_blue" -> drawRect(Brush.verticalGradient(listOf(Color(0xFF091B3A), Color(0xFF061022), Color(0xFF070A10))))
            "obsidian" -> drawRect(Brush.verticalGradient(listOf(Color(0xFF14171F), Color(0xFF090B0F))))
            "aurora_motion" -> {
                drawRect(Color(0xFF050E12))
                val a = phase * 2f * PI.toFloat()
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF10B981).copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * (0.25f + 0.5f * (0.5f + 0.5f * cos(a))), size.height * 0.22f),
                        radius = size.maxDimension * 0.65f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF38BDF8).copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * (0.75f - 0.5f * (0.5f + 0.5f * sin(a))), size.height * 0.45f),
                        radius = size.maxDimension * 0.6f
                    )
                )
            }
            "neon_pulse_motion" -> {
                drawRect(Color(0xFF0C0714))
                val pulse = 0.16f + 0.14f * sin(phase * 2f * PI.toFloat())
                drawRect(
                    Brush.linearGradient(
                        listOf(Color(0xFFEC4899).copy(alpha = pulse), Color(0xFF06B6D4).copy(alpha = pulse * 0.8f), Color.Transparent)
                    )
                )
            }
            else -> drawRect(Brush.verticalGradient(listOf(Color(0xFF052E24), Color(0xFF071614), Color(0xFF070B0D))))
        }
    }
}

@Composable
fun VerifiedProfileCoverBanner(
    isVerified: Boolean,
    settings: PlatformSettingsDto,
    config: VerifiedProfileConfigDto,
    height: Dp = 112.dp,
    modifier: Modifier = Modifier
) {
    if (!canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_COVER)) return
    val isMotion = config.coverPreset == "emerald_wave" || config.coverPreset == "cyber_grid_motion"
    val phase = if (isMotion) {
        val inf = rememberInfiniteTransition(label = "vp_cov")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
            label = "vp_cov_p"
        )
        v
    } else 0f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
    ) {
        when (config.coverPreset) {
            "gold_horizon" -> {
                drawRect(Brush.linearGradient(listOf(Color(0xFF451A03), Color(0xFFD97706), Color(0xFF1C1917))))
                drawCircle(Color(0xFFFDE68A).copy(alpha = 0.35f), size.minDimension * 0.45f, Offset(size.width * 0.78f, size.height * 0.38f))
            }
            "emerald_wave" -> {
                drawRect(Brush.linearGradient(listOf(Color(0xFF022C22), Color(0xFF047857), Color(0xFF0F172A))))
                val path = Path().apply {
                    moveTo(0f, size.height)
                    var x = 0f
                    while (x <= size.width) {
                        val y = size.height * 0.58f + sin(x * 0.025f + phase * 2f * PI.toFloat()) * 14f
                        lineTo(x, y)
                        x += 12f
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(path, Color(0xFF34D399).copy(alpha = 0.38f))
            }
            "cyber_grid_motion" -> {
                drawRect(Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF042F2E))))
                val shift = (phase * 28f)
                var x = -28f + shift
                while (x < size.width + 28f) {
                    drawLine(Color(0xFF38BDF8).copy(alpha = 0.25f), Offset(x, 0f), Offset(x, size.height), 1.4f)
                    x += 28f
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(Color(0xFF10B981).copy(alpha = 0.2f), Offset(0f, y), Offset(size.width, y), 1.2f)
                    y += 22f
                }
            }
            else -> {
                drawRect(Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF0EA5E9), Color(0xFF0F172A))))
                drawCircle(Color.White.copy(alpha = 0.14f), size.minDimension * 0.5f, Offset(size.width * 0.2f, size.height * 0.25f))
            }
        }
    }
}

@Composable
fun ProfileAvatarWithFrame(
    avatarBase64: String?,
    displayName: String,
    size: Dp = 84.dp,
    hasActiveStory: Boolean = false,
    isVerified: Boolean = false,
    settings: PlatformSettingsDto = PlatformSettingsDto(),
    config: VerifiedProfileConfigDto = VerifiedProfileConfigDto(),
    modifier: Modifier = Modifier
) {
    val bmp = rememberDecodedBase64Bitmap(avatarBase64)
    val frameKey = if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_AVATAR_FRAME)) config.avatarFrame else "none"
    val ringBrush = when {
        hasActiveStory -> Brush.sweepGradient(listOf(Color(0xFF10B981), Color(0xFF38BDF8), Color(0xFFEC4899), Color(0xFFF59E0B), Color(0xFF10B981)))
        frameKey == "gold" -> Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFD97706), Color(0xFFFEF08A)))
        frameKey == "emerald" -> Brush.linearGradient(listOf(Color(0xFF34D399), Color(0xFF059669), Color(0xFF6EE7B7)))
        frameKey == "blue" -> Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF93C5FD)))
        frameKey == "aurora" -> Brush.sweepGradient(listOf(Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFF34D399)))
        else -> null
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(if (ringBrush != null) Modifier.background(ringBrush).padding(3.dp) else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape).padding(2.dp))
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "صورة $displayName",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = "صورة $displayName",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }
    }
}

@Composable
fun StyledVerifiedDisplayName(
    name: String,
    isVerified: Boolean,
    settings: PlatformSettingsDto,
    config: VerifiedProfileConfigDto,
    baseStyle: TextStyle = MaterialTheme.typography.titleMedium,
    modifier: Modifier = Modifier
) {
    val color = if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_NAME_COLOR)) {
        when (config.nameColorKey) {
            "emerald" -> Color(0xFF34D399)
            "blue" -> Color(0xFF38BDF8)
            "gold" -> Color(0xFFFBBF24)
            "rose" -> Color(0xFFF472B6)
            else -> MaterialTheme.colorScheme.onSurface
        }
    } else MaterialTheme.colorScheme.onSurface

    val effect = if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_NAME_EFFECT)) config.nameEffectKey else "none"
    val shadow = if (effect == "glow" || effect == "gradient") {
        Shadow(color = color.copy(alpha = 0.65f), offset = Offset(0f, 0f), blurRadius = 10f)
    } else null

    val brush = if (effect == "gradient") {
        Brush.horizontalGradient(listOf(color, Color(0xFF38BDF8), Color(0xFFFDE047)))
    } else null

    val resolvedStyle = if (brush != null) {
        baseStyle.copy(fontWeight = FontWeight.Bold, brush = brush, shadow = shadow)
    } else {
        baseStyle.copy(fontWeight = FontWeight.Bold, color = color, shadow = shadow)
    }

    Text(
        text = name,
        style = resolvedStyle,
        modifier = modifier
    )
}

@Composable
fun VerifiedCustomStatusPill(
    isVerified: Boolean,
    settings: PlatformSettingsDto,
    config: VerifiedProfileConfigDto,
    modifier: Modifier = Modifier
) {
    if (!canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.EXTRA_CUSTOM_STATUS)) return
    if (config.customStatus.isBlank()) return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
    ) {
        Text(
            text = "✦ ${config.customStatus}",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Suppress("DEPRECATION")
@Composable
fun AnnotatedSocialText(
    text: String,
    style: TextStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
    onHashtagClick: (String) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val mentionColor = Color(0xFF38BDF8)
    val annotated = remember(text, accent, mentionColor) {
        val regex = Regex("(#([\\p{L}\\p{N}_]{1,40})|@([\\p{L}\\p{N}._]{2,30}))")
        buildAnnotatedString {
            var last = 0
            regex.findAll(text).forEach { m ->
                if (m.range.first > last) append(text.substring(last, m.range.first))
                val token = m.value
                if (token.startsWith("#")) {
                    pushStringAnnotation(tag = "HASHTAG", annotation = token.removePrefix("#"))
                    withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(token) }
                    pop()
                } else {
                    pushStringAnnotation(tag = "MENTION", annotation = token.removePrefix("@"))
                    withStyle(SpanStyle(color = mentionColor, fontWeight = FontWeight.SemiBold)) { append(token) }
                    pop()
                }
                last = m.range.last + 1
            }
            if (last < text.length) append(text.substring(last))
        }
    }
    ClickableText(
        text = annotated,
        style = style,
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "HASHTAG", start = offset, end = offset).firstOrNull()?.let {
                onHashtagClick(it.item); return@ClickableText
            }
            annotated.getStringAnnotations(tag = "MENTION", start = offset, end = offset).firstOrNull()?.let {
                onMentionClick(it.item)
            }
        }
    )
}
