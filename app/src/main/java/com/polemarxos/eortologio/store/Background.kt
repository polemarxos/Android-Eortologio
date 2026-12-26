package com.polemarxos.eortologio.store

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Battery savers (above all on Xiaomi / HyperOS) stop the midnight update of the widgets and the reminders when
 * the app is not running. These open the phone's own pages where the user lets the app run in the background.
 */
object Background {
    val isXiaomi: Boolean get() = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

    fun batteryFree(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Android's own question «Να επιτρέπεται να εκτελείται στο παρασκήνιο;». */
    @SuppressLint("BatteryLife")
    fun askBattery(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        if (!start(context, direct)) start(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) || appDetails(context)
    }

    /** Xiaomi «Αυτόματη εκκίνηση»; if that page isn't there, the app's info page. */
    fun openAutostart(context: Context) {
        val pages = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.miui.securitycenter", "com.miui.powercenter.PowerSettings"),
        )
        for (c in pages) if (start(context, Intent().setComponent(c))) return
        appDetails(context)
    }

    fun appDetails(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))

    private fun start(context: Context, i: Intent): Boolean =
        runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
}
