<#
.SYNOPSIS
    Builds Mise and uploads it to the GitHub release phones update from.

.DESCRIPTION
    Builds the debug APK into build\github-update\ (as mise-<version code>.apk, with a
    version.json describing it), then puts both in the "updates" release of the private
    GitHub repo. Phones find it the next time the app opens, or from Settings > App updates.

    The APK is uploaded under its new name first and version.json replaced after it, so a
    phone checking mid-upload never sees a version.json pointing at a missing file. Older
    APKs are removed from the release afterwards.

    Needs the GitHub CLI (gh), signed in to an account that can write to the repo.

.PARAMETER Repo
    The GitHub repo, owner/name. Default wysockiisaac-art/mise.

.PARAMETER NoBuild
    Upload the last build again without rebuilding.

.EXAMPLE
    .\publish-github-update.ps1
#>
param(
    [string]$Repo = 'wysockiisaac-art/mise',
    [switch]$NoBuild
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$tag = 'updates'   # must match GitHubUpdates.TAG in the app
$stage = Join-Path $root 'build\github-update'

# Runs gh, returning its output and failing on a non-zero exit. Errors are left to gh to print.
function Invoke-Gh {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { $output = & gh @args } finally { $ErrorActionPreference = $previous }
    if ($LASTEXITCODE -ne 0) { throw "gh $($args -join ' ') failed (see above)." }
    $output
}

if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw "The GitHub CLI (gh) is needed. Install it from cli.github.com." }

if (-not $NoBuild) {
    # Use the JDK and Gradle home set up for this project, when they're there.
    $toolchain = Join-Path $env:LOCALAPPDATA 'MiseBuild'
    $jdk = Get-ChildItem (Join-Path $toolchain 'jdk') -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
    $gradleHome = Join-Path $toolchain 'gradle-home'
    if (Test-Path $gradleHome) { $env:GRADLE_USER_HOME = $gradleHome }

    Write-Host "Building Mise ..." -ForegroundColor Cyan
    & (Join-Path $root 'gradlew.bat') -p $root ':app:prepareGitHubUpdate' "-PgithubRepo=$Repo" --console=plain
    if ($LASTEXITCODE -ne 0) { throw "The build failed (see above)." }
}

$versionFile = Join-Path $stage 'version.json'
if (-not (Test-Path $versionFile)) { throw "Nothing built yet. Run without -NoBuild first." }
$version = Get-Content $versionFile -Raw | ConvertFrom-Json
$apk = Join-Path $stage $version.apk
if (-not (Test-Path $apk)) { throw "$($version.apk) is missing from $stage. Run without -NoBuild." }

# The release that always holds the newest build.
$previous = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
& gh release view $tag -R $Repo --json tagName 2>&1 | Out-Null
$exists = $LASTEXITCODE -eq 0
$ErrorActionPreference = $previous
if (-not $exists) {
    Write-Host "Creating the '$tag' release in $Repo ..." -ForegroundColor Cyan
    Invoke-Gh release create $tag -R $Repo --title 'App updates' --prerelease `
        --notes 'The newest Mise build. Phones download it from Settings > App updates; publish-github-update.ps1 replaces it.' | Out-Null
}

Write-Host "Uploading Mise $($version.versionName) to $Repo ..." -ForegroundColor Cyan
Invoke-Gh release upload $tag $apk -R $Repo --clobber | Out-Null
Invoke-Gh release upload $tag $versionFile -R $Repo --clobber | Out-Null

$old = Invoke-Gh release view $tag -R $Repo --json assets -q '.assets[].name' |
    Where-Object { $_ -like 'mise-*.apk' -and $_ -ne $version.apk }
foreach ($name in $old) { Invoke-Gh release delete-asset $tag $name -R $Repo -y | Out-Null }

Write-Host ""
Write-Host "Published Mise $($version.versionName) (code $($version.versionCode)) to $Repo, release '$tag'." -ForegroundColor Green
