# How AdBerry Compares

> **Method.** Feature claims below are based on publicly documented behaviour of
> each Android browser, not on a controlled lab audit. Install sizes are
> approximate and change with every release, ABI and device. Verify anything
> important on your own phone before switching. AdBerry's numbers are measured
> from `AdBerry-2.7.0.apk`.

The interesting comparison is not "which browser is best". It is **which
trade-off you want**. AdBerry deliberately trades engine ownership, extensions
and tabs for auditability and a combined filter set, and from 2.7.0 it bundles a
media engine instead of relying on another app.

---

## 1. At a glance

| | **AdBerry** | Chrome | Brave | Firefox | DuckDuckGo | Opera | Via | Samsung Internet |
|---|---|---|---|---|---|---|---|---|
| **Install size** | **~95 MB** (engine bundled) | ~200 MB+ | ~180 MB+ | ~90 MB+ | ~40 MB+ | ~150 MB+ | ~2 MB | ~100 MB+ |
| **Engine** | System WebView | Blink | Blink | Gecko | System WebView | Blink | System WebView | Blink |
| **Media downloader** | **yt-dlp + FFmpeg, real formats** | Basic | No | No | No | No | No | No |
| **Ad/tracker blocking** | Built in, network + cosmetic | No | Shields | Extensions (uBlock) | Tracker blocking | Built in | Basic option | Content-blocker extensions |
| **YouTube in-stream ads** | JS + URL rules (best effort) | No | Partial | Via uBlock | No | No | No | No |
| **18+ domain filter** | **Built in** | No | No | No | No | No | No | No |
| **Restricted Mode + SafeSearch** | **Linked to 18+ toggle** | No | No | No | SafeSearch setting | No | No | No |
| **Secure DNS** | Helper → system Private DNS | System | In-browser | In-browser DoH | System | In-browser | System | System |
| **Extensions** | No (WebView) | No | No | **Yes** | No | No | No | Content blockers only |
| **Tabs** | No | Yes | Yes | Yes | Yes | Yes | Yes | Yes |
| **Sync** | No | Google | Brave | Mozilla | No | Opera | No | Samsung |
| **Private/incognito** | No | Yes | Yes | Yes | Yes (Fire Button) | Yes | Yes | Yes |
| **Google sign-in in-app** | Limited by Google | Yes | Yes | Yes | Yes | Yes | Yes | Yes |
| **Open source** | **Yes, MIT** | No | Yes | Yes | Yes | No | No | No |
| **Telemetry** | **None** | Yes | Minimal | Some | None | Yes | Unknown | Yes |
| **Min Android** | 8.0 | 8.0+ | 7.0+ | 5.0+ | 5.0+ | 7.0+ | 5.0+ | 7.0+ |
| **Dependencies** | **1** | Huge | Huge | Huge | Medium | Huge | Small | Huge |

---

## 2. What each one is actually good at

### AdBerry

**Good at:** being tiny, readable and opinionated. One WebView, one window, one
filter pipeline. Ad blocking, cosmetic cleanup, an adult domain filter,
Restricted Mode and SafeSearch are wired together by default. Clearing data
keeps logins. No telemetry and no background service.

**Not good at:** power browsing. No tabs, no extensions, no sync, no password
manager, no private mode. Rendering and security depend on the system WebView.
Google sign-in is at the mercy of Google's embedded-WebView policy. Adult
filtering is domain-level and cannot inspect posts on mixed sites.

### Chrome

**Good at:** reference rendering, Google sync, password manager, safety
browsing, frequent updates, the widest site compatibility.

**Not good at:** privacy defaults. No built-in ad blocker. No Android extensions.
Large install and memory footprint. It is the benchmark everything else is
measured against, but it is not a tiny browser.

### Brave

**Good at:** ads/tracker blocking on by default (Shields), fingerprint
randomisation, HTTPS upgrades, a familiar Chromium engine, per-site shield
controls.

**Not good at:** size. In-stream YouTube ads are not fully removed. No Android
extensions. The crypto/BAT layer is polarising. It is still a full browser,
not a minimal one.

### Firefox

