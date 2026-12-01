package studio.wallpapers.system

import studio.wallpapers.R
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.images.Images
import java.io.File
import java.io.IOException

enum class Destination(val flags: Int, val label: Int) {
    HOME(WallpaperManager.FLAG_SYSTEM, R.string.dest_home),
    LOCK(WallpaperManager.FLAG_LOCK, R.string.dest_lock),
    BOTH(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK, R.string.dest_both)
}

sealed interface ApplyResult {
    data object Applied : ApplyResult
    data class SystemEditor(val intent: Intent) : ApplyResult
}

class WallpaperService(private val context: Context, private val images: Images) {
    suspend fun apply(item: Wallpaper, dest: Destination, width: Int, height: Int): ApplyResult = withContext(Dispatchers.IO) {
        val manager = WallpaperManager.getInstance(context)
        check(manager.isWallpaperSupported && manager.isSetWallpaperAllowed) {
            context.getString(R.string.policy_error)
        }
        val bitmap = images.cropped(item, width, height, home = dest == Destination.HOME)
        try {
            val id = try { manager.setBitmap(bitmap, null, false, dest.flags) }
                catch (_: SecurityException) { 0 }
                catch (_: IOException) { 0 }
                catch (_: UnsupportedOperationException) { 0 }
            if (id > 0) ApplyResult.Applied else {
                val directory = File(context.cacheDir, "exports").apply { mkdirs() }
                directory.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
                val file = File.createTempFile("wall-", ".png", directory)
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                val uri = FileProvider.getUriForFile(context, context.packageName + ".exports", file)
                val intent = try { manager.getCropAndSetWallpaperIntent(uri) }
                    catch (_: IllegalArgumentException) { error(context.getString(R.string.no_editor)) }
                ApplyResult.SystemEditor(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        } finally { bitmap.recycle() }
    }
}
