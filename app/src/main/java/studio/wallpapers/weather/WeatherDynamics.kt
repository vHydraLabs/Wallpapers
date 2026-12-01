package studio.wallpapers.weather

import kotlin.math.*
import kotlin.random.Random

internal class Flake(val depth: Float, val seed: Float, var x: Float, var y: Float) {
    val exposure = .008f + .011f * depth + .003f * cos(seed)
    var vx = 0f
    var vy = 0f
}
/** A contact line stays pinned until the weight of the drop overcomes surface tension. */
internal class Bead(var x: Float, var y: Float, var radius: Float, val grain: Float, val phase: Float) {
    var speed = 0f
    var sliding = false
    var stretch = 0f
    // A newly landed bead spreads over the first few frames of contact.
    private var contact = 1f
    fun touchDown() { contact = .28f }
    var untilResidue = .014f + .016f * grain
    val skew = .14f * sin(phase)
    val lobe = .09f * cos(phase * 1.7f)
    val radiusX get() = radius * contact * (1.04f + .13f * grain - .14f * stretch)
    val radiusY get() = radius * contact * (.92f + .16f * grain + .61f * stretch)

    fun advance(dt: Float, rainfall: Float) {
        contact = min(1f, contact + dt * 8f)
        radius += dt * (.00017f * rainfall - .000075f)
        val adhesion = .0051f + grain * .0046f + .0015f * sin(phase + y * 51f)
        if (radius > adhesion) sliding = true
        if (radius < adhesion * .80f) sliding = false
        val terminal = if (sliding) ((radius - adhesion * .70f) * 23f).coerceIn(0f, .24f) else 0f
        speed += (terminal - speed) * (1f - exp(-dt * 8f))
        stretch += ((speed * 7f).coerceAtMost(1f) - stretch) * (1f - exp(-dt * 12f))
        val distance = speed * dt
        x += distance * (.065f * sin(phase + 36f*y) + .035f * sin(1.7f*phase + 81f*y))
        y += distance
        untilResidue -= distance
    }

    fun absorb(other: Bead) {
        val a = radius * radius * radius
        val b = other.radius * other.radius * other.radius
        val fraction = b / (a + b)
        x += (other.x - x) * fraction
        y += (other.y - y) * fraction
        speed += (other.speed - speed) * fraction
        stretch += (other.stretch - stretch) * fraction
        radius = cbrt(a + b)
        sliding = sliding || other.sliding
    }
}

/** Ejecta originate at the screen edge and fall back to it under gravity. */
internal class Splash {
    var x = 0f
    val y = 1f
    var age = 1f
    var depth = 0f
    var count = 0
    var lifetime = 0f
    val vx = FloatArray(4)
    val vy = FloatArray(4)
    val size = FloatArray(4)
    val visible get() = age < lifetime

    fun hit(atX: Float, drop: Flake, random: Random) {
        x = atX
        depth = drop.depth
        age = 0f
        lifetime = 0f
        val energy = (drop.vy * depth).coerceIn(0f, 1.5f)
        count = (1 + (random.nextFloat() * (1f + 2.5f * energy)).toInt()).coerceAtMost(vx.size)
        for (i in 0 until count) {
            vx[i] = drop.vx * .065f + (random.nextFloat() - .5f) * (.04f + energy * .14f)
            vy[i] = -(.018f + (.025f + energy * .12f) * random.nextFloat())
            size[i] = .00027f + .00077f * depth * random.nextFloat()
            lifetime = max(lifetime, -vy[i] / HALF_GRAVITY)
        }
    }

    companion object { const val HALF_GRAVITY = .45f }
}

/** Coordinates are measured in viewport heights; particle travel is independent of frame rate. */
internal class WeatherDynamics(private val random: Random = Random.Default) {
    val rain = Array(180) { particle() }
    val snow = Array(100) { particle() }
    val beads = ArrayList<Bead>(MAX_BEADS)
    val splashes = Array(18) { Splash() }
    private var nextSplash = 0
    private var wakeAge = 2f
    private var wakeStart = false
    var strikeReach = 0f
        private set
    var wakeGlow = 0f
        private set
    var rainCount = 0
    var snowCount = 0
    var cloud = 0f
    var deck = 0f
    var fog = 0f
    var wetGlass = 0f
        private set
    var flash = 0f
    var flashX = .5f
    var driftX = 0f
    var driftY = 0f
    var convection = 0f
        private set
    private var initialized = false
    private var time = 0f
    private var stormTimer = 9f
    private var flashAge = 2f
    private var rainfall = 0f
    private var beadCredit = 0f
    private var snowfall = 0f
    private var wx = 0f
    private var wz = 0f
    private var lastWidth = 1f

