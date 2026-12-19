package com.sspro

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UpdateActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_UPDATE_NOW = "com.sspro.ACTION_UPDATE_NOW"
        const val ACTION_UPDATE_LATER = "com.sspro.ACTION_UPDATE_LATER"
        const val EXTRA_UPDATE_URL = "extra_update_url"
        const val EXTRA_UPDATE_VERSION = "extra_update_version"
        const val UPDATE_NOTIFICATION_ID = 2
    }

    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(UPDATE_NOTIFICATION_ID)

        when (intent.action) {
            ACTION_UPDATE_NOW -> {
                val url = intent.getStringExtra(EXTRA_UPDATE_URL) ?: return
                val version = intent.getStringExtra(EXTRA_UPDATE_VERSION) ?: ""
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_UPDATE_URL, url)
                    putExtra(EXTRA_UPDATE_VERSION, version)
                }
                context.startActivity(openIntent)
            }
            ACTION_UPDATE_LATER -> {
                // Notification dismissed by user
            }
        }
    }
}
