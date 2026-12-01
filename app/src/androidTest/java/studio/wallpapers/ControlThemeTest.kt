package studio.wallpapers

import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import studio.wallpapers.data.AppearanceSettings
import studio.wallpapers.data.SurfaceStyle
import studio.wallpapers.ui.ControlTheme
import studio.wallpapers.ui.LocalControls
import studio.wallpapers.ui.Symbol

@RunWith(AndroidJUnit4::class)
class ControlThemeTest {
    @Test fun expressiveReadsFrameworkColorsInBothModes() = runBlocking {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            for (dark in listOf(false, true)) {
                val rendered = MutableStateFlow<Pair<Int,Int>?>(null)
                var expected = 0 to 0
                scenario.onActivity { activity ->
                    val config = Configuration(activity.resources.configuration)
                    val mode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
                    expected = activity.getColor(if (dark) android.R.color.system_primary_dark else android.R.color.system_primary_light) to
                        activity.getColor(if (dark) android.R.color.system_on_primary_dark else android.R.color.system_on_primary_light)
                    activity.setContent {
                        CompositionLocalProvider(LocalConfiguration provides config) {
                            ControlTheme(AppearanceSettings(style = SurfaceStyle.MATERIAL_EXPRESSIVE)) {
                                val colors = LocalControls.current
                                SideEffect { rendered.value = colors.primary.toArgb() to colors.onPrimary.toArgb() }
                            }
                        }
                    }
                }
                assertEquals(expected, withTimeout(5_000) { rendered.first { it != null } })
            }
            scenario.onActivity { activity ->
                assertEquals(Symbol.entries.size, Symbol.entries.map { it.materialIcon }.toSet().size)
                Symbol.entries.forEach { requireNotNull(activity.getDrawable(it.materialIcon)) }
            }
        }
    }
}
