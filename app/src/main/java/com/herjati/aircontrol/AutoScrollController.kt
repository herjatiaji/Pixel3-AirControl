package com.herjati.aircontrol

import android.os.Handler
import android.os.Looper

class AutoScrollController(
    private val config: ControlConfig,
    private val onScrollStep: (mode: AutoScrollMode) -> Unit,
    private val onStateChanged: (mode: AutoScrollMode) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    var currentMode: AutoScrollMode = AutoScrollMode.OFF
        private set

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (currentMode == AutoScrollMode.OFF) return
            onScrollStep(currentMode)
            val delayMs = when (currentMode) {
                AutoScrollMode.REELS_SWIPE -> config.reelsIntervalSec * 1000L
                AutoScrollMode.READ_SMOOTH -> config.readIntervalSec * 1000L
                AutoScrollMode.OFF -> return
            }
            handler.postDelayed(this, delayMs)
        }
    }

    fun start(mode: AutoScrollMode) {
        stop()
        if (mode == AutoScrollMode.OFF) return
        currentMode = mode
        onStateChanged(mode)
        val initialDelay = if (mode == AutoScrollMode.REELS_SWIPE) 1500L else 900L
        handler.postDelayed(tickRunnable, initialDelay)
    }

    fun toggle(preferredMode: AutoScrollMode = AutoScrollMode.READ_SMOOTH) {
        if (currentMode == AutoScrollMode.OFF) {
            start(preferredMode)
        } else {
            stop()
        }
    }

    fun stop() {
        handler.removeCallbacks(tickRunnable)
        if (currentMode != AutoScrollMode.OFF) {
            currentMode = AutoScrollMode.OFF
            onStateChanged(AutoScrollMode.OFF)
        }
    }
}
