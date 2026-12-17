package io.github.vivekkumar9798.launcher.ui

import android.annotation.TargetApi
import android.app.Activity
import android.app.Dialog
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import io.github.vivekkumar9798.launcher.R
import io.github.vivekkumar9798.launcher.VRLauncher
import io.github.vivekkumar9798.launcher.databinding.VrlauncherSheetButtonBinding
import io.github.vivekkumar9798.launcher.databinding.VrlauncherSheetContentBinding
import io.github.vivekkumar9798.launcher.databinding.VrlauncherSheetRowBinding

/** A panel that slides up from the bottom edge. */
internal class Sheet(private val activity: Activity, title: String, message: String? = null) {
    private val dialog = Dialog(activity, R.style.vrlauncher_Sheet)
    private val binding = VrlauncherSheetContentBinding.inflate(activity.layoutInflater)
    private val body get() = binding.vrlauncherSheetBody

    init {
        dialog.setContentView(binding.root)
        binding.vrlauncherTitle.text = title
        setMessage(message)
    }

    fun setMessage(text: String?) {
        binding.vrlauncherMessage.text = text
        binding.vrlauncherMessage.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    fun add(view: View) = apply { body.addView(view) }

    /** One of several options. The current one has a check mark. */
    fun choice(label: String, isCurrent: Boolean, action: () -> Unit) =
        row(if (isCurrent) R.drawable.vrlauncher_ic_check else R.drawable.vrlauncher_ic_blank, label, action)

    fun row(icon: Int, label: String, action: () -> Unit) = apply {
        val row = VrlauncherSheetRowBinding.inflate(activity.layoutInflater, body, false).root
        row.text = label
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        row.setOnClickListener { dismiss(); action() }
        body.addView(row)
    }

    fun button(label: Int, action: () -> Unit) = apply {
        val button = VrlauncherSheetButtonBinding.inflate(activity.layoutInflater, body, false).root
        button.setText(label)
        button.setOnClickListener { dismiss(); action() }
        body.addView(button)
    }

    fun secure() = apply { dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }

    fun show() = apply {
        dialog.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) drawBehindNavigationBar(this)
        }
        dialog.show()
        if (VRLauncher.get(activity).isFullyLocked) dialog.window?.setSystemBarsHidden(true)
    }

    fun dismiss() = dialog.dismiss()

    @TargetApi(Build.VERSION_CODES.R)
    private fun drawBehindNavigationBar(window: Window) {
        window.attributes = window.attributes.apply { fitInsetsTypes = WindowInsets.Type.statusBars() }
        val padding = body.paddingBottom
        body.setOnApplyWindowInsetsListener { view, insets ->
            val bar = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, padding + bar)
            insets
        }
    }
}
