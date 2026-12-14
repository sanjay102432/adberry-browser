# Contributing to AdBerry

Thanks for taking the time to help. AdBerry is small on purpose, so the best
contributions are usually **focused** — a filter improvement, a playback fix, a
documentation correction, or a well-reproduced bug report.

---

## Ways to contribute

| You have… | Do this |
|---|---|
| A bug report | Open an issue with the template below |
| A site that loads badly | Include the URL, what you expected, and a screenshot or logcat line |
| A false positive (legit site blocked) | Report the domain; it goes in `AdBlocker.ALLOW` or the filter exceptions |
| A missing ad/tracker | Report the host; it may belong in a filter list upstream |
| A code change | Open a PR that keeps the browser shell around 1 MB and documents any engine change |
| A YouTube fix | Test with the checklist in [§4](#4-youtube-playback-changes) |
| Better docs | PRs are welcome; keep claims accurate and verifiable |

---

## 1. Ground rules

- **Keep the shell small.** The release APK is about 95 MB only because of the
  bundled media engine; the browser shell itself is still roughly 1.7 MB
  uncompressed. Shell changes that add a lot of code need a strong reason.
- **Dependencies are deliberate.** WebKit, Core, DocumentFile and the
  youtubedl-android engine. Adding another needs discussion first.
- **Pure Java, one Activity.** No Kotlin, no Compose, no AppCompat, no
  fragments, no navigation library.
- **No telemetry.** No analytics, crash reporting, ad SDKs or update services.
- **Fail open.** A missing or corrupt filter must never prevent browsing.
- **Keep logins.** “Clear data” may remove cache and site storage, but not
  cookies.
- **Respect upstream licenses.** Filter data keeps its license (see `LICENSE`).

---

## 2. Before you code

1. Search existing issues and PRs.
2. For anything larger than a small fix, open an issue first so we can agree on
   the approach.
3. Build debug and confirm the baseline works:

   ```powershell
   .\gradlew.bat assembleDebug
   ```

---

## 3. Code style

- 4-space indentation, no tabs.
- Java 17, no `var` in hot paths, explicit imports.
- Keep methods short; `MainActivity` is large only because it must stay small
  after R8.
- Match the surrounding naming: `adblock` (no capital B) for the feature,
  `adult` for the 18+ filter, `desktop` for the user-agent toggle.
- Comments explain **why**, not what. Existing comments mark the decisions that
  were expensive to learn (dark mode, JSON rewriting, SABR streaming).
- Do not reformat unrelated lines in a PR; it makes review harder.
- Add or update the comment block when you change a non-obvious constant.

### JavaScript (`yt.js`, `adblock.js`)

- ES5-compatible where possible; it runs before page scripts.
- No `:has()` selectors.
- No timers faster than 1 s.
- `adblock.js` must exit early on YouTube, Google, appassets and sub-frames.

---

## 4. YouTube playback changes

YouTube is the most fragile part of the app. Every change to `yt.js` must pass
this checklist on a real device:

- [ ] A normal video starts within about a second of tapping it.
- [ ] A long video (> 30 min) plays; SABR streaming is not broken.
- [ ] Seeking works forward and backward.
- [ ] Switching videos repeatedly does not slow down.
- [ ] Fullscreen and rotation work.
- [ ] No “Something went wrong” / infinite spinner.
- [ ] Shorts scroll and play.
- [ ] An ad, if shown, is skipped, and the real video is **not** skipped.

**Never** remove `serverAbrStreamingUrl`, rewrite request bodies, compress
timers, or walk the whole player tree. Those caused the 2.4 latency regression.

---

## 5. Filter changes

### Add an allow exception

Add the **registrable domain** (not a subdomain) to `AdBlocker.ALLOW`:

```java
"example.com",
```

The suffix walk makes it cover `www.example.com`, `cdn.example.com`, and so on.
Explain in the PR why the domain must never be blocked.

### Add or remove a filter list

1. Download it to `tools/filters/` (git-ignored).
2. Pass it to `build_filters.py` (see [docs/BUILDING.md](docs/BUILDING.md)).
3. Regenerate `blocklist.bloom`, `allowlist.bloom` and `adblock.js`.
4. Report the before/after counts and the final APK size in the PR.

### Adult list

Adult hosts come from StevenBlack porn and OISD NSFW-small, merged and
parent-reduced by `build_adult.py`, then compiled at **0.01%** FPR. Do not lower
the FPR without also reporting the size increase.

---

## 6. Testing

There is no instrumentation suite yet. A PR should at least cover:

- Cold start → home page renders.
- Address bar: host, IP, `https://` URL, plain search, `intent:` link.
- Ad blocking on/off on a news site.
- Adult filter on/off: block page appears and “Go back” works.
- Restricted Mode cookie is set when 18+ is on.
- Clear data keeps Google/YouTube login.
- Download a small file and open it from the Downloads page.
- Rotate during video playback.
- Back button: exits fullscreen → history back → system back.

Attach `adb logcat` for crashes:

```powershell
adb logcat -d | Select-String "com.samosa.minitube|AndroidRuntime"
```

---

## 7. Commits and pull requests

### Commit messages

Use a short imperative subject, optionally with a scope:

```text
yt: only strip top-level ad keys
filter: allow example.com (breaks checkout)
ui: hide bottom bar on youtube-nocookie
docs: correct bloom FPR claim
```

### PR checklist

- [ ] The change is focused and explained.
- [ ] `./gradlew assembleDebug` passes.
- [ ] `./gradlew assembleRelease` passes and the browser shell stays around 1 MB (the media engine adds ~95 MB).
- [ ] No keystore, password, `local.properties` or `tools/filters/` in the diff.
- [ ] Docs updated if behaviour, files or counts changed.
- [ ] `CHANGELOG.md` updated for user-visible changes.

PRs that include secrets or a signed APK will be rejected.

---

## 8. Reporting bugs

Include:

1. AdBerry version (Menu → About) and Android version/device.
2. The exact URL (or a minimal one that reproduces it).
3. What you expected vs. what happened.
4. Whether ad blocking / 18+ filtering / desktop mode were on.
5. A screenshot and, for crashes, a logcat excerpt.

Please **do not** paste personal data, cookies or full browsing history.

---

## 9. License of contributions

By submitting a pull request you agree that your contribution is licensed under
the project's **MIT** license (see `LICENSE`). Do not contribute code or filter
data that you do not have the right to license.