**Good at:** being the only mainstream Android browser with **real extensions**,
including uBlock Origin. Gecko independence from Chromium. DoH controls. Good
privacy posture and sync.

**Not good at:** size and memory compared with WebView clients. Some sites are
tested only against Chromium. YouTube ad blocking depends on the extension you
install and its current filters.

### DuckDuckGo

**Good at:** fire-button clearing, tracker blocking, no account required, an
optional app-tracking-protection VPN on Android, a simple UI.

**Not good at:** extensions, deep customisation, in-stream YouTube ads. Uses the
system WebView, so rendering follows the same engine as AdBerry. No built-in
adult domain filter.

### Opera

**Good at:** built-in ad blocker, free VPN/proxy, data saving, a polished
Chromium UI.

**Not good at:** size, telemetry, closed source. No Android extensions. In-stream
YouTube ads are not removed.

### Via

**Good at:** extreme size (a few MB), speed, a minimal WebView browser with
basic ad-block options and a download manager.

**Not good at:** transparency (closed source), advanced filtering, 18+ filtering,
privacy guarantees. Its small size comes from shipping no engine — the same
trick AdBerry uses, but AdBerry opens the policy layer for inspection.

### Samsung Internet

**Good at:** a mature Chromium browser with content-blocker extensions, good
one-hand UI, Samsung account sync, video assistant.

**Not good at:** size, cross-vendor sync, telemetry, closed source. Content
blockers are limited compared with full ad blockers, and there is no 18+ filter.

---

## 3. The two axes that matter

```mermaid
quadrantChart
    title Size vs policy control
    x-axis Small install --> Large install
    y-axis Few controls --> Many privacy controls
    quadrant-1 Full browsers with blockers
    quadrant-2 Tiny focused blockers
    quadrant-3 Minimal browsers
    quadrant-4 Big default browsers
    AdBerry: [0.08, 0.82]
    Via: [0.12, 0.35]
    DuckDuckGo: [0.28, 0.62]
    Firefox: [0.55, 0.88]
    Brave: [0.72, 0.80]
    Opera: [0.78, 0.55]
    Chrome: [0.90, 0.30]
    Samsung Internet: [0.68, 0.50]
```

AdBerry sits in the top-left: very small, comparatively strong policy control.
Firefox and Brave sit top-right: large, but with extensions or mature shields.
Chrome sits bottom-right: large and capable, but not a privacy filter.

---

## 4. Feature-by-feature notes

### Ad and tracker blocking

| Browser | Mechanism | Granularity |
|---|---|---|
| AdBerry | `shouldInterceptRequest` + Bloom host filters + 450 cosmetic selectors + YouTube JS | host + generic selectors + YouTube ad URLs |
| Brave | Shields (network + cosmetic, community lists) | per-site, per-category |
| Firefox | uBlock Origin (if installed) | near-uBlock parity |
| DuckDuckGo | tracker block lists | tracker hosts |
| Opera | built-in blocker | network + cosmetic |
| Via | optional ad block | host list |
| Samsung Internet | content-blocker apps | list-dependent |
| Chrome | none | — |

AdBerry's weakness is **site-specific cosmetic rules** and path-specific network
rules. Its strength is that the whole policy is ~15 KB of Java and JavaScript
plus precompiled host lists, with no per-site state.

### YouTube

Only AdBerry and Firefox-with-uBlock attempt in-stream ad handling. AdBerry
removes ad metadata, blocks ad-only URLs and clicks skip buttons; it does not
block `googlevideo.com`, because that is the video CDN. Brave has limited
YouTube handling that varies by version. Everyone else either shows the ad or
relies on the user's extension.

### Adult content

AdBerry is the only browser in this table with a **built-in adult domain
filter** and a link between that filter, YouTube Restricted Mode and Google
SafeSearch. Everyone else either has no such feature or relies on system-level
DNS/parental controls.

This is a domain filter, not a content classifier. It cannot catch adult posts
on Reddit/X, adult images on search engines, or a brand-new domain that is not
in the list. For system-wide coverage, enable Private DNS
(`family.cloudflare-dns.com`) — AdBerry's Secure DNS helper opens the screen.

### Secure DNS

