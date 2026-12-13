package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.ui.theme.LocalGlassPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RainyFocusBackground(
    modifier: Modifier = Modifier,
    atmosphere: com.example.ui.theme.AtmosphereConfiguration = com.example.ui.theme.AtmosphereConfiguration(),
    soundBoost: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val backdropRequest = remember(context) {
        ImageRequest.Builder(context)
            .data(R.drawable.img_rainy_backdrop_1797162634844)
            .size(720, 1280)
            .crossfade(250)
            .build()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.bgTop, palette.bgMid, palette.bgBottom)
                )
            )
    ) {
        // Subtle atmospheric window artwork decoded off the main thread
        AsyncImage(
            model = backdropRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.15f,
            modifier = Modifier.fillMaxSize(),
        )

        AtmosphereCanvas(
            atmosphere = atmosphere,
            soundBoost = soundBoost,
            modifier = Modifier.fillMaxSize(),
        )

        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    strong: Boolean = false,
    glowColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val tintAccent = glowColor ?: palette.accentPrimary
    val fillBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (strong) 0.12f else 0.08f),
            tintAccent.copy(alpha = if (strong) 0.11f else 0.06f),
            palette.bgMid.copy(alpha = if (strong) 0.58f else 0.44f),
        )
    )
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            glowColor?.copy(alpha = 0.52f) ?: palette.glassBorderTop.copy(alpha = 0.72f),
            palette.glassBorderTop.copy(alpha = 0.18f),
            palette.glassBorderBottom.copy(alpha = 0.12f),
        )
    )

    val interactiveModifier = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush = fillBrush, shape = shape)
            .border(width = 0.8.dp, brush = borderBrush, shape = shape)
            .then(interactiveModifier)
            .padding(contentPadding),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassModalBottomSheet(
    onDismiss: () -> Unit,
    glowColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bgMid.copy(alpha = 0.96f),
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(palette.glassBorderTop.copy(alpha = 0.65f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun GlassPill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    leadingIcon: ImageVector? = null,
    accentOverride: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    val accent = accentOverride ?: palette.accentPrimary
    val bgColor = if (selected) accent.copy(alpha = 0.28f) else palette.glassSurface
    val borderColor = if (selected) accent.copy(alpha = 0.78f) else palette.glassBorderBottom
    val contentColor = if (selected) palette.textPrimary else palette.textSecondary

    Surface(
        modifier = modifier.then(if (onClick != null) Modifier.minimumInteractiveComponentSize() else Modifier),
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        onClick = onClick ?: {},
        enabled = onClick != null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) accent else contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val palette = LocalGlassPalette.current
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.accentPrimary,
            contentColor = palette.bgTop,
            disabledContainerColor = palette.glassSurface,
            disabledContentColor = palette.textSecondary,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLines: Int = 1,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = palette.textSecondary) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder, color = palette.textSecondary.copy(alpha = 0.6f)) }
        } else null,
        singleLine = singleLine,
        maxLines = maxLines,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.textPrimary,
            unfocusedTextColor = palette.textPrimary,
            focusedContainerColor = palette.glassSurface.copy(alpha = 0.45f),
            unfocusedContainerColor = palette.glassSurface.copy(alpha = 0.25f),
            focusedBorderColor = palette.accentPrimary,
            unfocusedBorderColor = palette.glassBorderTop.copy(alpha = 0.5f),
            cursorColor = palette.accentPrimary,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun CalmSoundOrbVisualizer(
    isPlaying: Boolean,
    energy: Float,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val transition = rememberInfiniteTransition(label = "sound_orb")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple",
    )
    val floatAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "float_angle",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.22f
            val boost = if (isPlaying) energy * 24f else 0f

            if (isPlaying) {
                for (ring in 0..2) {
                    val phase = (pulse + ring * 0.33f) % 1f
                    val radius = baseRadius + phase * (size.minDimension * 0.28f + boost)
                    val alpha = (1f - phase) * 0.40f
                    drawCircle(
                        color = palette.accentPrimary.copy(alpha = alpha),
                        radius = radius,
                        center = center,
                    )
                }
            }

            // Floating mini orbs
            for (orb in 0..3) {
                val angle = floatAngle + orb * (PI / 2f).toFloat()
                val orbitDist = baseRadius * 1.45f + (if (isPlaying) energy * 16f else 0f)
                val pos = Offset(
                    x = center.x + cos(angle) * orbitDist,
                    y = center.y + sin(angle) * orbitDist * 0.65f,
                )
                drawCircle(
                    color = (if (orb % 2 == 0) palette.orbPrimary else palette.orbSecondary)
                        .copy(alpha = if (isPlaying) 0.55f else 0.22f),
                    radius = if (isPlaying) 8.dp.toPx() + energy * 4.dp.toPx() else 5.dp.toPx(),
                    center = pos,
                )
            }

            // Center frosted core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentPrimary.copy(alpha = if (isPlaying) 0.85f else 0.38f),
                        palette.accentSecondary.copy(alpha = if (isPlaying) 0.35f else 0.14f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = baseRadius * 1.35f + boost,
                ),
                radius = baseRadius * 1.35f + boost,
                center = center,
            )
        }
    }
}

@Composable
fun StudyDeskEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val context = LocalContext.current
            val deskRequest = remember(context) {
                ImageRequest.Builder(context)
                    .data(R.drawable.img_study_desk_zen_1797162634094)
                    .size(800, 420)
                    .crossfade(200)
                    .build()
            }
            AsyncImage(
                model = deskRequest,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(18.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                GlassPrimaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String,
    trailing: @Composable (() -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}
