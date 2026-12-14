# Building AdBerry

Everything needed to build, sign and release AdBerry from source. The app is
pure Java with a single dependency, so the build is small and fast.

---

## 1. Requirements

| Tool | Version | Notes |
|---|---|---|
| **JDK** | 17 or newer | The build uses Java 17 bytecode. JDK 21/24 also work. |
| **Android SDK** | Platform **36**, Build-Tools 36+ | `compileSdk = 36`, `targetSdk = 36` |
| **Gradle** | wrapper (8.14.3) | Do **not** install Gradle globally; use `./gradlew` |
| **Python** | 3.9+ | Only for regenerating filter assets (optional) |
| **OS** | Windows, macOS, Linux | PowerShell/CMD, bash or zsh |

The Android Gradle Plugin is `8.13.2` (declared in the root
`build.gradle.kts`). It requires JDK 17+ and downloads itself on first run.

---

## 2. Point Gradle at the SDK

Create `local.properties` in the repository root (it is **git-ignored**):

```properties
# Windows
sdk.dir=C\:\\Users\\you\\AppData\\Local\\Android\\Sdk

# macOS / Linux
# sdk.dir=/home/you/Android/Sdk
```

Alternatively set the `ANDROID_HOME` or `ANDROID_SDK_ROOT` environment
variable. If neither exists, Gradle fails with:

```text
SDK location not found. Define a valid SDK location with an ANDROID_HOME
environment variable or by setting the sdk.dir path in your project's local
properties file.
```

---

## 3. Debug build

```powershell
# Windows
.\gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```

Output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install it:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Debug builds are signed with the standard Android debug key and can be
installed alongside a release build only if the package and signature match —
they do not, so uninstall the release first if you switch.

---

## 4. Release build

Release builds enable R8 minification and resource shrinking.

### Unsigned release

```powershell
.\gradlew.bat assembleRelease
```

Without signing configuration you get `app-release-unsigned.apk`. This is useful
for inspecting the final size and ProGuard output.

### Signed release

Signing is deliberately **never hard-coded**. The build reads four values from
environment variables first, then from `local.properties`.

Environment variables:

| Variable | Meaning |
|---|---|
| `ADBERRY_KEYSTORE` | Absolute path to the `.jks` / `.keystore` file |
| `ADBERRY_STORE_PASSWORD` | Keystore password |
| `ADBERRY_KEY_ALIAS` | Key alias inside the keystore |
| `ADBERRY_KEY_PASSWORD` | Key password |

`local.properties` equivalents:

```properties
adberry.keystore=C:/keys/adberry.jks
adberry.storePassword=********
adberry.keyAlias=adberry
adberry.keyPassword=********
# sdk.dir=... (keep this line too)
```

PowerShell example (session only, not written to disk):

```powershell
$env:ADBERRY_KEYSTORE      = "D:\keys\adberry.jks"
$env:ADBERRY_STORE_PASSWORD = "********"
$env:ADBERRY_KEY_ALIAS     = "adberry"
$env:ADBERRY_KEY_PASSWORD  = "********"

.\gradlew.bat assembleRelease --no-daemon
```

If the keystore file is missing or any value is empty, the release build
proceeds **unsigned** instead of failing. That keeps forks buildable without the
maintainer's key.

### Create a keystore (first time)

```powershell
keytool -genkeypair -v `
  -keystore adberry.jks `
  -alias adberry `
  -keyalg RSA -keysize 4096 -validity 10000 `
  -storepass ******** -keypass ******** `
  -dname "CN=AdBerry, O=YourName, C=IN"
```

> [!WARNING]
> Never commit a keystore or its passwords. `.gitignore` already excludes
> `*.jks`, `*.keystore`, `key.properties` and `local.properties`. Losing the key
> means you can no longer update an installed build — back it up offline.

### Verify the APK

```powershell
$buildTools = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0"

# package identity
& "$buildTools\aapt.exe" dump badging app\build\outputs\apk\release\app-release.apk |
    Select-String "^package:|^application-label:"

# signature
& "$buildTools\apksigner.bat" verify --print-certs `
    app\build\outputs\apk\release\app-release.apk

# checksum
(Get-FileHash app\build\outputs\apk\release\app-release.apk -Algorithm SHA256).Hash
```

You should see `package: name='com.samosa.minitube' versionCode='19'
versionName='2.7.0'` and a valid v2 signature.

### Media engine artifacts

Version 2.7.0 depends on two large AARs from Maven Central:

| Artifact | Size |
|---|---|
| `...:library:0.18.1` | 59,213,110 bytes |
| `...:ffmpeg:0.18.1` | 139,371,444 bytes |

