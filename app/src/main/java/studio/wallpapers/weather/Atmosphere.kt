package studio.wallpapers.weather

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.*

internal data class Area(val lat: Double, val lon: Double) {
    init { require(lat in -90.0..90.0 && lon in -180.0..180.0) }
    companion object {
        fun approximate(lat: Double, lon: Double) = Area(round(lat * 10) / 10, round(lon * 10) / 10)
    }
}

internal enum class WeatherKind { CLEAR, CLOUD, FOG, RAIN, SNOW, STORM }

internal val WeatherKind.frameMillis: Long get() = when (this) {
    WeatherKind.RAIN, WeatherKind.SNOW, WeatherKind.STORM -> 16L
    else -> 33L
}

internal data class Conditions(
    val area: Area, val observed: Long, val fetched: Long, val code: Int,
    val cloud: Float, val precipitation: Float, val wind: Float, val bearing: Float, val gust: Float
) {
    val kind: WeatherKind get() = when (code) {
        0, 1 -> WeatherKind.CLEAR
        2, 3 -> WeatherKind.CLOUD
        45, 48 -> WeatherKind.FOG
        in 71..77, 85, 86 -> WeatherKind.SNOW
        95, 96, 99 -> WeatherKind.STORM
        else -> WeatherKind.RAIN
    }
}

internal data class SkyPosition(val east: Float, val elevation: Float)

// Solar declination and equation of time from NOAA's fractional-year approximation.
// Longitude and UTC determine the sun independently of the phone's time zone.
internal fun sunlight(area: Area, millis: Long): SkyPosition {
    val utc = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC)
    val hour = utc.hour + utc.minute / 60.0 + utc.second / 3600.0
    val g = 2 * PI / utc.toLocalDate().lengthOfYear() * (utc.dayOfYear - 1 + (hour - 12) / 24)
    val e = 229.18 * (.000075 + .001868*cos(g) - .032077*sin(g) - .014615*cos(2*g) - .040849*sin(2*g))
    val dec = .006918 - .399912*cos(g) + .070257*sin(g) - .006758*cos(2*g) +
        .000907*sin(2*g) - .002697*cos(3*g) + .00148*sin(3*g)
    val angle = Math.toRadians(hour * 15 + area.lon + e / 4 - 180)
    return skyPosition(area, angle, dec)
}

// Leading lunar orbital terms, projected into the observer's local sky (J2000).
internal fun moonPosition(area: Area, millis: Long): SkyPosition {
    val days = (millis - 946728000000L) / 86400000.0
    val anomaly = Math.toRadians(134.963 + 13.064993 * days)
    val node = Math.toRadians(93.272 + 13.229350 * days)
    val longitude = Math.toRadians(218.316 + 13.176396 * days + 6.289 * sin(anomaly))
    val latitude = Math.toRadians(5.128 * sin(node))
    val tilt = Math.toRadians(23.4393)
    val ra = atan2(sin(longitude)*cos(tilt) - tan(latitude)*sin(tilt), cos(longitude))
    val dec = asin(sin(latitude)*cos(tilt) + cos(latitude)*sin(tilt)*sin(longitude))
    val sidereal = Math.toRadians(280.46061837 + 360.98564736629 * days + area.lon)
    return skyPosition(area, sidereal - ra, dec)
}

private fun skyPosition(area: Area, angle: Double, declination: Double): SkyPosition {
    val latitude = Math.toRadians(area.lat)
    val elevation = sin(latitude)*sin(declination) + cos(latitude)*cos(declination)*cos(angle)
    return SkyPosition((-cos(declination)*sin(angle)).toFloat(), elevation.toFloat())
}

internal fun moonPhase(millis: Long): Float {
    val cycles = (millis - 947182440000L) / (29.530588853 * 86400000.0)
    return (cycles - floor(cycles)).toFloat()
}

internal const val WEATHER_ID = "live:local-weather"
