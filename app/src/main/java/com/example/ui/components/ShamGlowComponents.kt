package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamBlueGlow
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamEmeraldBright
import com.example.ui.theme.ShamEmeraldGlow
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilver
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.SyriaFlagBlack
import com.example.ui.theme.SyriaFlagGreen
import com.example.ui.theme.SyriaFlagRed
import com.example.ui.theme.SyriaFlagWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SyrianIndependenceFlag(
    modifier: Modifier = Modifier.size(width = 34.dp, height = 22.dp)
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .border(0.75.dp, ShamSilver.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
    ) {
        val w = size.width
        val h = size.height
        val stripeH = h / 3f

        drawRect(color = SyriaFlagGreen, topLeft = Offset(0f, 0f), size = Size(w, stripeH))
        drawRect(color = SyriaFlagWhite, topLeft = Offset(0f, stripeH), size = Size(w, stripeH))
        drawRect(color = SyriaFlagBlack, topLeft = Offset(0f, stripeH * 2f), size = Size(w, stripeH))

        val starRadius = stripeH * 0.36f
        val centerY = stripeH * 1.5f
        val starXs = listOf(w * 0.25f, w * 0.50f, w * 0.75f)
        starXs.forEach { cx ->
            val path = Path()
            val innerRadius = starRadius * 0.4f
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) starRadius else innerRadius
                val angle = -PI / 2.0 + i * (PI / 5.0)
                val x = cx + (r * cos(angle)).toFloat()
                val y = centerY + (r * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = SyriaFlagRed)
        }
    }
}

/**
 * Unified Sham AI Icon System:
 * - Sleek horizontal rounded rectangle frame (width slightly wider than height)
 * - Smooth, consistent rounded corners
 * - Icon strictly centered inside the rectangle
 * - Dark obsidian/elevated black surface with subtle emerald glow & luminous green border
 */
@Composable
fun ShamGlowIconBox(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    boxSize: Dp = 46.dp,
    iconTint: Color = ShamEmerald,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val rectWidth = boxSize * 1.24f
    val rectHeight = boxSize * 0.86f
    val cornerRadius = (rectHeight * 0.34f).coerceIn(8.dp, 13.dp)
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = if (selected) {
        ShamEmeraldBright.copy(alpha = 0.92f)
    } else {
        ShamEmerald.copy(alpha = 0.56f)
    }
    val containerColor = if (selected) {
        ShamEmerald.copy(alpha = 0.16f)
    } else {
        ShamSurfaceElevated
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else Modifier

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .testTag("sham_glow_icon_frame")
                .size(width = rectWidth, height = rectHeight)
                .drawBehind {
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                if (selected) ShamEmerald.copy(alpha = 0.28f) else ShamEmeraldGlow,
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.maxDimension * 0.76f
                        ),
                        topLeft = Offset(-size.width * 0.12f, -size.height * 0.14f),
                        size = Size(size.width * 1.24f, size.height * 1.28f)
                    )
                }
                .clip(shape)
                .background(containerColor)
                .border(1.dp, borderColor, shape)
                .then(clickModifier)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(rectHeight * 0.58f)
            )
        }
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(rectWidth * 0.56f)
                .height(2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            ShamEmerald.copy(alpha = 0.12f),
                            ShamEmerald.copy(alpha = if (selected) 0.95f else 0.75f),
                            ShamEmerald.copy(alpha = 0.12f)
                        )
                    )
                )
        )
    }
}

/**
 * Compact unified icon wrapper for inline action buttons, toolbars, chips, and bottom navigation.
 */
@Composable
fun ShamUnifiedIcon(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    boxSize: Dp = 32.dp,
    iconSize: Dp? = null,
    selected: Boolean = false,
    tint: Color = ShamEmerald
) {
    val effectiveBoxSize = iconSize?.let { (it * 1.62f).coerceIn(28.dp, 46.dp) } ?: boxSize
    ShamGlowIconBox(
        icon = icon,
        contentDescription = contentDescription,
        modifier = modifier,
        boxSize = effectiveBoxSize,
        iconTint = tint,
        selected = selected,
        onClick = null
    )
}

@Composable
fun ShamBrandLogoHeader(
    subtitle: String = "شام AI",
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(ShamEmeraldGlow, ShamBlueGlow, Color.Transparent)
                        ),
                        radius = size.maxDimension * 0.62f
                    )
                }
                .clip(CircleShape)
                .border(1.2.dp, ShamEmerald.copy(alpha = 0.85f), CircleShape)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_sham_logo_src_1796970706098),
                contentDescription = "شعار Sham AI",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column {
            Text(
                text = "Sham AI",
                style = MaterialTheme.typography.titleMedium,
                color = ShamSilverBright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = ShamEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        SyrianIndependenceFlag()
    }
}

@Composable
fun ShamGlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val base = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(
            Brush.linearGradient(
                listOf(ShamSurfaceDark, ShamSurfaceElevated.copy(alpha = 0.88f))
            )
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(ShamEmerald.copy(alpha = 0.4f), ShamBlue.copy(alpha = 0.3f))
            ),
            shape = shape
        )
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Box(modifier = base.padding(14.dp), content = content)
}

@Composable
fun ShamBackgroundScaffoldSurface(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        ShamObsidian,
                        Color(0xFF090F19),
                        ShamObsidian
                    )
                )
            ),
        content = content
    )
}
