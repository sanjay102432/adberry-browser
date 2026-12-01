# Changelog

All notable changes to AdBerry are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[semantic versioning](https://semver.org/).

The Android package ID stays `com.samosa.minitube` across all versions so
updates install over existing builds and keep shortcuts, downloads, logins and
settings.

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
