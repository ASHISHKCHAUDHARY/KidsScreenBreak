package com.ashish.kidsscreenbreak.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager

object AppLabels {
    fun labelFor(context: Context, packageName: String): String {
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    fun homeLauncherPackages(context: Context): Set<String> {
        val found = mutableSetOf(
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher",
            "com.google.android.apps.tv.launcherx",
            "com.android.tvlauncher",
            "com.gathin.tvhome",
        )
        query(
            context.packageManager,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            found,
        )
        return found
    }

    fun launchablePackages(context: Context): Set<String> {
        val found = mutableSetOf<String>()
        val pm = context.packageManager
        query(pm, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), found)
        query(pm, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), found)
        found.removeAll(homeLauncherPackages(context))
        found.remove("com.ashish.kidsscreenbreak")
        return found
    }

    fun imePackages(context: Context): Set<String> {
        return try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.inputMethodList.map { it.packageName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun query(pm: PackageManager, intent: Intent, into: MutableSet<String>) {
        try {
            pm.queryIntentActivities(intent, 0).forEach { into += it.activityInfo.packageName }
        } catch (_: Exception) {
        }
    }
}
