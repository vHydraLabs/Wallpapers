# Wallpapers

Wallpapers is a wallpaper selector for Android 14 and later. Photo wallpapers work offline. Frame a photo once, keep it in your carousel, and apply it to your lock screen, home screen, or both.

## Install

Download the APK from [GitHub Releases](https://github.com/vHydraLabs/Wallpapers/releases). The 1.5.1 APK is a debug-signed build. You can install it over earlier builds signed by vHydraLabs with the same key. Android may ask you to allow installation from the app that opened the download.

## Use Wallpapers

1. Tap **+** and choose a photo in the Android Photo Picker.
2. Pinch to zoom, drag to frame, and switch between the lock and home previews. Tap **Save** to add the wallpaper to your collection.
   To create a diptych, tap **Separate crops** and frame each screen independently. **Link crops** uses the current view for both screens. Existing photos start with their original crop on both.
3. Swipe to a saved wallpaper and tap its card to apply it. Android may open the system wallpaper editor for final confirmation.
4. Open **Settings** to preview **Liquid Glass**, **Material 3 Expressive**, or **Xiaomi HyperOS 4** and save your choice. Expressive uses Android’s system color palette and Material Symbols Rounded. HyperOS uses a large left-aligned title, grouped controls and soft glass that responds to touch. Both follow the system light or dark theme. Liquid Glass also lets you adjust refraction strength and edge width.

Wallpapers keeps a private copy of each imported photo and stores its framing separately. Moving or deleting the gallery original leaves the saved wallpaper available. Uninstalling the app or clearing its data removes the collection.

The interface supports English, Spanish, Czech, Russian, and German. The optional invisible launcher widget opens a confirmation where a two-second hold launches Wallpapers.

## Live weather

Tap the cloud in the carousel, then **Use my approximate location**. The preview shows the latest weather reading and its timestamp. Save the sky to your collection, open its card and choose **Set live wallpaper**. Android shows the destinations supported by your device.

The app sends coordinates rounded to one decimal place to [Open-Meteo](https://open-meteo.com/) and caches the last successful reading. It checks for new conditions about every 30 minutes while the weather wallpaper or its animated preview is visible. When Android restricts location access the wallpaper uses the last available area. Without a connection it keeps the cached weather and continues calculating the solar cycle locally. It requests approximate foreground location only.

Tap **Try weather** in the weather editor to scrub from day to night with clouds, drizzle or a thunderstorm. Leaving the trial restores local weather. **Night rain** opens a separate offline wallpaper with distant city lights. Save it to the collection and apply it through Android just like the local sky.

The live sky follows the local Sun and Moon. Waking the screen sends a brief gust through the clouds. A thunderstorm adds forked lightning. Rain falls to the bottom edge of the screen and splashes back up. Beads attached to the glass merge, slide and refract the lights behind them. Tilting the phone moves the background and falling rain at different speeds. The renderer pauses motion when Android disables animations or enters battery saver. Weather data is provided by [Open-Meteo](https://open-meteo.com/) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## Build from source

Use JDK 17 and the Android SDK with Platform 35 installed. Open the repository in Android Studio, or run the included Gradle wrapper from the project root.

```sh
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To run the instrumented tests, connect an Android 14 or newer device or emulator and run the following command.

```sh
./gradlew :app:connectedDebugAndroidTest
```

The Kotlin source is under `app/src/main/java/studio/wallpapers`. Compose renders the carousel and editor. Room stores the collection, DataStore stores appearance preferences, and the Liquid Glass renderer samples the backdrop with an AGSL runtime shader.

## License

The original Wallpapers source is available under the [MIT License](LICENSE). Libre Caslon Text is distributed under the [SIL Open Font License 1.1](app/src/main/assets/fonts/Caslon-OFL.txt). The AndroidX Material 3 motion tokens and the Gradle wrapper use the [Apache License 2.0](app/src/main/assets/licenses/AndroidX-Material3.txt).

The Expressive icons are Google's Material Symbols Rounded, converted to Android vector drawables. [Source](https://github.com/google/material-design-icons) · [Apache License 2.0](app/src/main/assets/licenses/Material-Symbols.txt)
