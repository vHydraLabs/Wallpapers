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
import studio.wallpapers.images.*
import studio.wallpapers.system.*

class LibraryModel(application: Application, private val state: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as WallsApp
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
    fun transform(aspect: Float, ax: Float, ay: Float, dx: Float, dy: Float, scale: Float) {
        val item = draft.value ?: return
        val imageAspect = item.originalWidth.toFloat() / item.originalHeight
        val zoom = (item.zoom * scale).coerceIn(1f, 8f)
        val before = frame(imageAspect, aspect, item.centerX, item.centerY, item.zoom)
        val after = frame(imageAspect, aspect, item.centerX, item.centerY, zoom)
        val (x, y) = gesture(before, after, ax, ay, dx, dy)
        state["draft"] = item.copy(centerX = x, centerY = y, zoom = zoom)
    }

    fun save() = operation(app.getString(R.string.saving)) {
        val item = draft.value ?: return@operation
        app.prefs.rememberMode(item.homePreview)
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
        if (isNewDraft && item != null) viewModelScope.launch {
            if (!app.collection.contains(item.id)) images.discard(item)
        }
        state["draft"] = null
    }

    fun closeDetail() { state["detail"] = null }

    fun apply(item: Wallpaper, destination: Destination, width: Int, height: Int) = operation(app.getString(R.string.applying)) {
        when (val result = app.service.apply(item, destination, width, height)) {
            ApplyResult.Applied -> {
                closeDetail()
                message = app.getString(R.string.applied, app.getString(destination.label))
            }
            is ApplyResult.SystemEditor -> systemIntents.send(result.intent)
        }
    }
}
