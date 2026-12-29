package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.local.SentimentSnapshotEntity
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SentimentTrendChart(
    snapshots: List<SentimentSnapshotEntity>,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(color = SentimentPositive, label = strings.positive)
                LegendDot(color = SentimentNeutral, label = strings.neutral)
                LegendDot(color = SentimentNegative, label = strings.negative)
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (snapshots.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.noCommentsTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val points = snapshots.takeLast(12)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val padH = 12.dp.toPx()
                    val padV = 12.dp.toPx()
                    val usableW = (w - padH * 2).coerceAtLeast(1f)
                    val usableH = (h - padV * 2).coerceAtLeast(1f)

                    // Horizontal guide lines (0%, 50%, 100%)
                    listOf(0f, 0.5f, 1f).forEach { frac ->
                        val y = padV + usableH * frac
                        drawLine(
                            color = gridColor,
                            start = Offset(padH, y),
                            end = Offset(w - padH, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    fun ratioY(ratio: Float): Float = padV + usableH * (1f - ratio.coerceIn(0f, 1f))
                    fun indexX(idx: Int): Float = if (points.size == 1) {
                        w / 2f
                    } else {
                        padH + usableW * (idx.toFloat() / (points.size - 1))
                    }

                    fun drawSeries(color: Color, fillAlpha: Float, extractor: (SentimentSnapshotEntity) -> Float) {
                        val path = Path()
                        val fillPath = Path()
                        points.forEachIndexed { idx, snap ->
                            val x = indexX(idx)
                            val y = ratioY(extractor(snap))
                            if (idx == 0) {
                                path.moveTo(x, y)
                                fillPath.moveTo(x, h - padV)
                                fillPath.lineTo(x, y)
                            } else {
                                path.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                            if (idx == points.lastIndex) {
                                fillPath.lineTo(x, h - padV)
                                fillPath.close()
                            }
                        }
                        if (points.size > 1) {
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(color.copy(alpha = fillAlpha), Color.Transparent)
                                )
                            )
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(
                                    width = 2.8.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                        points.forEachIndexed { idx, snap ->
                            val x = indexX(idx)
                            val y = ratioY(extractor(snap))
                            drawCircle(color = color, radius = 4.5.dp.toPx(), center = Offset(x, y))
                        }
                    }

                    drawSeries(SentimentPositive, 0.22f) { s ->
                        val total = s.totalComments.coerceAtLeast(1)
                        s.positiveCount.toFloat() / total
                    }
                    drawSeries(SentimentNeutral, 0.12f) { s ->
                        val total = s.totalComments.coerceAtLeast(1)
                        s.neutralCount.toFloat() / total
                    }
                    drawSeries(SentimentNegative, 0.15f) { s ->
                        val total = s.totalComments.coerceAtLeast(1)
                        s.negativeCount.toFloat() / total
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                val fmt = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${points.first().episodeLabel} • ${fmt.format(Date(points.first().timestamp))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (points.size > 1) {
                        Text(
                            text = "${points.last().episodeLabel} • ${fmt.format(Date(points.last().timestamp))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
