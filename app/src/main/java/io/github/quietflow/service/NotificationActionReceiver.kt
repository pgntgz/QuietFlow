package io.github.quietflow.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val serviceIntent = Intent(context, HeadsetService::class.java).apply {
            action = intent.action
            if (intent.hasExtra(HeadsetService.EXTRA_NOISE_CODE)) {
                putExtra(
                    HeadsetService.EXTRA_NOISE_CODE,
                    intent.getIntExtra(HeadsetService.EXTRA_NOISE_CODE, -1),
                )
            }
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}
