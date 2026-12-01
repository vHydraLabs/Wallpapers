package studio.wallpapers.weather

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface

/** Gravity projected onto the display, relative to the pose in which the view opened. */
internal class WindowTilt(context: Context, private val displayId: Int = Display.DEFAULT_DISPLAY) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val displays = context.getSystemService(DisplayManager::class.java)
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var listening = false
    private var rotation = -1
    private var referenceX = 0f
    private var referenceY = 0f
    @Volatile var x = 0f
        private set
    @Volatile var y = 0f
        private set

    @Synchronized fun track(enable: Boolean) {
        if (sensor == null || enable == listening) return
        rotation = -1
        x = 0f
        y = 0f
        if (enable) listening = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        else {
            listening = false
            manager.unregisterListener(this)
        }
    }

    @Synchronized override fun onSensorChanged(event: SensorEvent) {
        if (!listening) return
        val orientation = displays.getDisplay(displayId)?.rotation ?: Surface.ROTATION_0
        val gx = event.values[0]/SensorManager.GRAVITY_EARTH
        val gy = event.values[1]/SensorManager.GRAVITY_EARTH
        val horizontal = when (orientation) {
            Surface.ROTATION_90 -> -gy
            Surface.ROTATION_180 -> -gx
            Surface.ROTATION_270 -> gy
            else -> gx
        }
        val vertical = when (orientation) {
            Surface.ROTATION_90 -> -gx
            Surface.ROTATION_180 -> gy
            Surface.ROTATION_270 -> gx
            else -> -gy
        }
        if (rotation != orientation) {
            rotation = orientation
            referenceX = horizontal
            referenceY = vertical
            x = 0f
            y = 0f
        }
        x += .19f*(((horizontal-referenceX)*2.2f).coerceIn(-1f,1f)-x)
        y += .19f*(((vertical-referenceY)*2.2f).coerceIn(-1f,1f)-y)
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
