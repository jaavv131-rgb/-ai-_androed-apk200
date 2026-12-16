package com.example.ui.components.studio

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.video.EffectCategory
import com.example.video.EffectPreset
import com.example.video.VideoTransitionType
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private object ThumbnailBitmapCache {
    private val cache = LruCache<String, ImageBitmap>(48)

    fun load(path: String): ImageBitmap? {
        if (path.isBlank()) return null
        cache.get(path)?.let { return it }
        return runCatching {
            val file = File(path)
            if (!file.exists() || !file.isFile) return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            val maxSide = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = (maxSide / 128).coerceAtLeast(1)
            }
            BitmapFactory.decodeFile(path, decodeOpts)?.asImageBitmap()?.also {
                cache.put(path, it)
            }
        }.getOrNull()
    }
}

/**
 * Live-animated square effect preview tile driven by a single shared [phase] in 0f..1f.
 * Matches every built-in renderer family plus real cached bitmaps for imported image overlays.
 */
@Composable
fun EffectAnimatedThumbnail(
    preset: EffectPreset,
    phase: Float,
    modifier: Modifier = Modifier
) {
    val tint = Color(preset.defaultTweaks.tintColorHex)
    val speed = preset.defaultTweaks.speed.coerceIn(0.4f, 2.2f)
    val p = (phase * speed) % 1f
    val customBitmap = remember(preset.customAssetPath) {
        if (preset.rendererKey == "custom_image_overlay" && preset.customAssetPath.isNotBlank()) {
            ThumbnailBitmapCache.load(preset.customAssetPath)
        } else {
            null
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(StudioThemeTokens.TileBg)
            .clipToBounds()
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle shimmer sweep to indicate live overlay
            Canvas(Modifier.fillMaxSize()) {
                val x = (p * 1.8f - 0.4f) * size.width
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.24f), Color.Transparent),
                        start = Offset(x - size.width * 0.2f, 0f),
                        end = Offset(x + size.width * 0.2f, size.height)
                    )
                )
            }
            return@Box
        }

        val rk = preset.rendererKey.lowercase()
        val seed = remember(preset.id) { abs(preset.id.hashCode()) }

        Canvas(Modifier.fillMaxSize()) {
            drawBaseSampleScene(tint, preset.category, seed)
            when {
                rk.startsWith("lut_") || preset.category == EffectCategory.FILTER_LUT -> {
                    drawLutSplitPreview(tint, p, seed)
                }
                rk.contains("spark") || rk.contains("confetti") -> {
                    drawSparksPreview(tint, p, seed, confetti = rk.contains("confetti"))
                }
                rk.contains("snow") || rk.contains("star") -> {
                    drawSnowOrStarsPreview(tint, p, seed, stars = rk.contains("star"))
                }
                rk.contains("rain") -> drawRainPreview(tint, p, seed)
                rk.contains("bokeh") || preset.category == EffectCategory.PARTICLES -> {
                    drawBokehPreview(tint, p, seed)
                }
                rk.contains("glitch") || rk.contains("rgb") || preset.category == EffectCategory.GLITCH_DIGITAL -> {
                    drawGlitchPreview(tint, p, seed)
                }
                rk.contains("vhs") || rk.contains("retro") -> drawVhsPreview(tint, p)
                rk.contains("laser") || rk.contains("scan") -> drawScanLaserPreview(tint, p)
                rk.contains("lightning") -> drawLightningPreview(p)
                rk.contains("fire") || rk.contains("ember") -> drawFireEmbersPreview(p, seed)
                rk.contains("smoke") || rk.contains("mist") || preset.category == EffectCategory.FIRE_SMOKE_LIGHTNING -> {
                    drawSmokePreview(tint, p, seed)
                }
                rk.contains("leak") || rk.contains("flare") || rk.contains("god_ray") || rk.contains("prism") || preset.category == EffectCategory.LIGHT_LEAK -> {
                    drawLightLeakPreview(tint, p, seed)
                }
                rk.contains("frame") || rk.contains("rec") || preset.category == EffectCategory.FRAME_OVERLAY -> {
                    drawFrameOverlayPreview(tint, p, isRec = rk.contains("rec"))
                }
                preset.category == EffectCategory.PHOTO_FX -> drawPhotoAuraPreview(tint, p)
                preset.category == EffectCategory.AUDIO_SFX || preset.category == EffectCategory.AUDIO_VOICE_FX -> {
                    drawAudioWaveformPreview(tint, p, seed)
                }
                preset.category == EffectCategory.TEXT_ANIM || preset.category == EffectCategory.ARABIC_LETTERS -> {
                    drawTextBackdropGlow(tint, p)
                }
                preset.category == EffectCategory.THREE_D || preset.category == EffectCategory.CAMERA_ZOOM || preset.category == EffectCategory.MOTION_SHAKE -> {
                    drawMotionCameraPreview(tint, p, isShake = preset.category == EffectCategory.MOTION_SHAKE, is3d = preset.category == EffectCategory.THREE_D)
                }
                preset.category == EffectCategory.TRANSITION -> {
                    val mapped = VideoTransitionType.entries[(seed % (VideoTransitionType.entries.size - 1)) + 1]
                    drawTransitionFrame(mapped, p)
                }
                preset.category == EffectCategory.CINEMATIC -> drawCinematicPreview(tint, p)
                preset.category == EffectCategory.ANIME_GAMING -> drawAnimeGamingPreview(tint, p)
                preset.category == EffectCategory.ADS_PROMO -> drawPromoBurstPreview(tint, p)
                else -> drawGenericVisualFxPreview(tint, p, seed)
            }
        }

        if (preset.category == EffectCategory.TEXT_ANIM || preset.category == EffectCategory.ARABIC_LETTERS) {
            val glyph = if (preset.category == EffectCategory.ARABIC_LETTERS) "ش" else "Aa"
            val pulse = 0.72f + 0.28f * sin(p * 2f * PI.toFloat())
            Text(
                text = glyph,
                color = lerp(Color.White, tint, 0.35f),
                fontSize = if (preset.category == EffectCategory.ARABIC_LETTERS) 22.sp else 18.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.alpha(pulse)
            )
        }
    }
}

