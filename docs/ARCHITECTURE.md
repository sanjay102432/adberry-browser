# AdBerry Architecture

This document explains how the browser is put together: the layers, the threads,
the request path, the injection model, persistence, security and the performance
trade-offs. For the diagrams, see **[UML.md](UML.md)**; for the file-by-file map,
see **[FILE_STRUCTURE.md](FILE_STRUCTURE.md)**.

---

## 1. Design constraints

AdBerry is built under four hard constraints:

| Constraint | Consequence |
|---|---|
| **Browser shell under 1 MB** | No browser engine, no Compose/AppCompat in the shell, R8 + resource shrinking; the only large native payload is the optional yt-dlp/Python/FFmpeg engine (~95 MB) |
| **Sideload only** | No Play policy workarounds; the package ID can stay `com.samosa.minitube` forever |
| **One Activity, one WebView** | No tabs, no fragments, no navigation library; state lives in the Activity and in WebView history |
| **No telemetry** | No analytics, crash reporting, ad SDK or update service; network traffic is only the pages you visit |

Everything else follows from these. In particular, AdBerry is a **WebView
client**, not a browser engine. Chromium (the system WebView) renders and
executes; AdBerry supplies chrome, navigation policy, request filtering and
injected scripts.

---

## 2. System context

```mermaid
flowchart LR
    U["User"] -->|tap / type| MA["MainActivity"]
    MA --> WV["WebView<br/>(system Chromium)"]
    WV <-->|HTTP(S)| NET["Internet"]
    WV -->|shouldInterceptRequest| AB["AdBlocker"]
    AB --> BL["Bloom filters<br/>3 assets"]
    MA --> PR["SharedPreferences"]
    MA --> CM["CookieManager"]
    MA --> DM["DownloadManager"]
    MA --> WS["WebStorage"]
    MA -->|opens| SET["Android Settings<br/>Private DNS"]
    MA -->|opens| EXT["Other apps<br/>intent: / mailto: / market:"]
```

---

## 3. Layers

| Layer | Components | Runs on | Owns |
|---|---|---|---|
| **UI** | `MainActivity`, `activity_main.xml`, `res/` | main thread | chrome, menus, dialogs, fullscreen |
| **Engine** | `WebView`, `WebViewClient`, `WebChromeClient`, `WebViewAssetLoader` | WebView threads | rendering, JS, navigation callbacks, local assets |
| **Policy** | `AdBlocker`, `BloomFilter` | WebView background thread | block/allow/adult decisions, counter |
| **Injection** | `yt.js`, `adblock.js`, `media.js` | page threads | ad metadata removal, cosmetic hiding, media detection |
| **Media** | `DownloadEngine`, `MediaDownloadService`, `MediaPublisher` | service + engine pools | yt-dlp/FFmpeg jobs, progress, file publishing |
| **Persistence** | `Prefs`, `MediaJobStore`, `CookieManager`, `WebStorage`, `DownloadManager` | mixed | settings, jobs, logins, site data, downloads |
| **Build** | `tools/*.py` | developer machine | compile filter lists into assets |

The policy layer is deliberately independent of the UI: it has no `Context`
after construction, no Android views and no main-thread work. That is what makes
it safe to call from `shouldInterceptRequest`, which Android invokes on a
background thread.

---

## 4. Activity lifecycle

```mermaid
sequenceDiagram
    autonumber
    participant OS as Android
    participant A as MainActivity
    participant P as Prefs
    participant AB as AdBlocker
    participant WV as WebView

    OS->>A: onCreate(savedState)
    A->>A: setContentView(activity_main)
    A->>P: new Prefs(context)
    A->>AB: new AdBlocker(context)
    AB->>AB: load 3 Bloom filters (fail-open)
    A->>AB: setEnabled(prefs.adblock())
    A->>AB: setAdultEnabled(prefs.blockAdult())
    A->>P: setTheme(...)  // light/dark chrome toggle, default light
    A->>A: bind()  // find views
    A->>WV: setupWebView()
    A->>A: applyRestrictedMode(true) if 18+ on
    A->>A: setupBars()  // listeners + nav
    A->>A: applyTheme()  // dark chrome
    alt savedInstanceState != null
        A->>WV: restoreState(savedState)
    else cold start / intent
        A->>A: openIntent(getIntent())
    end
    A->>A: updateBars(webView.getUrl())
```

