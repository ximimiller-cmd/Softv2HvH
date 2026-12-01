ROOT=~/Softv2HvH
cat > "$ROOT/app/src/main/java/ai/venice/so2/AimAccessibility.kt" <<'EOF'
package ai.venice.so2

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class AimAccessibility : AccessibilityService() {
    companion object {
        @Volatile var inst: AimAccessibility? = null

        fun swipe(x1: Int, y1: Int, x2: Int, y2: Int) {
            val s = inst ?: return
            val p = Path().apply {
                moveTo(x1.toFloat(), y1.toFloat())
                lineTo(x2.toFloat(), y2.toFloat())
            }
            s.dispatchGesture(
                GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(p, 0, 45))
                    .build(), null, null
            )
        }

        fun tap(x: Int, y: Int) {
            val s = inst ?: return
            val p = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
            s.dispatchGesture(
                GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(p, 0, 40))
                    .build(), null, null
            )
        }
    }

    override fun onServiceConnected() { inst = this }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
EOF
