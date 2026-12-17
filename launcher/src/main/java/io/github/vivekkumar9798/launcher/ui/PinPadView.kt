package io.github.vivekkumar9798.launcher.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.vivekkumar9798.launcher.R

/** A number pad with one dot per digit. The PIN is never shown. */
internal class PinPadView(context: Context, attributes: AttributeSet? = null) : LinearLayout(context, attributes) {
    var onDone: (String) -> Unit = {}

    private val digits = StringBuilder()
    private val dots = LinearLayout(context).apply { gravity = Gravity.CENTER }
    private val pulse = ObjectAnimator.ofFloat(dots, View.ALPHA, 1f, 0.3f).apply {
        duration = 450
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
    }

    /** While true the pad ignores taps and the dots pulse. */
    var busy = false
        set(value) {
            field = value
            if (value) pulse.start() else pulse.cancel().also { dots.alpha = 1f }
        }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(dots, LayoutParams(LayoutParams.MATCH_PARENT, dp(44)))
        val keys = GridLayout(context).apply { columnCount = 3 }
        for (digit in "123456789") keys.addView(digitKey(digit), keyParams())
        keys.addView(iconKey(R.drawable.vrlauncher_ic_backspace, R.string.vrlauncher_key_delete, R.drawable.vrlauncher_key) { delete() }, keyParams())
        keys.addView(digitKey('0'), keyParams())
        val done = iconKey(R.drawable.vrlauncher_ic_check, R.string.vrlauncher_key_done, R.drawable.vrlauncher_key_accent) { onDone(digits.toString()) }
        done.id = R.id.vrlauncher_done
        done.setColorFilter(context.getColor(R.color.vrlauncher_on_accent))
        keys.addView(done, keyParams())
        addView(keys, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        describe()
    }

    fun clear() {
        digits.clear()
        dots.removeAllViews()
        describe()
    }

    /** Shakes the dots and empties the pad. */
    fun reject() {
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val step = dp(12).toFloat()
        ObjectAnimator.ofFloat(dots, View.TRANSLATION_X, 0f, -step, step, -step, step, -step / 2, 0f).apply {
            duration = 380
            start()
        }
        postDelayed(::clear, 380)
    }

    private fun add(digit: Char) {
        if (digits.length == MAX_DIGITS) return
        digits.append(digit)
        val dot = View(context).apply {
            setBackgroundResource(R.drawable.vrlauncher_accent_circle)
            scaleX = 0f
            scaleY = 0f
        }
        dots.addView(dot, LayoutParams(dp(14), dp(14)).apply { setMargins(dp(5), 0, dp(5), 0) })
        dot.animate().scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(OvershootInterpolator(3f)).start()
        describe()
    }

    private fun delete() {
        if (digits.isEmpty()) return
        digits.setLength(digits.length - 1)
        dots.removeViewAt(dots.childCount - 1)
        describe()
    }

    private fun describe() {
        dots.contentDescription =
            resources.getQuantityString(R.plurals.vrlauncher_digits_entered, digits.length, digits.length)
    }

    private fun digitKey(digit: Char) = TextView(context).apply {
        text = digit.toString()
        textSize = 28f
        gravity = Gravity.CENTER
        setTextColor(context.getColor(R.color.vrlauncher_text))
        setBackgroundResource(R.drawable.vrlauncher_key)
        onTap { add(digit) }
    }

    private fun iconKey(icon: Int, label: Int, background: Int, action: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = context.getString(label)
        setBackgroundResource(background)
        onTap(action)
    }

    private fun View.onTap(action: () -> Unit) {
        stateListAnimator = android.animation.AnimatorInflater.loadStateListAnimator(context, R.animator.vrlauncher_press)
        setOnClickListener {
            if (busy) return@setOnClickListener
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            action()
        }
    }

    private fun keyParams() = GridLayout.LayoutParams().apply {
        width = dp(72)
        height = dp(72)
        setMargins(dp(10), dp(7), dp(10), dp(7))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDetachedFromWindow() {
        pulse.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val MAX_DIGITS = 12
    }
}