All modern Android browsers benefit from the system Private DNS setting.
Firefox and Opera also have their own DoH settings. AdBerry cannot set Private
DNS programmatically (Android requires user action or a VPN/device-admin), so it
explains the setting, opens the system screen and copies the hostname.

### Extensions

This is the clearest dividing line:

- **Firefox**: full Android extension support.
- **Samsung Internet**: content-blocker extensions only.
- **Everyone else**, including AdBerry: none.
- **WebView-based browsers** (AdBerry, DuckDuckGo, Via) cannot support Chrome
  extensions at all, because WebView does not implement the extension APIs.

### Account and sync

Chrome, Brave, Firefox, DuckDuckGo, Opera and Samsung Internet all provide a
first-class browser account/sync experience. AdBerry has none. Google sign-in
inside its WebView is frequently rejected by Google; the app documents this and
offers the Chrome user-agent workaround.

### Privacy and telemetry

AdBerry has no analytics, crash reporter, ad SDK, update service or background
process. DuckDuckGo and Firefox are the closest mainstream equivalents. Brave
collects minimal usage data; Chrome, Opera and Samsung Internet collect more.

---

## 5. Where AdBerry wins

1. **Auditability.** Fifteen Java classes, three JS files, four Python tools.
   You can read every network and download decision.
2. **Combined policy.** Ads, cosmetic cleanup, adult domains, Restricted Mode
   and SafeSearch in one toggle set, not four extensions and settings screens.
3. **A full media downloader.** Format list, merge, conversion, subtitles,
   folder choice and background queue in the same app — no second APK.
4. **Login-preserving clear.** Cache/history/site data can be wiped without
   signing you out of Google or YouTube.
5. **No telemetry and no VPN.** The only background service is the downloader
   you explicitly start.

## 6. Where AdBerry loses

1. **Size.** ~95 MB because Python, yt-dlp and FFmpeg are bundled. Build without
   the media engine to get back to about 1 MB.
2. **No engine ownership.** Rendering, JS and security patches arrive with the
   system WebView, not with the app.
3. **No extensions.** uBlock Origin-class filtering is impossible. The 450
   generic selectors cannot match site-specific lists.
4. **No tabs or session management.** One WebView, one window.
5. **No sync, passwords, reading list or private mode.**
6. **Google sign-in is unreliable** because Google blocks embedded WebViews.
7. **Adult filtering is best-effort** and domain-level.
8. **In-stream YouTube ads are not guaranteed** to disappear; Google changes the
   player regularly.
9. **Closed filter updates.** Lists are compiled into the APK; updating them
   requires a new release.
10. **Media extraction follows yt-dlp.** A site change can break downloads until
    the engine is updated.

---

## 7. Choose by need

| If you want… | Choose |
|---|---|
| Ads and adult domains filtered plus a built-in video downloader | **AdBerry** |
| Maximum privacy control and per-site tweaking | Brave or Firefox + uBlock |
| Extensions on Android | Firefox |
| Google sync, passwords and the safest default | Chrome |
| One-hand UI and content blockers, Samsung ecosystem | Samsung Internet |
| A minimal second browser for quick lookups | Via |
| YouTube ad blocking as a priority | AdBerry (best effort) or Firefox + uBlock |
| A browser whose entire policy you can audit | **AdBerry** (MIT shell, ~4k lines) |
| A system-wide adult filter for every app | AdBerry's Secure DNS helper + Private DNS |
| The smallest possible APK | AdBerry built without the media engine, or Via |

---

## 8. Honest summary

AdBerry is not trying to replace Chrome. It is trying to answer a narrower
question:

> *What if you reuse the engine Android already ships, spend the budget on a
> small auditable policy layer, and add a self-contained media downloader?*

The answer is a single-window browser with an unusually broad filter set, a
capable downloader and a few honest limitations. The shell is about 1 MB; the
95 MB download is almost entirely the bundled yt-dlp/Python/FFmpeg engine. If
those trade-offs match your use, it
is a useful daily driver or a very good second browser. If you need extensions,
tabs or sync, use Firefox, Brave or Chrome — and keep AdBerry for the cases it
was built for.