Maven Central throttles these on some connections and Gradle abandons a stalled
socket, so `settings.gradle.kts` prefers a local mirror at `../offline-maven`
when it exists. Populate it with resumable downloads:

```powershell
powershell -ExecutionPolicy Bypass -File tools\fetch_media_engine.ps1
```

The script downloads `pom`, `module` and `aar` for `common`, `library` and
`ffmpeg`, resumes partial files and checks the byte counts. The mirror lives
outside the repository. If you do not need the downloader, delete the two
`youtubedl-android` dependencies plus `DownloadEngine`/`Media*` classes and the
APK returns to about 1 MB.

`app/src/main/res/raw/keep.xml` pins `R.raw.ytdlp`; without it the resource
shrinker removes the bundled yt-dlp executable and the engine fails at first
launch with a missing-resource error.

---

## 5. Size budget

The browser shell must stay **under 1 MB**. The 2.7.0 release is
**99,151,968 bytes (about 95 MB)** only because it bundles the optional
yt-dlp/Python/FFmpeg engine: roughly 95 MB of native libraries for two ABIs plus
a 3.2 MB yt-dlp executable in `res/raw`. Without the media engine the APK is
back to about 1 MB.

Before tagging a release, check:

```powershell
(Get-Item app\build\outputs\apk\release\app-release.apk).Length
```

If the APK grows unexpectedly, the usual causes are:

| Cause | Fix |
|---|---|
| A new dependency | Remove it, or use R8 rules to strip it |
| A larger filter list | Regenerate at a higher FPR, or trim sources |
| A stray asset | Check `app/src/main/assets` |
| An extra ABI | Keep `abiFilters` to `arm64-v8a` and `armeabi-v7a` |
| Whole resource archives | Keep `jniLibs.useLegacyPackaging = true`, otherwise the Python/FFmpeg `.zip.so` files may not unpack at runtime |
| Locale/resource bloat | Keep `localeFilters += listOf("en")` and resource shrinking on |
| Dependency metadata | Keep `dependenciesInfo { includeInApk = false }` |

Inspect what is inside:

```powershell
# list entries and compressed sizes
tar -tf app\build\outputs\apk\release\app-release.apk
```

---

## 6. Continuous integration

`.github/workflows/android-build.yml` builds a **debug** APK on every push and
pull request, and uploads it as a workflow artifact.

Release signing keys are intentionally **not** in CI. A sideloaded app with a
single maintainer does not need automatic signed releases, and storing a
keystore in repository secrets is an unnecessary risk. To release:

1. Build and sign locally with the steps above.
2. Create a git tag and a GitHub Release.
3. Attach the signed APK and its SHA-256.

If you fork and want CI releases, add the keystore as a base64 secret and write
it to a temporary file before `assembleRelease`. Never print the passwords.

---

## 7. Regenerating filter assets

The `.bloom` and `.js` assets are committed so the app works offline and does
not download lists at runtime. Regenerate them only when you intentionally
update the filters.

### 7.1 Download the raw lists

`tools/filters/` is git-ignored. Create it and fetch the sources you want:

```powershell
New-Item -ItemType Directory -Force tools\filters | Out-Null

# EasyList / EasyPrivacy
curl.exe -L -o tools\filters\easylist.txt    https://easylist.to/easylist/easylist.txt
curl.exe -L -o tools\filters\easyprivacy.txt https://easylist.to/easylist/easyprivacy.txt

# AdGuard DNS / Base / Tracking
curl.exe -L -o tools\filters\adguard_dns.txt      https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt
curl.exe -L -o tools\filters\adguard_base.txt     https://filters.adtidy.org/extension/ublock/filters/2.txt
curl.exe -L -o tools\filters\adguard_tracking.txt https://filters.adtidy.org/extension/ublock/filters/3.txt

# Adult sources
curl.exe -L -o tools\filters\stevenblack_porn.txt https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/porn/hosts
curl.exe -L -o tools\filters\oisd_nsfw_small.txt  https://small.oisd.nl/nsfw
```

URLs and list contents change over time. If a download 404s, find the current
mirror on the project's site; the scripts do not care which URL you use.

### 7.2 Compile ad/tracker lists

```powershell
python tools\build_filters.py tools\filters\out `
    tools\filters\adguard_dns.txt `
    tools\filters\easylist.txt `
    tools\filters\easyprivacy.txt `
    tools\filters\adguard_base.txt `
    tools\filters\adguard_tracking.txt