private fun DrawScope.drawBaseSampleScene(tint: Color, category: EffectCategory, seed: Int) {
    val top = lerp(Color(0xFF0D1B2A), tint, if (category == EffectCategory.FILTER_LUT) 0.12f else 0.28f)
    val mid = lerp(Color(0xFF1B263B), Color(0xFF0F2E2A), ((seed % 5) / 4f))
    val bot = Color(0xFF060A12)
    drawRect(Brush.verticalGradient(listOf(top, mid, bot)))

    // Stylized silhouette subject (portrait/landscape hint like CapCut thumbnails)
    val cx = size.width * 0.5f
    val horizonY = size.height * 0.68f
    drawCircle(
        color = Color.White.copy(alpha = 0.08f),
        radius = size.minDimension * 0.14f,
        center = Offset(size.width * 0.72f, size.height * 0.28f)
    )
    if (category == EffectCategory.PHOTO_FX || seed % 3 == 0) {
        // Soft portrait bust silhouette
        drawCircle(
            color = Color(0xFF283A52).copy(alpha = 0.9f),
            radius = size.minDimension * 0.15f,
            center = Offset(cx, size.height * 0.42f)
        )
        drawOval(
            color = Color(0xFF1E2D42).copy(alpha = 0.95f),
            topLeft = Offset(cx - size.width * 0.28f, size.height * 0.58f),
            size = Size(size.width * 0.56f, size.height * 0.55f)
        )
    } else {
        // Stylized mountain horizon
        val mountain = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, horizonY)
            lineTo(size.width * 0.32f, size.height * 0.46f)
            lineTo(size.width * 0.58f, size.height * 0.62f)
            lineTo(size.width * 0.82f, size.height * 0.42f)
            lineTo(size.width, horizonY)
            lineTo(size.width, size.height)
            close()
        }
        drawPath(mountain, Color(0xFF172536).copy(alpha = 0.92f))
    }
}

