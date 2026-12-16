package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamBlueSoft
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamEmeraldBright
import com.example.ui.theme.ShamSilverBright
import com.example.video.WatermarkChoreography
import com.example.video.WatermarkLogoCache
import kotlin.math.roundToInt

enum class WatermarkVariant(
    val defaultSize: Dp,
    val defaultOpacity: Float,
    val particleCount: Int,
    val showInnerDots: Boolean
) {
    SPLASH_HERO(defaultSize = 196.dp, defaultOpacity = 1f, particleCount = 12, showInnerDots = true),
    AI_LOADING(defaultSize = 36.dp, defaultOpacity = 0.96f, particleCount = 8, showInnerDots = true),
    CORNER_BADGE(defaultSize = 24.dp, defaultOpacity = 0.62f, particleCount = 6, showInnerDots = false),
    STUDIO_OVERLAY(defaultSize = 26.dp, defaultOpacity = 0.86f, particleCount = 6, showInnerDots = false)
}

private val WatermarkParticlePalette = listOf(
    ShamEmerald,
    ShamEmeraldBright,
    Color(0xFF00E5FF),
    ShamBlueSoft
)

/**
 * Local, offline, transparent-background animated brand watermark.
 * - Uses the original cached logo with smooth dark-matte transparency keying.
 * - Cinematic entrance + progressive AI Rub el Hizb wireframe construction + scanline.
 * - Pulsing emerald glow + rotating sweep halo + diagonal glossy light reflection sweep.
 * - Deterministic 3D-depth orbiting micro light particles + smooth breathing pulse.
 * - Seamless continuous loop; automatically pauses when backgrounded or when system reduces motion.
 * - Non-interactive (no click/pointer handlers) so it never blocks touches, buttons, or content.
 */
