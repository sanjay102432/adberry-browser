# File Structure

Every file that matters, what it is for, and whether it is committed or
generated. Sizes are from version 2.5.0.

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
| `app/build.gradle.kts` | `applicationId com.samosa.minitube`, min 26 / target 36 / compile 36, version 2.5.0, R8, resource shrinking, optional signing from env/`local.properties`, one dependency |
| `proguard-rules.pro` | `-dontwarn org.chromium.**` (WebView compile-time references) |
| `AndroidManifest.xml` | `INTERNET`, `ACCESS_NETWORK_STATE`, storage (≤ API 28), single `MainActivity`, `http`/`https` intent filter, `allowBackup`, cleartext enabled |

### Java classes

| File | Size | Role |
|---|---|---|
| `MainActivity.java` | 55 KB | Activity, WebView client/chrome client, navigation policy, menus/dialogs, clear data, downloads, secure DNS, Restricted Mode, JS bridges, theme (dormant) |
| `AdBlocker.java` | 7.3 KB | Host/URL filtering, adult block page, allow set, blocked counter |
| `BloomFilter.java` | 2.5 KB | Binary loader + FNV-1a/djb2 lookup |
| `Prefs.java` | 3.0 KB | Typed SharedPreferences wrapper + download id list |
| `YouTubeMode.java` | 1.4 KB | Host matcher + cached `yt.js` |
| `AdblockScript.java` | 1.0 KB | Cached `adblock.js` |

`MainActivity` is intentionally a single class over many small files: the app
must stay small, and splitting the Activity would add indirection without
saving bytes after R8.

### Assets

| File | Size | Committed | Role |
|---|---|---|---|
| `blocklist.bloom` | 364 KB | yes | 207,598 ad/tracker hosts, 0.1% FPR |
| `allowlist.bloom` | 401 B | yes | 214 filter-list exceptions |
| `adult.bloom` | 238 KB | yes | 101,659 adult hosts, 0.01% FPR |
| `adblock.js` | 8.8 KB | yes | 450 cosmetic selectors + guards |
| `yt.js` | 6.3 KB | yes | YouTube document-start script |
| `home.html` | 11.4 KB | yes | Offline start page, search, shortcuts, add-shortcut sheet |
| `downloads.html` | 5.3 KB | yes | In-app download list (status/open/remove) |
| `theme.js` | 781 B | yes | Dormant theme helper for local pages |
| `icons/*` | 36.8 KB | yes | Shortcut favicons + AdBerry logo in the home page |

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
| `drawable/bg_url.xml` | Address-bar pill background |
| `mipmap-*/ic_launcher*` | Launcher icon; adaptive icon on API 26+ |
| `values/colors.xml` | Dark palette (`bg`, `surface`, `text`, `accent #FF4D4D`, …) |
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
| `images/icon.png` | 256 px icon for the README |
| `images/banner.svg` | Repository banner |
| `images/ui-home.svg` | Layout schematic of the home screen |

---

## `tools/`

The filter compiler is **offline only**; none of it ships in the APK.

| File | Input | Output |
|---|---|---|
| `build_filters.py` | EasyList, EasyPrivacy, AdGuard DNS/Base/Tracking | `blocked_hosts.txt`, `allow_hosts.txt`, `cosmetic_selectors.txt` |
| `build_adult.py` | StevenBlack porn, OISD NSFW-small | `adult_hosts.txt` (parent-reduced) |
| `gen_bloom.py` | a hosts file | `.bloom` binary (magic, bits, hashes, count, bitset) |
| `gen_adblock_js.py` | `cosmetic_selectors.txt` | `adblock.js` |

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
classes.dex                 ~95 KB   six Java classes + support
assets/adult.bloom          238 KB   101,659 adult hosts
assets/blocklist.bloom      364 KB   207,598 ad/tracker hosts
assets/allowlist.bloom      401 B    214 exceptions
assets/adblock.js           8.8 KB   cosmetic filter
assets/yt.js                6.3 KB   YouTube script
assets/home.html           11.4 KB   start page
assets/downloads.html       5.3 KB   downloads page
assets/theme.js             781 B    dormant theme helper
assets/icons/*             36.8 KB   favicons
res/…                       vectors, layout, values
AndroidManifest.xml
META-INF/…                  signature (v2)
```

No native libraries, no Kotlin runtime, no AppCompat resources, no dependency
metadata. That is why the whole APK is 795 KB.
