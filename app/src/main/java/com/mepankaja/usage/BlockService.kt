package com.mepankaja.usage

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class BlockService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // Never block this app, the launcher, Settings or the system UI, so the user can't get locked out.
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        val settings = Intent(Settings.ACTION_SETTINGS).resolveActivity(packageManager)?.packageName
        if (pkg == packageName || pkg == home || pkg == settings || pkg == "com.android.systemui") return
        if (getSharedPreferences("limits", MODE_PRIVATE).getLong(pkg, 0) > System.currentTimeMillis()) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            Toast.makeText(this, "Blocked by Usage Tracker", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onInterrupt() {}
}
