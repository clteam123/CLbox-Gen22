package cn.clbox.toolbox.ui

import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import kotlin.math.abs

/** Keep the hit-test coordinate space stable: move only the child, not the host. */
class SwipeHost(context: Context) : FrameLayout(context) {
    var onSwipe: ((Float) -> Boolean)? = null
    var effectsEnabled = true
    private var downX = 0f
    private var downY = 0f
    private var horizontal = false
    private var eligible = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val density = resources.displayMetrics.density

    private fun hitsInteractive(view: View, x: Int, y: Int): Boolean {
        if (view.visibility != View.VISIBLE) return false
        val rect = Rect()
        if (!view.getGlobalVisibleRect(rect) || !rect.contains(x, y)) return false
        if (view is EditText || view is HorizontalScrollView || view is TouchTestView) return true
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) if (hitsInteractive(view.getChildAt(i), x, y)) return true
        }
        return false
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                horizontal = false
                getChildAt(0)?.let { it.animate().cancel(); it.translationX = 0f; it.alpha = 1f }
                eligible = !hitsInteractive(this, event.rawX.toInt(), event.rawY.toInt())
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (eligible && abs(dy) > slop && abs(dy) > abs(dx)) eligible = false
                if (eligible && abs(dx) > slop && abs(dx) > abs(dy) * 1.5f) {
                    horizontal = true
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val child = getChildAt(0)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                if (eligible && abs(dx) > slop && abs(dx) > abs(event.y-downY)*1.5f) horizontal = true
                if (horizontal && effectsEnabled) {
                    child?.translationX = (dx * 0.19f).coerceIn(-32f*density, 32f*density)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = event.x - downX
                child?.let {
                    if (effectsEnabled) it.animate().translationX(0f).setDuration(190L).start()
                    else it.translationX = 0f
                }
                if (event.actionMasked == MotionEvent.ACTION_UP && horizontal &&
                    abs(dx) >= maxOf(slop*3f, width*0.19f)) {
                    onSwipe?.invoke(dx)
                }
                horizontal = false
                return true
            }
        }
        return true
    }
}
