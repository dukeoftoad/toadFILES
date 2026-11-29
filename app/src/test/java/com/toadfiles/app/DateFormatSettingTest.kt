package com.toadfiles.app

import com.toadfiles.app.domain.DateFormat
import com.toadfiles.app.domain.Format
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * v2.9: the user-selectable date style (Settings → General → Date style) drives
 * `Format.dateTime` process-wide. The three styles must be mutually distinct for a
 * fixed timestamp and stable across calls, and the global must snap back to the
 * LOCALE default after each test so other tests never see a stray style.
 */
class DateFormatSettingTest {

    @After
    fun resetStyle() {
        Format.dateFormat = DateFormat.LOCALE
    }

    private val stamp = 1_799_500_000_000L // 2026-11-29 ~14:40 UTC

    @Test
    fun `ISO style renders year-first fixed-width`() {
        Format.dateFormat = DateFormat.ISO
        val text = Format.dateTime(stamp)
        // yyyy-MM-dd HH:mm — the fixed-width form verifiers and filenames expect.
        assertTrue("got: $text", Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""").matches(text))
    }

    @Test
    fun `READABLE style renders day-first with month abbreviation`() {
        Format.dateFormat = DateFormat.READABLE
        val text = Format.dateTime(stamp)
        // d MMM yyyy, HH:mm — "29 Nov 2026, 14:40" (locale-dependent month name).
        assertTrue("got: $text", Regex("""\d{1,2} \p{L}{3,}\.? \d{4}, \d{2}:\d{2}""").matches(text))
    }

    @Test
    fun `styles are mutually distinct for the same timestamp`() {
        val locale = Format.dateTime(stamp) // LOCALE default
        Format.dateFormat = DateFormat.ISO
        val iso = Format.dateTime(stamp)
        Format.dateFormat = DateFormat.READABLE
        val readable = Format.dateTime(stamp)
        assertNotEquals(iso, readable)
        // The LOCALE form can theoretically coincide with READABLE on some devices
        // (both day-first); the contract that must hold everywhere is ISO ≠ the rest.
        assertNotEquals(iso, locale)
    }

    @Test
    fun `each style is stable across calls`() {
        Format.dateFormat = DateFormat.ISO
        assertEquals(Format.dateTime(stamp), Format.dateTime(stamp))
        Format.dateFormat = DateFormat.READABLE
        assertEquals(Format.dateTime(stamp), Format.dateTime(stamp))
    }

    @Test
    fun `epoch-zero still renders the em dash placeholder`() {
        Format.dateFormat = DateFormat.ISO
        assertEquals("—", Format.dateTime(0L))
        Format.dateFormat = DateFormat.READABLE
        assertEquals("—", Format.dateTime(0L))
    }

    @Test
    fun `labels are user-facing and distinct`() {
        val labels = DateFormat.entries.map { it.label }.toSet()
        assertEquals(DateFormat.entries.size, labels.size)
        assertEquals("Follow system", DateFormat.LOCALE.label)
    }
}

/** Locale-independence guard: the ISO style must not drift with the device locale. */
class DateFormatLocaleIndependenceTest {

    @After
    fun resetStyle() {
        Format.dateFormat = DateFormat.LOCALE
    }

    @Test
    fun `ISO style is identical under any default locale`() {
        val stamp = 1_799_500_000_000L
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            Format.dateFormat = DateFormat.ISO
            val german = Format.dateTime(stamp)
            Locale.setDefault(Locale.JAPAN)
            val japanese = Format.dateTime(stamp)
            assertEquals(german, japanese)
        } finally {
            Locale.setDefault(original)
        }
    }
}
