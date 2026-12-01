package studio.wallpapers

import studio.wallpapers.R
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import studio.wallpapers.data.AppearanceSettings
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.data.PhotoCrop
import studio.wallpapers.images.*
import studio.wallpapers.system.*
import studio.wallpapers.weather.*

class LibraryModel(application: Application, private val state: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as WallsApp
    internal val weather get() = app.weather
    val images get() = app.images
    val items = app.collection.observe().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val draft = state.getStateFlow<Wallpaper?>("draft", null)
    val setupComplete = app.prefs.setupComplete
    val languageOpen = state.getStateFlow("languageOpen", false)
    fun showLanguages(open: Boolean) { state["languageOpen"] = open }
    fun chooseLanguage(tag: String) = operation(app.getString(R.string.saving)) {
        val manager = app.getSystemService(android.app.LocaleManager::class.java)
        manager.applicationLocales = android.os.LocaleList.forLanguageTags(tag)
        app.prefs.completeSetup()
        showLanguages(false)
    }
    val appearance = app.prefs.appearance
    val opticsOpen = state.getStateFlow("opticsOpen", false)
    fun setOpticsOpen(open: Boolean) { state["opticsOpen"] = open }
    fun saveOptics(settings: AppearanceSettings) = operation(app.getString(R.string.saving)) {
        app.prefs.saveAppearance(settings)
        setOpticsOpen(false)
    }
    val detail = state.getStateFlow<String?>("detail", null)
    val systemIntents = Channel<Intent>(Channel.BUFFERED)
    var busy by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var isNewDraft: Boolean
        get() = state["fresh"] ?: false
        private set(value) { state["fresh"] = value }

    init {
        viewModelScope.launch {
            images.prune(app.collection.files().toSet() + listOfNotNull(draft.value?.fileName))
        }
    }

    private fun operation(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        message = null
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.localizedMessage ?: app.getString(R.string.failed) }
            finally { busy = null }
        }
    }

    fun importPhoto(uri: Uri) = operation(app.getString(R.string.opening_photo)) {
        val mode = app.prefs.homePreview.first()
        val item = images.importPhoto(uri, mode)
        isNewDraft = true
        state["draft"] = item
    }

    fun openWeather() = openSky(WEATHER_ID)

    internal fun openSky(id: String) = operation(app.getString(R.string.opening)) {
        val saved = items.filterNotNull().first().firstOrNull { it.id == id }
        isNewDraft = saved == null
        state["draft"] = saved ?: Wallpaper(id,app.getString(skyName(id)),
            System.currentTimeMillis(),9,16,fileName="")
        state["detail"] = null
    }

    fun applyWeather(id: String) = operation(app.getString(R.string.opening)) {
        val manager = android.app.WallpaperManager.getInstance(app)
        check(manager.isWallpaperSupported && manager.isSetWallpaperAllowed) { app.getString(R.string.policy_error) }
        systemIntents.send(Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            android.content.ComponentName(app,if (id == NIGHT_RAIN_ID) NightRainService::class.java else LiveSkyService::class.java)))
    }

    fun select(item: Wallpaper) = operation(app.getString(R.string.opening)) {
        app.collection.select(item.id)
        state["detail"] = item.id
    }

    fun edit(item: Wallpaper) {
        isNewDraft = false
        state["draft"] = item
        state["detail"] = null
    }

    fun name(value: String) { draft.value?.let { state["draft"] = it.copy(name = value.take(80)) } }
    fun mode(home: Boolean) { draft.value?.let { state["draft"] = it.copy(homePreview = home) } }
    fun toggleDiptych() { draft.value?.let { state["draft"] = it.toggleDiptych() } }
    fun transform(aspect: Float, ax: Float, ay: Float, dx: Float, dy: Float, scale: Float) {
        val item = draft.value ?: return
        val imageAspect = item.originalWidth.toFloat() / item.originalHeight
        val crop = item.cropFor(item.homePreview)
        val zoom = (crop.scale * scale).coerceIn(1f, 8f)
        val before = frame(imageAspect, aspect, crop.x, crop.y, crop.scale)
        val after = frame(imageAspect, aspect, crop.x, crop.y, zoom)
        val (x, y) = gesture(before, after, ax, ay, dx, dy)
        state["draft"] = item.withCrop(item.homePreview, PhotoCrop(x, y, zoom))
    }

    fun save() = operation(app.getString(R.string.saving)) {
        val item = draft.value ?: return@operation
        if (!isSky(item.id)) app.prefs.rememberMode(item.homePreview)
        app.collection.save(item.copy(name = item.name.trim().ifEmpty { app.getString(R.string.my_wall) }))
        // Room publishes invalidations asynchronously after committing the transaction.
        // Keep the editor alive until the collection has a real destination for this ID.
        if (isNewDraft) items.filterNotNull().first { rows -> rows.any { it.id == item.id } }
        state["draft"] = null
        message = app.getString(R.string.saved)
    }

    fun cancel() {
        if (busy != null) return
        val item = draft.value
        if (isNewDraft && item != null && !isSky(item.id)) viewModelScope.launch {
            if (!app.collection.contains(item.id)) images.discard(item)
        }
        state["draft"] = null
    }

    fun closeDetail() { state["detail"] = null }

    private data class PairStep(val item: Wallpaper, val width: Int, val height: Int, val screen: Destination,
                                val lockApplied: Boolean = false) : java.io.Serializable

    fun systemHint(live: Boolean): String {
        val pair = state.get<PairStep>("pairEditor")
        return when {
            pair != null -> app.getString(R.string.pair_confirm, app.getString(pair.screen.label))
            live -> app.getString(R.string.weather_live_hint)
            else -> app.getString(R.string.editor_hint)
        }
    }

    fun editorFinished(accepted: Boolean) {
        val pair = state.remove<PairStep>("pairEditor")
        if (accepted && pair?.screen == Destination.LOCK) {
            operation(app.getString(R.string.applying)) { applyPair(pair.copy(screen=Destination.HOME)) }
        } else {
            closeDetail()
            message = app.getString(when {
                !accepted && pair?.lockApplied == true -> R.string.pair_partial
                !accepted -> R.string.editor_closed
                else -> R.string.editor_return
            })
        }
    }

    fun editorUnavailable(reason: Int) {
        val pair = state.remove<PairStep>("pairEditor")
        message = app.getString(if (pair?.lockApplied == true) R.string.pair_partial else reason)
    }

    private suspend fun applyPair(step: PairStep) {
        val result = try { app.service.apply(step.item, step.screen, step.width, step.height) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (!step.lockApplied) throw e
            message = app.getString(R.string.pair_partial)
            return
        }
        when (result) {
            is ApplyResult.SystemEditor -> {
                state["pairEditor"] = step
                systemIntents.send(result.intent)
            }
            ApplyResult.Applied -> if (step.screen == Destination.LOCK) {
                applyPair(step.copy(screen=Destination.HOME,lockApplied=true))
            } else {
                closeDetail()
                message = if (step.lockApplied) app.getString(R.string.applied,app.getString(Destination.BOTH.label))
                    else app.getString(R.string.applied,app.getString(Destination.HOME.label))
            }
        }
    }

    fun apply(item: Wallpaper, destination: Destination, width: Int, height: Int) = operation(app.getString(R.string.applying)) {
        if (destination == Destination.BOTH && item.cropFor(true) != item.cropFor(false)) {
            applyPair(PairStep(item,width,height,Destination.LOCK))
            return@operation
        }
        when (val result = app.service.apply(item, destination, width, height)) {
            ApplyResult.Applied -> {
                closeDetail()
                message = app.getString(R.string.applied, app.getString(destination.label))
            }
            is ApplyResult.SystemEditor -> systemIntents.send(result.intent)
        }
    }
}
