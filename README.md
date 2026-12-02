<div align="center">

<img src="docs/images/icon.png" width="112" alt="AdBerry icon">

# AdBerry Browser

**A 896 KB Android browser with a live news home screen, network-level ad blocking, a YouTube mode, an 18+ filter and secure-DNS guidance.**

[![Release](https://img.shields.io/github/v/release/sanjay102432/adberry-browser?style=flat-square&color=7C3AED&label=release)](https://github.com/sanjay102432/adberry-browser/releases)
[![APK](https://img.shields.io/badge/APK-896%20KB-7C3AED?style=flat-square)](https://github.com/sanjay102432/adberry-browser/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white)](#-install)
[![License](https://img.shields.io/github/license/sanjay102432/adberry-browser?style=flat-square)](LICENSE)
[![Build](https://img.shields.io/github/actions/workflow/status/sanjay102432/adberry-browser/android-build.yml?style=flat-square&label=build)](https://github.com/sanjay102432/adberry-browser/actions)
[![Dependencies](https://img.shields.io/badge/dependencies-1-2ea44f?style=flat-square)](app/build.gradle.kts)
[![Telemetry](https://img.shields.io/badge/telemetry-0-2ea44f?style=flat-square)](#-privacy--permissions)

[Install](#-install) · [Features](#-features) · [Architecture](#-architecture) · [Component map](#-component-map) · [Comparison](#-how-it-compares) · [Build](#-build-from-source) · [Docs](#-documentation)

</div>

![AdBerry banner](docs/images/banner.svg)

> [!NOTE]
> AdBerry is a **sideloaded**, single-WebView browser built for speed and a small
> footprint. It is not on Google Play, it does not ship a custom browser engine,
> and it is not affiliated with Google, YouTube or any browser vendor.

> [!TIP]
> **2.6.0** brings a news-first home screen with live headlines, category
> filters, a purple berry brand refresh, and matching light/dark themes.

---

## 📑 Table of contents

<details open>
<summary><b>Open the map</b></summary>

- [Quick facts](#-quick-facts)
- [What AdBerry is — and isn't](#-what-adberry-is--and-isnt)
- [The interface](#-the-interface)
- [Features](#-features)
- [Architecture](#-architecture)
  - [Request pipeline](#request-pipeline)
  - [Injection model](#injection-model)
  - [Threading and storage](#threading-and-storage)
- [Component map](#-component-map)
- [File structure](#-file-structure)
- [UML](#-uml)
- [How it compares](#-how-it-compares)
- [Install](#-install)
- [Build from source](#-build-from-source)
- [Filter pipeline](#-filter-pipeline)
- [Privacy & permissions](#-privacy--permissions)
- [FAQ and limitations](#-faq-and-limitations)
- [Roadmap](#-roadmap)
- [Documentation](#-documentation)
- [Credits](#-credits)
- [License](#-license)

</details>

---

## ⚡ Quick facts

| | |
|---|---|
| **Release APK** | `AdBerry-2.6.0.apk` — **916,862 bytes (896 KB)** |
| **Version** | `2.6.0` (`versionCode 18`) |
| **Package** | `com.samosa.minitube` (kept from older builds so updates install over them) |
| **Min / target SDK** | 26 (Android 8.0) / 36 |
| **Engine** | Android System WebView (Chromium) |
| **Language** | Java 17, one Activity, no Kotlin, no Compose, no AppCompat |
| **Dependencies** | `androidx.webkit:webkit:1.14.0` — **1** |
| **Release hardening** | R8 minify + resource shrinking, unsigned metadata stripped |
| **Telemetry / ads SDKs / analytics** | **none** |
| **Ad/tracker hosts** | 207,598 (Bloom filter, 0.1% FPR) |
| **Adult hosts** | 101,659 (separate Bloom filter, 0.01% FPR) |
| **Cosmetic selectors** | 450 generic element-hiding rules |
| **License** | MIT (code) |

> [!TIP]
> The bloated part of a browser is the engine. AdBerry reuses the WebView that
> Android already ships, then spends its 896 KB on **policy** — Bloom filters,
> request interception, a news reader, two small JavaScript files and a UI.

---

## 🧭 What AdBerry is — and isn't

**It is** a fast, auditable, single-window browser for people who want ads,
trackers and adult domains filtered without installing a 150 MB app, a VPN
service or a pile of extensions.

**It isn't** a Chromium fork. AdBerry is a *WebView client*: it owns the chrome,
the navigation policy, the request filter and the injected scripts. Chromium
does the rendering, JavaScript and networking.

This distinction explains almost every design choice in the repo:

- **Why so small?** No engine, no image pipeline, no UI toolkit. One XML layout
  and about 2,800 lines of Java + JavaScript.
- **Why no extensions?** Android WebView cannot run Chrome extensions. Filter
  lists are compiled into the app instead.
- **Why is Google sign-in limited?** Google blocks OAuth inside embedded
  WebViews (`disallowed_useragent`). The app can only improve the odds with a
  Chrome user-agent; it cannot bypass the policy.
- **Why is YouTube ad blocking best-effort?** In-stream ads are served from
  `googlevideo.com`, the same CDN as the video. AdBerry removes ad *metadata*
  and clicks skip buttons; it cannot block the CDN without breaking playback.

---

## 🖥️ The interface

<div align="center">
  <img src="docs/images/home-light.png" width="250" alt="AdBerry 2.6.0 home screen in the light theme">
  <img src="docs/images/home-dark.png" width="250" alt="AdBerry 2.6.0 home screen in the dark theme">
  <br>
  <img src="docs/images/news-ai.png" width="250" alt="AdBerry AI news category with live stories">
  <img src="docs/images/menu.png" width="250" alt="AdBerry native menu">
  <br>
  <sub>AdBerry 2.6.0 on Android — light theme, dark theme, the AI news filter, and the native menu.</sub>
</div>

The app is deliberately one screen:

| Region | What it does |
|---|---|
| **Top bar** | Back, forward, smart address bar (URL or Google search), reload |
| **Progress line** | 2 dp Chromium load progress |
| **WebView** | The page, rendered with its **own** colours on a white base |
| **Bottom bar** | **Home / YouTube / Menu** — icons only, active tab tinted purple |
| **Home page** | Local `home.html`: search, privacy indicators, shortcuts, live news categories and feed |
| **Menu** | Add custom shortcut, Downloads, Switch to dark theme, Desktop site, Google account, Clear browsing data, About AdBerry |

The bottom bar **hides on YouTube** (to give Shorts the full screen) and returns
as soon as you navigate to any other host. The menu toggles the chrome between
the AdBerry light and dark palettes; web pages still render in their own colours.

---

## ✨ Features

### News home

| Feature | How |
|---|---|
| **Live headlines** | The home page loads Top Stories, Technology, AI, Business, Health, Sports and World from BBC and Google News RSS through `api.rss2json.com`, without native networking code. |
| **Offline fallback** | `news-fallback.json` ships 28 real articles (four per category) so the feed still renders without a connection. |
| **Category filters** | Horizontally scrollable chips switch the feed instantly and cache each category for the session. |
| **News cards** | Thumbnail, headline, publisher, relative publish time and a tap-through to the original article. Missing images get a generated category thumbnail. |
| **States** | Shimmer skeletons while loading, plus an empty state with a retry action. |

### Blocking

| Feature | How |
|---|---|
| **Network ad/tracker blocking** | `shouldInterceptRequest` checks every subresource host, walking parent domains, against a 207,598-host Bloom filter. 214 filter-list exceptions are honoured. |
| **Website cleanup** | `adblock.js` injects 450 generic selectors at document start to hide ad slots, sticky banners and empty iframes. Skipped on YouTube/Google and inside sub-frames. |
| **Adult domain filter** | A separate 101,659-domain Bloom filter blocks **main frames and subresources**. A blocked page shows an "Adult content blocked" screen. Toggle independently of ad blocking. |
| **YouTube mode** | Document-start injection strips player ad keys, blocks ad URLs a host list can't express, hides ad cards and clicks visible skip buttons. |
| **Safe search** | When the 18+ filter is on: YouTube gets the Restricted Mode cookie (`PREF=f6=40000000`) and Google searches get `safe=active`. |
| **Secure DNS helper** | Explains Android Private DNS, opens the system screen and copies `family.cloudflare-dns.com` — encrypted DNS plus adult/malware filtering for the whole phone. |

<details>
<summary><b>Why two Bloom filters instead of one?</b></summary>

Ad blocking and adult blocking have different failure costs and different
lifetimes:

- The ad filter can be toggled off while the adult filter stays on.
- Adult blocking must apply to **main frames** (the page itself), while ad
  blocking only touches **subresources** — blocking a main-frame ad host would
  break the page you asked for.
- The adult list is built at a 10× lower false-positive rate (0.01% vs 0.1%),
  because a false positive there means a legitimate site is replaced by a block
  page.

Both filters share the same compact binary format and the same suffix walk.

</details>

### Browser

- Smart address bar: real hostnames/IPs load directly, everything else becomes
  a Google search.
- **Clear browsing data** clears cache, history, form data and non-Google site
  storage, resets the theme/desktop/block counter — but **keeps cookies**, so
  Google, YouTube and other signed-in sites stay logged in.
- In-app **Downloads** page backed by Android `DownloadManager` (status, open,
  remove).
- Desktop-site toggle with a Windows Chrome user-agent.
- Fullscreen video via `WebChromeClient`.
- Opens `http`/`https` links from other apps (appears in the browser chooser).
- Local home page works offline; custom shortcuts are stored in `localStorage`.
- No tabs, no sync, no background services — one WebView, one window.

---

## 🏗️ Architecture

AdBerry has six layers. Everything above the engine is small enough to read in
an afternoon.

```mermaid
flowchart TB
    subgraph UI["UI layer · main thread"]
        MA["MainActivity<br/>navigation, menu, dialogs"]
        XML["activity_main.xml<br/>top bar · WebView · bottom bar"]
        RES["res/ · colours, themes, vectors"]
    end

    subgraph ENGINE["Web engine · Chromium WebView"]
        WV["WebView"]
        WVC["WebViewClient<br/>URL policy + request interception"]
        WCC["WebChromeClient<br/>progress · fullscreen · console"]
        AL["WebViewAssetLoader<br/>appassets.androidplatform.net"]
    end

    subgraph POLICY["Policy layer · WebView background thread"]
        AB["AdBlocker<br/>suffix walk + URL rules"]
        BL["BloomFilter<br/>blocklist / allowlist / adult"]
    end

    subgraph INJECT["Injection layer · page JS"]
        YT["yt.js<br/>YouTube ad metadata + CSS"]
        AC["adblock.js<br/>450 cosmetic selectors"]
    end

    subgraph STORE["Persistence"]
        PR["Prefs<br/>SharedPreferences"]
        CK["CookieManager<br/>logins + Restricted Mode"]
        DM["DownloadManager<br/>files + download ids"]
        WS["WebStorage<br/>per-origin site data"]
    end

    subgraph BUILD["Offline build pipeline · Python"]
        BF["build_filters.py"]
        BA["build_adult.py"]
        GB["gen_bloom.py"]
        GA["gen_adblock_js.py"]
    end

    MA --> WV
    MA --> PR
    MA --> DM
    MA --> CK
    XML --> MA
    RES --> MA
    WV --> WVC
    WV --> WCC
    WVC --> AL
    WVC --> AB
    AB --> BL
    WVC --> WS
    WVC --> YT
    WVC --> AC
    BF --> GB
    BA --> GB
    GB --> BL
    BF --> GA
    GA --> AC
```

### Request pipeline

Every request the page makes passes through one function. The order matters:
local assets first, then the adult filter, then URL rules, then the host filter.

```mermaid
sequenceDiagram
    autonumber
    participant P as Page
    participant WV as WebView
    participant C as WebViewClient
    participant AL as AssetLoader
    participant AB as AdBlocker
    participant BF as BloomFilter
    participant NET as Internet

    P->>WV: GET https://host/path
    WV->>C: shouldInterceptRequest(request)
    C->>AL: is this an app asset?
    alt appassets.androidplatform.net
        AL-->>C: local stream
        C-->>WV: local response
    else theme image
        C-->>WV: local JPEG
    else remote
        C->>AB: intercept(url, isForMainFrame)
        alt host (or parent) is in adult filter
            AB-->>C: block page (main frame) / empty (subresource)
        else ad-blocking is on AND URL matches a YouTube ad rule
            AB-->>C: empty 200
        else host (or parent) in blocklist
            AB-->>C: empty 200
        else allowed / not listed
            AB-->>C: null
            C->>NET: real request
        end
        C-->>WV: response
    end
```

### Injection model

| Script | Scope | Applied by | Purpose |
|---|---|---|---|
| `yt.js` | YouTube + youtu.be hosts | `WebViewCompat.addDocumentStartJavaScript` | Strip ad keys, hide ad slots, click skip buttons |
| `adblock.js` | every origin (`*`) | same API | Hide generic ad containers; exits immediately on YouTube, Google, appassets and sub-frames |

If the device's WebView does not support `DOCUMENT_START_SCRIPT`, the app falls
back to `evaluateJavascript` on `onPageStarted` / `onPageFinished`. The scripts
are cached in memory after the first read, so injection costs one `evaluate`
call, not disk I/O.

### Threading and storage

- `shouldInterceptRequest` runs on a **WebView background thread**. `AdBlocker`
  keeps its mutable state in `volatile` flags and an `AtomicInteger`, and the
  filters are immutable after construction.
- Everything UI-related (`WebView`, dialogs, toasts, `DownloadManager` calls)
  runs on the main thread; download callbacks hop back with `Handler`.
- Settings live in one `SharedPreferences` file (`minitube`). Cookies are owned
  by `CookieManager`; downloads by the system `DownloadManager`; per-origin
  `localStorage` by `WebStorage`.
- Clearing data deliberately **does not** call `removeAllCookies()` or
  `deleteAllData()` — it deletes non-Google/non-YouTube origins only.

---

## 🧩 Component map

Every source file and what it owns:

<table>
<tr><th>Component</th><th>Type</th><th>Responsibility</th></tr>
<tr><td><code>MainActivity.java</code></td><td>Java · 55 KB</td><td>The browser shell: WebView setup, URL policy, menus, clearing data, downloads, secure DNS, Restricted Mode, bridges.</td></tr>
<tr><td><code>AdBlocker.java</code></td><td>Java · 7 KB</td><td>Host and URL blocking, adult main-frame block page, blocked counter. Runs on the WebView thread.</td></tr>
<tr><td><code>BloomFilter.java</code></td><td>Java · 2.5 KB</td><td>Loads the compact binary filter and answers <code>mightContain(host)</code> with FNV-1a + djb2 double hashing.</td></tr>
<tr><td><code>Prefs.java</code></td><td>Java · 3 KB</td><td>Typed wrapper over SharedPreferences: adblock, adult, desktop, theme, download ids.</td></tr>
<tr><td><code>YouTubeMode.java</code></td><td>Java · 1.4 KB</td><td>Matches YouTube hosts and caches <code>yt.js</code>.</td></tr>
<tr><td><code>AdblockScript.java</code></td><td>Java · 1 KB</td><td>Caches <code>adblock.js</code>.</td></tr>
<tr><td><code>yt.js</code></td><td>JavaScript · 6.3 KB</td><td>YouTube ad metadata removal, ad CSS, skip-button clicks. No <code>JSON.stringify</code> rewrite, no deep tree walk, no <code>:has()</code>.</td></tr>
<tr><td><code>adblock.js</code></td><td>JavaScript · 8.8 KB</td><td>450 generic cosmetic selectors with sub-frame and Google/YouTube guards.</td></tr>
<tr><td><code>blocklist.bloom</code></td><td>Binary · 364 KB</td><td>207,598 ad/tracker hosts.</td></tr>
<tr><td><code>allowlist.bloom</code></td><td>Binary · 401 B</td><td>214 global filter exceptions.</td></tr>
<tr><td><code>adult.bloom</code></td><td>Binary · 238 KB</td><td>101,659 adult hosts at 0.01% FPR.</td></tr>
<tr><td><code>home.html</code> / <code>downloads.html</code></td><td>HTML</td><td>Offline start page and in-app download manager UI. Both talk to Java through <code>MiniAdblock</code>, <code>MiniDownloads</code> and <code>MiniTheme</code> bridges.</td></tr>
<tr><td><code>activity_main.xml</code> + <code>res/</code></td><td>XML</td><td>Top bar, WebView, icon-only bottom bar, vectors, colours and dark chrome.</td></tr>
<tr><td><code>tools/*.py</code></td><td>Python</td><td>Offline filter compiler: merge lists, drop covered parents, generate Bloom filters and cosmetic JS.</td></tr>
</table>

The full class-by-class, asset-by-asset reference is in
**[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)**.

---

## 📁 File structure

```text
adberry-browser/
├── app/
│   ├── build.gradle.kts              # Android config, R8, optional signing
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml       # permissions, activity, link handling
│       ├── java/com/samosa/minitube/ # 6 Java classes (see component map)
│       ├── assets/
│       │   ├── home.html             # offline start page + custom shortcuts
│       │   ├── downloads.html        # in-app download manager
│       │   ├── yt.js                 # YouTube document-start script
│       │   ├── adblock.js            # cosmetic filter
│       │   ├── theme.js              # dormant theme helper
│       │   ├── blocklist.bloom       # 207,598 ad/tracker hosts
│       │   ├── allowlist.bloom       # 214 exceptions
│       │   ├── adult.bloom           # 101,659 adult hosts
│       │   └── icons/                # official shortcut favicons
│       └── res/
│           ├── layout/activity_main.xml
│           ├── drawable/             # toolbar, nav and menu vectors
│           ├── mipmap-*/             # launcher icon
│           └── values/               # colours, strings, styles
├── docs/
│   ├── ARCHITECTURE.md               # deep dive, lifecycle, threading, security
│   ├── FILE_STRUCTURE.md             # annotated every-file reference
│   ├── UML.md                        # class, sequence and state diagrams
│   ├── COMPARISON.md                 # AdBerry vs 8 browsers
│   ├── BUILDING.md                   # SDK, signing, filter regeneration
│   └── images/                       # icon, banner, UI schematic
├── tools/                            # Python filter compiler (offline only)
├── .github/workflows/android-build.yml
├── CHANGELOG.md
├── CONTRIBUTING.md
├── SECURITY.md
├── LICENSE
└── README.md
```

The annotated, line-by-line version — including what is generated, what is
git-ignored and why — is in **[docs/FILE_STRUCTURE.md](docs/FILE_STRUCTURE.md)**.

---

## 🧬 UML

A simplified view; the full diagrams (including the clear-data and YouTube
sequences) live in **[docs/UML.md](docs/UML.md)**.

```mermaid
classDiagram
    class MainActivity {
        -WebView webView
        -AdBlocker adBlocker
        -Prefs prefs
        +onCreate(Bundle)
        +shouldInterceptRequest(WebResourceRequest)
        +showMenu(View)
        +clearBrowsingData()
        +applyRestrictedMode(boolean)
    }

    class AdBlocker {
        -BloomFilter filter
        -BloomFilter allowFilter
        -BloomFilter adultFilter
        -AtomicInteger blocked
        +intercept(String, boolean) WebResourceResponse
        +setEnabled(boolean)
        +setAdultEnabled(boolean)
    }

    class BloomFilter {
        -long bits
        -int hashes
        -byte[] data
        +load(AssetManager, String) BloomFilter
        +mightContain(String) boolean
    }

    class Prefs {
        +adblock() boolean
        +blockAdult() boolean
        +desktop() boolean
        +theme() int
        +downloadIds() long[]
    }

    class YouTubeMode {
        +matches(String) boolean
        +script(Context) String
    }

    class AdblockScript {
        +script(Context) String
    }

    MainActivity --> AdBlocker
    MainActivity --> Prefs
    MainActivity --> YouTubeMode
    MainActivity --> AdblockScript
    AdBlocker --> BloomFilter
```

---

## 🆚 How it compares

Approximate figures for current Android releases; sizes vary by version, ABI and
device. AdBerry's numbers are measured from `AdBerry-2.6.0.apk`.

| | **AdBerry** | Chrome | Brave | Firefox | DuckDuckGo | Opera | Via |
|---|---|---|---|---|---|---|---|
| **Install size** | **896 KB** | ~200 MB+ | ~180 MB+ | ~90 MB+ | ~40 MB+ | ~150 MB+ | ~2 MB |
| **Engine** | System WebView | Blink | Blink | Gecko | System WebView | Blink | System WebView |
| **Built-in ad/tracker block** | Network + cosmetic | No | Shields | Via extensions | Tracker block | Yes | Basic |
| **YouTube in-stream ads** | JS + URL rules (best effort) | No | Partial | Via uBlock | No | No | No |
| **18+ domain filter** | **Yes, built in** | No | No | No | No | No | No |
| **Restricted Mode + SafeSearch** | **Yes, linked to 18+ toggle** | No | No | No | SafeSearch option | No | No |
| **Extensions** | No (WebView limit) | No | No | **Yes** | No | No | No |
| **Secure DNS** | Helper → system Private DNS | System | In-browser | In-browser DoH | System | In-browser | System |
| **Google sign-in in-app** | Limited by Google | Yes | Yes | Yes | Yes | Yes | Yes |
| **Open source** | **Yes, MIT** | No | Yes | Yes | Yes | No | No |
| **Telemetry** | **None** | Yes | Minimal | Some | None | Yes | Unknown |
| **Min Android** | 8.0 | 8.0+ | 7.0+ | 5.0+ | 5.0+ | 7.0+ | 5.0+ |
| **Dependencies** | **1** | Huge | Huge | Huge | Medium | Huge | Small |

### Where AdBerry wins

- **Size and auditability.** 896 KB, six Java classes, two JavaScript files and
  a Python filter compiler. You can read the whole request policy in one sitting.
- **One app, four policies.** Ad blocking, cosmetic cleanup, an adult domain
  filter, and Restricted Mode/SafeSearch are wired together instead of requiring
  extensions, lists and settings in four places.
- **No telemetry, no background service, no VPN.** Filtering happens inside the
  WebView request path.
- **Logins survive clearing.** Cache and site storage can be wiped without
  logging you out of Google or YouTube.
- **Fast build.** One dependency; release build is about half a minute locally.

### Where AdBerry loses

- **No engine ownership.** Security and rendering are tied to the system WebView
  version. AdBerry cannot ship its own Chromium.
- **No extensions.** uBlock Origin-class filtering and site-specific rules are
  not possible; host blocking plus 450 generic selectors cannot match it.
- **No tabs, sync, password manager, reading list or private mode.**
- **Google sign-in is at the mercy of Google's WebView policy.**
- **Adult filtering is best-effort.** It blocks domains, not posts on mixed sites
  such as Reddit or X, and cannot catch a brand-new domain.
- **In-stream YouTube ads are not guaranteed to disappear.** The player changes
  frequently; the script survives by being conservative.

The long version, with per-browser notes and a "when to choose what" guide, is
in **[docs/COMPARISON.md](docs/COMPARISON.md)**.

---

## 📦 Install

### From the release page

1. Open **[Releases](https://github.com/sanjay102432/adberry-browser/releases)**.
2. Download the latest `AdBerry-*.apk` release asset.
3. Allow "install unknown apps" for your file manager or browser.
4. Install. Android 8.0 or newer is required.

### With adb

```powershell
adb install -r AdBerry-2.6.0.apk
```

Verify the download:

| | |
|---|---|
| **Size** | 916,862 bytes |
| **SHA-256** | `8462803d97feb0f706bbd84557093bb7e1b50be24c80d3bb1278ba0ebcc28777` |
| **Signer** | `CN=MiniTube, O=Samosa, C=IN` (APK Signature Scheme v2) |

> [!IMPORTANT]
> Updates must be signed with the same key as the installed build. The package ID
> is `com.samosa.minitube` on purpose, so 2.6.0 installs over older AdBerry builds
> and keeps shortcuts, downloads, logins and settings.

---

## 🔨 Build from source

Requirements: **JDK 17+**, **Android SDK 36**, and the Gradle wrapper (bundled).

```powershell
# 1. Point Gradle at your SDK
#    local.properties -> sdk.dir=C\:\\Users\\you\\AppData\\Local\\Android\\Sdk

# 2. Debug build
.\gradlew.bat assembleDebug

# 3. Release build (unsigned unless signing is configured)
.\gradlew.bat assembleRelease
```

Signing is read from environment variables or `local.properties` — never
hard-coded:

```properties
adberry.keystore=C:/keys/adberry.jks
adberry.storePassword=********
adberry.keyAlias=adberry
adberry.keyPassword=********
```

...or `ADBERRY_KEYSTORE`, `ADBERRY_STORE_PASSWORD`, `ADBERRY_KEY_ALIAS`,
`ADBERRY_KEY_PASSWORD`. See **[docs/BUILDING.md](docs/BUILDING.md)** for the
full guide, CI notes and troubleshooting.

---

## 🧪 Filter pipeline

The filters are compiled **offline** and committed as binary assets; the app
never downloads a list at runtime.

```mermaid
flowchart LR
    A["EasyList<br/>EasyPrivacy<br/>AdGuard DNS/Base/Tracking"] --> B["build_filters.py"]
    B --> C["blocked_hosts.txt<br/>207,598"]
    B --> D["allow_hosts.txt<br/>214"]
    B --> E["cosmetic_selectors.txt<br/>450"]
    C --> F["gen_bloom.py<br/>FPR 0.1%"]
    D --> G["gen_bloom.py"]
    F --> H["blocklist.bloom<br/>364 KB"]
    G --> I["allowlist.bloom<br/>401 B"]
    E --> J["gen_adblock_js.py"]
    J --> K["adblock.js<br/>8.8 KB"]

    L["StevenBlack porn<br/>OISD NSFW-small"] --> M["build_adult.py"]
    M --> N["adult_hosts.txt<br/>101,659"]
    N --> O["gen_bloom.py<br/>FPR 0.01%"]
    O --> P["adult.bloom<br/>238 KB"]
```

Regenerate everything:

```powershell
python tools\build_filters.py tools\filters\out tools\filters\adguard_dns.txt `
    tools\filters\easylist.txt tools\filters\easyprivacy.txt `
    tools\filters\adguard_base.txt tools\filters\adguard_tracking.txt

python tools\gen_bloom.py tools\filters\out\blocked_hosts.txt app\src\main\assets\blocklist.bloom
python tools\gen_bloom.py tools\filters\out\allow_hosts.txt   app\src\main\assets\allowlist.bloom
python tools\gen_adblock_js.py tools\filters\out\cosmetic_selectors.txt app\src\main\assets\adblock.js

python tools\build_adult.py tools\filters\out\adult_hosts.txt `
    tools\filters\stevenblack_porn.txt tools\filters\oisd_nsfw_small.txt
python tools\gen_bloom.py tools\filters\out\adult_hosts.txt app\src\main\assets\adult.bloom 0.0001
```

> [!TIP]
> `tools/filters/` (the raw downloads, ~70 MB) is git-ignored. Only the compiled
> `.bloom` and `.js` outputs are versioned, which is why the repo stays under 1 MB.

<details>
<summary><b>Bloom filter binary format</b></summary>

```text
magic        int32  0x4D544246 ("MTBF")
bits         int32  number of bits
hashes       int32  number of hash functions
domains      int32  number of source domains (informational)
bitset       bytes  ceil(bits / 8)

lookup: for i in 0..hashes-1:
            index = (fnv1a(host) + i * djb2(host)) % bits
            require bit[index] == 1
```

Host matching is a suffix walk (`a.b.example.com` → `b.example.com` →
`example.com`), so one Bloom entry covers every subdomain without storing it.

</details>

---

## 🔒 Privacy & permissions

AdBerry has no analytics, no crash reporter, no ad SDK and no update service.
The only network traffic is the pages and subresources you ask for.

| Permission | Why |
|---|---|
| `INTERNET` | Load pages |
| `ACCESS_NETWORK_STATE` | Let the system/WebView react to connectivity |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | Save downloads on Android 8–9 only; newer versions use scoped storage through `DownloadManager` |

Hardening choices:

- `setAllowFileAccess(false)` and `setAllowContentAccess(false)` — web content
  cannot read local files through `file://` or `content://`.
- All `PermissionRequest`s from pages (camera, mic, geolocation) are **denied**.
- `usesCleartextTraffic="true"` is enabled so plain `http://` links still load;
  the WebView uses `MIXED_CONTENT_COMPATIBILITY_MODE`.
- Cookies are accepted for third-party contexts because Google/YouTube login
  flows need them.
- The release APK is minified with R8 and carries no dependency metadata.

See **[SECURITY.md](SECURITY.md)** to report a problem.

---

## ❓ FAQ and limitations

<details>
<summary><b>Why is the APK only 896 KB?</b></summary>

No browser engine, no native libraries, no Compose, no AppCompat, no image
loading library. R8 removes unused code and resources. The biggest assets are
the three Bloom filters (~602 KB uncompressed), which compress well in the APK.
</details>

<details>
<summary><b>Does it block every YouTube ad?</b></summary>

No. In-stream ads come from `googlevideo.com`, the same CDN as the video, so
they cannot be host-blocked without breaking playback. AdBerry removes ad keys
from player responses, blocks ad-only URLs and clicks skip buttons. Google can
change the player at any time. The script is deliberately conservative so it
does not slow down or corrupt normal playback.
</details>

<details>
<summary><b>Can I sign in to Google?</b></summary>

Sometimes, not reliably. Google blocks OAuth in embedded WebViews with
`disallowed_useragent`. The **Google account** menu item loads
`accounts.google.com` with a Chrome mobile user-agent, which occasionally gets
through. Otherwise use the YouTube page's **Open App** button (device account)
or Chrome. A Chrome session cannot be transferred into AdBerry's WebView.
</details>

<details>
<summary><b>Why is there no tab bar?</b></summary>

By design. One WebView, one window, one back stack keeps the app tiny and the
memory footprint low. Tabs are on the roadmap.
</details>

<details>
<summary><b>Why can't I install uBlock Origin?</b></summary>

Android WebView does not implement the Chrome extension APIs. AdBerry compiles
the network and generic cosmetic parts of popular lists into the app instead.
Site-specific and path-specific cosmetic rules are not applied.
</details>

<details>
<summary><b>Does clearing data log me out?</b></summary>

No. It flushes and keeps cookies, clears cache/history/form data and deletes
`localStorage` only for origins that are not Google, YouTube or AdBerry's own
asset host.
</details>

<details>
<summary><b>Why can't AdBerry turn on Private DNS itself?</b></summary>

Android does not expose Private DNS to third-party apps without VPN or
device-admin privileges. Menu → Secure DNS opens the system screen and copies
`family.cloudflare-dns.com`; you choose the setting.
</details>

<details>
<summary><b>Why is the package still <code>com.samosa.minitube</code>?</b></summary>

It is the original ID. Changing it would make 2.6.0 a different app: it would
not install over older builds and would not keep shortcuts, downloads or logins.
The display name is AdBerry.
</details>

<details>
<summary><b>Will a domain ever be blocked by mistake?</b></summary>

Yes, rarely. The ad filter uses a 0.1% false-positive rate and the adult filter
0.01%. If a legitimate site is blocked, add it to the allow list in
`AdBlocker.ALLOW` or rebuild the filters with an exception. Ad domains on mixed
sites (Reddit, X, image search) are outside what a domain filter can solve.
</details>

---

## 🗺️ Roadmap

- [ ] Tabs with a compact tab switcher
- [ ] Per-site toggles (ads, adult, desktop)
- [ ] Optional in-app filter updates with signature verification
- [ ] Download pause/resume and share sheet
- [ ] Light chrome option for the browser UI
- [ ] Automated on-device smoke tests (WebView + instrumentation)

---

## 📚 Documentation

| Document | What's inside |
|---|---|
| **[ARCHITECTURE.md](docs/ARCHITECTURE.md)** | Layers, lifecycle, request pipeline, threading, storage, security, performance decisions, binary formats |
| **[FILE_STRUCTURE.md](docs/FILE_STRUCTURE.md)** | Every directory and file, what generates it and whether it is committed |
| **[UML.md](docs/UML.md)** | Class diagram, navigation/admin sequences, YouTube injection, clear-data, state machine |
| **[COMPARISON.md](docs/COMPARISON.md)** | Feature matrix vs 8 Android browsers, per-browser notes, trade-offs |
| **[BUILDING.md](docs/BUILDING.md)** | SDK setup, debug/release builds, signing, CI, filter regeneration |
| **[CHANGELOG.md](CHANGELOG.md)** | Version history |
| **[CONTRIBUTING.md](CONTRIBUTING.md)** | Code style, filter contributions, PR checklist |
| **[SECURITY.md](SECURITY.md)** | Reporting and threat model |

---

## 🙏 Credits

- **Chromium / Android System WebView** — rendering and networking.
- **AndroidX WebKit** — `WebViewAssetLoader`, `DOCUMENT_START_SCRIPT`, dark-mode
  controls.
- **EasyList / EasyPrivacy** — filter rules (GPLv3 / CC BY-SA 3.0).
- **AdGuard** — Base, Tracking Protection and DNS filters (GPLv3).
- **StevenBlack hosts** and **OISD** — adult-domain sources.
- **Adblock for YouTube** — the extension rules that inspired the conservative
  `yt.js` port.
- Everyone who files a useful issue with a reproducible site and a logcat line.

AdBerry is not affiliated with Google, YouTube, Brave, Mozilla, DuckDuckGo,
Opera or any other vendor named in the comparison.

---

## 📄 License

**MIT** for the application code — see **[LICENSE](LICENSE)**.

Filter data embedded in the APK keeps its upstream license. If you
redistribute the APK, keep both the MIT notice and the upstream filter
attributions listed in **[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)**.