Notable lifecycle behaviour:

- **Session restore.** `onSaveInstanceState` calls `webView.saveState()`, so a
  cold start with a saved bundle returns to the previous page and scroll
  position. This is the app's only form of tab persistence.
- **Single task.** `launchMode="singleTask"` plus `onNewIntent` means external
  links reuse the running Activity instead of stacking new ones.
- **Back.** `onBackPressed` first exits fullscreen video, then goes back in the
  WebView, then delegates to the system.
- **Configuration changes.** Orientation, density, keyboard and UI mode are
  handled by the Activity (`configChanges`), so rotating does not recreate the
  WebView.
- **Destroy.** `onDestroy` stops the WebView and removes it from its parent to
  release native resources.

---

## 5. WebView configuration

`setupWebView()` is the single place where the engine is configured.

| Setting | Value | Reason |
|---|---|---|
| JavaScript | on | Modern sites require it; the filters are JS too |
| DOM storage / database | on | Home shortcuts and many sites need `localStorage` |
| Wide viewport / overview | on | Desktop-like layout on mobile |
| Zoom | built-in, no on-screen controls | Pinch zoom without clutter |
| Media playback gesture | not required | Autoplay on sites that expect it |
| Mixed content | `COMPATIBILITY_MODE` | Old `http` subresources still load on `https` pages |
| File access | **off** | Web content cannot read `file://` |
| Content access | **off** | Web content cannot read `content://` |
| Multiple windows | off | Popups load in the same WebView |
| Cache | `LOAD_DEFAULT` | Normal browser caching |
| Algorithmic darkening | **off** | Sites keep their own colours (fixes black pages) |
| `setForceDark` (API 29+) | **off** | Same reason |
| WebView background | **white** | An unpainted page looks like a browser page, not a dark screen |
| Cookies | accepted, third-party accepted | Google/YouTube sign-in flows |
| User agent | system UA, or desktop UA on toggle | Site compatibility |

Asset loading is handled by `WebViewAssetLoader`, which maps
`https://appassets.androidplatform.net/assets/...` to `app/src/main/assets`.
This gives the local pages a real HTTPS origin, so `localStorage` and
`JavascriptInterface` work without `file://` tricks.

---

## 6. Navigation and URL policy

```mermaid
flowchart TD
    I["input"] --> T["trim"]
    T --> E{"empty?"}
    E -->|yes| X["ignore"]
    E -->|no| S{"scheme?"}
    S -->|http / https / about| L["loadUrl(input)"]
    S -->|intent:| P["Intent.parseUri → startActivity"]
    S -->|other scheme| O["ACTION_VIEW → external app"]
    S -->|none| H{"looks like host or IPv4?"}
    H -->|yes| HTTPS["loadUrl(https:// + input)"]
    H -->|no| G["Google search"]
    G --> SAFE{"18+ filter on?"}
    SAFE -->|yes| GS["append &safe=active"]
    SAFE -->|no| GN["plain search"]
```

The host heuristic is two regular expressions:

- `HOST`: starts with an alphanumeric, contains a dot and a TLD, optional port,
  optional path/query/fragment.
- `IPV4`: four dotted octets, optional port/path.

`localhost` is accepted explicitly. Anything else becomes a Google search.

`shouldOverrideUrlLoading` sends every navigation through `handleUri`:

- `http`, `https`, `about`, `data`, `file`, `javascript` stay in the WebView.
- `intent:` is parsed with `Intent.parseUri`, forced to `CATEGORY_BROWSABLE`,
  stripped of component/selector (so a site cannot target a private component)
  and launched.
- Everything else (`mailto:`, `tel:`, `market:`, …) is handed to the system.

---

## 7. Request interception

`shouldInterceptRequest` is the heart of the blocker. It runs for **every**
request, on a WebView background thread.

```java
// MainActivity.WebViewClient
WebResourceResponse local = assetLoader.shouldInterceptRequest(url);
if (local != null) return local;                 // 1. local app assets
return adBlocker.intercept(url, request.isForMainFrame());
```

