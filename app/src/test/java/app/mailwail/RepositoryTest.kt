package app.mailwail

import androidx.test.core.app.ApplicationProvider
import app.mailwail.core.AlarmSound
import app.mailwail.data.Repository
import app.mailwail.data.TestStage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class RepositoryTest {
    private val repo = Repository.forTest(ApplicationProvider.getApplicationContext())

    @Test fun settingsAreClampedWhenSaved() {
        repo.updateSettings { it.copy(volume = 500, snoozeMinutes = 99, sound = AlarmSound.ROOSTER) }
        val s = repo.settings.value
        assertTrue(s.volume in 10..100)
        assertTrue(s.snoozeMinutes in listOf(2, 5, 10))
        assertEquals(AlarmSound.ROOSTER, s.sound)
    }

    @Test fun mailTestFlow() {
        repo.startMailTest(1_000L)
        assertEquals(TestStage.WAITING, repo.mailTest.value.stage)
        repo.noteMailAlertSeen(2_000L, matched = false)
        assertTrue(repo.mailTest.value.sawUnmatched)
        repo.markMailTestPassed(3_000L)
        assertEquals(TestStage.PASSED, repo.mailTest.value.stage)
        repo.resetMailTest()
        assertEquals(TestStage.IDLE, repo.mailTest.value.stage)
        assertEquals(3_000L, repo.mailTest.value.passedAt, "a passed test stays remembered")
    }

    @Test fun recordAlarmReturnsRowAndShowsInHistory() {
        val id = repo.recordAlarm(System.currentTimeMillis(), "Example booking", "Example booking open", "Venue A", false)
        assertTrue(id > 0)
        assertTrue(repo.history.value.any { it.id == id })
    }
}
