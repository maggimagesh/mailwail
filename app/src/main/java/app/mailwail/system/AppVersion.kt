package app.mailwail.system

import android.content.Context
import android.content.pm.PackageManager

/** The version shown at the bottom of Home and Settings, such as "Version 1.0.11". */
object AppVersion {
    fun label(context: Context): String {
        val name = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        return if (name.isNullOrBlank()) "" else "Version $name"
    }
}
