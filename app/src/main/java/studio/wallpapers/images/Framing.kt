package studio.wallpapers.images

import kotlin.math.max

/** Center and extents are fractions of the EXIF-oriented original. */
data class Frame(val x: Float, val y: Float, val width: Float, val height: Float) {
    val left get() = x - width / 2
    val top get() = y - height / 2
}

fun frame(imageAspect: Float, screenAspect: Float, x: Float, y: Float, zoom: Float): Frame {
    val w = minOf(1f, screenAspect / imageAspect) / max(1f, zoom)
    val h = minOf(1f, imageAspect / screenAspect) / max(1f, zoom)
    return Frame(x.coerceIn(w / 2, 1f - w / 2), y.coerceIn(h / 2, 1f - h / 2), w, h)
}

/** Anchor is the previous centroid in viewport coordinates. Pan is in viewport fractions. */
fun gesture(before: Frame, after: Frame, ax: Float, ay: Float, dx: Float, dy: Float): Pair<Float, Float> {
    val x = before.x + (ax - .5f) * (before.width - after.width) - dx * after.width
    val y = before.y + (ay - .5f) * (before.height - after.height) - dy * after.height
    return x.coerceIn(after.width / 2, 1 - after.width / 2) to
        y.coerceIn(after.height / 2, 1 - after.height / 2)
}
