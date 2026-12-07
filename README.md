# Billas Radio

Billas Radio is a free Android radio and podcast app for phones and Android/Google TV. It brings together live internet radio, podcast listening, and a simple car/TV-friendly player in one app.

## What it is
- A modern radio player built on the Radio Browser directory, with a bundled starter station list so it works even when the directory is unavailable.
- A podcast player (search, follow shows, stream episodes, download for offline listening).
- Designed to work well on touch screens and with TV/DPAD navigation.

## Features
- **Live radio**: browse and play thousands of internet radio stations.
- **Discover stations**: Home, Popular, Recent, Search, Genres, and Countries.
- **Favourites**: save stations and manage them easily.
- **Podcasts**: search podcasts, follow shows, view episodes, continue listening, and download episodes for offline playback (with saved progress/resume).
- **Playback controls**: play/pause/next/previous, background playback, notification/media controls, and resume last station.
- **Audio options**: equalizer presets, volume normalization, and audio passthrough option.
- **Sleep timer**: automatically stop playback after a set time.
- **Home screen widget**: compact 4x1 widget with artwork, title, and playback controls.
- **Backup & import**: export/import favourites (M3U) and import a remote playlist from a URL (M3U/PLS/JSON).
- **Customization**: themes, waveform visualizer styles, startup category, home/genre curation, and screensaver/ambient display.
- **Android TV support**: TV layout with DPAD-friendly navigation and a TV banner.
- **Language**: English UI.

## Build
- Open the `BillasRadio` project in Android Studio (or use Gradle) and build the `app` module.
- Debug APK output: `app/build/outputs/apk/debug/`

## Notes
- Station data comes from the community Radio Browser project; podcast search/feeds use public podcast sources (iTunes search + podcast RSS feeds).
- The in-app update URL is not configured in this build.