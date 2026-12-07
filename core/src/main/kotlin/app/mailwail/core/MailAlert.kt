package app.mailwail.core

/** What one mail alert on the phone says, as far as MailWail can see it. */
data class MailAlert(
    val sourcePackage: String,
    val sender: String,
    val subject: String,
    val preview: String,
    /** A line of Gmail's "N new messages" summary ("Sender  Subject"), not a mail's own alert. */
    val fromSummary: Boolean = false,
)

/**
 * The plain text of a notification, copied out of Android's extras.
 * Kept free of Android types so the parsing can be tested on any JVM.
 */
data class NotificationFields(
    val packageName: String?,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null,
    val textLines: List<String> = emptyList(),
    val isGroupSummary: Boolean = false,
)
