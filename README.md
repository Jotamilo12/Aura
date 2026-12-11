# Aura

Aura is a music player for Android. It plays the music you already have on your phone. No ads, no accounts, and it only goes online when you ask for lyrics or album art.

Current version: **3.12**. It's not on the Play Store, I build the APK myself.

## What it does

- Plays in the background, with controls in the notification, the lock screen, your headphones and Android Auto.
- Browse by songs, albums, artists, playlists and folders. Search ignores accents and capital letters.
- Opens right where you left off, same song and same second.
- Queue: play next, add to queue, remove songs or save the queue as a playlist. "Play all" queues the whole library.
- Playback speed from 0.5x to 2x, and an option to skip silences.
- Karaoke mode (takes out the vocals) and podcast mode (makes voices clearer).
- Equalizer with presets and bass boost.
- Sleep timer.
- Lyrics: it reads a `.lrc` file next to the song. If there isn't one, it can find them online (LRCLIB) and save them so they work offline. Synced lyrics highlight the line that's playing, and you can tap a line to jump there.
- Your recap: minutes listened, top songs, artists and albums by week, month, year or all time.
- Favorites, your own playlists, and you can delete songs from the phone (Android asks first).
- Light and dark theme, 9 accent colors and 15 languages.
- 3 home screen widgets.

## Install

Copy the APK to your phone and open it. Android will ask you to allow installs from that app.

To update, just install the new APK on top of the old one. Don't uninstall first, or you lose your playlists, favorites and stats.

## Android Auto

Since Aura doesn't come from the Play Store, Android Auto hides it until you turn on unknown sources:

1. On the phone, open the Android Auto settings.
2. Scroll down and tap the version number 10 times. Accept to turn on developer settings.
3. In the three dot menu, open developer settings and turn on "Unknown sources".
4. Unplug and reconnect Android Auto. If Aura still isn't there, check "Customize launcher" and turn it on.

## Building it

Open this folder in Android Studio and hit Run. You can also build it with Gradle 8.9 and JDK 17:

```
gradle assembleRelease
```

The build files go to `%LOCALAPPDATA%\AuraBuild\out` and not inside the project. I keep the project in OneDrive, and OneDrive locks files in the middle of a build. The release build is signed with the debug key, so it installs without setting up a keystore.

My own scripts to build and publish stay on my computer, they're not on GitHub.

## Tech

- Kotlin, Jetpack Compose (Material 3) and Media3 / ExoPlayer
- Android 8.0 or newer, targets Android 14
- JDK 17 to build

The code is in `app/src/main/java/com/jotam/aura/`:

- `data/` the music library, settings, favorites, playlists and history
- `playback/` the player service, the queue, equalizer, karaoke and sleep timer
- `lyrics/` reading `.lrc` files and searching LRCLIB
- `widget/` the home screen widgets
- `ui/` screens, components and the theme

The texts are in `app/src/main/res/values*/strings.xml`. English is the base language.

## Permissions

- Read your audio files
- Notifications, for the player controls
- Keep playing with the app closed and the screen off
- Internet, only for lyrics and album art when you ask for them
- Change system settings, only if you set a song as your ringtone or alarm

Your music never leaves the phone.

---

Made by Camilo Calderón · [Instagram @jotamilo12](https://www.instagram.com/jotamilo12)
