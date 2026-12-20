package cn.clbox.toolbox.ui

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.widget.ScrollView
import kotlin.math.abs

class ElasticScrollView(context: Context) : ScrollView(context) {
    var effectsEnabled = true
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private val maxPull = 28f * resources.displayMetrics.density

    init {
        isFillViewport = true
        overScrollMode = View.OVER_SCROLL_NEVER
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val content = getChildAt(0)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastY = event.y
                downX = event.x
                downY = event.y
                content?.let { it.animate().cancel(); it.translationY = 0f }
            }
            MotionEvent.ACTION_MOVE -> {
                val delta = event.y - lastY
                if (effectsEnabled && abs(event.y-downY) > abs(event.x-downX) * 1.2f) {
                    content?.let {
                        if ((!canScrollVertically(-1) && delta > 0) || (!canScrollVertically(1) && delta < 0)) {
                            it.translationY = (it.translationY + delta * 0.18f).coerceIn(-maxPull,maxPull)
                        } else it.translationY *= 0.65f
                    }
                }
                lastY = event.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                content?.let {
                    if (effectsEnabled) it.animate().translationY(0f).setDuration(210L).start()
                    else it.translationY = 0f
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }
}