    private fun particle() = Flake(.12f+.88f*random.nextFloat(),random.nextFloat()*6.28f,
        random.nextFloat(), random.nextFloat())

    fun wake() {
        wakeAge = 0f
        wakeStart = true
    }

    fun step(c: Conditions, aspect: Float, seconds: Float, motion: Boolean) {
        val dt = if (motion) seconds.coerceIn(0f,.10f) else 0f
        if (aspect != lastWidth) {
            val scale = aspect / lastWidth
            rain.forEach { it.x *= scale }; snow.forEach { it.x *= scale }; beads.forEach { it.x *= scale }
            splashes.forEach { it.x *= scale }
            lastWidth = aspect
        }
        val kind = c.kind
        val wet = kind == WeatherKind.RAIN || kind == WeatherKind.STORM
        val snowing = kind == WeatherKind.SNOW
        val weight = if (!initialized || !motion) 1f else 1f-exp(-dt*.68f)
        val thick = when (kind) {
            WeatherKind.STORM -> 1f
            WeatherKind.RAIN, WeatherKind.SNOW -> .84f
            WeatherKind.FOG -> .52f
            else -> ((c.cloud-.53f)*1.9f).coerceIn(0f,.94f)
        }
        fun approach(value: Float, target: Float) = value + (target-value)*weight
        cloud = approach(cloud,c.cloud)
        wetGlass = approach(wetGlass,if (wet) 1f else 0f)
        deck = approach(deck,thick)
        fog = approach(fog,if (kind==WeatherKind.FOG) 1f else 0f)
        val rate = sqrt(c.precipitation.coerceIn(0f,45f))
        val rainFloor = if (kind == WeatherKind.STORM) .48f else .15f
        rainfall = approach(rainfall,if (wet) (rainFloor+.21f*rate).coerceAtMost(1f) else 0f)
        snowfall = approach(snowfall,if (snowing) (.22f+.24f*rate).coerceAtMost(1f) else 0f)
        val bearing = Math.toRadians(c.bearing.toDouble())
        time = (time + dt) % 3600f
        val gust = max(0f,c.gust-c.wind)*(.5f+.5f*sin(time*.39f))* (.5f+.5f*sin(time*.97f))
        wx = approach(wx,-sin(bearing).toFloat()*(c.wind+gust))
        wz = approach(wz,-cos(bearing).toFloat()*(c.wind+gust))
        // All three mirrored texture layers repeat together after 200 texture widths.
        if (wakeStart) {
            if (kind == WeatherKind.STORM && motion) stormTimer = .52f
            wakeStart = false
        }
        val wakeBefore = wakeAge
        wakeAge = if (motion) min(2f, wakeAge+dt) else 2f
        fun eased(t: Float): Float {
            val u = t*.5f
            return u*u*(3f-2f*u)
        }
        val travel = eased(wakeAge) - eased(wakeBefore)
        wakeGlow = if (motion && wakeAge < 2f) sin(PI.toFloat()*wakeAge*.5f) else 0f
        // Even an almost calm ground reading leaves a small amount of upper-air drift.
        val windX = if (c.wind < 1f) -.85f else -sin(bearing).toFloat()
        val windY = if (c.wind < 1f) -.16f else -cos(bearing).toFloat()
        val glide = if (motion) .048f*travel else 0f
        driftX = (driftX - (wx*.0007f + windX*.0015f)*dt - windX*glide) % 200f
        driftY = (driftY - (wz*.0003f + windY*.0007f)*dt - windY*glide*.52f) % 200f
        convection = (convection + dt*(.009f + .0007f*c.wind)) % (2f*PI.toFloat())
        rainCount = (rain.size*rainfall*aspect.coerceIn(.48f,1f)).roundToInt()
        snowCount = (snow.size*snowfall*aspect.coerceIn(.48f,1f)).roundToInt()
        for (splash in splashes) if (splash.visible) splash.age = if (motion) splash.age+dt else 1f
        for (i in 0 until rainCount) advance(rain[i],aspect,dt,false)
        for (i in 0 until snowCount) advance(snow[i],aspect,dt,true)
        if (!initialized && wet) repeat((34f * aspect).roundToInt().coerceIn(14, 32)) {
            landOnGlass(aspect)
        }
        initialized = true
        if (dt > 0) {
            beadCredit += rainfall * dt * (2f + 3f * aspect.coerceAtMost(1f))
            if (beadCredit >= 1f) {
                beadCredit -= 1f
                landOnGlass(aspect)
            }
            updateBeads(dt)
            flashAge += dt
            if (kind == WeatherKind.STORM) {
                stormTimer -= dt
                if (stormTimer <= 0) {
                    flashX = .15f+.7f*random.nextFloat()
                    flashAge=0f
                    stormTimer=14f+random.nextFloat()*22f
                }
            } else { flashAge=2f; stormTimer=9f }
        }
        flash = if (motion && kind==WeatherKind.STORM && flashAge<1.2f)
            (1f-exp(-flashAge*28))*exp(-flashAge*3.6f) else 0f
        strikeReach = if (flash>0f) (flashAge/.18f).coerceIn(0f,1f) else 0f
    }

