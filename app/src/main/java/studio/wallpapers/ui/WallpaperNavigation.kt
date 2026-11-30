package studio.wallpapers.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.*
import studio.wallpapers.data.Wallpaper

internal enum class Screen { Collection, Create, Editor, Actions, Optics }

internal const val CardCornerFraction = .105f
internal val LocalPhotoTransition = staticCompositionLocalOf<@Composable (String, Boolean) -> Modifier> { { _, _ -> Modifier } }

private class PhotoOutline(private val fraction: State<Float>) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(Rect(Offset.Zero, size), CornerRadius(size.minDimension * fraction.value)))
}

@Composable
internal fun rememberCollectionPager(wallpapers: List<Wallpaper>): PagerState {
    val activeIndex = wallpapers.indexOfFirst { it.selected }
    // Construct the pager at the committed selection. The page count and the page keys
    // now belong to the same collection revision, including the very first insertion.
    return key(wallpapers.getOrNull(activeIndex)?.id) {
        rememberPagerState(initialPage = activeIndex.coerceAtLeast(0)) { wallpapers.size }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun WallpaperNavigation(screen: Screen, content: @Composable (Screen) -> Unit) {
    // A new import has no existing card to share with the editor. Keep its entire
    // transition outside the shared-element scope, including the frame after insertion.
    Crossfade(screen == Screen.Create, modifier = Modifier.fillMaxSize(),
        animationSpec = tween(240), label = "New wallpaper") { creating ->
        if (creating) {
            content(Screen.Create)
            return@Crossfade
        }
        val collectionScreen = if (screen == Screen.Create) Screen.Collection else screen
        SharedTransitionLayout {
            val navigation = updateTransition(collectionScreen, label = "Navigation")
            val corner = navigation.animateFloat(
                transitionSpec = { tween(330, easing = FastOutSlowInEasing) }, label = "Photo corners"
            ) { if (it == Screen.Collection) CardCornerFraction else 0f }
            val outline = remember(corner) { PhotoOutline(corner) }
            navigation.AnimatedContent(modifier = Modifier.fillMaxSize(), transitionSpec = {
                val returning = targetState == Screen.Collection
                val layers = if (returning) {
                    EnterTransition.None togetherWith fadeOut(tween(230))
                } else {
                    fadeIn(tween(230)) togetherWith ExitTransition.KeepUntilTransitionsFinished
                }
                layers.apply { targetContentZIndex = if (returning) 0f else 1f }.using(null)
            }) { route ->
                val visibility = this
                CompositionLocalProvider(LocalPhotoTransition provides { id, loaded ->
                    if (!loaded) Modifier else Modifier.sharedBounds(
                        rememberSharedContentState("photo/$id"), visibility,
                        boundsTransform = { _, _ -> tween(330, easing = FastOutSlowInEasing) },
                        enter = fadeIn(tween(160)), exit = ExitTransition.None,
                        zIndexInOverlay = if (visibility.transition.targetState == EnterExitState.Visible) 1f else 0f,
                        clipInOverlayDuringTransition = remember(id, outline) { OverlayClip(outline) }
                    )
                }) {
                    content(route)
                }
            }
        }
    }
}