Inside `AdBlocker.intercept`:

```text
1. adultEnabled && isAdult(url)
     main frame  -> "Adult content blocked" HTML page
     subresource -> empty 200
2. !enabled || mainFrame -> null                // ads only touch subresources
3. isBlockedUrl(url) -> empty 200               // YouTube path/query rules
4. host == null / allowed -> null
5. isBlocked(host) -> empty 200
6. otherwise -> null                            // real network request
```

### Host matching

Both the block and adult filters use a **suffix walk**:

```text
ads.tracker.example.com
    ↓
tracker.example.com
    ↓
example.com
```

If any suffix is in the filter, the request is blocked. Storing only registrable
domains means the Bloom filter needs 207k entries instead of millions of
subdomains.

The allow check walks the same suffixes against:

1. a hard-coded `ALLOW` set (Google, YouTube, CDNs, captcha providers, …),
2. the 214-entry filter-exception Bloom,
3. `appassets.androidplatform.net` (always allowed).

Allow checks run **before** block checks, so a filter-list false positive can be
overridden without rebuilding the blocklist.

### Adult blocking

The adult filter is checked first and applies to **main frames too** — that is
the point. A blocked top-level page is replaced with a self-contained HTML error
page (no network), and subresources get an empty response. The filter is
independent of the ad-block toggle.

### YouTube URL rules

Some ad requests share a host with legitimate traffic. `isBlockedUrl` matches
only patterns that are unambiguously ad-related:

| Pattern | Why |
|---|---|
| `youtube.com/pagead/` | display/companion ads |
| `youtube.com/youtubei/v1/player/ad_break` | mid-roll ad break |
| `youtube.com/get_midroll_` | mid-roll metadata |
| `google.com/pagead/` | Google display ads |
| `get_video_info` + `adunit` | legacy ad unit request |
| `googlevideo.com/initplayback` + `oad=` | ad-initiated playback |

### Failure mode

The blocker **fails open**. If an asset is missing or malformed, the filter is
`null` and every request is allowed. A missing filter should never brick the
browser.

---

## 8. Injection model

Two scripts are injected at **document start**, before the page's own scripts:

| Script | Host rules | Notes |
|---|---|---|
| `yt.js` | `youtube.com`, `*.youtube.com`, `youtu.be`, `*.youtu.be`, `youtube-nocookie.com`, `*.youtube-nocookie.com` | ~6.3 KB |
| `adblock.js` | `*` | ~8.8 KB, exits early on YouTube/Google/appassets and in sub-frames |

`WebViewCompat.addDocumentStartJavaScript` guarantees the code runs before page
JavaScript, which is what makes `ytInitialPlayerResponse` interception possible.
If the feature is unavailable, `fallbackInject()` runs the same script from
`onPageStarted`/`onPageFinished`; it is later, so some ads may slip through, but
the page still works.

### `yt.js` behaviour

The 2.5 script is deliberately conservative after the 2.4 latency regression:

| Hook | What it does | What it no longer does |
|---|---|---|
| `ytInitialPlayerResponse` setter | removes `adPlacements`, `adSlots`, `playerAds` | deep-walks the whole tree |
| `JSON.parse` | if the text contains an ad key, strip the top level | re-serialise the result |
| `Response.prototype.json` | strip top-level ad keys | rewrite fetch bodies |
| `google_ad_status` | forced to `1` | — |
| `web_streaming_watch` | forced `false` | timer compression |
| CSS | hides ad slots, feed ads, badges | `:has()` selectors |
| 1 s interval | clicks visible skip/close buttons | seek or change playback speed |

The script never removes `serverAbrStreamingUrl`: long videos use SABR streaming
and deleting that URL breaks playback. It also never seeks, so a misdetected ad
cannot fast-forward the real video.

### `adblock.js` behaviour

- 450 generic selectors generated from EasyList/AdGuard `##` rules.
- Injects one `<style>` element; no MutationObserver, no polling.
- Exits immediately when `window.top !== window` (sub-frame), or when the host is
  YouTube, Google, Googleusercontent, gstatic or the app-asset origin.

