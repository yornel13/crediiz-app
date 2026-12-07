package com.project.vortex.callsagent.presentation.postcall.whatsapp

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

/**
 * Opens WhatsApp on a prepared chat. Package visibility for both apps is
 * declared in the manifest (`<queries>`), required since API 30 to see them.
 */
object WhatsAppLauncher {

    private val PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun isInstalled(context: Context): Boolean = PACKAGES.any { context.isInstalled(it) }

    /** False when no app could take the link (e.g. WhatsApp removed meanwhile). */
    fun open(context: Context, link: String): Boolean =
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        }

    private fun Context.isInstalled(packageName: String): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
}
