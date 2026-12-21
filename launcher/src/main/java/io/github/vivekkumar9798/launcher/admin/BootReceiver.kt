package io.github.vivekkumar9798.launcher.admin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.vivekkumar9798.launcher.VRLauncher
import io.github.vivekkumar9798.launcher.ui.LauncherHomeActivity

/**
 * Opens our home screen once the phone has started, in case Android opened another one.
 *
 * Our home screen supports direct boot, so Android normally opens it first. This covers a host app that
 * turned direct boot off for it: the phone's own launcher then opens first, and not every one hands over.
 * Device Owner apps may start activities from the background.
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
