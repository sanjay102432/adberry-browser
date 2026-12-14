# File Structure

Every file that matters, what it is for, and whether it is committed or
generated. Sizes are from version 2.7.0.

---

## Repository root

```text
adberry-browser/
├── .github/
│   └── workflows/
│       └── android-build.yml      # CI: build debug APK, upload artifact
├── app/                           # the Android module
├── docs/                          # architecture, UML, comparison, build guide
├── gradle/wrapper/                # Gradle wrapper JAR + properties
├── tools/                         # offline filter compiler (Python)
├── .gitignore
├── build.gradle.kts               # root: Android Gradle Plugin 8.13.2
├── settings.gradle.kts            # project name "AdBerry", module :app
├── gradle.properties              # JVM args, parallel, caching, AndroidX
├── gradlew / gradlew.bat          # Gradle wrapper scripts
├── CHANGELOG.md
├── CONTRIBUTING.md
├── SECURITY.md
├── THIRD_PARTY_NOTICES.md
├── LICENSE
└── README.md
```

| File | Committed | Purpose |
|---|---|---|
| `.gitignore` | yes | Excludes build output, keystores, `local.properties`, raw filter downloads |
| `build.gradle.kts` | yes | Declares AGP `8.13.2`; no other plugins |
| `settings.gradle.kts` | yes | Repositories and `:app` module |
| `gradle.properties` | yes | 2 GB JVM heap, parallel + caching, AndroidX |
| `gradlew`, `gradlew.bat` | yes | Reproducible Gradle 8.14.3 |
| `gradle/wrapper/*` | yes | Wrapper JAR and distribution URL |
| `local.properties` | **no** | Machine-specific `sdk.dir`; created by Android Studio or by hand |
| `LICENSE` | yes | MIT license for the application code |
| `THIRD_PARTY_NOTICES.md` | yes | Upstream licenses for embedded filter data |

---

## `app/`

```text
app/
├── build.gradle.kts
├── proguard-rules.pro
└── src/main/
    ├── AndroidManifest.xml
    ├── java/com/samosa/minitube/
    │   ├── MainActivity.java
    │   ├── AdBlocker.java
    │   ├── BloomFilter.java
    │   ├── Prefs.java
    │   ├── YouTubeMode.java
    │   └── AdblockScript.java
    ├── assets/
    │   ├── home.html
    │   ├── downloads.html
    │   ├── theme.js
    │   ├── yt.js
    │   ├── adblock.js
    │   ├── blocklist.bloom
    │   ├── allowlist.bloom
    │   ├── adult.bloom
    │   └── icons/
    │       ├── adberry.png
    │       ├── tradingview.png
    │       ├── forexfactory.png
    │       ├── reddit.png
    │       ├── news.png
    │       ├── gemini.png
    │       ├── chatgpt.svg
    │       └── deepseek.svg
    └── res/
        ├── layout/activity_main.xml
        ├── drawable/…             # toolbar, nav, menu and background vectors
        ├── mipmap-*/…             # launcher icon densities
        └── values/
            ├── colors.xml
            ├── strings.xml
            └── themes.xml
```

### Module configuration

| File | Purpose |
|---|---|
| `app/build.gradle.kts` | `applicationId com.samosa.minitube`, min 26 / target 36 / compile 36, version 2.7.0, `abiFilters` arm64+armv7, R8, resource shrinking, optional signing from env/`local.properties`, WebKit/Core/DocumentFile and the yt-dlp engine |
| `proguard-rules.pro` | `-dontwarn org.chromium.**` plus keep rules for `com.yausername.**`, Jackson, Kotlin and annotations |
| `AndroidManifest.xml` | `INTERNET`, `ACCESS_NETWORK_STATE`, storage (≤ API 28), `POST_NOTIFICATIONS`, foreground-service data-sync, `largeHeap`, media service, FileProvider, single `MainActivity`, `http`/`https` intent filter, `allowBackup`, cleartext enabled |

### Java classes

