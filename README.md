# Persian Music Player

A lightweight native Android music player with a modern, minimal interface and Persian lyrics support planned.

## Current foundation

- Native Android application written in Kotlin.
- Minimum Android version: Android 6.0 (API 23).
- Dark interface with Persian labels.
- Local audio discovery through Android MediaStore.
- Local playback powered by AndroidX Media3 ExoPlayer and a background MediaSession service.
- Search by song title, artist, and album.
- Initial sections for recently played, songs, artists, albums, playlists, and folders.
- GitHub Actions workflow builds a debug APK.

## Offline-first, multi-server design

The app is being structured to support zero, one, or multiple independent storage servers. The local music files remain on the phone. Servers store metadata, lyrics, translations, and edit history only.

- Stable independent server IDs; no shared database assumptions.
- Independent read/health checks, so one offline provider does not block the others.
- Aggregated reads with source-server identity retained.
- Explicit single-server write destinations by default; no accidental write broadcast.
- Conflicting versions are preserved and surfaced instead of silently overwriting one another.
- Provider API v1 and setup notes: [SYNC_ARCHITECTURE.md](SYNC_ARCHITECTURE.md).

Server authentication will use a secure Android Keystore-backed credential vault before real user credentials are introduced. Never put API keys in the APK or repository.

## Build

GitHub Actions builds `app/build/outputs/apk/debug/app-debug.apk` on pushes to `main`.

## Product constraints

- No online music streaming.
- Music files stay on the device.
- Keep the app lightweight for lower-end Android phones.
- Free hosting is optional; limits, sleep policies, and data retention vary by provider.
