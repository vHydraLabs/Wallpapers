package studio.wallpapers

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import studio.wallpapers.ui.Wallpapers

class MainActivity : ComponentActivity() {
    private var motionRate = 0f
    private val restoreRefreshRate = Runnable { preferRate(0f) }

    private fun preferRate(rate: Float) {
        val params = window.attributes
        if (params.preferredRefreshRate != rate) {
            params.preferredRefreshRate = rate
            window.attributes = params
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        window.decorView.removeCallbacks(restoreRefreshRate)
        if (!hasFocus) {
            preferRate(0f)
            return
        }
        val screen = display ?: return
        val mode = screen.mode
        motionRate = screen.supportedModes.asSequence()
            .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
            .flatMap { (it.alternativeRefreshRates.asSequence() + it.refreshRate) }
            .filter { it in 61f..120.5f }
            .maxOrNull() ?: 0f
        boostTransition()
    }

    internal fun boostTransition() {
        if (!hasWindowFocus() || motionRate == 0f) return
        window.decorView.removeCallbacks(restoreRefreshRate)
        preferRate(motionRate)
        window.decorView.postDelayed(restoreRefreshRate, 850L)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                window.decorView.removeCallbacks(restoreRefreshRate)
                preferRate(motionRate)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> boostTransition()
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        val model = androidx.lifecycle.ViewModelProvider(this)[LibraryModel::class.java]
        if (savedInstanceState == null && intent.component?.className == "$packageName.WeatherSettingsActivity") {
            model.openWeather()
        }
        setContent { Wallpapers(model) }
    }
}
