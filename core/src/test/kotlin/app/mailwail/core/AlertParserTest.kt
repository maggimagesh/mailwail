package app.mailwail.core

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AlertParserTest {
    @Test fun gmailSingleMail() {
        val alerts = AlertParser.parse(
            NotificationFields(
                packageName = "com.google.android.gm",
                title = "Magesh",
                text = "Doomsday bookings open at Rakki for 17 Dec",
                bigText = "Doomsday bookings open at Rakki for 17 Dec\nBook now, shows are filling fast",
                subText = "me@example.com",
            ),
        )
        assertEquals(1, alerts.size)
        assertEquals("Magesh", alerts[0].sender)
        assertEquals("Doomsday bookings open at Rakki for 17 Dec", alerts[0].subject)
        assertEquals("Book now, shows are filling fast", alerts[0].preview)
    }

    @Test fun gmailSummaryOfSeveralMails() {
        val alerts = AlertParser.parse(
            NotificationFields(
                packageName = "com.google.android.gm",
                title = "2 new messages",
                textLines = listOf("Magesh   Doomsday bookings open", "Bank   Your statement"),
                isGroupSummary = true,
            ),
        )
        assertEquals(listOf("Magesh   Doomsday bookings open", "Bank   Your statement"), alerts.map { it.subject })
    }

    @Test fun bigTextOnly() {
        val alerts = AlertParser.parse(NotificationFields("com.google.android.gm", bigText = "\n\nDoomsday booking\nrest"))
        assertEquals("Doomsday booking", alerts.single().subject)
    }

    @Test fun otherAppsGiveNothing() {
        for (pkg in listOf(null, "", "com.whatsapp", "com.google.android.gm.fake", "com.google.android.gmail",
            "com.google.android.g", " com.google.android.gm", "com.google.android.gm ", "COM.GOOGLE.ANDROID.GM", "app.mailwail")) {
            assertTrue(AlertParser.parse(NotificationFields(pkg, text = "Doomsday booking")).isEmpty(), "pkg=$pkg")
        }
        assertTrue(SourceFilter.isMailApp("com.google.android.gm.lite"))
    }

    @Test fun hugeInputIsCappedAndLinesLimited() {
        val huge = "x".repeat(2_000_000)
        val alerts = AlertParser.parse(
            NotificationFields("com.google.android.gm", title = huge, text = huge, bigText = huge,
                textLines = List(500) { "line $it" }),
        )
        assertTrue(alerts.all { it.subject.length <= Text.MAX_INPUT_CHARS && it.sender.length <= Text.MAX_INPUT_CHARS })
        assertEquals(1 + AlertParser.MAX_LINES, alerts.size)
    }

    @Test fun blankNotificationGivesNothing() {
        assertTrue(AlertParser.parse(NotificationFields("com.google.android.gm", title = "Gmail", text = "  ")).isEmpty())
    }
}
