package io.github.vivekkumar9798.launcher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.widget.ImageView
import io.github.vivekkumar9798.launcher.R

/** An icon that must be held. A ring fills while it is held, then the long click listener runs. */
internal class HoldButton(context: Context, attributes: AttributeSet? = null) : ImageView(context, attributes) {
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private val stroke = 3 * resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = context.getColor(R.color.vrlauncher_accent)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> animateTo(1f, HOLD_MILLIS)
            MotionEvent.ACTION_UP -> {
                performClick()
                animateTo(0f, RELEASE_MILLIS)
            }
            MotionEvent.ACTION_CANCEL -> animateTo(0f, RELEASE_MILLIS)
        }
        return true
    }

    /** A short tap does nothing but is still reported to accessibility services. */
    override fun performClick(): Boolean = super.performClick()

    private fun animateTo(target: Float, time: Long) {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = time
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            if (target == 1f) addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    performLongClick()
                    animateTo(0f, RELEASE_MILLIS)
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (progress > 0f) {
            canvas.drawArc(stroke, stroke, width - stroke, height - stroke, -90f, 360 * progress, false, ring)
        }
    }

    override fun onDetachedFromWindow() {
        animator?.removeAllListeners()
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val HOLD_MILLIS = 800L
        const val RELEASE_MILLIS = 200L
    }
}