Those guards matter: injecting hundreds of selectors into an ad iframe or into
YouTube costs style-recalculation time and can break the player.

---

## 9. Threading model

| Work | Thread | Synchronisation |
|---|---|---|
| Views, dialogs, toasts, menus | main | — |
| `shouldInterceptRequest` | WebView background | filters immutable; `enabled`/`adultEnabled` are `volatile`; counter is `AtomicInteger` |
| `WebStorage.getOrigins` callback | main (posted by framework) | — |
| Download callbacks / open file | main via `Handler` | — |
| Bloom filter load | main thread during `onCreate` | one-time, ~600 KB read |
| Script file load | first use | cached in a `synchronized` static field |
| yt-dlp format fetch | `DownloadEngine` pool (4) | callbacks posted to main |
| yt-dlp job + FFmpeg | `MediaDownloadService` pool (3) | one job per thread; `ConcurrentHashMap` cancel set |
| Job persistence | service worker | throttled writes, `MediaJobStore` lock |

No custom thread pools in the request path, no locks in the hot path, no disk
I/O during request interception. The Bloom lookup is a handful of integer
operations over a byte array.

### Media pipeline

```text
Download button ──► MainActivity.openMediaDownload()
                         │
                         ├─ DownloadEngine.fetchFormats(url)
                         │      └─ yt-dlp --dump-single-json ──► MediaInfo
                         │
                         ├─ MediaPickerDialog (video / audio / subs / folder)
                         │
                         └─ MediaJobStore.saveNow(job)
                                └─ MediaDownloadService.start(id)   [foreground]
                                       └─ DownloadEngine.executeJob()
                                              ├─ yt-dlp → cache/media/<id>/
                                              ├─ progress → MediaJob + notification
                                              └─ MediaPublisher.publish()
                                                     └─ SAF / MediaStore / files
```

Design points:

- **Formats come from `--dump-single-json`, not `VideoInfo`.** The typed mapper
  in youtubedl-android does not expose `subtitles`/`automatic_captions`, and the
  picker needs sizes, codecs and language names. `MediaInfo` parses the raw JSON
  with `org.json` and groups video by height, preferring MP4/H.264.
- **The service owns execution.** `MainActivity` only persists a job and calls
  `startForegroundService`; the service survives page navigation and screen-off
  and stops itself once no job is active.
- **Three concurrent jobs.** More yt-dlp processes than that starve FFmpeg and
  the UI on low-end phones.
- **Cancellation is cooperative plus forceful.** `DownloadEngine.cancel` sets a
  flag, calls `destroyProcessById`, deletes the temp tree and marks the job.
- **Publishing is a copy, not a move.** The engine always writes inside the app
  cache, then `MediaPublisher` streams the file into the chosen destination,
  which works for SAF trees, MediaStore pending entries and plain files.
- **Interruption is recoverable.** If the service dies, `onDestroy` marks
  running jobs `INTERRUPTED`; Retry restarts the job from zero.

---

## 10. Persistence

### SharedPreferences (`minitube`)

| Key | Type | Default | Meaning |
|---|---|---|---|
| `adblock` | boolean | `true` | network + cosmetic ad blocking |
| `block_adult` | boolean | `true` | 18+ domain filter + Restricted Mode + SafeSearch |
| `desktop` | boolean | `false` | desktop user-agent |
| `theme` | int | `0` | dormant theme mode (reset to 0 every start) |
| `theme_start` / `theme_end` | int | gradient | dormant gradient colours |
| `download_ids` | string | `""` | newest-first comma-separated `DownloadManager` ids |
| `media_jobs` | string | `"[]"` | JSON array of media jobs (max 60, newest first), written by `MediaJobStore` |
| `media_dest` | string | `""` | persisted SAF tree URI for media downloads; empty means `Downloads/AdBerry` |

### Cookies

`CookieManager` owns all web cookies. The app only writes one cookie of its own:
YouTube's `PREF=f6=40000000` (Restricted Mode) when the 18+ filter is on.

### WebStorage

`localStorage`/IndexedDB are per-origin. The home page stores custom shortcuts
under `minitube.shortcuts` (max 20). Clearing data deletes non-Google,
non-YouTube, non-appasset origins only.

