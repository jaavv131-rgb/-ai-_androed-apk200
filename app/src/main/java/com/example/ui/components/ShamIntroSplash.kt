package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamEmeraldBright
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import kotlinx.coroutines.delay

/**
 * Cold-launch animated intro splash for Sham AI.
 * Original vector ink-stroke calligraphy reveal inspired by classic Arabic broadcast calligraphy aesthetics:
 * pure black backdrop -> progressive calligraphic ink strokes converging into the Sham AI emblem ->
 * subtle neon-green glow -> "SHAM AI" + "ذكاء يصنع المستقبل" -> smooth transition to Home.
 */
@Composable
fun ShamIntroSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strokeProgress = remember { Animatable(0f) }
    val glowAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val subtitleAlpha = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        strokeProgress.snapTo(0f)
        glowAlpha.snapTo(0f)
        titleAlpha.snapTo(0f)
        subtitleAlpha.snapTo(0f)

        strokeProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1550, easing = FastOutSlowInEasing)
        )
        glowAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
        )
        titleAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
        subtitleAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        )
        delay(450L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(350)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .testTag("sham_intro_splash")
        ) {
            Text(
                text = "تخطي",
                style = MaterialTheme.typography.labelLarge,
                color = ShamSilverMuted,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, ShamEmerald.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onFinished)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("intro_splash_skip")
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
            ) {
                Canvas(modifier = Modifier.size(190.dp)) {
                    val w = size.width
                    val h = size.height
                    val cx = w / 2f
                    val cy = h / 2f
                    val progress = strokeProgress.value

                    if (glowAlpha.value > 0.01f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ShamEmerald.copy(alpha = 0.34f * glowAlpha.value),
                                    ShamEmerald.copy(alpha = 0.12f * glowAlpha.value),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = w * 0.56f
                            )
                        )
                    }

                    // Stroke 1: Outer calligraphic shield / octagonal arc enclosing the Sham monogram
                    val outerArcPath = Path().apply {
                        moveTo(cx, h * 0.14f)
                        cubicTo(w * 0.80f, h * 0.14f, w * 0.88f, h * 0.32f, w * 0.84f, h * 0.58f)
                        cubicTo(w * 0.80f, h * 0.80f, w * 0.58f, h * 0.88f, cx, h * 0.88f)
                        cubicTo(w * 0.24f, h * 0.88f, w * 0.14f, h * 0.66f, w * 0.18f, h * 0.42f)
                        cubicTo(w * 0.22f, h * 0.22f, w * 0.42f, h * 0.15f, cx, h * 0.15f)
                    }

                    // Stroke 2: Calligraphic flowing 'ش' ribbon curving horizontally and sweeping up
                    val shamRibbonPath = Path().apply {
                        moveTo(w * 0.72f, h * 0.44f)
                        cubicTo(w * 0.68f, h * 0.60f, w * 0.56f, h * 0.60f, w * 0.54f, h * 0.46f)
                        cubicTo(w * 0.52f, h * 0.60f, w * 0.40f, h * 0.60f, w * 0.38f, h * 0.46f)
                        cubicTo(w * 0.34f, h * 0.64f, w * 0.25f, h * 0.72f, w * 0.35f, h * 0.77f)
                        cubicTo(w * 0.46f, h * 0.81f, w * 0.63f, h * 0.74f, w * 0.68f, h * 0.66f)
                    }

                    // Stroke 3: Ascending diagonal ink accent connecting to Sham AI apex
                    val apexAccentPath = Path().apply {
                        moveTo(w * 0.29f, h * 0.36f)
                        quadraticTo(w * 0.46f, h * 0.26f, w * 0.68f, h * 0.33f)
                    }

                    val strokeBrush = Brush.linearGradient(
                        colors = listOf(ShamSilverBright, ShamEmeraldBright, ShamEmerald),
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    )

                    fun drawSegmented(path: Path, startFrac: Float, endFrac: Float, widthPx: Float, colorOverride: Color? = null) {
                        val segProgress = ((progress - startFrac) / (endFrac - startFrac)).coerceIn(0f, 1f)
                        if (segProgress <= 0f) return
                        val pm = PathMeasure()
                        pm.setPath(path, false)
                        val segment = Path()
                        pm.getSegment(0f, pm.length * segProgress, segment, true)
                        val style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        if (colorOverride != null) {
                            drawPath(path = segment, color = colorOverride, style = style)
                        } else {
                            drawPath(path = segment, brush = strokeBrush, style = style)
                        }
                    }

                    drawSegmented(outerArcPath, 0.0f, 0.52f, widthPx = 5.5f, colorOverride = ShamEmerald.copy(alpha = 0.88f))
                    drawSegmented(shamRibbonPath, 0.25f, 0.88f, widthPx = 10.5f)
                    drawSegmented(apexAccentPath, 0.58f, 1.0f, widthPx = 6.5f, colorOverride = ShamEmeraldBright)

                    // Three calligraphic diamond dots converging at the end of the reveal
                    val dotsAlpha = ((progress - 0.70f) / 0.30f).coerceIn(0f, 1f)
                    if (dotsAlpha > 0.01f) {
                        val dotPoints = listOf(
                            Offset(cx, h * 0.24f),
                            Offset(cx - w * 0.065f, h * 0.30f),
                            Offset(cx + w * 0.065f, h * 0.30f)
                        )
                        dotPoints.forEach { pt ->
                            val r = 6.5f * dotsAlpha
                            val diamond = Path().apply {
                                moveTo(pt.x, pt.y - r)
                                lineTo(pt.x + r, pt.y)
                                lineTo(pt.x, pt.y + r)
                                lineTo(pt.x - r, pt.y)
                                close()
                            }
                            drawPath(diamond, color = ShamEmeraldBright.copy(alpha = dotsAlpha))
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = "SHAM AI",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 5.sp
                    ),
                    color = ShamSilverBright,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(titleAlpha.value)
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "ذكاء يصنع المستقبل",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamEmerald,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(subtitleAlpha.value)
                )
            }
        }
    }
}
