# onecast

An all-in-one Android audio content player uniting **Music**, **Live Radio**, **Podcasts**, **Audiobooks**, and **Local Audio** into a single dark-mode, offline-first Jetpack Compose + AndroidX Media3 experience.

## Features
- **Music**: YouTube Music catalog search/browse/radio autoplay, synced & plain lyrics via LRCLIB + local `.lrc` sidecars, quality-aware streaming.
- **Live Radio**: Global directory via Radio-Browser, `.m3u`/`.m3u8`/`.pls`/`.asx`/`.xspf` playlist import, live ICY metadata, and direct stream recording to local files.
- **Podcasts**: iTunes/Apple search, RSS 2.0 & Atom parsing, Podcasting 2.0 JSON chapters & transcripts, Podlove Simple Chapters, clickable show-note timestamps, OPML 2.0 import/export, and background sync via WorkManager.
- **Audiobooks**: LibriVox catalog & Internet Archive artwork resolution, chapter-level + whole-book auto-resume with smart rewind, timestamped bookmarks.
- **Aggressive Caching & Offline Downloads**: Dual-tier Media3 `SimpleCache` (configurable LRU streaming cache + non-evicting permanent offline download cache via `DownloadService`).
- **Audio Engine**: 5-band Equalizer with presets, Bass Boost, Loudness Normalization, per-format playback speeds, Sleep Timer with 15s fade-out + shake-to-extend, Android Auto browse tree, and Home Screen widget.

## Building & Downloading APKs
Compilation, lint checks, unit tests, and APK builds run automatically on **GitHub Actions** (`.github/workflows/build.yml`).
Download `onecast-debug-apk` or `onecast-release-apk` directly from the latest workflow run artifacts or Releases tab.
