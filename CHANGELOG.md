# Changelog

All notable changes to AdBerry are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[semantic versioning](https://semver.org/).

The Android package ID stays `com.samosa.minitube` across all versions so
updates install over existing builds and keep shortcuts, downloads, logins and
settings.

---

## [2.7.0] — 2026-12-14

Built-in media downloader. APK: **99,151,968 bytes (about 95 MB, 94.6 MiB)**,
`versionCode 19`, same `CN=MiniTube` signing key. The jump in size is the
bundled yt-dlp/Python/FFmpeg engine for `arm64-v8a` and `armeabi-v7a`.

### Added

- **yt-dlp + FFmpeg media downloader** inside the browser
  (`youtubedl-android` 0.18.1): the toolbar Download button appears on
  supported sites and on pages with a `<video>` element.
- Native format sheet built from yt-dlp's `--dump-single-json` output: up to
  4K/1440p/1080p/720p/480p or Best, MP3/M4A/original audio, manual and
  auto-generated subtitle languages, and a per-download folder choice.
- Foreground download service with a three-download queue, live progress,
  speed, size and ETA, system notifications, cancel, retry, remove and
  interrupted-download recovery.
- Publishing through a SAF tree, MediaStore `Downloads/AdBerry` (API 29+) or
  the legacy public Downloads/app Movies folder, with unique file names.
- **Update engine** action in the Downloads page to fetch the latest stable
  yt-dlp without an app update.
- `media.js` page detector, `res/raw/keep.xml` to stop resource shrinking from
  dropping the yt-dlp binary, and `tools/fetch_media_engine.ps1` for resumable
  engine downloads.
- Optional local Maven mirror (`../offline-maven`) so builds do not depend on
  Maven Central's throttled 59 MB and 139 MB artifacts.

### Changed

- `downloads.html` now has a Media downloads section above the browser
  downloads list, with a folder line and engine status.
- Minimal JS bridge additions (`MiniMedia`) and two menu items: Download video
  from this page, and Download folder.
- Version `2.7.0`, `versionCode 19`; `POST_NOTIFICATIONS`,
  `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_DATA_SYNC` permissions;
  `largeHeap` for the engine.

### Notes

- The engine is **GPL-3.0**. See the licensing section of the README before
  distributing binaries.

---

## [2.6.0] — 2026-12-03

News-first home screen and purple brand refresh. APK: **916,862 bytes
(896 KB)**, `versionCode 18`, same `CN=MiniTube` signing key.

### Added

- News-first home page: Top Stories, Technology, AI, Business, Health, Sports
  and World categories with horizontally scrollable filter chips.
- Live BBC / Google News headlines through a CORS-safe JSONP reader, with
  per-category caching and a 28-article offline fallback.
- News cards with thumbnail, headline, publisher, relative time and a link to
  the original article, plus shimmer skeletons and an empty state.
- Purple berry launcher icon and matching in-app header logo.
- Light theme with a purple dark variant, switchable from the menu.

### Changed

- All brand accents moved from red to purple (`#5B21F5` / `#7C3AED`), including
  the bottom bar, progress indicators, menu dialogs, About, Downloads and block
  pages.
- Shortcuts are presented as a two-column grid with an Add Shortcut tile and an
  Edit mode for removal.
- Home link targets use new AI / news shortcuts and source-specific "See More"
  links.

### Removed

- The old "Trending Now" home section.
- The Trending item in the bottom navigation; the bar is now Home / YouTube /
  Menu.

---

## [2.5.0] — 2026-12-01

First public release. APK: **814,168 bytes (795 KB)**, `versionCode 16`,
signed with the existing `CN=MiniTube` key (APK Signature Scheme v2).

### Added

- Public open-source release under the MIT license.
- Full documentation set: architecture, file structure, UML, comparison,
  build guide, contributing and security policy.
- Repository banner, icon and a home-screen layout schematic.
- CI workflow that builds a debug APK on every push and pull request.

### Changed

- Display name is **AdBerry** (package ID unchanged).
- About dialog reports **AdBerry 2.5**.
- Theme menu removed. The chrome stays on the dark palette and websites render
  in their own colours on a white WebView base.

### Fixed (from the 2.4 line)

- White pages no longer render black on Android 13+ (algorithmic darkening and
  `setForceDark` are disabled).
- YouTube video start latency: removed the global `JSON.stringify` patch,
  XHR body rewrites, timer compression and the deep player-tree walk. The
  in-stream ad script only strips top-level ad keys, adds CSS and clicks
  visible skip buttons.
- Host filter and path/query URL rules no longer interfere with video playback
  (`serverAbrStreamingUrl` is never removed).
- Clearing browsing data keeps logins: cookies are preserved and only
  non-Google / non-YouTube site storage is deleted.

---

## [2.4] — 2026-11

### Added

- Built-in 18+ domain filter using a dedicated Bloom filter at 0.01% FPR,
  applied to main frames and subresources.
- YouTube Restricted Mode cookie (`PREF=f6=40000000`) and Google SafeSearch
  (`safe=active`) linked to the 18+ toggle.
- Secure DNS helper: explains Android Private DNS, opens the system screen and
  copies `family.cloudflare-dns.com`.
- In-app Downloads page backed by `DownloadManager`.
- Icon-only bottom navigation (Home / YouTube / Menu).

### Changed

- Menu rebuilt with icons; desktop-site toggle and download management.
- YouTube tab opens Shorts; the bottom bar hides on YouTube hosts.

### Fixed

- Video playback and latency regressions caused by aggressive ad-script hooks.
- Black “laptop screen” pages caused by forced dark mode.

---

## [2.0] — 2026

### Added

- YouTube video support inside the WebView.
- Network-level host blocking with Bloom filters and a cosmetic JavaScript
  filter.
- Parent-domain reduction in the filter compiler.
- Offline home page with shortcuts and an in-app download manager.
- Single dependency (`androidx.webkit:webkit`), pure Java, one Activity.

---

## Earlier versions

Versions before 2.0 were local builds of a minimal WebView wrapper (“MiniTube”)
and were never published. The package ID, keystore and update path are inherited
from those builds.

---

## Versioning notes

- **MAJOR** — user-visible behaviour that breaks expectations, or a package
  change (not planned).
- **MINOR** — new features such as tabs, per-site toggles or filter updates.
- **PATCH** — fixes that do not change settings or storage.

Filter data is versioned with the app. Updating the embedded lists requires a
new release; the app does not download filters at runtime.
