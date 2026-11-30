package studio.wallpapers.widget

import android.animation.ObjectAnimator
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.*
import studio.wallpapers.MainActivity
import studio.wallpapers.R
import kotlin.math.roundToInt

class HoldActivity : Activity() {
    private lateinit var hold: Button
    private lateinit var progress: ProgressBar
    private var animation: ObjectAnimator? = null
    private val open = Runnable {
        if (hasWindowFocus() && !isFinishing) {
            startActivity(Intent.makeMainActivity(ComponentName(this, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Wallpapers"
        setFinishOnTouchOutside(true)
        val pad = (20 * resources.displayMetrics.density).roundToInt()
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        hold = Button(this).apply {
            setText(R.string.hold)
            // Accessibility services can activate the confirmation with their standard click action.
            setOnClickListener { open.run() }
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> startHold()
                    MotionEvent.ACTION_MOVE -> if (event.x < 0 || event.y < 0 || event.x > view.width || event.y > view.height) stopHold()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> stopHold()
                }
                true
            }
            setOnKeyListener { _, key, event ->
                if (key !in listOf(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_SPACE)) false
                else {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) startHold()
                    if (event.action == KeyEvent.ACTION_UP) stopHold()
                    true
                }
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad)
            addView(hold, -1, -2)
            addView(progress, -1, -2)
            addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                setText(R.string.cancel); setOnClickListener { finish() }
            })
        })
    }

    private fun startHold() {
        stopHold()
        hold.isPressed = true
        animation = ObjectAnimator.ofInt(progress, "progress", 0, 1000).apply {
            duration = 2000
            interpolator = android.view.animation.LinearInterpolator()
            start()
        }
        hold.postDelayed(open, 2000)
    }

    private fun stopHold() {
        hold.removeCallbacks(open)
        animation?.cancel()
        hold.isPressed = false
        progress.progress = 0
    }

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (!focused && ::hold.isInitialized) stopHold()
    }

    override fun onPause() {
        stopHold()
        super.onPause()
    }
}
