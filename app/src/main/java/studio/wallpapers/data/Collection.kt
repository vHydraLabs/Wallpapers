package studio.wallpapers.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.Serializable

@Entity(tableName = "wallpapers")
data class Wallpaper(
    @PrimaryKey val id: String,
    val name: String,
    val created: Long,
    val originalWidth: Int,
    val originalHeight: Int,
    val centerX: Float = .5f,
    val centerY: Float = .5f,
    val zoom: Float = 1f,
    val homePreview: Boolean = false,
    val selected: Boolean = false,
    val fileName: String = id
) : Serializable

@Dao
abstract class CollectionDao {
    @Query("SELECT * FROM wallpapers ORDER BY created ASC, id ASC")
    abstract fun observe(): Flow<List<Wallpaper>>

    @Query("SELECT fileName FROM wallpapers")
    abstract suspend fun files(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM wallpapers WHERE id = :id)")
    abstract suspend fun contains(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun put(item: Wallpaper)

    @Query("UPDATE wallpapers SET selected = (id = :id)")
    abstract suspend fun select(id: String)

    @Transaction
    open suspend fun save(item: Wallpaper) {
        put(item)
        select(item.id)
    }
}

@Database(entities = [Wallpaper::class], version = 1, exportSchema = false)
abstract class CollectionDb : RoomDatabase() {
    abstract fun collection(): CollectionDao
}

private val Context.preferences by preferencesDataStore("editor")
enum class SurfaceStyle(val title: String) {
    LIQUID_GLASS("Liquid Glass"),
    MATERIAL_EXPRESSIVE("Material 3 Expressive"),
    XIAOMI_HYPEROS("Xiaomi HyperOS")
}

data class AppearanceSettings(
    val intensity: Int = 100,
    val edgeDp: Int = 12,
    val style: SurfaceStyle = SurfaceStyle.LIQUID_GLASS
)

class EditorPreferences(private val context: Context) {
    private val onboarded = booleanPreferencesKey("languageSetupComplete")
    val setupComplete = context.preferences.data.map { it[onboarded] ?: false }
    suspend fun completeSetup() { context.preferences.edit { it[onboarded] = true } }

    private val home = booleanPreferencesKey("lastHomePreview")
    private val intensity = intPreferencesKey("refractionIntensityPercent")
    private val edge = intPreferencesKey("refractionEdgeDp")
    private val style = stringPreferencesKey("controlSurfaceStyle")
    val appearance = context.preferences.data.map { prefs ->
        val defaults = AppearanceSettings()
        AppearanceSettings((prefs[intensity] ?: defaults.intensity).coerceIn(0, 160),
            (prefs[edge] ?: defaults.edgeDp).coerceIn(4, 24),
            SurfaceStyle.entries.firstOrNull { it.name == prefs[style] } ?: defaults.style)
    }
    suspend fun saveAppearance(value: AppearanceSettings) {
        context.preferences.edit {
            it[intensity] = value.intensity
            it[edge] = value.edgeDp
            it[style] = value.style.name
        }
    }

    val homePreview = context.preferences.data.map { it[home] ?: false }
    suspend fun rememberMode(value: Boolean) { context.preferences.edit { it[home] = value } }
}
