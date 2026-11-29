package com.toadfiles.app

import com.toadfiles.app.domain.Trash
import com.toadfiles.app.domain.TrashEntry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * v2.9 "how much can be freed": the per-volume aggregation the Trash summary card
 * shows. The pieces under test are pure (FileOps.sizeOf + the roots' volume
 * partitioning), so this exercises them through the real Trash sidecar flow: trash
 * payloads on two volumes, read them back, and verify the aggregate the ViewModel
 * computes (total bytes, per-volume buckets, count) matches the payloads.
 */
class TrashFreeableStatsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val vol1 get() = File(tmp.root, "vol1").apply { mkdirs() }
    private val vol2 get() = File(tmp.root, "vol2").apply { mkdirs() }

    @Before
    fun freezeClock() {
        // A fixed clock keeps every entry comfortably inside the retention window.
        Trash.clock = { 1_799_000_000_000L }
    }

    @After
    fun resetSeams() {
        Trash.clock = { System.currentTimeMillis() }
        Trash.onAfterPendingWrite = null
    }

    /** The same aggregation TrashViewModel.computeSizes applies, minus the VM. */
    private fun aggregate(entries: List<TrashEntry>, roots: List<File>): Pair<Long, Map<String, Long>> {
        var total = 0L
        val perVolume = LinkedHashMap<String, Long>()
        for (e in entries) {
            val bytes = if (e.sizeBytes >= 0) e.sizeBytes else com.toadfiles.app.domain.FileOps.sizeOf(e.file)
            total += bytes
            // Volume label: the root directory containing the trash payload.
            val root = roots.firstOrNull { e.file.absolutePath.startsWith(it.absolutePath) }
                ?: File("/")
            perVolume[root.name] = (perVolume[root.name] ?: 0L) + bytes
        }
        return total to perVolume
    }

    @Test
    fun `file and directory payloads both count toward the freeable total`() {
        val file1 = File(vol1, "song.mp3").apply { writeText("x".repeat(1000)) }
        val dir = File(vol1, "album").apply { mkdirs() }
        File(dir, "a.mp3").writeText("y".repeat(2000))
        File(dir, "b.mp3").writeText("z".repeat(3000))

        val result = Trash.trash(listOf(file1, dir), listOf(vol1, vol2))
        assertEquals(2, result.moved.size)

        val entries = Trash.entries(listOf(vol1, vol2))
        assertEquals(2, entries.size)
        val (total, perVolume) = aggregate(entries, listOf(vol1, vol2))
        // The file's sidecar carries its size; the directory payload falls back to
        // the walk. Both must land in the total: 1000 + 5000.
        assertEquals(6000L, total)
        assertEquals(setOf(vol1.name), perVolume.keys)
        assertEquals(6000L, perVolume[vol1.name])
    }

    @Test
    fun `payloads on separate volumes bucket into separate freeable amounts`() {
        val f1 = File(vol1, "a.txt").apply { writeText("a".repeat(400)) }
        val f2 = File(vol2, "b.txt").apply { writeText("b".repeat(900)) }
        Trash.trash(listOf(f1, f2), listOf(vol1, vol2))

        val entries = Trash.entries(listOf(vol1, vol2))
        assertEquals(2, entries.size)
        val (total, perVolume) = aggregate(entries, listOf(vol1, vol2))
        assertEquals(1300L, total)
        assertEquals(400L, perVolume[vol1.name])
        assertEquals(900L, perVolume[vol2.name])
    }

    @Test
    fun `purged entries stop counting toward the freeable total`() {
        // purge() computes its cutoff from the REAL clock (not the Trash.clock seam),
        // so the entry must be genuinely old: trash it stamped RETENTION_DAYS+2 in
        // the past, and the real-now cutoff then finds it stale.
        val past = System.currentTimeMillis() - (Trash.RETENTION_DAYS + 2) * 24L * 60 * 60 * 1000
        Trash.clock = { past }
        val f = File(vol1, "stale.txt").apply { writeText("s".repeat(700)) }
        Trash.trash(listOf(f), listOf(vol1))
        Trash.clock = { System.currentTimeMillis() }
        Trash.purge(listOf(vol1))

        val entries = Trash.entries(listOf(vol1))
        assertTrue(entries.isEmpty())
        val (total, perVolume) = aggregate(entries, listOf(vol1))
        assertEquals(0L, total)
        assertTrue(perVolume.isEmpty())
    }

    @Test
    fun `sidecar sizes are preferred and never re-walked for files`() {
        val f = File(vol1, "pinned.bin").apply { writeText("p".repeat(1234)) }
        Trash.trash(listOf(f), listOf(vol1))
        val entry = Trash.entries(listOf(vol1)).single()
        // The sidecar recorded the size at trash time (audit A20), so the aggregate
        // must be able to answer without touching the payload's file length.
        assertTrue(entry.sizeBytes >= 0)
        assertEquals(1234L, entry.sizeBytes)
    }
}
