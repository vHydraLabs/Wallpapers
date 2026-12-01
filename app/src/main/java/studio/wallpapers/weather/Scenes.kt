package studio.wallpapers.weather

import studio.wallpapers.R
import kotlin.math.cos

internal const val NIGHT_RAIN_ID = "live:night-window"
internal fun isSky(id: String) = id == WEATHER_ID || id == NIGHT_RAIN_ID
internal fun skyName(id: String) = if (id == NIGHT_RAIN_ID) R.string.night_window else R.string.weather_title

/** Artistic scenes and editor trials never enter the location or weather stores. */
internal enum class TrialWeather(val label: Int, val code: Int, val cloud: Float, val rate: Float, val wind: Float) {
    CLOUDS(R.string.weather_cloud, 2, .64f, 0f, 3f),
    DRIZZLE(R.string.drizzle, 53, .86f, 1.1f, 2f),
    STORM(R.string.weather_storm, 95, 1f, 9f, 8f);
    fun conditions() = Conditions(Area(0.0,0.0),0L,0L,code,cloud,rate,wind,245f,wind*1.45f)
}

internal val windowRain = Conditions(Area(0.0,0.0),0L,0L,63,.95f,4.2f,3.5f,238f,6f)
internal val windowNight = SkyPosition(-.50f,-.48f)

internal fun trialLight(progress: Float): SkyPosition {
    val t = progress.coerceIn(0f,1f)
    return SkyPosition(-.15f-.64f*t, (.18+.72*cos(Math.PI*t)).toFloat())
}
