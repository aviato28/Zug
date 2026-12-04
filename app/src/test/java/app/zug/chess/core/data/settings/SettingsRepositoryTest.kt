package app.zug.chess.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import app.cash.turbine.test
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SettingsRepositoryTest {
    private lateinit var dir: File
    private lateinit var scope: CoroutineScope
    private lateinit var store: DataStore<Preferences>
    private lateinit var repo: SettingsRepository

    @Before
    fun setUp() {
        dir = File.createTempFile("zug-settings", "").apply { delete(); mkdirs() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        store = PreferenceDataStoreFactory.create(scope = scope) { File(dir, "settings.preferences_pb") }
        repo = SettingsRepository(store)
    }

    @After
    fun tearDown() {
        scope.cancel()
        dir.deleteRecursively()
    }

    @Test
    fun defaults() = runTest {
        assertEquals("Naman", repo.userName.first())
        assertTrue(repo.haptics.first())
        assertTrue(repo.sound.first())
        assertFalse(repo.moveConfirmation.first())
        assertTrue(repo.trainingWheels.first())
        assertFalse(repo.dailyReminder.first())
        assertFalse(repo.coachEnabled.first())
        assertEquals(Settings(), repo.settings.first())
    }

    @Test
    fun settersUpdateFlows() = runTest {
        repo.haptics.test {
            assertTrue(awaitItem())
            repo.setHaptics(false)
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        repo.setUserName("  Ada ")
        repo.setSound(false)
        repo.setMoveConfirmation(true)
        repo.setTrainingWheels(false)
        repo.setDailyReminder(true)
        repo.setCoachEnabled(true)
        assertEquals(
            Settings("Ada", haptics = false, sound = false, moveConfirmation = true, trainingWheels = false, dailyReminder = true, coachEnabled = true),
            repo.settings.first(),
        )
    }

    @Test
    fun blankNameIsIgnored() = runTest {
        repo.setUserName("Ada")
        repo.setUserName("   ")
        assertEquals("Ada", repo.userName.first())
    }
}
