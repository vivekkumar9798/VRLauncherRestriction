package io.github.vivekkumar9798.launcher.admin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.vivekkumar9798.launcher.VRLauncher
import io.github.vivekkumar9798.launcher.ui.LauncherHomeActivity

/**
 * Opens our home screen as soon as the phone has started, so a full lock comes back by itself.
 *
 * Before the user's storage is unlocked, Android can only start a launcher that supports direct boot,
 * so the phone's own launcher opens first. Some hand over to the default home app afterwards, but late
 * and not on every phone. Device Owner apps may start activities from the background.
 */
internal class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!VRLauncher.get(context).shouldOpenHomeAfterBoot) return
        context.startActivity(
            Intent(context, LauncherHomeActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
