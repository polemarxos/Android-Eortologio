package com.polemarxos.eortologio

import android.app.Application
import android.content.Context
import com.polemarxos.eortologio.data.Eortologio
import com.polemarxos.eortologio.notify.Reminders

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Reminders.createChannels(this)
        Reminders.schedule(this)
    }

    companion object {
        @Volatile private var cal: Eortologio? = null

        /** The calendar, read once from the app's assets. */
        fun calendar(context: Context): Eortologio = cal ?: synchronized(this) {
            cal ?: Eortologio { name -> context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() } }
                .also { cal = it }
        }
    }
}
