param(
    [string]$BunVersion = "1.5.0"
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$CacheDir = Join-Path $RepoRoot "android\.cache\bun"
$OutBase = Join-Path $RepoRoot "android\app\src\full\jniLibs"
New-Item -ItemType Directory -Force -Path $CacheDir | Out-Null

$artifacts = @(
    @{
        Name   = "bun-linux-aarch64-android.zip"
        Abi    = "arm64-v8a"
        Sha256 = "9610f78e357d65578f6ce79f0737c8b7ac9e4f0388df43f9986da330b58552df"
    },
    @{
        Name   = "bun-linux-x64-android-baseline.zip"
        Abi    = "x86_64"
        Sha256 = "3f2dd66e873a68f19608068669e6c40d8da73d66e3b84e63bf7353d1151bce41"
    }
)

Add-Type -AssemblyName System.IO.Compression.FileSystem

foreach ($a in $artifacts) {
    $zipPath = Join-Path $CacheDir $a.Name
    $url = "https://github.com/oven-sh/bun/releases/download/bun-v$BunVersion/$($a.Name)"

    if (-not (Test-Path $zipPath)) {
        Write-Host "Downloading $url ..."
        Invoke-WebRequest -Uri $url -OutFile $zipPath -UseBasicParsing
    }

    $gotHash = (Get-FileHash -Path $zipPath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($gotHash -ne $a.Sha256) {
        Remove-Item -Force -ErrorAction SilentlyContinue $zipPath
        throw "SHA-256 mismatch for $($a.Name): got $gotHash, want $($a.Sha256)"
    }
    Write-Host "SHA-256 verified for $($a.Name)"

    $dir = Join-Path $OutBase $a.Abi
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    $out = Join-Path $dir "libmagpie_bun.so"

    $zip = [System.IO.Compression.ZipFile]::OpenRead($zipPath)
    try {
        $entry = $zip.Entries | Where-Object { $_.Name -eq "bun" } | Select-Object -First 1
        if (-not $entry) { throw "Could not find 'bun' entry inside $($a.Name)" }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $out, $true)
    } finally {
        $zip.Dispose()
    }

    $fs = [System.IO.File]::OpenRead($out)
    try {
        $magic = New-Object byte[] 4
        $read = $fs.Read($magic, 0, 4)
        if ($read -ne 4 -or $magic[0] -ne 0x7F -or $magic[1] -ne 0x45 -or $magic[2] -ne 0x4C -or $magic[3] -ne 0x46) {
            throw "$out is not a valid ELF binary"
        }
    } finally {
        $fs.Dispose()
    }
    $mb = [math]::Round((Get-Item $out).Length / 1MB, 2)
    Write-Host "Extracted $out ($mb MB)"
}
