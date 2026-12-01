# Security Policy

AdBerry is a small, sideloaded Android browser. It handles web content and
network filtering, so security reports are taken seriously.

---

## Supported versions

| Version | Supported |
|---|---|
| **2.5.x** | ✅ Yes |
| 2.4 and older | ❌ No — please update |

Only the latest release receives fixes.

---

## Reporting a vulnerability

**Please do not open a public issue for a security problem.**

Use GitHub's private reporting:

1. Go to the repository's **Security** tab.
2. Click **Report a vulnerability**.
3. Describe the issue, affected version, and reproduction steps.

If private reporting is unavailable, contact the maintainer through the GitHub
profile listed on the repository and ask for a private channel.

### What to include

- AdBerry version (Menu → About) and Android/WebView version.
- A clear description of the impact.
- Minimal reproduction steps or a proof of concept.
- Whether it requires a malicious website, a malicious app, or physical access.
- Any suggested fix, if you have one.

### What to expect

- Acknowledgement within a reasonable time.
- A fix in the next release for confirmed issues.
- Credit in the release notes if you want it.

Please give us time to ship a fix before public disclosure.

---

## Scope

### In scope

- The app's Java code (`MainActivity`, `AdBlocker`, `BloomFilter`, `Prefs`,
  `YouTubeMode`, `AdblockScript`).
- The bundled JavaScript (`yt.js`, `adblock.js`, `theme.js`) and HTML pages.
- The `JavascriptInterface` bridges (`MiniAdblock`, `MiniDownloads`,
  `MiniTheme`).
- Intent handling (`http`/`https`/`intent:` links).
- Data clearing and storage behaviour.
- The release build configuration and signing setup.
- The offline filter compiler in `tools/`.

### Out of scope

- Vulnerabilities in **Android System WebView / Chromium** — report those to
  Google. AdBerry uses whatever WebView the device ships.
- Vulnerabilities in **Android itself** or the device vendor's firmware.
- Websites being able to detect the browser or show ads anyway.
- The accuracy of third-party filter lists.
- Adult filtering bypasses that use legitimate mixed-content sites (Reddit, X,
  search engines); this is a documented limitation, not a vulnerability.
- Google refusing sign-in inside an embedded WebView.
- Issues that require a rooted device or physical access without a realistic
  threat model.

---

## Security model

AdBerry assumes:

- The system WebView is trusted to render and sandbox web content.
- The user installs APKs from sources they trust.
- Filter data is trusted because it is compiled into the APK.

Mitigations in place:

| Risk | Mitigation |
|---|---|
| Web page reading local files | `allowFileAccess=false`, `allowContentAccess=false` |
| Page requesting camera/mic/location | all `PermissionRequest`s denied |
| `intent:` launching private components | `CATEGORY_BROWSABLE`, component/selector cleared |
| Malicious page calling JS bridges | bridges are read-only or gated by `downloadsPageVisible`; no file access |
| Signing secrets in the repo | signing read from env vars or git-ignored `local.properties` |
| Debug/telemetry leakage | release minified, `BuildConfig` disabled, no analytics |
| Cleartext traffic | allowed for compatibility; sites that support HTTPS use it |

Known limits:

- A compromised or outdated **system WebView** is outside the app's control.
- `JavascriptInterface` is attached for all pages. Current bridges expose only
  booleans, colour strings and guarded download operations. Any future
  write-capable bridge must add an origin check.
- The ad blocker is a **privacy** feature, not a security boundary.
- The adult filter is a domain filter; it does not inspect page content.

---

## Safe harbour

We will not pursue legal action against researchers who:

- act in good faith,
- avoid privacy violations, data destruction and service disruption,
- give us reasonable time to fix the issue before disclosure.

Thank you for helping keep AdBerry users safe.