private fun DrawScope.drawLutSplitPreview(tint: Color, p: Float, seed: Int) {
    val splitX = size.width * (0.25f + 0.5f * (0.5f - 0.5f * cos(p * 2f * PI.toFloat())))
    val secondary = if (seed % 2 == 0) Color(0xFF3B82F6) else Color(0xFFF59E0B)
    clipRect(left = splitX) {
        drawRect(
            brush = Brush.linearGradient(
                listOf(tint.copy(alpha = 0.58f), secondary.copy(alpha = 0.46f))
            ),
            blendMode = BlendMode.Overlay
        )
        drawRect(tint.copy(alpha = 0.24f))
    }
    drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = Offset(splitX, 0f),
        end = Offset(splitX, size.height),
        strokeWidth = 1.6f
    )
}

private fun DrawScope.drawSparksPreview(tint: Color, p: Float, seed: Int, confetti: Boolean) {
    val palette = listOf(Color(0xFFFFD54F), tint, Color(0xFF00E5FF), Color(0xFFFF5252), Color(0xFFEC4899))
    for (i in 0 until 14) {
        val h = (seed * 31 + i * 97) and 0xFFFF
        val baseX = (h % 100) / 100f
        val baseY = ((h / 100) % 100) / 100f
        val life = (p + i * 0.13f) % 1f
        val x = ((baseX + sin((life * 6.28f) + i) * 0.1f + 1f) % 1f) * size.width
        val y = (if (confetti) ((baseY + life) % 1f) else ((baseY - life * 0.75f + 1f) % 1f)) * size.height
        val alpha = sin(life * PI.toFloat()).coerceIn(0f, 1f)
        val c = if (confetti) palette[i % palette.size] else lerp(Color(0xFFFFF176), tint, (i % 3) / 2f)
        if (confetti) {
            drawRect(c.copy(alpha = alpha), Offset(x, y), Size(4.5f, 3f))
        } else {
            drawCircle(c.copy(alpha = alpha * 0.4f), radius = 4.5f, center = Offset(x, y))
            drawCircle(Color.White.copy(alpha = alpha), radius = 1.7f, center = Offset(x, y))
        }
    }
}

private fun DrawScope.drawSnowOrStarsPreview(tint: Color, p: Float, seed: Int, stars: Boolean) {
    for (i in 0 until 16) {
        val h = (seed * 17 + i * 73) and 0xFFFF
        val bx = (h % 100) / 100f
        val by = ((h / 100) % 100) / 100f
        val x = if (stars) bx * size.width else ((bx + sin(p * 6.28f + i) * 0.06f + 1f) % 1f) * size.width
        val y = if (stars) by * size.height else ((by + p + i * 0.09f) % 1f) * size.height
        val twinkle = if (stars) (0.3f + 0.7f * abs(sin(p * 6.28f + i * 0.8f))) else 0.85f
        val r = if (stars) (1.2f + (i % 3) * 0.7f) else (1.5f + (i % 3) * 1.1f)
        drawCircle(lerp(Color.White, tint, 0.25f).copy(alpha = twinkle), radius = r, center = Offset(x, y))
    }
}

