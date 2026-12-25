package com.eurekatv.app.detection

class RemoteShortcutDetector(
    private val doublePressWindowMs: Long = 550L,
    private val triggerCooldownMs: Long = 1_500L
) {
    private var lastKeyDownMs: Long = -1L
    private var lastTriggerMs: Long = -1L

    fun onTargetKeyDown(nowMs: Long): Boolean {
        if (lastTriggerMs >= 0L && (nowMs - lastTriggerMs) < triggerCooldownMs) {
            return false
        }
        if (lastKeyDownMs >= 0L && (nowMs - lastKeyDownMs) in 1L..doublePressWindowMs) {
            lastKeyDownMs = -1L
            lastTriggerMs = nowMs
            return true
        }
        lastKeyDownMs = nowMs
        return false
    }

    fun reset() {
        lastKeyDownMs = -1L
    }
}
