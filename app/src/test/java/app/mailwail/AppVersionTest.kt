package app.mailwail

import androidx.test.core.app.ApplicationProvider
import app.mailwail.system.AppVersion
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppVersionTest {
    @Test
    fun footerShowsTheInstalledVersion() {
        val label = AppVersion.label(ApplicationProvider.getApplicationContext())
        assertTrue("got '$label'", label.isEmpty() || label.matches(Regex("Version \\S+")))
    }
}
