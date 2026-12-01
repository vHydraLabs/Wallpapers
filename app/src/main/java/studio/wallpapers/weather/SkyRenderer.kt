package studio.wallpapers.weather

import android.content.Context
import android.graphics.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import studio.wallpapers.R
import kotlin.math.*

internal class SkyArt(val bank: Bitmap, val deck: Bitmap, val city: Bitmap, val skyCode: String, val dropCode: String, val rainCode: String) {
    companion object {
        private val guard=Mutex()
        private var loaded: SkyArt?=null
        suspend fun load(context: Context): SkyArt = withContext(Dispatchers.IO) {
            guard.withLock {
                loaded ?: context.resources.let { res ->
                    fun text(id: Int) = res.openRawResource(id).bufferedReader().use { it.readText() }
                    SkyArt(BitmapFactory.decodeResource(res,R.drawable.cloud_bank),
                        BitmapFactory.decodeResource(res,R.drawable.storm_deck),
                        BitmapFactory.decodeResource(res,R.drawable.night_city),
                        text(R.raw.weather_sky),text(R.raw.weather_drop),text(R.raw.weather_rain)).also { loaded=it }
                }
            }
        }
    }
}

/** One renderer per visible surface. Only immutable images are shared between engines. */
internal class SkyRenderer(private val art: SkyArt) {
    private val dynamics = WeatherDynamics()
    private val sky = runCatching { RuntimeShader(art.skyCode).apply {
        fun texture(b: Bitmap) = BitmapShader(b,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }
        setInputShader("bank",texture(art.bank))
        setInputShader("deck",texture(art.deck))
        setInputShader("city",texture(art.city))
        setFloatUniform("citySize",art.city.width.toFloat(),art.city.height.toFloat())
        setFloatUniform("texSize",art.bank.width.toFloat(),art.bank.height.toFloat())
    } }.getOrNull()
    private val drop = sky?.let { runCatching { RuntimeShader(art.dropCode) }.getOrNull() }
    private val rainLight = sky?.let { runCatching { RuntimeShader(art.rainCode) }.getOrNull() }
    private val skyPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val particles = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND }
    private val beadPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fallbackTextures = arrayOf(art.bank, art.deck, art.city).map {
        BitmapShader(it, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
    }
    private val fallbackMatrix = Matrix()
    private val contactLine = Path()
    private val beadMatrix = Matrix()
    private val fallbackBolt = Path()
    private var previous = -1L
    private var skyMinute = Long.MIN_VALUE
    private var skyArea: Area? = null
    private var solar = SkyPosition(0f, 0f)
    private var lunar = SkyPosition(0f, 0f)
    private var phase = 0f
    private var cameraX = 0f
    private var cameraY = 0f

    fun wake() {
        previous = -1L
        cameraX = 0f
        cameraY = 0f
        dynamics.wake()
    }

    fun draw(canvas: Canvas, c: Conditions, width: Int, height: Int, epoch: Long, uptime: Long, motion: Boolean,
             lightOverride: SkyPosition? = null, tiltX: Float = 0f, tiltY: Float = 0f) {
        if (width <= 0 || height <= 0) return
        val w=width.toFloat(); val h=height.toFloat()
        val dt = if (previous < 0) 0f else (uptime-previous)/1000f
        previous = uptime
        dynamics.step(c,w/h,dt,motion)
        if (skyMinute != epoch/60_000 || skyArea != c.area) {
            skyMinute = epoch/60_000
            skyArea = c.area
            solar = sunlight(c.area, epoch)
            lunar = moonPosition(c.area, epoch)
            phase = moonPhase(epoch)
        }
        val light = lightOverride ?: solar
        val day=((light.elevation+.1f)/.3f).coerceIn(0f,1f)
        val city = ((-.025f-light.elevation)/.18f).coerceIn(0f,1f) * dynamics.wetGlass
        val response = 1f-exp(-16f*dt.coerceIn(0f,.1f))
        cameraX = if (motion) cameraX+(tiltX-cameraX)*response else 0f
        cameraY = if (motion) cameraY+(tiltY-cameraY)*response else 0f
        val tx = cameraX
        val ty = cameraY
        val hardware = canvas.isHardwareAccelerated
        if (hardware && sky != null) {
            sky.setFloatUniform("extent",w,h)
            sky.setFloatUniform("drift",dynamics.driftX,dynamics.driftY)
            sky.setFloatUniform("convection",dynamics.convection)
            sky.setFloatUniform("tilt",tx,ty)
            sky.setFloatUniform("cityMix",city)
            sky.setFloatUniform("wake",dynamics.strikeReach,dynamics.wakeGlow)
            sky.setFloatUniform("weather",dynamics.cloud,dynamics.deck,dynamics.fog,dynamics.flash)
            sky.setFloatUniform("light",light.east,light.elevation,phase,dynamics.flashX)
            sky.setFloatUniform("lunar",lunar.east,lunar.elevation)
            skyPaint.shader=sky
            canvas.drawRect(0f,0f,w,h,skyPaint)
        } else drawFallback(canvas,w,h,day,city,tx,ty)
        particles.style = Paint.Style.FILL
        val wetLight = rainLight.takeIf {
            hardware && sky != null && (dynamics.rainCount > 0 || dynamics.splashes.any { it.visible })
        }
        if (wetLight != null && sky != null) {
            wetLight.setFloatUniform("extent", w, h)
            wetLight.setFloatUniform("daylight", day)
            wetLight.setInputShader("sky", sky)
        }
        particles.shader = wetLight
        particles.color = if (wetLight != null) Color.WHITE else
            Color.rgb((80 + 115*day).toInt(), (89 + 113*day).toInt(), (103 + 104*day).toInt())
        for (i in 0 until dynamics.rainCount) {
            val p = dynamics.rain[i]
            particles.alpha = (39 + 112 * p.depth * p.depth).toInt()
            particles.strokeWidth = max(.55f, h * (.00020f + .00052f * p.depth))
            val x = (p.x + tx * .011f * p.depth) * h
            val travelY = 4f * p.y.coerceIn(0f, 1f) * (1f - p.y.coerceIn(0f, 1f))
            val y = (p.y + ty * .006f * p.depth * travelY) * h
            canvas.drawLine(x - p.vx * p.exposure * h, y - p.vy * p.exposure * h, x, y, particles)
        }
        for (s in dynamics.splashes) {
            if (!s.visible) continue
            val t = s.age
            val cx = (s.x + tx * .011f * s.depth) * h
            for (i in 0 until s.count) {
                val dy = t * (s.vy[i] + Splash.HALF_GRAVITY * t)
                if (dy > 0f) continue
                val remaining = 1f + Splash.HALF_GRAVITY * t / s.vy[i]
                particles.alpha = ((57 + 103 * s.depth) * remaining.coerceIn(0f, 1f)).toInt()
                val x = cx + h * s.vx[i] * t
                val y = (s.y + dy) * h
                canvas.drawCircle(x, y, max(.48f, h * s.size[i]), particles)
            }
        }
        particles.shader = null
        for (i in 0 until dynamics.snowCount) {
            val p=dynamics.snow[i]
            particles.color=Color.argb((48+135*p.depth).toInt(),226,233,239)
            canvas.drawCircle(p.x*h,p.y*h,max(.65f,h*(.00055f+.0015f*p.depth)),particles)
        }
        if (hardware && sky != null && drop != null && dynamics.beads.isNotEmpty()) {
            drop.setInputShader("sky", sky)
            drop.setFloatUniform("extent", w, h)
            beadPaint.alpha = 255
            for (b in dynamics.beads) {
                val rx = b.radiusX * h
                val ry = b.radiusY * h
                val x = b.x * h
                val y = b.y * h
                drop.setFloatUniform("centerPx", x, y)
                drop.setFloatUniform("radii", rx, ry)
                drop.setFloatUniform("shape", b.skew, b.lobe, b.stretch)
                beadPaint.shader = drop
                canvas.drawRect(x - 1.24f*rx, y - ry, x + 1.24f*rx, y + ry, beadPaint)
            }
        } else if (dynamics.beads.isNotEmpty()) {
            val layer = when { city > .5f -> 2; dynamics.deck > .55f -> 1; else -> 0 }
            val image = when (layer) { 2 -> art.city; 1 -> art.deck; else -> art.bank }
            val scale = max(w/image.width,h/image.height)*(if (layer==2) 1.035f else 1f)
            val shiftX = if (layer==2) tx*.005f*h else -dynamics.driftX*image.width*scale
            val shiftY = if (layer==2) ty*.005f*h else -dynamics.driftY*image.height*scale
            val texture = fallbackTextures[layer]
            for (b in dynamics.beads) {
                val x = b.x*h
                val y = b.y*h
                val rx = b.radiusX*h
                val ry = b.radiusY*h
                val neck = .73f - .30f*b.stretch
                val top = x + b.skew*rx
                contactLine.rewind()
                contactLine.moveTo(top, y-ry)
                contactLine.cubicTo(top+rx*neck,y-ry, x+rx,y-ry*.25f, x+rx,y)
                contactLine.cubicTo(x+rx,y+ry*.64f, x+rx*.56f,y+ry, top,y+ry)
                contactLine.cubicTo(x-rx*.64f,y+ry, x-rx,y+ry*.49f, x-rx,y)
                contactLine.cubicTo(x-rx,y-ry*.36f, top-rx*neck,y-ry, top,y-ry)
                contactLine.close()
                beadMatrix.setScale(scale,scale)
                beadMatrix.postTranslate((w-image.width*scale)*.5f+shiftX,(h-image.height*scale)*.5f+shiftY)
                beadMatrix.postScale(-rx/(.22f*h),-ry/(.22f*h),x,y)
                texture.setLocalMatrix(beadMatrix)
                beadPaint.shader=texture
                beadPaint.alpha = (if (layer==2) 230f else 65f + 155f*day).toInt()
                canvas.drawPath(contactLine, beadPaint)
            }
        }
    }

    private fun drawFallback(canvas: Canvas,w: Float,h: Float,day: Float,city: Float,tx: Float,ty: Float) {
        canvas.drawColor(Color.rgb((9+77*day).toInt(),(18+109*day).toInt(),(36+141*day).toInt()))
        val stormDeck = dynamics.deck>.55f
        val artImage=if (stormDeck) art.deck else art.bank
        val texture=fallbackTextures[if (stormDeck) 1 else 0]
        val scale=max(w/artImage.width,h/artImage.height)
        val bw=artImage.width*scale; val bh=artImage.height*scale
        fallbackMatrix.setScale(scale,scale)
        fallbackMatrix.postTranslate((w-bw)*.5f-dynamics.driftX*bw,(h-bh)*.5f-dynamics.driftY*bh)
        texture.setLocalMatrix(fallbackMatrix)
        skyPaint.shader=texture
        skyPaint.alpha=(255*max(dynamics.deck,dynamics.cloud)*(.18f+.82f*day)).roundToInt()
        canvas.drawRect(0f,0f,w,h,skyPaint)
        skyPaint.alpha=255
        if (city > .001f) {
            val cover = max(w/art.city.width,h/art.city.height)*1.035f
            fallbackMatrix.setScale(cover,cover)
            fallbackMatrix.postTranslate((w-art.city.width*cover)*.5f+tx*.005f*h,
                (h-art.city.height*cover)*.5f+ty*.005f*h)
            fallbackTextures[2].setLocalMatrix(fallbackMatrix)
            skyPaint.shader=fallbackTextures[2]
            skyPaint.alpha=(city*255).roundToInt()
            canvas.drawRect(0f,0f,w,h,skyPaint)
            skyPaint.alpha=255
        }
        if (dynamics.flash > .018f) {
            val cx = dynamics.flashX*w
            fallbackBolt.rewind()
            fallbackBolt.moveTo(cx,h*.34f)
            for (i in 1..18) {
                val shift = sin(i*4.31f + dynamics.flashX*31f) + .55f*sin(i*1.18f)
                fallbackBolt.lineTo(cx+.014f*h*shift,h*(.34f+.38f*i/18))
            }
            val saved = canvas.save()
            canvas.clipRect(0f,0f,w,h*(.34f+.38f*dynamics.strikeReach))
            particles.style = Paint.Style.STROKE
            particles.strokeWidth = max(1f,h*.0018f)
            particles.color = Color.argb((230*dynamics.flash).toInt(),220,232,255)
            canvas.drawPath(fallbackBolt,particles)
            canvas.restoreToCount(saved)
        }
    }

}
