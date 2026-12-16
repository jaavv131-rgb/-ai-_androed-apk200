package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
 * Cold-launch animated intro splash for Sham AI featuring the cinematic offline
 * animated brand watermark (progressive AI wireframe assembly, pulsing emerald glow,
 * orbiting particles, diagonal light reflection sweep, and smooth breathing loop).
 */
@Composable
fun ShamIntroSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titleAlpha = remember { Animatable(0f) }
    val subtitleAlpha = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        titleAlpha.snapTo(0f)
        subtitleAlpha.snapTo(0f)

        delay(820L)
        titleAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
        )
        subtitleAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        )
        delay(880L)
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
                    .padding(12.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, ShamEmerald.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onFinished)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("intro_splash_skip")
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
            ) {
                AnimatedBrandWatermark(
                    variant = WatermarkVariant.SPLASH_HERO,
                    size = 188.dp,
                    showLabel = false,
                    playEntrance = true,
                    testTagName = "splash_animated_watermark"
                )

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

                Spacer(Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .alpha(subtitleAlpha.value)
                        .size(width = 110.dp, height = 2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, ShamEmeraldBright, Color.Transparent)
                            )
                        )
                )
            }
        }
    }
}
