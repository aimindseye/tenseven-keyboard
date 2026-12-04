package io.github.aimindseye.tenseven.keyboard.ime

import android.view.InputDevice
import android.view.MotionEvent

/** Last touch-surface sample seen by this app, so the setup wizard can show whether the phone delivers it. */
object TouchpadProbe {
    @Volatile
    var last: String? = null

    fun isTouchSurface(source: Int): Boolean = (source and InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD

    fun record(e: MotionEvent) {
        if (!isTouchSurface(e.source)) return
        last = describe(e.device?.name, e.source, e.actionMasked, e.x, e.y)
    }

    fun describe(
        deviceName: String?,
        source: Int,
        action: Int,
        x: Float,
        y: Float,
    ): String = "${deviceName ?: "?"} source=0x${source.toString(16)} action=$action x=${x.toInt()} y=${y.toInt()}"
}