private fun DrawScope.drawRainPreview(tint: Color, p: Float, seed: Int) {
    val c = lerp(Color(0xFF93C5FD), tint, 0.3f)
    for (i in 0 until 12) {
        val bx = ((seed + i * 29) % 100) / 100f
        val by = ((p * 1.4f + i * 0.17f) % 1f)
        val x = bx * size.width
        val y = by * size.height
        drawLine(c.copy(alpha = 0.75f), Offset(x, y), Offset(x - 4f, y + 12f), strokeWidth = 1.4f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawBokehPreview(tint: Color, p: Float, seed: Int) {
    for (i in 0 until 7) {
        val angle = p * 2f * PI.toFloat() + i * 0.9f
        val cx = size.width * (0.18f + ((seed + i * 37) % 64) / 100f) + cos(angle) * 5f
        val cy = size.height * (0.18f + ((seed + i * 53) % 64) / 100f) + sin(angle) * 4f
        val r = size.minDimension * (0.09f + (i % 3) * 0.045f)
        val c = if (i % 2 == 0) tint else Color(0xFF60A5FA)
        drawCircle(c.copy(alpha = 0.28f), radius = r, center = Offset(cx, cy))
        drawCircle(c.copy(alpha = 0.55f), radius = r, center = Offset(cx, cy), style = Stroke(1.2f))
    }
}

private fun DrawScope.drawGlitchPreview(tint: Color, p: Float, seed: Int) {
    val shift = sin(p * 12f * PI.toFloat()) * size.width * 0.08f
    for (i in 0 until 5) {
        val y = size.height * (((i * 0.19f + p * 0.6f + (seed % 7) * 0.05f) % 0.9f) + 0.05f)
        val h = size.height * (0.04f + (i % 3) * 0.03f)
        drawRect(Color(0xFFFF1744).copy(alpha = 0.55f), Offset(shift, y), Size(size.width, h), blendMode = BlendMode.Screen)
        drawRect(Color(0xFF00E5FF).copy(alpha = 0.55f), Offset(-shift, y + 1.5f), Size(size.width, h), blendMode = BlendMode.Screen)
    }
    drawRect(tint.copy(alpha = 0.16f))
}

private fun DrawScope.drawVhsPreview(tint: Color, p: Float) {
    var y = 0f
    while (y < size.height) {
        drawLine(Color.Black.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += 4f
    }
    val bandY = (p * size.height) % size.height
    drawRect(Color.White.copy(alpha = 0.22f), Offset(0f, bandY), Size(size.width, 5f))
    drawRect(tint.copy(alpha = 0.15f))
}

private fun DrawScope.drawScanLaserPreview(tint: Color, p: Float) {
    val y = size.height * (0.12f + 0.76f * abs(sin(p * PI.toFloat())))
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.Transparent, tint.copy(alpha = 0.45f), Color.Transparent),
            startY = y - 14f,
            endY = y + 14f
        ),
        topLeft = Offset(0f, y - 14f),
        size = Size(size.width, 28f)
    )
    drawLine(Color.White, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
}

private fun DrawScope.drawLightningPreview(p: Float) {
    val flash = if ((p > 0.18f && p < 0.34f) || (p > 0.68f && p < 0.78f)) 0.95f else 0.35f
    drawRect(Color(0xFF38BDF8).copy(alpha = flash * 0.22f))
    val bolt = Path().apply {
        moveTo(size.width * 0.58f, size.height * 0.08f)
        lineTo(size.width * 0.38f, size.height * 0.48f)
        lineTo(size.width * 0.54f, size.height * 0.50f)
        lineTo(size.width * 0.40f, size.height * 0.92f)
    }
    drawPath(bolt, Color(0xFF38BDF8).copy(alpha = flash * 0.6f), style = Stroke(5.5f, cap = StrokeCap.Round))
    drawPath(bolt, Color.White.copy(alpha = flash), style = Stroke(2.2f, cap = StrokeCap.Round))
}

private fun DrawScope.drawFireEmbersPreview(p: Float, seed: Int) {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.Transparent, Color(0xFFFF6D00).copy(alpha = 0.38f), Color(0xFFFF1744).copy(alpha = 0.72f))
        )
    )
    for (i in 0 until 10) {
        val life = (p + i * 0.11f) % 1f
        val x = (((seed + i * 31) % 86 + 7) / 100f) * size.width + sin(life * 9f + i) * 3f
        val y = size.height * (1f - life * 0.85f)
        val a = (1f - life).coerceIn(0f, 1f)
        drawCircle(Color(0xFFFFAB00).copy(alpha = a), radius = 2.6f, center = Offset(x, y))
    }
}

