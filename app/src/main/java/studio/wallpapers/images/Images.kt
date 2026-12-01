package studio.wallpapers.images

import studio.wallpapers.R
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import studio.wallpapers.data.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.*

class Images(private val context: Context) {
    private val directory by lazy { File(context.filesDir, "originals").apply { mkdirs() } }
    private val previewDecode = Mutex()
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    // An outgoing screen already holds its bitmap. A weak handoff lets the incoming size use
    // that same image on its first frame without extending its memory lifetime.
    private val recent = LruCache<String, java.lang.ref.WeakReference<Bitmap>>(12)

    fun readyPreview(item: Wallpaper, edge: Int): Bitmap? =
        cache.get("${item.id}/$edge") ?: recent.get(item.id)?.get()

    fun releaseCachedPreviews() = cache.evictAll()

    suspend fun importPhoto(uri: Uri, home: Boolean): Wallpaper = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val temp = File(directory, "$id.part")
        val original = File(directory, id)
        try {
            val resolver = context.contentResolver
            val input = resolver.openInputStream(uri) ?: throw IOException(context.getString(R.string.open_error))
            input.use { source -> temp.outputStream().use { source.copyTo(it) } }
            var width = 0
            var height = 0
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(temp)) { decoder, info, _ ->
                width = info.size.width
                height = info.size.height
                decoder.setTargetSize(1, 1)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }.recycle()
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }?.substringBeforeLast('.')?.take(80)?.takeIf { it.isNotBlank() } ?: context.getString(R.string.my_wall)
            if (!temp.renameTo(original)) throw IOException(context.getString(R.string.copy_error))
            Wallpaper(id, name, System.currentTimeMillis(), width, height, homePreview = home)
        } finally { temp.delete() }
    }

    suspend fun preview(item: Wallpaper, edge: Int): Bitmap = withContext(Dispatchers.IO) {
        val key = "${item.id}/$edge"
        previewDecode.withLock {
            cache.get(key) ?: ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(directory, item.fileName))) { d, info, _ ->
                val shrink = min(1.0, edge.toDouble() / max(info.size.width, info.size.height))
                d.setTargetSize(max(1, (info.size.width * shrink).roundToInt()), max(1, (info.size.height * shrink).roundToInt()))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }.also { cache.put(key, it) }
        }.also { recent.put(item.id, java.lang.ref.WeakReference(it)) }
    }

    suspend fun cropped(item: Wallpaper, width: Int, height: Int, home: Boolean = false): Bitmap = withContext(Dispatchers.IO) {
        val crop = item.cropFor(home)
        val view = frame(item.originalWidth.toFloat() / item.originalHeight, width.toFloat() / height,
            crop.x, crop.y, crop.scale)
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(directory, item.fileName))) { decoder, info, _ ->
            val ratio = min(1.0, width.toDouble() / (info.size.width * view.width))
            val w = max(1, (info.size.width * ratio).roundToInt())
            val h = max(1, (info.size.height * ratio).roundToInt())
            decoder.setTargetSize(w, h)
            val left = (w * view.left).roundToInt().coerceIn(0, w - 1)
            val top = (h * view.top).roundToInt().coerceIn(0, h - 1)
            decoder.crop = Rect(left, top, (w * (view.left + view.width)).roundToInt().coerceIn(left + 1, w),
                (h * (view.top + view.height)).roundToInt().coerceIn(top + 1, h))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }

    suspend fun discard(item: Wallpaper) = withContext(Dispatchers.IO) { File(directory, item.fileName).delete() }
    suspend fun prune(keep: Set<String>) = withContext(Dispatchers.IO) {
        val threshold = System.currentTimeMillis() - 86_400_000L
        directory.listFiles()?.filter { it.name !in keep && it.lastModified() < threshold }?.forEach { it.delete() }
    }
}
