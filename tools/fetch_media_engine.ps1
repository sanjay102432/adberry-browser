# Fetches the yt-dlp / FFmpeg engine artifacts into .\..\offline-maven.
#
# Maven Central throttles the two large AARs (59 MB + 139 MB) hard on some
# connections. Gradle's own downloader gives up on a stalled socket, so this
# script downloads with curl, resumes from partial files and verifies the size.
# Re-run it any time; already downloaded files are skipped.
#
# Usage:
#   powershell -ExecutionPolicy Bypass -File tools\fetch_media_engine.ps1

param(
    [string]$RepoRoot = (Join-Path $PSScriptRoot "..\..\offline-maven")
)

$ErrorActionPreference = "Stop"
$base = "https://repo1.maven.org/maven2/io/github/junkfood02/youtubedl-android"

# module = expected AAR size in bytes
$modules = [ordered]@{
    "common"  = 5186
    "library" = 59213110
    "ffmpeg"  = 139371444
}

foreach ($module in $modules.Keys) {
    $version = "0.18.1"
    $dir = Join-Path $RepoRoot "io\github\junkfood02\youtubedl-android\$module\$version"
    New-Item -ItemType Directory -Force -Path $dir | Out-Null

    foreach ($ext in @("pom", "module")) {
        $url = "$base/$module/$version/$module-$version.$ext"
        $out = Join-Path $dir "$module-$version.$ext"
        if (-not (Test-Path $out)) {
            Write-Host "Fetching $module.$ext"
            Invoke-WebRequest -Uri $url -OutFile $out -UseBasicParsing
        }
    }

    $aar = Join-Path $dir "$module-$version.aar"
    $expected = $modules[$module]
    $url = "$base/$module/$version/$module-$version.aar"

    for ($attempt = 1; $attempt -le 100; $attempt++) {
        $size = 0
        if (Test-Path $aar) { $size = (Get-Item $aar).Length }
        if ($size -ge $expected) { break }
        Write-Host ("$module.aar {0:N0}/{1:N0} bytes (attempt $attempt)" -f $size, $expected)
        curl.exe -sS -L -C - --retry 3 --retry-all-errors --max-time 900 -o $aar $url
        Start-Sleep -Milliseconds 600
    }

    $final = if (Test-Path $aar) { (Get-Item $aar).Length } else { 0 }
    if ($final -ne $expected) {
        throw "$module.aar is $final bytes, expected $expected"
    }
    Write-Host "$module.aar OK ($final bytes)"
}

Write-Host "Media engine artifacts are ready in $RepoRoot"
