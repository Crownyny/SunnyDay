package com.apppao.couplecanvas.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** Vuelve a levantar el servicio al reiniciar el teléfono si hay una sala. */
class PaoBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences("pao_preferences", Context.MODE_PRIVATE)
        val room = prefs.getString("room_code", null)
        if (room.isNullOrBlank()) return
        if (!prefs.getBoolean("keep_alive", true)) return

        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, KeepAliveService::class.java)
            )
        }
    }
}
