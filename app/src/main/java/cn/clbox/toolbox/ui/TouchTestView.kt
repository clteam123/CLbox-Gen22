package cn.clbox.toolbox.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

class TouchTestView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var x = -1f
    private var y = -1f
    private var count = 0
    private val density = context.resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFFFFFFFF.toInt())
        paint.color = 0xFF26324A.toInt()
        paint.textSize = 14f * density
        paint.isFakeBoldText = true
        canvas.drawText("触摸测试区域", 14f * density, 24f * density, paint)
        paint.textSize = 11f * density
        paint.isFakeBoldText = false
        paint.color = 0xFF75809A.toInt()
        canvas.drawText("触摸次数：$count", 14f * density, 45f * density, paint)
        if (x >= 0f && y >= 0f) {
            paint.color = 0xFF627EF7.toInt()
            canvas.drawCircle(x, y, max(7f, 10f * density), paint)
            paint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(x, y, max(2f, 3f * density), paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                count++
                x = event.x
                y = event.y
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                x = event.x
                y = event.y
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                x = event.x
                y = event.y
                invalidate()
                return true
            }
        }
        return true
    }
}
