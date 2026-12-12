# Persian Music Player

A lightweight native Android music player with a modern, minimal interface and Persian lyrics support planned.

## Current foundation

- Native Android application written in Kotlin.
- Minimum Android version: Android 6.0 (API 23).
- Dark interface with Persian labels.
- Local audio discovery through Android MediaStore.
- Audio permission handling for Android 13+ and older Android versions.
- Local playback powered by AndroidX Media3 ExoPlayer.
- Search by song title, artist, and album.
- Initial sections for recently played, songs, artists, albums, playlists, and folders.
- GitHub Actions workflow configured to build a debug APK.

## Build

The GitHub Actions workflow builds the debug APK on pushes to `main` and manual workflow dispatches.

Expected artifact:
`app/build/outputs/apk/debug/app-debug.apk`

## Planned work

The current commit is an initial functional foundation, not the complete product. Remaining work includes:

- Reliable background playback and media notification/session controls.
- Persistent playlists and folder hierarchy filtering.
- Sorting by title, date added, duration, and file size.
- Full player screen, album artwork, and gesture controls.
- Offline lyrics and Persian translations with line timing and editing.
- Cloud API and owner web panel.
- Automated build verification and device testing.

No online music streaming is included in the product plan. Music files remain on the user's device; the planned server stores metadata, lyrics, translations, and edit history.
