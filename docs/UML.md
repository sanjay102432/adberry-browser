# UML

All diagrams are [Mermaid](https://mermaid.js.org/) and render directly on
GitHub. They describe version 2.7.0.

---

## 1. Class diagram

```mermaid
classDiagram
    direction LR

    class MainActivity {
        -WebView webView
        -EditText urlBar
        -ProgressBar progress
        -View bottomBar
        -AdBlocker adBlocker
        -Prefs prefs
        -WebViewAssetLoader assetLoader
        -boolean googleSignIn
        -boolean ytDocStart
        -boolean adblockDocStart
        +onCreate(Bundle)
        +onNewIntent(Intent)
        +onBackPressed()
        +onSaveInstanceState(Bundle)
        +shouldInterceptRequest(WebResourceRequest) WebResourceResponse
        -setupWebView()
        -setupBars()
        -navigate(String)
        -handleUri(Uri) boolean
        -updateBars(String)
        -updateNav()
        -showMenu(View)
        -toggleAdblock()
        -toggleAdult()
        -applyRestrictedMode(boolean)
        -clearBrowsingData()
        -clearSiteStorage()
        -showSecureDns()
        -enqueueDownload(String, String, String, String) long
        -fallbackInject(String)
    }

    class AdBlocker {
        -BloomFilter filter
        -BloomFilter allowFilter
        -BloomFilter adultFilter
        -AtomicInteger blocked
        -volatile boolean enabled
        -volatile boolean adultEnabled
        +intercept(String, boolean) WebResourceResponse
        -isAdult(String) boolean
        -isBlocked(String) boolean
        -isAllowed(String) boolean
        -isBlockedUrl(String) boolean
        -blockedPage() WebResourceResponse
        +setEnabled(boolean)
        +setAdultEnabled(boolean)
        +blockedCount() int
        +resetCount()
    }

    class BloomFilter {
        -long bits
        -int hashes
        -byte[] data
        +load(AssetManager, String) BloomFilter
        +mightContain(String) boolean
    }

    class Prefs {
        -SharedPreferences sp
        +adblock() boolean
        +setAdblock(boolean)
        +blockAdult() boolean
        +setBlockAdult(boolean)
        +desktop() boolean
        +setDesktop(boolean)
        +theme() int
        +downloadIds() long[]
        +addDownloadId(long)
        +removeDownloadId(long)
        +mediaDest() String
        +setMediaDest(String)
    }

    class YouTubeMode {
        +matches(String) boolean
        +script(Context) String
    }

    class AdblockScript {
        +script(Context) String
    }

    class ThemeBridge {
        <<inner>>
        +mode() int
        +start() String
        +end() String
        +image() String
    }

    class DownloadBridge {
        <<inner>>
        +list() String
        +open(long) String
        +remove(long) String
    }

    class AdblockBridge {
        <<inner>>
        +enabled() boolean
        +adult() boolean
    }

    class MediaBridge {
        <<inner>>
        +detect(String, String, String)
        +list() String
        +folder() String
        +status() String
        +cancel(String) String
        +retry(String) String
        +remove(String) String
        +open(String) String
        +clearFinished() String
        +pickFolder()
        +updateEngine()
        +openPicker()
    }

    class DownloadEngine {
        <<static>>
        +prime(Context)
        +fetchFormats(Context, String, FetchCallback)
        +executeJob(Context, MediaJob, JobCallback)
        +cancel(Context, String)
        +updateEngine(Context, UpdateCallback)
        +isReady() boolean
        +statusText() String
    }

    class MediaDownloadService {
        -ExecutorService pool
        +onCreate()
        +onStartCommand(Intent, int, int)
        +onDestroy()
        +start(Context, String)
        +isRunning() boolean
    }

    class MediaJobStore {
        <<static>>
        +init(Context)
        +get(Context, String) MediaJob
        +all(Context) List
        +saveNow(Context, MediaJob)
        +persist(Context)
        +json(Context) String
        +recoverActive(Context, String)
    }

    class MediaPublisher {
        <<static>>
        +publish(Context, MediaJob, File, List) Result
        +delete(Context, MediaJob)
        +folderLabel(Context, String) String
    }

    class MediaInfo {
        +title String
        +videos List
        +audios List
        +subtitles List
        +parse(String, String) MediaInfo
    }

    class MediaJob {
        +id String
        +url String
        +status int
        +progress float
        +speed long
        +active() boolean
        +finished() boolean
    }

    class MediaPickerDialog {
        +show()
        +dismiss()
        +refreshFolder()
    }

    class WebView
    class WebViewClient
    class WebChromeClient

    MainActivity --> AdBlocker : filters requests
    MainActivity --> Prefs : settings
    MainActivity --> YouTubeMode : loads yt.js
    MainActivity --> AdblockScript : loads adblock.js
    MainActivity *-- ThemeBridge : addJavascriptInterface
    MainActivity *-- DownloadBridge : addJavascriptInterface
    MainActivity *-- AdblockBridge : addJavascriptInterface
    MainActivity *-- MediaBridge : addJavascriptInterface
    MainActivity --> MediaPickerDialog : opens
    MainActivity --> MediaDownloadService : starts jobs
    MediaPickerDialog --> MediaJob : creates
    MediaDownloadService --> DownloadEngine : executes
    DownloadEngine --> MediaInfo : parses formats
    DownloadEngine --> MediaPublisher : publishes
    DownloadEngine --> MediaJobStore : persists
    MediaDownloadService --> MediaJobStore : persists
    MainActivity --> WebView : owns
    WebView --> WebViewClient : callbacks
    WebView --> WebChromeClient : callbacks
    AdBlocker o-- BloomFilter : blocklist
    AdBlocker o-- BloomFilter : allowlist
    AdBlocker o-- BloomFilter : adult
```

`MainActivity` is the only class that owns the WebView and its dialogs. The
media service, engine and publisher deliberately live outside the Activity so
downloads survive navigation.

---

## 2. Cold start to home page

```mermaid
sequenceDiagram
    autonumber
    participant OS as Android
    participant A as MainActivity
    participant P as Prefs
    participant AB as AdBlocker
    participant AL as WebViewAssetLoader
    participant WV as WebView

    OS->>A: onCreate()
    A->>P: new Prefs()
    A->>AB: new AdBlocker()
    AB->>AB: load blocklist / allowlist / adult
    A->>P: read adblock, blockAdult, desktop
    A->>WV: setupWebView()
    A->>WV: addDocumentStartJavaScript(yt.js, adblock.js)
    A->>A: setupBars()
    A->>WV: loadUrl(home.html)
    WV->>AL: shouldInterceptRequest(appassets/home.html)
    AL-->>WV: local HTML
    WV->>WV: document-start scripts run
    WV-->>A: onPageFinished(home.html)
    A->>A: applyPageTheme() (local page only)
```

Opening a second link from another app goes through `onNewIntent()` →
`openIntent()` → `loadUrl()`, reusing the same task.

---

## 3. Navigation and request interception

```mermaid
sequenceDiagram
    autonumber
    participant U as User
    participant A as MainActivity
    participant WV as WebView
    participant C as WebViewClient
    participant AL as AssetLoader
    participant AB as AdBlocker
    participant BF as BloomFilter
    participant N as Network

    U->>A: tap link / press Go
    A->>A: navigate(input) or shouldOverrideUrlLoading
    A->>WV: loadUrl(url)
    WV->>C: shouldInterceptRequest(request)
    C->>AL: map appassets?
    alt local asset
        AL-->>C: stream
        C-->>WV: local response
    else remote request
        C->>AB: intercept(url, isForMainFrame)
        alt adult host (main frame)
            AB->>BF: suffix walk adult
            BF-->>AB: hit
            AB-->>C: blocked HTML page
        else adult host (subresource)
            AB-->>C: empty 200
        else YouTube ad URL
            AB-->>C: empty 200
        else ad/tracker host
            AB->>BF: suffix walk blocklist
            BF-->>AB: hit
            AB-->>C: empty 200
        else allowed / unlisted
            AB-->>C: null
            C->>N: real request
            N-->>C: response
        end
        C-->>WV: response
    end
    WV-->>U: render
```

The order is fixed: **local assets → adult → URL rules → host blocklist →
network**. Allow checks run inside steps 3–4 before any block decision.

---

## 4. YouTube: tap a video

```mermaid
sequenceDiagram
    autonumber
    participant U as User
    participant WV as WebView
    participant YJ as yt.js
    participant AB as AdBlocker
    participant YT as YouTube

    U->>WV: open m.youtube.com/shorts
    WV->>YJ: document-start injection
    YJ->>YJ: define ytInitialPlayerResponse setter
    YJ->>YJ: wrap JSON.parse and Response.json
    YJ->>YJ: add ad CSS
    U->>WV: tap a video
    WV->>YT: player request
    YT-->>WV: player response with ad keys
    WV->>YJ: JSON.parse / Response.json
    YJ->>YJ: delete adPlacements, adSlots, playerAds
    YJ-->>WV: clean response (same tick)
    WV->>AB: subresource requests
    AB-->>WV: block ad-only URLs, allow googlevideo
    WV->>U: playback starts immediately
    loop every 1 s
        YJ->>YJ: click visible skip / close buttons
    end
```

Key property: the response is **not** re-serialised. The script mutates the
parsed object and returns it, so playback does not wait on a `JSON.stringify`
round trip. `serverAbrStreamingUrl` is never touched.

---

## 5. Adult content block page

```mermaid
sequenceDiagram
    autonumber
    participant U as User
    participant WV as WebView
    participant C as WebViewClient
    participant AB as AdBlocker
    participant BF as BloomFilter

    U->>WV: open adult.example
    WV->>C: shouldInterceptRequest(main frame)
    C->>AB: intercept(url, true)
    AB->>AB: adultEnabled?
    AB->>BF: mightContain("adult.example")
    BF-->>AB: true
    AB-->>C: 200 text/html "Adult content blocked"
    C-->>WV: local error page
    WV-->>U: block page with "Go back"
```

Because the block happens at the main frame, the adult site's HTML is never
delivered. Subresources are blocked with an empty 200, so a page that is partly
adult cannot assemble its assets.

---

## 6. Clear browsing data

```mermaid
sequenceDiagram
    autonumber
    participant U as User
    participant A as MainActivity
    participant CM as CookieManager
    participant WV as WebView
    participant WS as WebStorage
    participant P as Prefs

    U->>A: Menu → Clear browsing data
    A->>U: confirmation dialog ("logins stay")
    U->>A: Clear
    A->>CM: flush()  (do NOT remove cookies)
    A->>WV: clearCache(true)
    A->>WV: clearHistory()
    A->>WV: clearFormData()
    A->>WS: getOrigins(callback)
    WS-->>A: origin map
    loop each origin
        alt google / youtube / youtu.be / appassets
            A->>A: keep
        else other
            A->>WS: deleteOrigin(origin)
        end
    end
    A->>P: theme=0, gradient default, desktop=false
    A->>A: delete theme image, reset blocked count
    A->>A: applyTheme()
    A-->>U: "Browsing data cleared. Logins kept."
```

`clearSiteStorage()` is asynchronous: the WebStorage callback is posted to the
main thread, so the toast may appear before the last origin is deleted. This is
intentional — `deleteOrigin` is fire-and-forget and the UI should not block.

---

## 7. Download flow

```mermaid
sequenceDiagram
    autonumber
    participant U as User
    participant WV as WebView
    participant A as MainActivity
    participant DM as DownloadManager
    participant P as Prefs
    participant W as downloads.html

    U->>WV: tap a download link
    WV->>A: DownloadListener(url, ua, disposition, mime)
    alt storage permission needed (API ≤ 28)
        A->>U: request WRITE_EXTERNAL_STORAGE
        U-->>A: granted
    end
    A->>A: URLUtil.guessFileName()
    A->>DM: enqueue Request (cookie + UA + notification)
    DM-->>A: download id
    A->>P: addDownloadId(id)
    A->>W: open downloads page (600 ms later)
    W->>A: MiniDownloads.list()
    A-->>W: JSON array
    U->>W: open / remove
    W->>A: MiniDownloads.open(id) / remove(id)
```

The `MiniDownloads` bridge refuses all calls unless the current URL is the
downloads page (`downloadsPageVisible`), so a random web page cannot enumerate
or delete the user's downloads.

### 7.1 Media download flow

```mermaid
sequenceDiagram
    autonumber
    participant U as User
    participant MA as MainActivity
    participant DE as DownloadEngine
    participant PD as MediaPickerDialog
    participant JS as MediaJobStore
    participant DS as MediaDownloadService
    participant MP as MediaPublisher

    U->>MA: tap toolbar Download
    MA->>DE: fetchFormats(url)
    DE-->>MA: MediaInfo
    MA->>PD: show formats
    U->>PD: choose quality / subtitles / folder
    PD->>MA: onDownload(MediaJob)
    MA->>JS: saveNow(job)
    MA->>DS: startForegroundService(jobId)
    DS->>DE: executeJob(job)
    DE->>DE: yt-dlp → cache/media/<id>/
    loop every progress line
        DE-->>DS: onChanged(job)
        DS-->>MA: notification + store flush
    end
    DE->>MP: publish(file, subtitles)
    MP-->>DE: uri, name, mime
    DE-->>DS: DONE
    DS-->>U: completion notification
```

A web page can start this flow only through the `MiniMedia.openPicker()` bridge,
and the picker still requires an explicit tap on **Download**.

---

## 8. State: bottom bar and YouTube mode

```mermaid
stateDiagram-v2
    [*] --> Visible
    Visible --> Hidden: URL host matches youtube.com / youtu.be
    Hidden --> Visible: navigate to any other host
    Visible --> Hidden: fullscreen video
    Hidden --> Visible: exit fullscreen
    Visible --> Visible: Home / Menu tap
    Hidden --> Hidden: YouTube navigation
```

`updateBars(url)` recomputes this on every page start, finish and history change.
The active icon colour is also derived here: Home for `home.html`, YouTube for
YouTube hosts, Menu always neutral.

---

## 9. State: filters

```mermaid
stateDiagram-v2
    state "Ad filtering" as Ads {
        [*] --> On
        On --> Off: Menu → Block ads
        Off --> On: Menu → Block ads
    }

    state "Adult filtering" as Adult {
        [*] --> OnAdult
        OnAdult --> OffAdult: Menu → Block 18+
        OffAdult --> OnAdult: Menu → Block 18+
    }

    state "Side effects of adult ON" as Effects {
        [*] --> RestrictedMode
        RestrictedMode: YouTube PREF=f6=40000000
        RestrictedMode --> SafeSearch
        SafeSearch: Google adds safe=active
    }

    Adult --> Effects: toggle on / startup
```

The two filters are independent: turning ads off leaves adult blocking and
Restricted Mode untouched.

---

## 10. Extending the diagram set

When adding a feature, update:

1. the class diagram (new class or method),
2. the relevant sequence if the request path changes,
3. the state diagram if a new persistent mode appears,
4. `ARCHITECTURE.md` and `FILE_STRUCTURE.md` if a file is added.
