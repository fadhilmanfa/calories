package com.muhammadfadhil0.calories.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** Android 8+ asks per app before it may install APKs; older versions use the installer's own prompt. */
fun canInstallUpdates(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

/** Opens Calories' own "Allow from this source" switch, falling back for ROMs that lack that screen. */
fun openInstallSettings(context: Context) {
    val pkg = Uri.parse("package:${context.packageName}")
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg))
            add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))
        }
        add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
    }
    for (intent in candidates) {
        val opened = runCatching {
            context.startActivity(intent)
        }.isSuccess
        if (opened) return
    }
}
