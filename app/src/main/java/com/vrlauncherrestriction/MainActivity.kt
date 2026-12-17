package com.vrlauncherrestriction

import android.os.Bundle
import android.view.animation.OvershootInterpolator
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.vrlauncherrestriction.databinding.ActivityMainBinding
import io.github.vivekkumar9798.launcher.VRLauncher
import io.github.vivekkumar9798.launcher.model.LockState
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val binding by lazy { ActivityMainBinding.inflate(layoutInflater) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VRLauncher.lock(this, "com.google.android.deskclock")
        enableEdgeToEdge()
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { VRLauncher.get(this@MainActivity).state.collect(::show) }
        }
    }

    private fun show(state: LockState) {
        val (title, message) = when (state) {
            LockState.FullLocked -> R.string.locked_title to R.string.locked_message
            LockState.BasicOnly -> R.string.basic_title to R.string.basic_message
            else -> R.string.open_title to R.string.open_message
        }
        binding.title.setText(title)
        binding.message.setText(message)
        binding.icon.apply {
            scaleX = 0.7f
            scaleY = 0.7f
            animate().scaleX(1f).scaleY(1f).setDuration(500).setInterpolator(OvershootInterpolator()).start()
        }
    }
}