### Downloads

Browser downloads go through `DownloadManager` to the public Downloads
directory. The app stores only the ids; the Downloads page asks
`DownloadManager` for status and reconciles missing entries. The HTTP cookie and
user-agent are forwarded so authenticated downloads work.

Media downloads are separate. `MediaJobStore` keeps up to 60 `MediaJob` objects
as one JSON string in the same `minitube` preferences file; progress ticks only
mutate the in-memory cache and the foreground service flushes it about once a
second. Finished files live wherever `MediaPublisher` put them (SAF tree,
`Downloads/AdBerry` or the app Movies folder), and `MediaJob` keeps only the URI,
display name and MIME type.

### Theme (dormant)

The theme engine (gradients, custom image, `theme.js`) still exists but is
unreachable from the 2.5 menu. `prefs.setTheme(0)` runs on every start and on
clear, and `applyPageTheme()` only touches the local home/downloads pages.

---

## 11. UI construction

```text
FrameLayout root
└── LinearLayout mainLayout (vertical)
    ├── LinearLayout topBar (52dp)
    │   ├── ImageButton back
    │   ├── ImageButton forward
    │   ├── EditText urlBar (weight 1)
    │   └── ImageButton reload
    ├── ProgressBar (2dp)
    ├── FrameLayout (weight 1)
    │   └── WebView
    └── LinearLayout bottomBar (56dp)
        ├── LinearLayout navHome   → ImageView ic_nav_home
        ├── LinearLayout navYoutube→ ImageView ic_nav_youtube
        └── LinearLayout navMenu   → ImageView ic_nav_menu
```

- The bottom bar is hidden when the current host matches `YouTubeMode.matches`.
- Icons are tinted with the accent colour for the active section and `text_dim`
  otherwise (`updateBars`).
- The menu is a `PopupMenu`; icons are forced visible through a reflective
  `setForceShowIcon` call (the public API hides them by default).
- Fullscreen video is handled by adding the custom view to `root` and hiding both
  bars; `onHideCustomView` restores them.
- Theme/background is painted behind the WebView, but the WebView itself is
  white so pages are never composited over a dark backdrop.

---

## 12. Clearing browsing data

`clearBrowsingData()` intentionally separates **identity** from **content**:

| Cleared | Kept |
|---|---|
| HTTP cache (`clearCache(true)`) | Cookies (all sites) |
| WebView history / back-forward list | Google + YouTube `localStorage` |
| Form data / autofill | AdBerry's own asset storage |
| `localStorage` of other origins | Downloads |
| Desktop mode → off | Shortcuts (they live in appasset storage) |
| Blocked counter, theme → defaults | Ad / adult settings |

The confirmation dialog says exactly this, and the toast confirms
“Browsing data cleared. Logins kept.”

---

## 13. Security model

### What the app assumes

- The WebView (Chromium) is trusted to render and sandbox web content.
- The user installs APKs from sources they trust; the release is signed.
- Filter data is trusted because it is compiled into the APK.

### Mitigations in place

| Risk | Mitigation |
|---|---|
| Web page reading local files | `allowFileAccess=false`, `allowContentAccess=false` |
| Page requesting camera/mic/location | `onPermissionRequest` always denies |
| `intent:` URL launching private components | category forced to `BROWSABLE`, component/selector nulled |
| Malicious page calling JS bridges | bridges are read-only or guarded by `downloadsPageVisible`; no setters, no file access |
| Third-party cookie tracking | accepted on purpose for Google login; the network filter still blocks known trackers |
| Cleartext interception | `usesCleartextTraffic=true` for compatibility; sites that support HTTPS use it |
| Debug/telemetry leakage | release is minified, `BuildConfig` disabled, no analytics or crash SDK |
| Signing secrets in the repo | build reads keystore/passwords from env or git-ignored `local.properties` |

### Known limits

- A compromised or outdated **system WebView** is outside the app's control.
- `JavascriptInterface` is attached to the WebView for all pages. The interfaces
  expose only booleans, colour strings and guarded download operations, but a
  future write-capable bridge would need an origin check.
