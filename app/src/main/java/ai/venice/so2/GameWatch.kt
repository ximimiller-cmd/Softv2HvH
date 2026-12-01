ROOT=~/Softv2HvH
cat > "$ROOT/app/src/main/java/ai/venice/so2/GameWatch.kt" <<'EOF'
package ai.venice.so2

import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.accessibilityservice.AccessibilityService

class GameWatch : AccessibilityService() {
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == "com.axlebolt.standoff2" && !ScreenService.running) {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
    override fun onServiceConnected() {}
    override fun onInterrupt() {}
}
EOF