private fun DrawScope.drawSmokePreview(tint: Color, p: Float, seed: Int) {
    for (i in 0 until 5) {
        val life = (p + i * 0.2f) % 1f
        val cx = size.width * (0.2f + ((seed + i * 23) % 60) / 100f) + sin(life * 4f + i) * 6f
        val cy = size.height * (0.9f - life * 0.7f)
        val r = size.minDimension * (0.18f + life * 0.22f)
        val a = sin(life * PI.toFloat()) * 0.32f
        drawCircle(lerp(Color.White, tint, 0.35f).copy(alpha = a), radius = r, center = Offset(cx, cy))
    }
}

private fun DrawScope.drawLightLeakPreview(tint: Color, p: Float, seed: Int) {
    val cx = size.width * (0.2f + 0.6f * (0.5f + 0.5f * cos(p * 2f * PI.toFloat() + seed)))
    val cy = size.height * (0.25f + 0.5f * (0.5f + 0.5f * sin(p * 2f * PI.toFloat())))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.75f), tint.copy(alpha = 0.55f), Color.Transparent),
            center = Offset(cx, cy),
            radius = size.maxDimension * 0.68f
        ),
        center = Offset(cx, cy),
        radius = size.maxDimension * 0.68f,
        blendMode = BlendMode.Screen
    )
}

private fun DrawScope.drawFrameOverlayPreview(tint: Color, p: Float, isRec: Boolean) {
    val pad = 8f
    val alpha = 0.65f + 0.35f * sin(p * 2f * PI.toFloat())
    drawRoundRect(
        color = tint.copy(alpha = alpha),
        topLeft = Offset(pad, pad),
        size = Size(size.width - pad * 2, size.height - pad * 2),
        cornerRadius = CornerRadius(6f, 6f),
        style = Stroke(2.2f)
    )
    if (isRec) {
        drawCircle(
            color = Color(0xFFFF1744).copy(alpha = if (p < 0.5f) 1f else 0.2f),
            radius = 4f,
            center = Offset(pad + 8f, pad + 8f)
        )
    }
}

private fun DrawScope.drawPhotoAuraPreview(tint: Color, p: Float) {
    val center = Offset(size.width * 0.5f, size.height * 0.45f)
    for (i in 0 until 2) {
        val ring = (p + i * 0.5f) % 1f
        drawCircle(
            color = tint.copy(alpha = (1f - ring) * 0.75f),
            radius = size.minDimension * (0.14f + ring * 0.32f),
            center = center,
            style = Stroke(2f)
        )
    }
}

private fun DrawScope.drawAudioWaveformPreview(tint: Color, p: Float, seed: Int) {
    val bars = 9
    val gap = size.width / (bars + 2)
    for (i in 0 until bars) {
        val hFrac = 0.18f + 0.58f * abs(sin(p * 4f * PI.toFloat() + i * 0.65f + (seed % 5)))
        val bh = size.height * hFrac
        val x = gap * (i + 1.5f)
        drawLine(
            color = if (i % 2 == 0) tint else Color(0xFF00E5FF),
            start = Offset(x, size.height * 0.5f - bh * 0.5f),
            end = Offset(x, size.height * 0.5f + bh * 0.5f),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawTextBackdropGlow(tint: Color, p: Float) {
    val r = size.maxDimension * (0.4f + 0.18f * sin(p * 2f * PI.toFloat()))
    drawCircle(
        brush = Brush.radialGradient(listOf(tint.copy(alpha = 0.5f), Color.Transparent)),
        radius = r
    )
}

private fun DrawScope.drawMotionCameraPreview(tint: Color, p: Float, isShake: Boolean, is3d: Boolean) {
    val s = if (isShake) 1f else (0.72f + 0.22f * sin(p * 2f * PI.toFloat()))
    val dx = if (isShake) sin(p * 16f * PI.toFloat()) * 4f else 0f
    val deg = if (is3d) sin(p * 2f * PI.toFloat()) * 14f else 0f
    translate(dx, 0f) {
        rotate(deg) {
            scale(s) {
                drawRoundRect(
                    color = tint.copy(alpha = 0.85f),
                    topLeft = Offset(size.width * 0.2f, size.height * 0.24f),
                    size = Size(size.width * 0.6f, size.height * 0.52f),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(2.2f)
                )
            }
        }
    }
}

private fun DrawScope.drawCinematicPreview(tint: Color, p: Float) {
    val barH = size.height * 0.15f
    drawRect(Color.Black, Offset.Zero, Size(size.width, barH))
    drawRect(Color.Black, Offset(0f, size.height - barH), Size(size.width, barH))
    val x = size.width * p
    drawLine(
        brush = Brush.horizontalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.7f), Color.Transparent)),
        start = Offset(x - size.width * 0.4f, size.height * 0.5f),
        end = Offset(x + size.width * 0.4f, size.height * 0.5f),
        strokeWidth = 3f
    )
}

