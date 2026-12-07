package app.mailwail.system

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * The maker's two profile links in the footer. They open in the phone's
 * browser; MailWail itself has no internet access and adds nothing to them.
 * The build's security check allows these two exact addresses and no others.
 */
object ProfileLinks {
    const val GITHUB = "https://github.com/maggimagesh"
    const val LINKEDIN = "https://www.linkedin.com/in/magesh-kumar-a-t-35782b184/"

    fun open(context: Context, url: String) {
        require(url == GITHUB || url == LINKEDIN) { "Only the two profile links can be opened" }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No browser found on this phone", Toast.LENGTH_SHORT).show()
        }
    }
}
