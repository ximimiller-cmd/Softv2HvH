package ai.venice.so2

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

data class Box(val x: Int, val y: Int, val w: Int, val h: Int, val ghost: Boolean, val target: Boolean)

class OverlayView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f }
    var boxes: List<Box> = emptyList()
    var cx = 0; var cy = 0

    override fun onDraw(canvas: Canvas) {
        val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.GREEN; strokeWidth = 3f }
        canvas.drawLine(cx - 18f, cy.toFloat(), cx + 18f, cy.toFloat(), cross)
        canvas.drawLine(cx.toFloat(), cy - 18f, cx.toFloat(), cy + 18f, cross)

        for (b in boxes) {
            p.color = when { b.target -> Color.YELLOW; b.ghost -> Color.rgb(90, 90, 255); else -> Color.rgb(30, 120, 255) }
            val h = b.h.toFloat()
            val head = floatArrayOf(b.x + b.w / 2f, b.y + h * 0.07f)
            val neck = floatArrayOf(b.x + b.w / 2f, b.y + h * 0.18f)
            val pelvis = floatArrayOf(b.x + b.w / 2f, b.y + h * 0.68f)
            canvas.drawRect(b.x.toFloat(), b.y.toFloat(), (b.x + b.w).toFloat(), (b.y + b.h).toFloat(), p)
            canvas.drawCircle(head[0], head[1], h * 0.07f, p)
            canvas.drawLine(neck[0], neck[1], pelvis[0], pelvis[1], p)
            canvas.drawLine(neck[0], neck[1], b.x.toFloat(), neck[1] + h * 0.05f, p)
            canvas.drawLine(neck[0], neck[1], (b.x + b.w).toFloat(), neck[1] + h * 0.05f, p)
            canvas.drawLine(pelvis[0], pelvis[1], b.x + b.w * 0.25f, (b.y + b.h).toFloat(), p)
            canvas.drawLine(pelvis[0], pelvis[1], b.x + b.w * 0.75f, (b.y + b.h).toFloat(), p)
        }
    }
}