| File | Size | Role |
|---|---|---|
| `MainActivity.java` | 100 KB | Activity, WebView client/chrome client, navigation policy, menus/dialogs, clear data, downloads, media picker/folder, secure DNS, Restricted Mode, JS bridges, theme (dormant) |
| `DownloadEngine.java` | 24 KB | yt-dlp/FFmpeg init, `--dump-single-json` format fetch, job execution, progress parsing, cancel, engine update, error text |
| `MediaDownloadService.java` | 11 KB | `dataSync` foreground service, three-worker queue, summary/result notifications, interruption recovery |
| `MediaInfo.java` | 11 KB | Raw yt-dlp JSON → video rows, audio choices, subtitles, labels and sizes |
| `MediaPickerDialog.java` | 21 KB | Native bottom sheet for format, subtitle and folder selection |
| `MediaPublisher.java` | 18 KB | SAF / MediaStore / legacy / app-folder publishing, unique names, delete and folder label |
| `MediaJob.java` | 5.4 KB | Persisted job model and status helpers |
| `MediaJobStore.java` | 7 KB | In-memory + SharedPreferences job cache with JSON bridge output |
| `MediaUrls.java` | 3.7 KB | Supported/DRM host lists, host parsing, `media.js` loader |
| `MediaTypes.java` | 2.8 KB | MIME mapping, extension parsing and safe filenames |
| `AdBlocker.java` | 7.3 KB | Host/URL filtering, adult block page, allow set, blocked counter |
| `BloomFilter.java` | 2.5 KB | Binary loader + FNV-1a/djb2 lookup |
| `Prefs.java` | 5.4 KB | Typed SharedPreferences wrapper + download id list + media folder |
| `YouTubeMode.java` | 1.4 KB | Host matcher + cached `yt.js` |
| `AdblockScript.java` | 1.0 KB | Cached `adblock.js` |

`MainActivity` is intentionally a single class over many small files: the shell
must stay small, and splitting the Activity would add indirection without saving
bytes after R8. The media pipeline is separate because it runs in a service.

### Assets

| File | Size | Committed | Role |
|---|---|---|---|
| `blocklist.bloom` | 364 KB | yes | 207,598 ad/tracker hosts, 0.1% FPR |
| `allowlist.bloom` | 401 B | yes | 214 filter-list exceptions |
| `adult.bloom` | 238 KB | yes | 101,659 adult hosts, 0.01% FPR |
| `adblock.js` | 8.8 KB | yes | 450 cosmetic selectors + guards |
| `yt.js` | 6.3 KB | yes | YouTube document-start script |
| `media.js` | 2 KB | yes | Reports `<video>`/`og:video` sources to the Download button |
| `home.html` | 39.1 KB | yes | News-first start page: search, privacy indicators, shortcuts, category chips, feed, skeletons, empty state |
| `downloads.html` | 13.7 KB | yes | Browser downloads plus the media jobs section (progress, cancel, retry, folder) |
| `theme.js` | 753 B | yes | Applies the saved light/dark theme to local pages |
| `icons/*` | 49.9 KB | yes | Shortcut favicons + purple AdBerry berry logo |

The `.bloom` files are **generated** by the Python tools but are committed on
purpose: the app has no runtime download step, and the release must be
self-contained.

### Resources

| File | Purpose |
|---|---|
| `layout/activity_main.xml` | Top bar, progress, WebView, icon-only bottom bar |
| `drawable/ic_nav_home.xml` | Distinct house icon (2.5) |
| `drawable/ic_nav_youtube.xml` | Rounded play-card icon (2.5) |
| `drawable/ic_nav_menu.xml` | Hamburger icon (2.5) |
| `drawable/ic_menu_*.xml` | Desktop, shield, adult, download, clear, DNS, account, info, reset |
| `drawable/ic_back/forward/reload/home/menu/play.xml` | Toolbar and legacy icons |
| `drawable/ic_download.xml` | Toolbar Download button |
| `drawable/ic_menu_folder.xml` | Media folder menu item |
| `drawable/ic_stat_download.xml` | Download notification icon |
| `drawable/bg_url.xml` | Address-bar pill background |
| `mipmap-*/ic_launcher*` | Launcher icon; adaptive icon on API 26+ |
| `raw/keep.xml` | `tools:keep="@raw/ytdlp"` so shrinking keeps the engine |
| `xml/file_paths.xml` | FileProvider roots for saved media and cache |
| `values/colors.xml` | Dark palette (`bg`, `surface`, `text`, `accent #5B21F5`, …) |
| `values/strings.xml` | App name, URL hint, nav labels, content descriptions |
| `values/themes.xml` | `Theme.MiniTube`, `ToolBtn`, `NavItem`, `NavIcon` (26 dp) |

