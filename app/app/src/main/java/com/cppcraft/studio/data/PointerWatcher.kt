package com.cppcraft.studio.data

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice

/** Tracks mouse / trackpad / trackball presence (hot-plug aware). */
class PointerWatcher(context: Context) {
    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private var listener: InputManager.InputDeviceListener? = null

    fun isPointerConnected(): Boolean {
        for (id in inputManager.inputDeviceIds) {
            val device = inputManager.getInputDevice(id) ?: continue
            val sources = device.sources
            if (sources and InputDevice.SOURCE_MOUSE != 0) return true
            if (sources and InputDevice.SOURCE_TOUCHPAD != 0) return true
            if (sources and InputDevice.SOURCE_TRACKBALL != 0) return true
        }
        return false
    }

    fun start(onChange: (Boolean) -> Unit) {
        stop()
        val callback = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = onChange(isPointerConnected())
            override fun onInputDeviceRemoved(deviceId: Int) = onChange(isPointerConnected())
            override fun onInputDeviceChanged(deviceId: Int) = onChange(isPointerConnected())
        }
        listener = callback
        inputManager.registerInputDeviceListener(callback, Handler(Looper.getMainLooper()))
    }

    fun stop() {
        listener?.let { inputManager.unregisterInputDeviceListener(it) }
        listener = null
    }
}
