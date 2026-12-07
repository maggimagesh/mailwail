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
                text = "Example bookings open at Venue A for 1 Jan",
                bigText = "Example bookings open at Venue A for 1 Jan\nBook now, shows are filling fast",
                subText = "me@example.com",
            ),
        )
        assertEquals(1, alerts.size)
        assertEquals("Magesh", alerts[0].sender)
        assertEquals("Example bookings open at Venue A for 1 Jan", alerts[0].subject)
        assertEquals("Book now, shows are filling fast", alerts[0].preview)
    }

    @Test fun gmailSummaryOfSeveralMails() {
        val alerts = AlertParser.parse(
            NotificationFields(
                packageName = "com.google.android.gm",
                title = "2 new messages",
                textLines = listOf("Magesh   Example bookings open", "Bank   Your statement"),
                isGroupSummary = true,
            ),
        )
        assertEquals(listOf("Magesh   Example bookings open", "Bank   Your statement"), alerts.map { it.subject })
    }

    @Test fun bigTextOnly() {
        val alerts = AlertParser.parse(NotificationFields("com.google.android.gm", bigText = "\n\nExample booking\nrest"))
        assertEquals("Example booking", alerts.single().subject)
    }

    @Test fun otherAppsGiveNothing() {
        for (pkg in listOf(null, "", "com.whatsapp", "com.google.android.gm.fake", "com.google.android.gmail",
            "com.google.android.g", " com.google.android.gm", "com.google.android.gm ", "COM.GOOGLE.ANDROID.GM", "app.mailwail")) {
            assertTrue(AlertParser.parse(NotificationFields(pkg, text = "Example booking")).isEmpty(), "pkg=$pkg")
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
