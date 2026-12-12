package uz.bakhrom.app.voicerecorder

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Intentionally empty. Android 10+ gives ordinary apps silence from the microphone while a
 * phone call is active; apps with an enabled accessibility service are exempt from that rule.
 * The service handles no events and cannot read window content.
 */
class CallAccessService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    companion object {
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            val me = ComponentName(context, CallAccessService::class.java).flattenToString()
            return enabled?.split(':')?.any { it.equals(me, ignoreCase = true) } == true
        }
    }
}
