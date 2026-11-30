package studio.wallpapers

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import studio.wallpapers.data.CollectionDb
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.ui.LocalPhotoTransition
import studio.wallpapers.ui.Screen
import studio.wallpapers.ui.WallpaperNavigation
import studio.wallpapers.ui.rememberCollectionPager

@RunWith(AndroidJUnit4::class)
class SaveNavigationTest {
    @Test
    fun firstAndSubsequentInsertionsReturnToTheCommittedCard() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CollectionDb::class.java).build()
        val dao = db.collection()
        val draft = mutableStateOf<Wallpaper?>(null)
        val visible = MutableStateFlow("")
        val openEditor = MutableStateFlow("")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        val rows by remember { dao.observe() }.collectAsState(initial = emptyList())
                        val pager = rememberCollectionPager(rows)
                        val route = if (draft.value == null) Screen.Collection else Screen.Create
                        WallpaperNavigation(route) { page ->
                            if (page == Screen.Create) {
                                draft.value?.let { item ->
                                    val photo = LocalPhotoTransition.current(item.id, true)
                                    assertEquals(Modifier, photo)
                                    Box(Modifier.fillMaxSize().then(photo).onGloballyPositioned {
                                        openEditor.value = item.id
                                    })
                                }
                            } else {
                                val snapshot = rows
                                HorizontalPager(state = pager, key = { snapshot[it].id }) { index ->
                                    val item = snapshot[index]
                                    Box(Modifier.size(140.dp, 280.dp)
                                        .then(LocalPhotoTransition.current(item.id, true))
                                        .onGloballyPositioned {
                                            if (draft.value == null && pager.currentPage == index) visible.value = item.id
                                        })
                                }
                            }
                        }
                    }
                }
                repeat(3) { index ->
                    val item = Wallpaper("new-$index", "Photo $index", index.toLong(), 80, 120)
                    scenario.onActivity { draft.value = item }
                    withTimeout(5_000) { openEditor.first { it == item.id } }
                    dao.save(item)
                    dao.observe().first { rows -> rows.any { it.id == item.id && it.selected } }
                    scenario.onActivity { draft.value = null }
                    withTimeout(5_000) { visible.first { it == item.id } }
                }
            }
        } finally { db.close() }
    }
}
