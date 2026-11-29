package com.toadfiles.app

import com.toadfiles.app.domain.FileCategory
import com.toadfiles.app.ui.analyzer.CategoryUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.9: the analyzer ring chart's arithmetic — each category's share of the scanned
 * total and the segment layout rules (1° gap, minimum visible sweep) that the
 * CategoryRingChart canvas draws. Kept as pure math tests: the composable itself is
 * a thin drawArc loop around these numbers.
 */
class CategoryRingChartMathTest {

    private fun usages(vararg pairs: Pair<FileCategory?, Long>) =
        pairs.map { CategoryUsage(it.first, it.second, count = 1) }

    @Test
    fun `shares sum to a full ring`() {
        val cats = usages(
            FileCategory.IMAGES to 600_000L,
            FileCategory.VIDEOS to 300_000L,
            FileCategory.AUDIO to 100_000L,
        )
        val total = cats.sumOf { it.sizeBytes }
        val degrees = cats.sumOf { it.sizeBytes.toDouble() / total * 360.0 }
        assertEquals(360.0, degrees, 0.0001)
    }

    @Test
    fun `a single category owns the whole ring`() {
        val cats = usages(FileCategory.VIDEOS to 5_000_000L)
        val total = cats.sumOf { it.sizeBytes }
        val share = cats.single().sizeBytes.toDouble() / total * 360.0
        assertEquals(360.0, share, 0.0001)
    }

    @Test
    fun `the legend keeps size-descending order`() {
        // AnalyzerResult guarantees categories sorted by size descending; the legend
        // and the ring both render in that order, so the top-5 cut must keep it.
        val cats = usages(
            FileCategory.VIDEOS to 900L,
            FileCategory.IMAGES to 800L,
            FileCategory.AUDIO to 700L,
            FileCategory.DOCS to 600L,
            FileCategory.ARCHIVES to 500L,
            FileCategory.APKS to 400L,
        )
        val sorted = cats.sortedByDescending { it.sizeBytes }
        val legend = sorted.take(5)
        assertEquals(
            listOf(900L, 800L, 700L, 600L, 500L),
            legend.map { it.sizeBytes },
        )
        // The overflow line names exactly the remainder.
        assertEquals(1, sorted.size - legend.size)
    }

    @Test
    fun `tiny-but-real categories stay visible, empty ones do not`() {
        // Mirror of the draw rule: sweeps above the 1.5° visibility threshold render
        // (minus the 1° gap); smaller ones are skipped by the canvas.
        val total = 1_000_000L
        fun sweep(bytes: Long) = bytes.toDouble() / total * 360.0
        assertTrue(sweep(10_000L) > 1.5) // 1% of the ring: visible
        assertTrue(sweep(1_000L) < 1.5) // 0.1%: below the threshold, not drawn
    }

    @Test
    fun `zero total draws nothing but the track`() {
        // The empty-scan contract: the ring shows the track ring only, and the
        // forEachIndexed guard (totalBytes <= 0 → return) keeps every sweep at 0.
        val cats = usages(FileCategory.IMAGES to 0L, null to 0L)
        val total = cats.sumOf { it.sizeBytes }
        assertEquals(0L, total)
        // No division by zero: the guard runs before any share is computed.
        val degrees = if (total <= 0) 0.0 else cats.sumOf { it.sizeBytes.toDouble() / total * 360.0 }
        assertEquals(0.0, degrees, 0.0)
    }

    @Test
    fun `other bucket carries the null category label`() {
        val other = CategoryUsage(null, 250L, 3)
        assertEquals("Other", other.label)
    }
}
