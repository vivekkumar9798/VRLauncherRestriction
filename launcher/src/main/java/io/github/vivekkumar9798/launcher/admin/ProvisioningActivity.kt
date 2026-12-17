package io.github.vivekkumar9798.launcher.admin

import android.annotation.SuppressLint
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.os.Bundle

/** Answers the questions Android 12 and later ask an app during QR code setup. */
@SuppressLint("InlinedApi") // Only Android 10 and later sends these actions.
internal class ProvisioningActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val answer = Intent()
        if (intent.action == DevicePolicyManager.ACTION_GET_PROVISIONING_MODE) {
            answer.putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_MODE,
                DevicePolicyManager.PROVISIONING_MODE_FULLY_MANAGED_DEVICE,
            )
        }
        setResult(RESULT_OK, answer)
        finish()
    }
}
