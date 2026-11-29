package com.toadfiles.app

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.toadfiles.app.data.SettingsRepository
import com.toadfiles.app.domain.DateFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * v2.9 settings round-trips against a real DataStore file — a fresh, isolated store
 * per test (the SettingsRepositoryTest pattern).
 *
 * inkBorders is tri-state: absent key = null (follow theme), "true" = on, "false" =
 * off, and setInkBorders(null) REMOVES the key rather than writing a literal.
 */
class InkBordersSettingTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun newRepo(): SettingsRepository = SettingsRepository(
        store = PreferenceDataStoreFactory.create(scope = scope) {
            File(tmp.root, "${System.nanoTime()}.preferences_pb")
        },
    )

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun inkBordersDefaultsToFollowTheme() = runTest {
        // Fresh datastore: no key, no override.
        assertNull(newRepo().settings.first().inkBorders)
    }

    @Test
    fun inkBordersOnAndOffRoundTrip() = runTest {
        val r = newRepo()
        r.setInkBorders(true)
        assertEquals(true, r.settings.first().inkBorders)
        r.setInkBorders(false)
        assertEquals(false, r.settings.first().inkBorders)
    }

    @Test
    fun clearingOverrideReturnsToFollowTheme() = runTest {
        val r = newRepo()
        r.setInkBorders(true)
        r.setInkBorders(null)
        assertNull(r.settings.first().inkBorders)
    }

    @Test
    fun otherV29SettingsRoundTripAlongsideIt() = runTest {
        val r = newRepo()
        r.setHapticsEnabled(false)
        r.setDateFormat(DateFormat.ISO)
        r.setGridColumns(4)
        r.setInkBorders(false)
        val s = r.settings.first()
        assertEquals(false, s.hapticsEnabled)
        assertEquals(DateFormat.ISO, s.dateFormat)
        assertEquals(4, s.gridColumns)
        assertEquals(false, s.inkBorders)
    }

    @Test
    fun gridColumnsClampedToValidRange() = runTest {
        val r = newRepo()
        r.setGridColumns(99)
        assertEquals(6, r.settings.first().gridColumns)
        r.setGridColumns(-3)
        assertEquals(0, r.settings.first().gridColumns)
    }
}
