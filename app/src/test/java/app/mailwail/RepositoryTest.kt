package app.mailwail

import androidx.test.core.app.ApplicationProvider
import app.mailwail.core.AlarmSound
import app.mailwail.core.SettingsPolicy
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
        repo.updateSettings { it.copy(snoozeMinutes = 99, sound = AlarmSound.ROOSTER) }
        val s = repo.settings.value
        assertTrue(s.snoozeMinutes in SettingsPolicy.SNOOZE_MINUTES)
        assertEquals(AlarmSound.ROOSTER, s.sound)
    }

    @Test fun followsThePhoneByDefaultEvenIfAnOldBuildSavedRingOnSilent() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getSharedPreferences("mailwail_settings", android.content.Context.MODE_PRIVATE)
            .edit().clear().putBoolean("ring_on_silent", true).putInt("volume", 100).commit()
        val fresh = Repository.forTest(context)
        assertEquals(false, fresh.settings.value.ringOnSilent)
        fresh.updateSettings { it.copy(ringOnSilent = true) }
        assertEquals(true, Repository.forTest(context).settings.value.ringOnSilent)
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

    @Test fun ringAgainTimeIsSavedAndKept() {
        for (m in SettingsPolicy.SNOOZE_MINUTES) {
            repo.updateSettings { it.copy(snoozeMinutes = m) }
            assertEquals(m, repo.settings.value.snoozeMinutes)
        }
        repo.updateSettings { it.copy(snoozeMinutes = 3) }
        assertEquals(SettingsPolicy.DEFAULT_SNOOZE, repo.settings.value.snoozeMinutes)
    }
}
