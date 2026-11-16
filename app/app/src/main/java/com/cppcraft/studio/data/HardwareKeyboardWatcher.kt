package com.cppcraft.studio.data

import android.content.Context
import android.content.res.Configuration
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice

/**
 * Tracks physical keyboards (USB / Bluetooth / emulator) so the editor can drop
 * the soft IME while a real keyboard is attached. Watches hot-plug events, which
 * matters for Bluetooth keyboards connected after the app started.
 */
class HardwareKeyboardWatcher(context: Context) {
    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private var listener: InputManager.InputDeviceListener? = null

    fun isConnected(): Boolean {
        for (id in inputManager.inputDeviceIds) {
            val device = inputManager.getInputDevice(id) ?: continue
            // Touch panels report a KEYBOARD source on some devices; a real keyboard
            // is QWERTY/12-key and does not include a touchscreen source.
            if (device.sources and InputDevice.SOURCE_KEYBOARD == 0) continue
            if (device.sources and InputDevice.SOURCE_TOUCHSCREEN != 0) continue
            val type = device.keyboardType
            if (type != Configuration.KEYBOARD_QWERTY && type != Configuration.KEYBOARD_12KEY) continue
            return true
        }
        return false
    }

    fun start(onChange: (Boolean) -> Unit) {
        stop()
        val callback = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = onChange(isConnected())
            override fun onInputDeviceRemoved(deviceId: Int) = onChange(isConnected())
            override fun onInputDeviceChanged(deviceId: Int) = onChange(isConnected())
        }
        listener = callback
        inputManager.registerInputDeviceListener(callback, Handler(Looper.getMainLooper()))
    }

    fun stop() {
        listener?.let { inputManager.unregisterInputDeviceListener(it) }
        listener = null
    }
}
