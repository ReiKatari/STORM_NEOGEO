package com.stormneogeo.emulator.ui.emulator.overlay

/**
 * Unified 3-gesture state machine for Fast Forward and Rewind on-screen hotkeys (Rule 27):
 * - Single short tap (< 260 ms): toggle latched ON/OFF.
 * - Press-and-hold (>= 260 ms): momentary active while held, turns OFF on release (never opens wheel).
 * - Fast double-tap (<= 280 ms): restores pre-tap state cleanly and opens the Circular Speed Radial Wheel.
 */
class SpeedHotkeyGestureController(
    private val isActiveProvider: () -> Boolean,
    private val onSetActive: (Boolean) -> Unit,
    private val onOpenRadialWheel: () -> Unit,
    private val onHaptic: () -> Unit = {},
    val holdThresholdMs: Long = HOLD_THRESHOLD_MS,
    val doubleTapWindowMs: Long = DOUBLE_TAP_WINDOW_MS,
) {
    private var isPressed = false
    private var pressStartMs = 0L
    private var pressToken = 0L
    private var holdActivated = false
    private var stateBeforePress = false
    private var preFirstTapActive = false
    private var lastTapUpMs = -1L
    private var isSecondTapCandidate = false

    fun onPressDown(nowMs: Long): Long {
        pressToken++
        isPressed = true
        holdActivated = false
        pressStartMs = nowMs
        stateBeforePress = isActiveProvider()
        isSecondTapCandidate = lastTapUpMs >= 0L && (nowMs - lastTapUpMs) in 0L..doubleTapWindowMs
        return pressToken
    }

    fun onHoldTimeout(token: Long) {
        if (!isPressed || token != pressToken || holdActivated) return
        holdActivated = true
        isSecondTapCandidate = false
        lastTapUpMs = -1L
        onSetActive(true)
        onHaptic()
    }

    fun onRelease(nowMs: Long) {
        if (!isPressed) return
        isPressed = false
        pressToken++
        val heldMs = (nowMs - pressStartMs).coerceAtLeast(0L)
        if (holdActivated || heldMs >= holdThresholdMs) {
            holdActivated = false
            isSecondTapCandidate = false
            lastTapUpMs = -1L
            onSetActive(false)
            return
        }
        if (isSecondTapCandidate) {
            isSecondTapCandidate = false
            lastTapUpMs = -1L
            onSetActive(preFirstTapActive)
            onHaptic()
            onOpenRadialWheel()
            return
        }
        preFirstTapActive = stateBeforePress
        onSetActive(!stateBeforePress)
        lastTapUpMs = nowMs
        onHaptic()
    }

    fun onCancel() {
        if (isPressed && holdActivated) {
            onSetActive(false)
        }
        isPressed = false
        holdActivated = false
        isSecondTapCandidate = false
        pressToken++
    }

    companion object {
        const val HOLD_THRESHOLD_MS = 260L
        const val DOUBLE_TAP_WINDOW_MS = 450L
    }
}
