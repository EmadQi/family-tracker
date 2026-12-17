package io.github.emadqi.familytracker

import android.content.Context

object BuildConfigInfo {
    fun versionName(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }
}
