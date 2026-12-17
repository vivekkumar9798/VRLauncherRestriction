package io.github.vivekkumar9798.launcher.link

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import io.github.vivekkumar9798.launcher.R
import io.github.vivekkumar9798.launcher.VRLauncher
import io.github.vivekkumar9798.launcher.model.LockState
import io.github.vivekkumar9798.launcher.ui.LauncherHomeActivity

/** Receives the launcher's own links. Any app or web page can send them, so nothing changes here without the PIN. */
internal class LinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data?.takeIf { it.isHierarchical }
        val link = uri?.let { LauncherLink.parse(it.path, it.getQueryParameter("app")) }
        val launcher = VRLauncher.get(this)
        if (link != null && launcher.isSetUp) {
            // Until setup is finished the home screen is disabled, so there is nothing to open.
            if (launcher.restore() !is LockState.SetupNeeded) handle(link, launcher)
        }
        finish()
    }

    private fun handle(link: LauncherLink, launcher: VRLauncher) = when (link) {
        LauncherLink.Home -> openHome(null, null)
        LauncherLink.Admin -> openHome(LauncherHomeActivity.REQUEST_ADMIN, null)
        is LauncherLink.Allow -> openHome(LauncherHomeActivity.REQUEST_ALLOW, link.packageName)
        is LauncherLink.Open -> {
            val app = packageManager.getLaunchIntentForPackage(link.packageName)
            if (app != null && link.packageName in launcher.visibleApps) startActivity(app)
            else Toast.makeText(this, R.string.vrlauncher_link_not_allowed, Toast.LENGTH_LONG).show()
        }
    }

    private fun openHome(request: String?, packageName: String?) = startActivity(
        Intent(this, LauncherHomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(LauncherHomeActivity.EXTRA_REQUEST, request)
            .putExtra(LauncherHomeActivity.EXTRA_APP, packageName),
    )
}
