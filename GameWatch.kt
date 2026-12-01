package ai.venice.so2

import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.accessibilityservice.AccessibilityService

class GameWatch : AccessibilityService() {
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == "com.axlebolt.standoff2" && !ScreenService.running) {
            val i = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)   // один раз подтвердить захват, дальше сервис живёт
        }
    }
    override fun onServiceConnected() {}
    override fun onInterrupt() {}
}
