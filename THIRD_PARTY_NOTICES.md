# Third-Party Notices

AdBerry's application code is licensed under the **MIT** license (see
[`LICENSE`](LICENSE)). The APK embeds filter data derived from third-party
projects, which keeps its own license. If you redistribute the APK or the
compiled assets, keep these attributions.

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

The Android Gradle Plugin, Gradle and the Android SDK are build-time tools and
are not distributed inside the APK.

---

## Trademarks

Google, YouTube, Android, Chrome, Brave, Firefox, DuckDuckGo, Opera, Samsung
Internet and Via are trademarks of their respective owners. AdBerry is not
affiliated with, endorsed by, or sponsored by any of them.
