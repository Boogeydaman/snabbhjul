package se.snabbhjul.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Startar fliken igen när telefonen startas om eller appen uppdateras. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (context.prefs.getBoolean("on", false) && Settings.canDrawOverlays(context)) {
            WheelService.start(context)
        }
    }
}
