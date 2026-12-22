package com.herjati.aircontrol

import java.lang.ref.WeakReference

object AirControlBridge {
    private var serviceRef: WeakReference<AirControlAccessibilityService>? = null
    private var uiListenerRef: WeakReference<() -> Unit>? = null

    fun attachService(service: AirControlAccessibilityService) {
        serviceRef = WeakReference(service)
        notifyUi()
    }

    fun detachService() {
        serviceRef = null
        notifyUi()
    }

    fun getService(): AirControlAccessibilityService? = serviceRef?.get()

    fun setUiListener(listener: (() -> Unit)?) {
        uiListenerRef = if (listener != null) WeakReference(listener) else null
    }

    fun notifyUi() {
        uiListenerRef?.get()?.invoke()
    }
}
