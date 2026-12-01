ROOT=~/Softv2HvH
cat > "$ROOT/app/src/main/java/ai/venice/so2/OverlayView.kt" <<'EOF'
package ai.venice.so2

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

data class Box(val x: Int, val y: Int, val w: Int, val h: Int, val ghost: Boolean = false, val target: Boolean = false)

class OverlayView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GREEN
        strokeWidth = 3f
    }
    @Volatile var boxes: List<Box> = emptyList()
    @Volatile var cx = 0
    @Volatile var cy = 0

    override fun onDraw(canvas: Canvas) {
        canvas.drawLine(cx - 18f, cy.toFloat(), cx + 18f, cy.toFloat(), cross)
        canvas.drawLine(cx.toFloat(), cy - 18f, cx.toFloat(), cy + 18f, cross)

        for (b in boxes) {
            p.color = when {
                b.target -> Color.YELLOW
                b.ghost -> Color.rgb(90, 90, 255)
                else -> Color.rgb(30, 120, 255)
            }
            val h = b.h.toFloat()
            val mx = b.x + b.w / 2f
            val headY = b.y + h * 0.07f
            val neckY = b.y + h * 0.18f
            val pelvisY = b.y + h * 0.68f
            val bottomY = b.y + b.h.toFloat()

            canvas.drawRect(b.x.toFloat(), b.y.toFloat(), (b.x + b.w).toFloat(), bottomY, p)
            canvas.drawCircle(mx, headY, h * 0.07f, p)
            canvas.drawLine(mx, neckY, mx, pelvisY, p)
            canvas.drawLine(mx, neckY, b.x.toFloat(), neckY + h * 0.05f, p)
            canvas.drawLine(mx, neckY, (b.x + b.w).toFloat(), neckY + h * 0.05f, p)
            canvas.drawLine(mx, pelvisY, b.x + b.w * 0.25f, bottomY, p)
            canvas.drawLine(mx, pelvisY, b.x + b.w * 0.75f, bottomY, p)
        }
    }
}
EOF
