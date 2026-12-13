package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.models.HeatmapDayCell
import com.example.models.StudyAnalyticsSummary
import com.example.ui.theme.LocalGlassPalette

@Composable
fun StudyHeatmapCard(
    analytics: StudyAnalyticsSummary,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val animatedGoal by animateFloatAsState(
        targetValue = analytics.dailyGoalProgress,
        animationSpec = tween(500),
        label = "heatmap_goal_ring",
    )
    val todayHrs = analytics.todayMinutes / 60L
    val todayMins = analytics.todayMinutes % 60L
    val cells = analytics.heatmapDays
    val weeks = if (cells.isEmpty()) emptyList() else cells.chunked(7)

    GlassCard(
        strong = true,
        glowColor = palette.accentPrimary,
        modifier = modifier
            .fillMaxWidth()
            .testTag("study_heatmap_card"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Consistency Heatmap",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPill(
                            text = "${analytics.currentStreakDays}d streak",
                            selected = true,
                            leadingIcon = Icons.Rounded.LocalFireDepartment,
                            accentOverride = palette.warningColor,
                        )
                        GlassPill(
                            text = "Best ${analytics.longestStreakDays}d",
                            selected = false,
                            leadingIcon = Icons.Rounded.EmojiEvents,
                            accentOverride = palette.accentSecondary,
                        )
                    }
                }

                // Compact daily goal progress ring
                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 6.dp.toPx()
                        val inset = stroke / 2f + 2.dp.toPx()
                        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                        val topLeft = Offset(inset, inset)
                        drawArc(
                            color = palette.glassSurfaceStrong,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        if (animatedGoal > 0.005f) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(palette.accentPrimary, palette.accentSecondary, palette.accentPrimary)
                                ),
                                startAngle = -90f,
                                sweepAngle = animatedGoal * 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                    }
                    Text(
                        text = "${(animatedGoal * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Text(
                text = "Today: ${todayHrs}h ${todayMins}m of ${analytics.dailyGoalHours}h goal • Last 28 days",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )

            // 4-week x 7-day heatmap grid
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                weeks.forEach { weekRow ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        weekRow.forEach { cell ->
                            HeatmapCellTile(
                                cell = cell,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Legend row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Less  ",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
                (0..4).forEach { lvl ->
                    val swatchColor = heatmapColorForLevel(lvl)
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(swatchColor)
                            .border(0.6.dp, palette.glassBorderBottom, RoundedCornerShape(4.dp)),
                    )
                    Spacer(Modifier.size(4.dp))
                }
                Text(
                    text = " More",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun HeatmapCellTile(
    cell: HeatmapDayCell,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val fill = heatmapColorForLevel(cell.level)
    val borderColor = if (cell.isToday) palette.accentPrimary else palette.glassBorderBottom

    Box(
        modifier = modifier
            .aspectRatio(1.25f)
            .clip(RoundedCornerShape(7.dp))
            .background(fill)
            .border(
                width = if (cell.isToday) 1.5.dp else 0.75.dp,
                color = borderColor,
                shape = RoundedCornerShape(7.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (cell.isToday) {
            Text(
                text = "•",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textPrimary,
            )
        }
    }
}

@Composable
private fun heatmapColorForLevel(level: Int) = LocalGlassPalette.current.let { palette ->
    when (level) {
        0 -> palette.glassSurface.copy(alpha = 0.22f)
        1 -> palette.accentPrimary.copy(alpha = 0.28f)
        2 -> palette.accentPrimary.copy(alpha = 0.48f)
        3 -> palette.accentPrimary.copy(alpha = 0.72f)
        else -> palette.accentPrimary
    }
}
