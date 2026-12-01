package studio.wallpapers.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import studio.wallpapers.LibraryModel
import studio.wallpapers.R
import studio.wallpapers.glass.*
import java.util.Locale

private val languages = mapOf("en" to "English", "es" to "Español", "cs" to "Čeština",
    "ru" to "Русский", "de" to "Deutsch")

@Composable
internal fun LanguageSetup(model: LibraryModel, canCancel: Boolean) {
    val context = LocalContext.current
    val systemLanguage = LocalConfiguration.current.locales[0].language
    var choice by rememberSaveable { mutableStateOf(systemLanguage.takeIf(languages::containsKey) ?: "en") }
    val strings = remember(context, choice) {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(choice)) }
        context.createConfigurationContext(config)
    }
    val scene = rememberBackdrop()
    BackHandler(canCancel) { model.showLanguages(false) }
    Box(Modifier.fillMaxSize().background(Night)) {
        Box(Modifier.fillMaxSize().capture(scene)) { Ambient(Modifier.fillMaxSize()) }
        Column(Modifier.align(Alignment.Center).safeDrawingPadding().widthIn(max = 400.dp)
            .fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Label("Wallpapers", 28.sp, weight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Label(strings.getString(R.string.choose_language), 18.sp, LocalControls.current.secondaryText)
            Spacer(Modifier.height(24.dp))
            AppSurface(scene, Modifier.fillMaxWidth(), followsFinger = false) {
                Column {
                    languages.forEach { (tag, title) ->
                        Row(Modifier.fillMaxWidth().height(50.dp)
                            .selectable(choice == tag, role = Role.RadioButton) { choice = tag }
                            .padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Label(title)
                            if (choice == tag) Glyph(Symbol.Check, size = 18.dp, tint=LocalControls.current.primary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            AppSurface(scene, Modifier.height(48.dp), onClick = { model.chooseLanguage(choice) }, primary=true) {
                Label(strings.getString(R.string.continue_setup), modifier = Modifier.padding(horizontal = 24.dp))
            }
            if (canCancel) Box(Modifier.height(48.dp).clickable { model.showLanguages(false) },
                contentAlignment = Alignment.Center) { Label(strings.getString(R.string.cancel), color = LocalControls.current.secondaryText) }
            model.message?.let { Label(it, 14.sp, maxLines = 3) }
        }
    }
}