- The ad filter is not a security boundary; it is best-effort privacy.

---

## 14. Performance decisions

| Decision | Effect |
|---|---|
| Bloom filters, suffix walk | constant-time host checks, no per-request allocation |
| Parent reduction in the build | 218k → 207k entries; no subdomain entries at runtime |
| Scripts cached in memory | one disk read per process, not per page |
| `DOCUMENT_START_SCRIPT` | no evaluation race with page scripts |
| No `JSON.stringify`/XHR rewrite | video start is not blocked on re-serialisation |
| Shallow ad-key removal | no full-tree walk of player/feed JSON |
| No `:has()` CSS | avoids expensive style recalculation |
| Cosmetic skip on YouTube/Google/sub-frames | large sites do less work |
| Single dependency, R8 | 95 KB dex, fast cold start |
| `WebView.saveState` | warm-looking return to the last page |
| White WebView background | no extra compositing layer for dark mode |

The 2.4 regression that made tapping a video slow was caused by exactly the
opposite choices: a global `JSON.stringify` patch, compressed timers, XHR body
rewrites and a deep tree walk. 2.5 removed them.

---

## 15. Build and packaging

- **R8** with `proguard-android-optimize.txt`; `-dontwarn org.chromium.**` because
  WebView references Chromium classes at compile time only.
- **Resource shrinking** on; unused drawables/strings are removed.
- **Locale filter** `en` only, so support libraries don't ship dozens of locales.
- **Dependency metadata** excluded from the APK.
- **Packaging excludes** Kotlin metadata, `DebugProbesKt.bin` and `META-INF`
  version files; Kotlin classes survive only because youtubedl-android needs
  them.
- **Native libraries** come from the media engine and are restricted to
  `arm64-v8a` and `armeabi-v7a` with `useLegacyPackaging = true` so the Python
  and FFmpeg zip payloads can be extracted at runtime.
- **Kept resources** — `res/raw/keep.xml` pins `R.raw.ytdlp`; without it the
  shrinker removes the yt-dlp executable.

The output is an APK of about 95 MB (browser shell plus engine). Without the
media engine it is about 1 MB.

---

## 16. Extending the app

### Add a filter list

1. Download the list to `tools/filters/`.
2. Add it to the `build_filters.py` invocation in [BUILDING.md](BUILDING.md).
3. Regenerate `blocklist.bloom` / `allowlist.bloom` / `adblock.js`.
4. Rebuild and check the false-positive set.

### Add an allow exception

Add the registrable domain to `AdBlocker.ALLOW`. It applies to both the ad and
adult filters, and to subdomains via the suffix walk.

### Add a menu item

1. Add an id and title in `showMenu`.
2. Add an icon in `res/drawable/`.
3. Handle the id in the click switch.
4. If it changes filtering, update `Prefs`, the `AdBlocker` flag and the bridge.

### Change the YouTube script

Keep the rules:

- never remove `serverAbrStreamingUrl`,
- never seek or change playback rate,
- never re-serialise request bodies,
- no `:has()` in CSS.

Each of those broke playback or latency in earlier versions.

### Change the adult FPR

`gen_bloom.py` takes an optional FPR, e.g. `0.0001` (0.01%). Lower FPR = larger
file. The current adult filter is 238 KB at 0.01%.

---

## 17. Failure modes

| Symptom | Likely cause | Handling |
|---|---|---|
| No blocking at all | missing/corrupt `.bloom` | fail open; rebuild assets |
| Ads return on YouTube | Google changed player | script is best-effort; update `yt.js` |
| Video “Something went wrong” | SABR URL removed or player response corrupted | re-check `yt.js`; keep SABR URL |
| Slow video start | expensive JS hooks or CSS | remove patches; keep shallow stripping |
| Google sign-in refused | Google blocks embedded WebView | documented limitation; use device account/Chrome |
| Page renders black | forced dark / algorithmic darkening | disabled in 2.5; WebView background is white |
| Adult filter blocks a legit site | Bloom false positive | add to `AdBlocker.ALLOW`, rebuild |
| `assembleRelease` unsigned | no keystore/passwords configured | set env vars or `local.properties` |
