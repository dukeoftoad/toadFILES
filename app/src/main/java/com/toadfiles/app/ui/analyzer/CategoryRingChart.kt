package com.toadfiles.app.ui.analyzer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.toadfiles.app.domain.FileCategory
import com.toadfiles.app.domain.Format
import com.toadfiles.app.domain.FilterMode
import com.toadfiles.app.ui.components.filterIconFor

/**
 * v2.9: the analyzer's category-share ring. One drawArc sweep per category plus an
 * "Other" remainder, theme-colored, with the scanned total in the middle. The ring is
 * read-only (no gesture tracking) so it stays cheap inside the scrolling results list;
 * a screen reader gets the same story through the semantics description.
 *
 * Colors reuse the theme roles (primary → tertiary variants) rather than a private
 * palette, so the ring follows the user's accent and dark mode automatically.
 */
@Composable
internal fun CategoryRingChart(
    categories: List<CategoryUsage>,
    totalBytes: Long,
    modifier: Modifier = Modifier,
) {
    val ringColors = rememberRingColors(categories.size)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val description = if (totalBytes > 0) {
        "Scanned content: ${Format.size(totalBytes)}. " +
            categories.joinToString(", ") { "${it.label} ${Format.size(it.sizeBytes)}" }
    } else {
        "Scanned content: nothing found"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(148.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Butt)
                val inset = stroke.width / 2
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                // Track first: an empty scan shows the empty ring, not a hole.
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = stroke,
                )
                var start = -90f // noon: the ring reads like a clock
                categories.forEachIndexed { i, c ->
                    if (totalBytes <= 0L) return@forEachIndexed
                    val sweep = (c.sizeBytes.toFloat() / totalBytes.toFloat()) * 360f
                    // Keep a 1° gap between segments so adjacent categories read as
                    // segments even when they share a color role.
                    if (sweep > 1.5f) {
                        drawArc(
                            color = ringColors[i % ringColors.size],
                            startAngle = start,
                            sweepAngle = sweep - 1f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = stroke,
                        )
                    }
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (totalBytes > 0) Format.size(totalBytes) else "0 B",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "scanned",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(20.dp))
        // Legend mirrors the bar list's order (size-descending) and colors, so the
        // ring and the list below it tell one story.
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.take(5).forEachIndexed { i, c ->
                RingLegendRow(
                    color = ringColors[i % ringColors.size],
                    label = c.label,
                    sizeText = Format.size(c.sizeBytes),
                )
            }
            if (categories.size > 5) {
                Text(
                    "… and ${categories.size - 5} more",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RingLegendRow(color: Color, label: String, sizeText: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = CircleShape, color = color, modifier = Modifier.size(10.dp)) {}
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Text(
            sizeText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The ring's color cycle: theme roles that stay distinct in both light and dark
 * schemes (primary, tertiary, secondary variants) with a muted fallback for deep
 * category lists. `remember`-free: the colors come from MaterialTheme reads, which
 * are already snapshot-observed.
 */
@Composable
private fun rememberRingColors(count: Int): List<Color> = listOf(
    MaterialTheme.colorScheme.primary,
    MaterialTheme.colorScheme.tertiary,
    MaterialTheme.colorScheme.secondary,
    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f),
    MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
    MaterialTheme.colorScheme.onSurfaceVariant,
).let { if (count <= it.size) it else it }