private fun DrawScope.drawAnimeGamingPreview(tint: Color, p: Float) {
    val c = Offset(size.width * 0.5f, size.height * 0.5f)
    for (i in 0 until 8) {
        val a = (i * 45f + p * 90f) * (PI / 180.0)
        val r0 = size.minDimension * 0.28f
        val r1 = size.maxDimension * 0.68f
        drawLine(
            color = if (i % 2 == 0) tint.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.5f),
            start = Offset(c.x + cos(a).toFloat() * r0, c.y + sin(a).toFloat() * r0),
            end = Offset(c.x + cos(a).toFloat() * r1, c.y + sin(a).toFloat() * r1),
            strokeWidth = 2f
        )
    }
}

private fun DrawScope.drawPromoBurstPreview(tint: Color, p: Float) {
    val x = (p * 1.8f - 0.4f) * size.width
    drawRect(
        brush = Brush.linearGradient(
            listOf(Color.Transparent, tint.copy(alpha = 0.65f), Color.White.copy(alpha = 0.7f), Color.Transparent),
            start = Offset(x - 16f, 0f),
            end = Offset(x + 16f, size.height)
        )
    )
}

private fun DrawScope.drawGenericVisualFxPreview(tint: Color, p: Float, seed: Int) {
    val angle = p * 360f + (seed % 180)
    rotate(angle) {
        drawArc(
            brush = Brush.sweepGradient(listOf(Color.Transparent, tint, Color(0xFF00E5FF), Color.Transparent)),
            startAngle = 0f,
            sweepAngle = 220f,
            useCenter = false,
            topLeft = Offset(size.width * 0.16f, size.height * 0.16f),
            size = Size(size.width * 0.68f, size.height * 0.68f),
            style = Stroke(3f, cap = StrokeCap.Round)
        )
    }
}

/**
 * Animated A/B clip transition preview thumbnail for CapCut-style transition selector.
 */
@Composable
fun TransitionAnimatedThumbnail(
    transition: VideoTransitionType,
    phase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.clipToBounds()) {
        drawTransitionFrame(transition, phase)
    }
}

private fun DrawScope.drawSceneA(alpha: Float = 1f) {
    drawRect(
        brush = Brush.linearGradient(
            listOf(Color(0xFF064E3B).copy(alpha = alpha), Color(0xFF00E676).copy(alpha = alpha * 0.85f))
        )
    )
    drawCircle(Color.White.copy(alpha = alpha * 0.22f), size.minDimension * 0.18f, Offset(size.width * 0.34f, size.height * 0.42f))
}

private fun DrawScope.drawSceneB(alpha: Float = 1f) {
    drawRect(
        brush = Brush.linearGradient(
            listOf(Color(0xFF1E3A8A).copy(alpha = alpha), Color(0xFF38BDF8).copy(alpha = alpha * 0.9f))
        )
    )
    val p = Path().apply {
        moveTo(size.width * 0.55f, size.height * 0.26f)
        lineTo(size.width * 0.82f, size.height * 0.74f)
        lineTo(size.width * 0.28f, size.height * 0.74f)
        close()
    }
    drawPath(p, Color.White.copy(alpha = alpha * 0.28f))
}