    private fun advance(p: Flake, aspect: Float, dt: Float, frozen: Boolean) {
        val parallax = .04f+.09f*p.depth
        val flutter = if (frozen) sin(time*(.8f+p.depth)+p.seed)*.65f else 0f
        val targetX = (wx*.44f+flutter)*parallax
        val terminal = if (frozen) .60f+p.depth else 4.0f+5.0f*p.depth
        val drag = if (!initialized) 1f else 1f-exp(-dt*(if (frozen) 2.5f else 6f))
        p.vx += (targetX-p.vx)*drag
        p.vy += ((terminal + wz*.06f).coerceAtLeast(.28f)*parallax-p.vy)*drag
        val oldY = p.y
        p.x += p.vx*dt
        p.y += p.vy*dt
        if (!frozen && oldY < 1f && p.y >= 1f) {
            val x = p.x - (p.y-1f)*p.vx/p.vy
            if (x in 0f..aspect && p.depth > .40f && random.nextFloat() < p.depth) {
                splashes[nextSplash].hit(x,p,random)
                nextSplash = (nextSplash+1) % splashes.size
            }
            p.y -= 1.03f
            p.x = random.nextFloat()*aspect
        } else if (p.y > 1.025f) {
            p.y -= 1.055f
            p.x = random.nextFloat()*aspect
        }
        if (p.x < -.04f) p.x += aspect+.08f
        if (p.x > aspect+.04f) p.x -= aspect+.08f
    }

    private fun makeBead(x: Float, y: Float, radius: Float) =
        Bead(x, y, radius, random.nextFloat(), random.nextFloat() * 2f * PI.toFloat())

    private fun landOnGlass(aspect: Float) {
        val x = random.nextFloat() * aspect
        val y = random.nextFloat()
        val u = random.nextFloat()
        val incoming = makeBead(x, y, .0012f + .0114f * u * u)
        if (initialized) incoming.touchDown()
        if (beads.size < MAX_BEADS) {
            beads.add(incoming)
        } else {
            val nearest = beads.minBy { val dx = it.x - x; val dy = it.y - y; dx*dx + dy*dy }
            if (hypot(nearest.x - x, nearest.y - y) < nearest.radius + incoming.radius) {
                nearest.absorb(incoming)
            } else if (incoming.radius > .006f) {
                // Keep foreground arrivals visible on a saturated pane. Only retire a fine contact.
                val fine = beads.minBy { it.radius }
                if (fine.radius < .0025f) {
                    beads.remove(fine)
                    beads.add(incoming)
                }
            }
        }
    }

    private fun updateBeads(dt: Float) {
        for (i in beads.indices.reversed()) {
            val b = beads[i]
            b.advance(dt, rainfall)
            if (b.radius < .00055f || b.y - b.radiusY > 1f) {
                beads.removeAt(i)
                continue
            }
            // A receding contact line can pinch off a smaller stationary bead on its actual path.
            if (b.untilResidue <= 0f && b.sliding) {
                b.untilResidue = .019f + .047f * random.nextFloat()
                if (beads.size < MAX_BEADS) {
                    val radius = b.radius * (.18f + .17f * random.nextFloat())
                    beads.add(makeBead(b.x - b.skew * b.radiusX, b.y - b.radiusY - 1.3f * radius, radius))
                    b.radius = cbrt(b.radius*b.radius*b.radius - radius*radius*radius)
                }
            }
            for (j in 0 until i) {
                val a = beads[j]
                val dx = a.x - b.x
                val dy = a.y - b.y
                val reach = a.radius + b.radius
                if (dx*dx + dy*dy < reach*reach) {
                    a.absorb(b)
                    beads.removeAt(i)
                    break
                }
            }
        }
    }

    private companion object { const val MAX_BEADS = 48 }
}
