package studio.wallpapers

import android.graphics.RuntimeShader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import studio.wallpapers.weather.*
import studio.wallpapers.data.PhotoCrop
import studio.wallpapers.data.Wallpaper
import java.time.Instant
import kotlin.math.cbrt
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class WeatherSceneTest {
    @Test fun weatherResponseRetainsAreaAndRatesAcrossRestart() {
        val current=JSONObject("""{"time":1730000000,"interval":900,"weather_code":95,"cloud_cover":97,
            "precipitation":1.5,"wind_speed_10m":8,"wind_direction_10m":90,"wind_gusts_10m":13}""")
        val area=Area.approximate(-25.31,-57.62)
        val c=WeatherRepository.fromCurrent(area,current,1730000010000)
        assertEquals(Area(-25.3,-57.6),c.area)
        assertEquals(WeatherKind.STORM,c.kind)
        assertEquals(6f,c.precipitation,0f)
        assertEquals(c,WeatherRepository.decode(JSONObject(WeatherRepository.encode(c).toString())))
        assertEquals(WeatherKind.FOG,c.copy(code=48).kind)
        assertEquals(WeatherKind.SNOW,c.copy(code=86).kind)
    }

    @Test fun solarCycleAndWindRespectLocationAndTime() {
        val noon=Instant.parse("2026-03-20T12:00:00Z").toEpochMilli()
        assertTrue(sunlight(Area(0.0,0.0),noon).elevation>.98f)
        assertTrue(sunlight(Area(0.0,180.0),noon).elevation<-.98f)
        val moon = moonPosition(Area(0.0,0.0), noon)
        val opposite = moonPosition(Area(0.0,180.0), noon)
        assertEquals(-moon.elevation, opposite.elevation, .001f)
        assertEquals(-moon.east, opposite.east, .001f)
        val w=Conditions(Area(0.0,0.0),noon,noon,63,1f,4f,8f,90f,14f)
        val layers=WeatherDynamics()
        repeat(600) { layers.step(w,.5f,1f/60,true) }
        assertTrue(layers.rainCount>0 && layers.beads.isNotEmpty())
        assertTrue(layers.rain.take(layers.rainCount).all { it.vx<0 && it.vy>0 })
        val before=layers.driftX
        layers.step(w,.5f,1f,false)
        assertEquals(before,layers.driftX,0f)
    }

    @Test fun androidCompilesWeatherShaders() {
        val res=InstrumentationRegistry.getInstrumentation().targetContext.resources
        for (id in intArrayOf(R.raw.weather_sky,R.raw.weather_drop,R.raw.weather_rain)) {
            RuntimeShader(res.openRawResource(id).bufferedReader().use { it.readText() })
        }
    }

    @Test fun dropletsReachTheEdgeAndTrialTimeIsIndependent() {
        for (aspect in listOf(.46f,1.7f)) {
            val scene = WeatherDynamics(Random(713))
            var resets = 0
            val before = FloatArray(scene.rain.size)
            repeat(480) {
                for (i in before.indices) before[i] = scene.rain[i].y
                scene.step(windowRain,aspect,1f/60,true)
                for (i in 0 until scene.rainCount) {
                    if (scene.rain[i].y < before[i]) {
                        assertTrue(before[i] > .97f)
                        resets++
                    }
                }
                assertTrue(scene.splashes.filter { it.visible }.all { it.y == 1f && (0 until it.count).all { i -> it.vy[i] < 0f } })
            }
            assertTrue(resets > 20)
        }
        assertTrue(trialLight(0f).elevation > .8f && trialLight(1f).elevation < -.45f)
        assertEquals(WeatherKind.STORM, TrialWeather.STORM.conditions().kind)
        assertEquals(WeatherKind.RAIN, windowRain.kind)
    }

    @Test fun pinnedWaterMergesByVolumeAndStretchesOnlyAfterRelease() {
        val pinned = Bead(.18f, .28f, .002f, .62f, 1f)
        repeat(60) { pinned.advance(1f/60, .5f) }
        assertEquals(.18f, pinned.x, 0f)
        assertEquals(.28f, pinned.y, 0f)
        assertEquals(0f, pinned.stretch, 0f)
        val heavy = Bead(.181f, .28f, .009f, .31f, 2f)
        val r = pinned.radius
        val expectedRadius = cbrt(r*r*r + heavy.radius*heavy.radius*heavy.radius)
        pinned.absorb(heavy)
        assertEquals(expectedRadius, pinned.radius, .0000001f)
        repeat(45) { pinned.advance(1f/60, .5f) }
        assertTrue(pinned.y > .30f && pinned.stretch > 0f && pinned.radiusY > pinned.radiusX)
        assertNotEquals(heavy.skew, pinned.skew, .0001f)
    }

    @Test fun sprayReturnsToTheEdgeAndVariesWithEachImpact() {
        val random = Random(571)
        val spray = Splash()
        val drop = Flake(.85f, 2f, .12f, 1f).apply { vy = .96f; vx = -.1f }
        val counts = mutableSetOf<Int>()
        repeat(60) {
            spray.hit(.12f, drop, random)
            counts.add(spray.count)
            assertEquals(1f, spray.y, 0f)
            for (i in 0 until spray.count) {
                val up = spray.vy[i]
                val end = -up / Splash.HALF_GRAVITY
                val mid = end * .5f
                assertTrue(end > 0f && end <= spray.lifetime)
                assertTrue(mid * (up + Splash.HALF_GRAVITY * mid) < 0f)
                assertEquals(0f, end * (up + Splash.HALF_GRAVITY * end), .000001f)
            }
        }
        assertTrue(counts.size >= 3)
    }

    @Test fun diptychsSplitAndRelinkFromTheVisibleScreen() {
        val old = Wallpaper("a","Legacy",0,120,80,centerX=.65f,zoom=2f)
        val newHome = PhotoCrop(.34f,.42f,2.8f)
        assertEquals(old.cropFor(false),old.cropFor(true))
        val split = old.toggleDiptych().withCrop(true,newHome)
        assertEquals(old.cropFor(false),split.cropFor(false))
        assertEquals(newHome,split.cropFor(true))
        val linked = split.copy(homePreview=true).toggleDiptych()
        assertNull(linked.homeCrop)
        assertEquals(newHome,linked.cropFor(false))
        assertEquals(newHome,linked.cropFor(true))
    }

    @Test fun wakeGlideStormLeaderAndContinuousImpacts() {
        val calm = Conditions(Area(0.0,0.0),0,0,3,.9f,0f,0f,0f,0f)
        val clouds = WeatherDynamics()
        val slow = WeatherDynamics()
        clouds.wake()
        repeat(120) { clouds.step(calm,.52f,1f/60,true) }
        repeat(60) { slow.step(calm,.52f,1f/30,true) }
        assertTrue(clouds.driftX - slow.driftX > .035f)
        val afterWake = clouds.driftX
        repeat(120) { clouds.step(calm,.52f,1f/60,true) }
        assertEquals(slow.driftX, clouds.driftX - afterWake, .0001f)
        val storm = calm.copy(code=95)
        val wet = WeatherDynamics()
        wet.wake()
        var drawingLeader = false
        var fullBolt = false
        var impactsAfterLightning = 0
        repeat(600) { frame ->
            wet.step(storm,.52f,1f/60,true)
            assertTrue(wet.rainCount >= 30)
            if (wet.flash > 0 && wet.strikeReach in .03f.. .95f) drawingLeader = true
            if (wet.flash > .05f && wet.strikeReach == 1f) fullBolt = true
            if (frame > 180 && wet.splashes.any { it.age == 0f }) impactsAfterLightning++
        }
        assertTrue(drawingLeader && fullBolt)
        assertTrue(impactsAfterLightning > 10)
        assertEquals(0f,wet.flash,0f)
        wet.wake()
        repeat(120) { wet.step(storm,.52f,1f/60,false) }
        assertEquals(0f,wet.flash,0f)
        assertFalse(wet.splashes.any { it.visible })
        val dry = WeatherDynamics()
        dry.wake()
        repeat(180) { dry.step(calm,.52f,1f/60,true) }
        assertFalse(dry.splashes.any { it.visible })
        assertEquals(0f,dry.flash,0f)
    }
}