private fun DrawScope.drawTransitionFrame(transition: VideoTransitionType, phase: Float) {
    // Pause briefly at start & end like CapCut transition loops
    val t = ((phase - 0.15f) / 0.7f).coerceIn(0f, 1f)
    when (transition) {
        VideoTransitionType.NONE -> {
            if (phase < 0.5f) drawSceneA() else drawSceneB()
            drawLine(Color.White.copy(alpha = 0.65f), Offset(size.width * 0.5f, 4f), Offset(size.width * 0.5f, size.height - 4f), 1.5f)
        }
        VideoTransitionType.CROSSFADE -> {
            drawSceneA(1f)
            drawSceneB(t)
        }
        VideoTransitionType.SLIDE_LEFT -> {
            translate(left = -size.width * t) { drawSceneA() }
            translate(left = size.width * (1f - t)) { drawSceneB() }
        }
        VideoTransitionType.SLIDE_RIGHT -> {
            translate(left = size.width * t) { drawSceneA() }
            translate(left = -size.width * (1f - t)) { drawSceneB() }
        }
        VideoTransitionType.ZOOM_IN -> {
            scale(1f + t * 0.6f) { drawSceneA(1f - t) }
            scale(0.55f + t * 0.45f) { drawSceneB(t) }
        }
        VideoTransitionType.ZOOM_OUT -> {
            scale(1f - t * 0.4f) { drawSceneA(1f - t) }
            scale(1.55f - t * 0.55f) { drawSceneB(t) }
        }
        VideoTransitionType.FLASH_WHITE -> {
            if (t < 0.5f) drawSceneA() else drawSceneB()
            val flash = sin(t * PI.toFloat()).coerceIn(0f, 1f)
            drawRect(Color.White.copy(alpha = flash * 0.92f))
        }
        VideoTransitionType.WIPE_RIGHT -> {
            drawSceneA()
            clipRect(right = size.width * t) { drawSceneB() }
            drawLine(Color.White.copy(alpha = 0.8f), Offset(size.width * t, 0f), Offset(size.width * t, size.height), 1.6f)
        }
        VideoTransitionType.GLITCH_CUT -> {
            if (t < 0.5f) drawSceneA() else drawSceneB()
            val g = sin(t * PI.toFloat())
            if (g > 0.1f) drawGlitchPreview(Color(0xFF00E5FF), phase, 7)
        }
        VideoTransitionType.SPIN_360 -> {
            rotate(t * 180f) {
                if (t < 0.5f) drawSceneA() else drawSceneB()
            }
        }
        VideoTransitionType.BLUR_DISSOLVE -> {
            drawSceneA(1f)
            drawSceneB(t)
            val haze = sin(t * PI.toFloat()) * 0.32f
            drawRect(Color.White.copy(alpha = haze))
        }
        VideoTransitionType.FLIP_3D -> {
            val sx = abs(cos(t * PI.toFloat())).coerceAtLeast(0.06f)
            drawRect(Color.Black)
            scale(scaleX = sx, scaleY = 1f) {
                if (t < 0.5f) drawSceneA() else drawSceneB()
            }
        }
        VideoTransitionType.MASK_CIRCLE -> {
            drawSceneA()
            val maxR = sqrt(size.width * size.width + size.height * size.height) * 0.55f
            val circle = Path().apply {
                addOval(
                    androidx.compose.ui.geometry.Rect(
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = (maxR * t).coerceAtLeast(1f)
                    )
                )
            }
            clipPath(circle) { drawSceneB() }
        }
        VideoTransitionType.LIGHT_BURN -> {
            drawSceneA()
            drawSceneB(t)
            val burn = sin(t * PI.toFloat())
            drawRect(Color(0xFFFF9100).copy(alpha = burn * 0.72f), blendMode = BlendMode.Screen)
        }
        VideoTransitionType.SMOKE_SWEEP -> {
            drawSceneA()
            drawSceneB(t)
            val smoke = sin(t * PI.toFloat())
            drawCircle(
                Color.White.copy(alpha = smoke * 0.55f),
                radius = size.maxDimension * (0.25f + smoke * 0.45f),
                center = Offset(size.width * t, size.height * 0.5f)
            )
        }
    }
}
