package app.mailwail.listen

import android.app.Notification
import app.mailwail.core.NotificationFields

/** Copies the plain text out of a notification. Never throws. */
object NotificationText {
    fun from(packageName: String?, notification: Notification?): NotificationFields? {
        if (packageName == null || notification == null) return null
        return try {
            val e = notification.extras ?: return null
            fun text(key: String): String? = try {
                e.getCharSequence(key)?.toString()
            } catch (_: RuntimeException) {
                null
            }
            val lines = try {
                e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.mapNotNull { it?.toString() }
            } catch (_: RuntimeException) {
                null
            }.orEmpty()
            NotificationFields(
                packageName = packageName,
                title = text(Notification.EXTRA_TITLE) ?: text(Notification.EXTRA_TITLE_BIG),
                text = text(Notification.EXTRA_TEXT),
                bigText = text(Notification.EXTRA_BIG_TEXT),
                subText = text(Notification.EXTRA_SUB_TEXT),
                textLines = lines,
                isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            )
        } catch (_: RuntimeException) {
            null // a malformed notification from another app must never crash MailWail
        }
    }
}
