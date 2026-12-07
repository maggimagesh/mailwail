package app.mailwail

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import app.mailwail.system.ProfileLinks
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PrivacyTest {
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test fun footerOpensExactlyTheTwoProfiles() {
        for (url in listOf(ProfileLinks.GITHUB, ProfileLinks.LINKEDIN)) {
            ProfileLinks.open(app, url)
            val started = assertNotNull(shadowOf(app).nextStartedActivity)
            assertEquals(Intent.ACTION_VIEW, started.action)
            assertEquals(url, started.dataString)
            assertTrue(started.hasCategory(Intent.CATEGORY_BROWSABLE))
        }
    }

    @Test fun anyOtherLinkIsRefused() {
        val bad = listOf(
            "https://evil.example/?u=" + ProfileLinks.GITHUB,
            "http://github.com/maggimagesh",
            "https://github.com/maggimagesh@evil.example",
            "https://github.com/maggimagesh/",
            "javascript:alert(1)",
            "file:///data/data/app.mailwail/databases/mailwail.db",
            "content://app.mailwail/history",
            "",
        )
        bad.forEach { url -> assertFailsWith<IllegalArgumentException>(url) { ProfileLinks.open(app, url) } }
        assertEquals(null, shadowOf(app).nextStartedActivity)
    }

    @Test fun manifestHasNoInternetAndBackupIsOff() {
        @Suppress("DEPRECATION")
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = info.requestedPermissions.orEmpty().toSet()
        assertFalse("android.permission.INTERNET" in perms)
        assertFalse("android.permission.ACCESS_NETWORK_STATE" in perms)
        assertFalse("android.permission.READ_CONTACTS" in perms)
        assertTrue("android.permission.POST_NOTIFICATIONS" in perms)
        assertEquals(0, app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP)
    }
}
