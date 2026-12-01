package studio.wallpapers.weather

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Paint
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import studio.wallpapers.R
import studio.wallpapers.WallsApp
import java.util.concurrent.Executors

class NightRainService : LiveSkyService() {
    override val nightWindow = true
}

open class LiveSkyService : WallpaperService() {
    protected open val nightWindow = false
    override fun onCreateEngine(): Engine = SkyEngine()

    private inner class SkyEngine : Engine() {
        private val weather = (application as WallsApp).weather
        private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        private val scope = CoroutineScope(SupervisorJob() + worker)
        private val power = getSystemService(PowerManager::class.java)
        private val tilt by lazy { WindowTilt(applicationContext, displayContext?.display?.displayId ?: 0) }
        private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE; textAlign=Paint.Align.CENTER }
        private var rendering: Job? = null
        private var renderer: SkyRenderer? = null
        private var holderReady=false
        private var shown=false
        private var interactive = power.isInteractive
        private var wakeNumber = if (interactive) 1L else 0L
        private var renderedWake = 0L // Render thread only.
        private val displayReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (updateInteractive(power.isInteractive)) schedule()
            }
        }
        private val surfaceGuard=Any()
        @Volatile private var aliveSurface: SurfaceHolder?=null

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            registerReceiver(displayReceiver, IntentFilter(Intent.ACTION_SCREEN_ON).apply {
                addAction(Intent.ACTION_SCREEN_OFF)
            }, Context.RECEIVER_NOT_EXPORTED)
            updateInteractive(power.isInteractive)
        }

        private fun updateInteractive(value: Boolean): Boolean {
            if (interactive == value) return false
            interactive = value
            if (value) wakeNumber++
            return true
        }

        override fun onVisibilityChanged(visible: Boolean) {
            updateInteractive(power.isInteractive)
            shown=visible
            schedule()
        }
        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder,format,width,height)
            synchronized(surfaceGuard) { aliveSurface=holder }
            holderReady=true
            schedule()
        }
        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            if (rendering?.isActive != true && holderReady) schedule()
        }
        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            synchronized(surfaceGuard) { aliveSurface=null }
            holderReady=false
            rendering?.cancel()
            super.onSurfaceDestroyed(holder)
        }
        override fun onDestroy() {
            unregisterReceiver(displayReceiver)
            synchronized(surfaceGuard) { aliveSurface=null }
            scope.cancel()
            worker.close()
            super.onDestroy()
        }

        private fun schedule() {
            rendering?.cancel()
            if (!holderReady || !interactive) return
            val visible = shown
            val wake = if (visible) wakeNumber else null
            val holder = surfaceHolder
            rendering=scope.launch {
                if (renderer == null) renderer=SkyRenderer(SkyArt.load(applicationContext))
                val readings = if (nightWindow) flowOf(windowRain) else weather.readings
                var data=readings.first()
                coroutineScope {
                    val current = launch { readings.collect { data=it } }
                    val refresh = launch {
                        if (visible && !nightWindow) while (isActive) {
                            try { weather.refresh() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                            delay(300_000)
                        }
                    }
                    try {
                        do {
                            val animate=visible && !power.isPowerSaveMode && ValueAnimator.areAnimatorsEnabled()
                            tilt.track(animate && data!=null)
                            val start=SystemClock.elapsedRealtime()
                            draw(holder,data,animate,wake)
                            if (!visible) break
                            val interval = when {
                                data == null -> 1_000L
                                animate -> data?.kind?.frameMillis ?: 33L
                                else -> 10_000L
                            }
                            delay((interval-(SystemClock.elapsedRealtime()-start)).coerceAtLeast(4L))
                        } while (isActive)
                    } finally { tilt.track(false); current.cancel(); refresh.cancel() }
                }
            }
        }

        private fun draw(holder: SurfaceHolder, data: Conditions?, animate: Boolean, wake: Long?) = synchronized(surfaceGuard) {
            if (aliveSurface !== holder || !holder.surface.isValid) return@synchronized
            val canvas=try { holder.lockHardwareCanvas() } catch (_: Exception) {
                try { holder.lockCanvas() } catch (_: Exception) { null }
            } ?: return@synchronized
            try {
                if (data != null) {
                    if (wake != null && wake != renderedWake) {
                        renderedWake = wake
                        if (animate) renderer?.wake()
                    }
                    renderer?.draw(canvas,data,canvas.width,canvas.height,
                        System.currentTimeMillis(),SystemClock.elapsedRealtime(),animate,
                        if (nightWindow) windowNight else null,tilt.x,tilt.y)
                }
                else {
                    canvas.drawColor(Color.rgb(27,34,47))
                    hint.textSize=(canvas.width*.038f).coerceIn(14f,52f)
                    canvas.drawText(getString(R.string.weather_setup_hint),canvas.width/2f,canvas.height*.52f,hint)
                }
            } finally {
                try { holder.unlockCanvasAndPost(canvas) }
                catch (e: IllegalStateException) { if (holder.surface.isValid) throw e }
            }
        }
    }
}