@Composable
fun AnimatedBrandWatermark(
    modifier: Modifier = Modifier,
    variant: WatermarkVariant = WatermarkVariant.CORNER_BADGE,
    size: Dp = variant.defaultSize,
    brandLabel: String = WatermarkChoreography.DEFAULT_BRAND_LABEL,
    showLabel: Boolean = true,
    opacity: Float = variant.defaultOpacity,
    enabled: Boolean = true,
    playEntrance: Boolean = true,
    testTagName: String = "shor_animated_watermark"
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val shouldAnimate = enabled && isStarted && !reduceMotion

    val entranceAnim = remember { Animatable(if (playEntrance && shouldAnimate) 0f else 1f) }
    LaunchedEffect(playEntrance, shouldAnimate) {
        if (!playEntrance || !shouldAnimate) {
            entranceAnim.snapTo(1f)
        } else if (entranceAnim.value < 0.99f) {
            entranceAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = WatermarkChoreography.ENTRANCE_DURATION_MS.toInt(),
                    easing = LinearEasing
                )
            )
        }
    }

    val loopPhase: Float = if (shouldAnimate) {
        val infinite = rememberInfiniteTransition(label = "brand_watermark_loop")
        val anim by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = WatermarkChoreography.LOOP_DURATION_MS.toInt(),
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "brand_watermark_phase"
        )
        anim
    } else {
        0.22f
    }

    val targetPx = remember(size, density) { with(density) { size.roundToPx() }.coerceAtLeast(36) }
    val logoImage = remember(targetPx) {
        WatermarkLogoCache.getTransparentLogo(context, targetPx)?.asImageBitmap()
    }

    val entrance = WatermarkChoreography.entranceEased(entranceAnim.value)
    val effectiveAlpha = (opacity * (0.12f + 0.88f * entrance)).coerceIn(0f, 1f)
    val canvasBoxSize = size * 1.28f // room for orbiting particles & halo without clipping

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (size >= 40.dp) 6.dp else 4.dp),
            modifier = modifier
                .alpha(effectiveAlpha)
                .testTag(testTagName)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(canvasBoxSize)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
            ) {
                Canvas(modifier = Modifier.size(canvasBoxSize)) {
                    val w = this.size.width
                    val h = this.size.height
                    val emblem = minOf(w, h) / 1.28f
                    val breath = WatermarkChoreography.breathScale(loopPhase)
                    val entryScale = 0.72f + 0.28f * entrance
                    val floatY = emblem * WatermarkChoreography.floatOffsetNorm(loopPhase) +
                        (1f - entrance) * emblem * 0.14f
                    val cx = w * 0.5f
                    val cy = h * 0.5f + floatY
                    val centerPt = Offset(cx, cy)

                    val particles = WatermarkChoreography.computeParticles(loopPhase, variant.particleCount)

                    fun drawParticles(front: Boolean) {
                        particles.forEach { pt ->
                            if (pt.inFront != front) return@forEach
                            val px = cx + pt.xNorm * emblem * entryScale
                            val py = cy + pt.yNorm * emblem * entryScale
                            val r = (emblem * 0.036f * pt.radiusScale).coerceAtLeast(1.1f)
                            val c = WatermarkParticlePalette[pt.colorIndex]
                            drawCircle(c.copy(alpha = pt.alpha * 0.40f), r * 2.2f, Offset(px, py))
                            drawCircle(c.copy(alpha = pt.alpha), r, Offset(px, py))
                            if (front) {
                                drawCircle(Color.White.copy(alpha = pt.alpha * 0.85f), r * 0.45f, Offset(px, py))
                            }
                        }
                    }

                    // 1. Back orbiting micro particles
                    drawParticles(front = false)

                    // 2. Pulsing emerald-to-blue radial glow aura
                    val pulse = WatermarkChoreography.glowPulse(loopPhase)
                    val auraR = emblem * 0.82f * entryScale * (0.94f + 0.08f * pulse)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to ShamEmerald.copy(alpha = 0.48f * pulse),
                                0.52f to ShamBlue.copy(alpha = 0.22f * pulse),
                                1f to Color.Transparent
                            ),
                            center = centerPt,
                            radius = auraR.coerceAtLeast(1f)
                        ),
                        radius = auraR,
                        center = centerPt
                    )

                    // 3. Rotating subtle emerald-cyan sweep halo ring
                    val ringR = emblem * 0.50f * entryScale * breath
                    rotate(degrees = loopPhase * 360f, pivot = centerPt) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    ShamEmerald.copy(alpha = 0.82f),
                                    Color(0xFF00E5FF).copy(alpha = 0.72f),
                                    ShamBlueSoft.copy(alpha = 0.42f),
                                    Color.Transparent
                                ),
                                center = centerPt
                            ),
                            radius = ringR,
                            center = centerPt,
                            style = Stroke(width = (emblem * 0.032f).coerceAtLeast(1.1f))
                        )
                    }

                    // 4. Original transparent-keyed logo with progressive AI-assembly reveal
                    val logoSide = (emblem * 0.94f * entryScale * breath).coerceAtLeast(4f)
                    val left = cx - logoSide * 0.5f
                    val top = cy - logoSide * 0.5f
                    if (logoImage != null) {
                        val drawLogo = {
                            drawImage(
                                image = logoImage,
                                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                dstSize = IntSize(logoSide.roundToInt(), logoSide.roundToInt()),
                                alpha = entrance.coerceIn(0f, 1f)
                            )
                        }
                        if (entrance < 0.99f) {
                            clipRect(
                                left = left,
                                top = top,
                                right = left + logoSide,
                                bottom = top + logoSide * entrance
                            ) { drawLogo() }
                        } else {
                            drawLogo()
                        }
                    }

                    // 5. Diagonal glossy light reflection sweep masked strictly onto the logo pixels
                    val sheen = WatermarkChoreography.sheenProgress(loopPhase)
                    if (sheen != null && entrance > 0.42f) {
                        val sx = left + logoSide * sheen
                        val bandW = logoSide * 0.36f
                        clipRect(left = left, top = top, right = left + logoSide, bottom = top + logoSide) {
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        ShamEmeraldBright.copy(alpha = 0.55f),
                                        Color.White.copy(alpha = 0.80f),
                                        Color(0xFF00E5FF).copy(alpha = 0.40f),
                                        Color.Transparent
                                    ),
                                    start = Offset(sx - bandW, top),
                                    end = Offset(sx + bandW, top + logoSide)
                                ),
                                topLeft = Offset(left, top),
                                size = Size(logoSide, logoSide),
                                blendMode = BlendMode.SrcAtop
                            )
                        }
                    }

                    // 6. Progressive AI Rub el Hizb geometric construction trace (interlocking 8-pointed star)
                    val starSide = logoSide * 0.58f
                    val corner = starSide * 0.14f
                    val sqRect = Rect(
                        cx - starSide * 0.5f,
                        cy - starSide * 0.5f,
                        cx + starSide * 0.5f,
                        cy + starSide * 0.5f
                    )
                    val sqPath = Path().apply {
                        addRoundRect(RoundRect(sqRect, CornerRadius(corner, corner)))
                    }
                    val pm = PathMeasure()
                    pm.setPath(sqPath, false)
                    val pathLen = pm.length
                    val strokeW = (emblem * 0.026f).coerceAtLeast(1f)
                    val strokeStyle = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)

                    fun drawSquareSegment(rotDeg: Float, startFrac: Float, endFrac: Float, color: Color) {
                        val seg = Path()
                        val s = (startFrac.coerceIn(0f, 1f)) * pathLen
                        val e = (endFrac.coerceIn(0f, 1f)) * pathLen
                        if (e > s) {
                            pm.getSegment(s, e, seg, true)
                            rotate(rotDeg, pivot = centerPt) {
                                drawPath(seg, color = color, style = strokeStyle)
                            }
                        }
                    }

                    if (entrance < 0.99f) {
                        val traceAlpha = 0.35f + 0.65f * (1f - ((entrance - 0.72f) / 0.28f).coerceIn(0f, 1f))
                        drawSquareSegment(0f, 0f, (entrance * 1.15f).coerceIn(0f, 1f), ShamEmeraldBright.copy(alpha = traceAlpha))
                        drawSquareSegment(45f, 0f, ((entrance - 0.14f) / 0.86f).coerceIn(0f, 1f), Color(0xFF00E5FF).copy(alpha = traceAlpha))

                        // Three diamond dots converging at upper right during AI construction (matching 'ش')
                        if (variant.showInnerDots && entrance > 0.55f) {
                            val dAlpha = ((entrance - 0.55f) / 0.45f).coerceIn(0f, 1f)
                            val dr = emblem * 0.036f * dAlpha
                            val offsets = listOf(
                                Offset(cx + logoSide * 0.11f, cy - logoSide * 0.21f),
                                Offset(cx + logoSide * 0.07f, cy - logoSide * 0.15f),
                                Offset(cx + logoSide * 0.15f, cy - logoSide * 0.15f)
                            )
                            offsets.forEach { pt ->
                                val diamond = Path().apply {
                                    moveTo(pt.x, pt.y - dr)
                                    lineTo(pt.x + dr, pt.y)
                                    lineTo(pt.x, pt.y + dr)
                                    lineTo(pt.x - dr, pt.y)
                                    close()
                                }
                                drawPath(diamond, color = ShamEmeraldBright.copy(alpha = dAlpha * 0.9f))
                            }
                        }

                        // Horizontal luminous AI scanline sweeping downward as logo assembles
                        if (entrance in 0.03f..0.97f) {
                            val scanY = top + logoSide * entrance
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, ShamEmeraldBright, Color.White, Color(0xFF00E5FF), Color.Transparent),
                                    startX = left,
                                    endX = left + logoSide
                                ),
                                start = Offset(left, scanY),
                                end = Offset(left + logoSide, scanY),
                                strokeWidth = (emblem * 0.028f).coerceAtLeast(1.2f)
                            )
                        }
                    } else {
                        // Continuous seamless holographic trace comets gliding along the 8-pointed star
                        val span = 0.22f
                        listOf(
                            Triple(0f, loopPhase, ShamEmeraldBright.copy(alpha = 0.34f)),
                            Triple(45f, (loopPhase + 0.5f) % 1f, Color(0xFF00E5FF).copy(alpha = 0.28f))
                        ).forEach { (rot, start, color) ->
                            val end = start + span
                            if (end <= 1f) {
                                drawSquareSegment(rot, start, end, color)
                            } else {
                                drawSquareSegment(rot, start, 1f, color)
                                drawSquareSegment(rot, 0f, end - 1f, color)
                            }
                        }
                    }

                    // 7. Front orbiting micro particles
                    drawParticles(front = true)
                }
            }

            if (showLabel && brandLabel.isNotBlank()) {
                val labelAlpha = ((entrance - 0.16f) / 0.84f).coerceIn(0f, 1f)
                val fontSp = when {
                    size >= 64.dp -> 18.sp
                    size >= 40.dp -> 13.sp
                    size >= 28.dp -> 11.5.sp
                    else -> 10.sp
                }
                val clean = brandLabel.trim()
                val splitIdx = clean.lastIndexOf(' ')
                val primary = if (splitIdx > 0) clean.substring(0, splitIdx + 1) else clean
                val accent = if (splitIdx > 0) clean.substring(splitIdx + 1) else ""
                val shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.78f),
                    offset = Offset(0f, 1f),
                    blurRadius = 3f
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.alpha(labelAlpha)
                ) {
                    Text(
                        text = primary,
                        style = TextStyle(
                            color = ShamSilverBright,
                            fontSize = fontSp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.2.sp,
                            shadow = shadow
                        ),
                        maxLines = 1
                    )
                    if (accent.isNotEmpty()) {
                        Text(
                            text = accent,
                            style = TextStyle(
                                color = ShamEmeraldBright,
                                fontSize = fontSp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp,
                                shadow = shadow
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
