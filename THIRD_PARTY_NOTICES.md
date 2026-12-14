# Third-Party Notices

AdBerry's application code is licensed under the **MIT** license (see
[`LICENSE`](LICENSE)). The APK embeds filter data derived from third-party
projects and, from 2.7.0, a GPL-3.0 media engine. Those keep their own licenses.
If you redistribute the APK or the compiled assets, keep these attributions and
the GPL source offer described below.

---

## Filter data embedded in the APK

| Project | Used for | License |
|---|---|---|
| [EasyList](https://easylist.to/) | ad host blocks and cosmetic selectors | GPLv3 / CC BY-SA 3.0 |
| [EasyPrivacy](https://easylist.to/) | tracker host blocks | GPLv3 / CC BY-SA 3.0 |
| [AdGuard DNS filter](https://github.com/AdguardTeam/AdGuardSDNSFilter) | ad/tracker host blocks | GPLv3 |
| [AdGuard Base filter](https://github.com/AdguardTeam/AdguardFilters) | ad host blocks and cosmetic selectors | GPLv3 |
| [AdGuard Tracking Protection](https://github.com/AdguardTeam/AdguardFilters) | tracker host blocks | GPLv3 |
| [StevenBlack hosts — porn](https://github.com/StevenBlack/hosts) | adult domain blocks | MIT |
| [OISD NSFW-small](https://oisd.nl/) | adult domain blocks | see the project's license |

The compiled forms are `blocklist.bloom`, `allowlist.bloom`, `adult.bloom` and
`adblock.js`. The upstream license applies to those derived assets, not to the
MIT-licensed Java/JavaScript application code that consumes them.

The filter compiler in `tools/` is original code and is MIT-licensed with the
rest of the repository.

> Filter lists change over time. If you rebuild the assets from a newer list,
> review that list's current license before redistributing the result.

---

## Libraries

| Library | Version | License |
|---|---|---|
| [AndroidX WebKit](https://developer.android.com/jetpack/androidx/releases/webkit) | 1.14.0 | Apache License 2.0 |
| [AndroidX Core](https://developer.android.com/jetpack/androidx/releases/core) | 1.8.0 | Apache License 2.0 |
| [AndroidX DocumentFile](https://developer.android.com/jetpack/androidx/releases/documentfile) | 1.0.1 | Apache License 2.0 |

The Android Gradle Plugin, Gradle and the Android SDK are build-time tools and
are not distributed inside the APK.

---

## Media engine embedded in the APK (2.7.0+)

| Project | Used for | License |
|---|---|---|
| [youtubedl-android](https://github.com/yausername/youtubedl-android) `library` / `ffmpeg` / `common` | JNI wrapper, packaging of Python and FFmpeg | **GPL-3.0** |
| [yt-dlp](https://github.com/yt-dlp/yt-dlp) | Media format extraction and downloading | Unlicense |
| [FFmpeg](https://ffmpeg.org/) | Merging streams, MP3/M4A conversion | LGPL-2.1+ / GPL-2.0+ as built upstream |
| [Python](https://www.python.org/) | Embedded runtime used by yt-dlp | PSF License 2.0 |
| [Kotlin standard library](https://kotlinlang.org/) | Required by youtubedl-android | Apache License 2.0 |
| [Jackson](https://github.com/FasterXML/jackson) | JSON mapper used inside youtubedl-android | Apache License 2.0 |
| [Commons IO](https://commons.apache.org/proper/commons-io/) | File helpers inside youtubedl-android | Apache License 2.0 |
| [QuickJS](https://bellard.org/quickjs/) | JavaScript runtime packaged as `libqjs.so` | MIT |

Because the APK bundles GPL-3.0 components, any redistribution of a release
binary is a combined work under GPL-3.0. The complete corresponding source is
this repository plus the unmodified upstream sources named above. Removing the
`youtubedl-android` dependencies and `DownloadEngine`/`Media*` classes produces
an MIT-only build.

---

## Trademarks

Google, YouTube, Android, Chrome, Brave, Firefox, DuckDuckGo, Opera, Samsung
Internet and Via are trademarks of their respective owners. AdBerry is not
affiliated with, endorsed by, or sponsored by any of them.