```

This writes `blocked_hosts.txt`, `allow_hosts.txt`,
`cosmetic_selectors.txt` and `stats.txt` into `tools\filters\out`. Only rules
that can be expressed safely as host blocks are kept; `$domain=`, path, popup,
CSP and redirect rules are skipped so a domain is never blocked more broadly
than the list intended.

### 7.3 Generate the assets

```powershell
# ad/tracker hosts -> Bloom filter (default FPR 0.1%)
python tools\gen_bloom.py tools\filters\out\blocked_hosts.txt `
    app\src\main\assets\blocklist.bloom

# allow exceptions -> Bloom filter
python tools\gen_bloom.py tools\filters\out\allow_hosts.txt `
    app\src\main\assets\allowlist.bloom

# cosmetic selectors -> JavaScript
python tools\gen_adblock_js.py tools\filters\out\cosmetic_selectors.txt `
    app\src\main\assets\adblock.js
```

### 7.4 Compile and generate the adult filter

```powershell
python tools\build_adult.py tools\filters\out\adult_hosts.txt `
    tools\filters\stevenblack_porn.txt `
    tools\filters\oisd_nsfw_small.txt

python tools\gen_bloom.py tools\filters\out\adult_hosts.txt `
    app\src\main\assets\adult.bloom 0.0001
```

`0.0001` is the optional fourth argument: a **0.01%** false-positive rate for
the adult filter, 10× stricter than the ad filter. Lower FPR = bigger file.

### 7.5 Verify

```powershell
Get-ChildItem app\src\main\assets -File | Select-Object Name, Length
Get-Content tools\filters\out\stats.txt
```

Expected order of magnitude for 2.7.0 (shell assets only; the engine lives in
`lib/` and `res/raw`):

```text
blocklist.bloom    ~364 KB   207,598 hosts
allowlist.bloom    ~401 B    214 exceptions
adult.bloom        ~238 KB   101,659 hosts
adblock.js         ~8.8 KB   450 selectors
```

Then rebuild and spot-check that normal sites still load. Remember: the filter
fails **open** if an asset is missing, so a missing file means “no blocking”,
not a crash.

---

## 8. Bloom filter format

```text
offset  size  field
0       4     magic      0x4D544246 ("MTBF")
4       4     bits       number of bits
8       4     hashes     number of hash functions
12      4     domains    source domain count (informational)
16      n     bitset     ceil(bits / 8) bytes
```

Lookup walks the host suffixes and requires every one of the `hashes` bits to be
set. AdBerry uses FNV-1a plus djb2 double hashing.

---

## 9. Troubleshooting

| Problem | Cause | Fix |
|---|---|---|
| `SDK location not found` | No `sdk.dir` / `ANDROID_HOME` | Create `local.properties` |
| `Unsupported class file major version` | Gradle not using JDK 17+ | Set `JAVA_HOME` or `org.gradle.java.home` |
| `illegal character: '\ufeff'` | A UTF-8 BOM in a `.java`/`.kts` file | Re-save without BOM (PowerShell `Set-Content -Encoding utf8` adds one) |
| Release APK unsigned | Keystore/passwords not configured | Set env vars or `local.properties` |
| Build fails on `:app:lintVitalRelease` | New API used below `minSdk` | Fix the call or raise `minSdk` |
| APK over 1 MB | New dependency or bigger assets | See [§5](#5-size-budget) |
| First build is slow | Gradle downloads AGP + dependencies | Later builds use the cache |
| `adblock.js` not updated | Forgot `gen_adblock_js.py` | Regenerate after editing selectors |

### Windows BOM note

`Set-Content -Encoding utf8` in Windows PowerShell 5.1 writes a **BOM**, which
`javac` rejects with `illegal character: '\ufeff'`. Use one of:

```powershell
# .NET, no BOM
[System.IO.File]::WriteAllText($path, $text, [System.Text.UTF8Encoding]::new($false))

# PowerShell 7
Set-Content -Path $path -Value $text -Encoding utf8NoBOM
```

---

## 10. Release checklist

- [ ] `versionCode` incremented and `versionName` updated in `app/build.gradle.kts`
- [ ] About dialog version string updated in `MainActivity`
- [ ] `CHANGELOG.md` entry added
- [ ] `assembleRelease` succeeds and the **browser shell** stays around 1 MB (the engine adds ~95 MB)
- [ ] `aapt dump badging` shows the right package, version and label
- [ ] `apksigner verify` shows a valid v2 signature
- [ ] SHA-256 recorded
- [ ] Tag created, Release published, APK attached
- [ ] README size/checksum updated if the release is mentioned there