---

## `docs/`

| File | Contents |
|---|---|
| `ARCHITECTURE.md` | Layers, lifecycle, request pipeline, injection, threading, storage, security, performance, extension guide |
| `FILE_STRUCTURE.md` | This file |
| `UML.md` | Class, sequence and state diagrams |
| `COMPARISON.md` | AdBerry vs 8 Android browsers |
| `BUILDING.md` | SDK, signing, CI, filter regeneration |
| `images/icon.png` | 512 px purple berry icon for the README |
| `images/banner.svg` | Repository banner |
| `images/home-light.png`, `home-dark.png`, `news-ai.png`, `menu.png` | Real device screenshots used by the README |

---

## `tools/`

The filter compiler is **offline only**; none of it ships in the APK.

| File | Input | Output |
|---|---|---|
| `build_filters.py` | EasyList, EasyPrivacy, AdGuard DNS/Base/Tracking | `blocked_hosts.txt`, `allow_hosts.txt`, `cosmetic_selectors.txt` |
| `build_adult.py` | StevenBlack porn, OISD NSFW-small | `adult_hosts.txt` (parent-reduced) |
| `gen_bloom.py` | a hosts file | `.bloom` binary (magic, bits, hashes, count, bitset) |
| `gen_adblock_js.py` | `cosmetic_selectors.txt` | `adblock.js` |
| `fetch_media_engine.ps1` | Maven Central | `../offline-maven` mirror of the yt-dlp/FFmpeg AARs (resumable) |

Raw downloads live in `tools/filters/` — about 70 MB — and are **git-ignored**.
Only the compiled outputs are committed.

---

## `.github/`

| File | Purpose |
|---|---|
| `workflows/android-build.yml` | Checks out, sets up JDK 17 and the Android SDK, runs `assembleDebug`, uploads the APK as a workflow artifact |

The workflow builds **debug** on purpose: release signing keys must never live
in CI for a sideloaded app. A maintainer builds and signs the release locally.

---

## Generated / ignored

| Path | Why it is not committed |
|---|---|
| `.gradle/`, `**/build/` | Gradle caches and build output |
| `local.properties` | Per-machine SDK path |
| `keystore.jks`, `*.jks`, `*.keystore`, `key.properties` | Signing secrets |
| `*.apk`, `*.aab`, `*.ap_`, `*.dex` | Build artifacts; the release APK lives in GitHub Releases |
| `tools/filters/` | ~70 MB of raw filter downloads |
| `.idea/`, `*.iml`, `.vscode/` | IDE state |
| `.DS_Store`, `Thumbs.db`, `desktop.ini` | OS noise |

---

## What ships in the APK

```text
classes.dex                 3.5 MB   15 Java classes + R8/Kotlin/Jackson support (1.2 MB compressed)
assets/adult.bloom          238 KB   101,659 adult hosts
assets/blocklist.bloom      364 KB   207,598 ad/tracker hosts
assets/allowlist.bloom      401 B    214 exceptions
assets/adblock.js           8.8 KB   cosmetic filter
assets/yt.js                6.3 KB   YouTube script
assets/media.js             2.0 KB   page media detector
assets/home.html           39.1 KB   news-first start page
assets/downloads.html      13.7 KB   browser + media downloads page
assets/theme.js             753 B    theme helper
assets/icons/*             49.9 KB   favicons + logo
lib/arm64-v8a/             51.6 MB   Python, FFmpeg, FFprobe, QuickJS (zip.so payloads)
lib/armeabi-v7a/           44.4 MB   the same set for 32-bit ARM
res/Nc                      3.2 MB   yt-dlp executable, pinned via res/raw/keep.xml
res/…                      vectors, layout, colours, FileProvider paths
AndroidManifest.xml
META-INF/…                  signature (v2)
```

About 95 MB of the 99 MB APK is the media engine. The browser shell — the
Bloom filters, HTML/JS assets and Java classes — is still roughly 1.7 MB
uncompressed, and dropping the engine dependencies returns the APK to about
1 MB.
