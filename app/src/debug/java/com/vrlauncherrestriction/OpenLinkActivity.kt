package com.vrlauncherrestriction

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import io.github.vivekkumar9798.launcher.VRLauncher

/** Debug builds only. Lets scripts/lock_flow_test.py call `openLink` with a link of its choice. */
class OpenLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data ?: return finish()
        val view = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        val handlers = packageManager.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY)
        Log.i("OpenLinkHandlers", handlers.joinToString { it.activityInfo.packageName + "/" + it.activityInfo.name })
        Log.i("OpenLink", "$uri = ${VRLauncher.get(this).openLink(this, uri).name}")
        finish()
    }
}
