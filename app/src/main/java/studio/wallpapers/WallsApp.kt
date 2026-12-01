package studio.wallpapers

import android.app.Application
import androidx.room.Room
import studio.wallpapers.data.*
import studio.wallpapers.images.Images
import studio.wallpapers.system.WallpaperService

class WallsApp : Application() {
    val collection: CollectionDao by lazy { Room.databaseBuilder(this, CollectionDb::class.java, "collection.db")
        .addMigrations(CollectionDb.addHomeCrop).build().collection() }
    private val imageStore = lazy { Images(this) }
    val images by imageStore

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (imageStore.isInitialized()) images.releaseCachedPreviews()
    }
    val service by lazy { WallpaperService(this, images) }
    internal val weather by lazy { studio.wallpapers.weather.WeatherRepository(this) }
    val prefs by lazy { EditorPreferences(this) }
}
