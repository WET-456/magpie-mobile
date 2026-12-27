param(
    [string]$GoExe = "",
    [string]$NdkPath = ""
)

$ErrorActionPreference = "Stop"

if (-not $GoExe) {
    $cmd = Get-Command go -ErrorAction SilentlyContinue
    if ($cmd) {
        $GoExe = $cmd.Source
    } elseif (Test-Path "C:\Program Files\Go\bin\go.exe") {
        $GoExe = "C:\Program Files\Go\bin\go.exe"
    } else {
        throw "go executable not found. Install Go or pass -GoExe."
    }
}

function Find-AndroidAmd64Clang {
    param([string]$Hint)
    $candidates = @()
    if ($Hint) { $candidates += $Hint }
    if ($env:ANDROID_NDK_HOME) { $candidates += $env:ANDROID_NDK_HOME }
    if ($env:ANDROID_NDK_ROOT) { $candidates += $env:ANDROID_NDK_ROOT }
    $sdkRoots = @()
    if ($env:ANDROID_HOME) { $sdkRoots += $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { $sdkRoots += $env:ANDROID_SDK_ROOT }
    if ($env:LOCALAPPDATA) { $sdkRoots += (Join-Path $env:LOCALAPPDATA "Android\Sdk") }
    foreach ($sdk in ($sdkRoots | Select-Object -Unique)) {
        $ndkRoot = Join-Path $sdk "ndk"
        if (Test-Path $ndkRoot) {
            Get-ChildItem -Directory $ndkRoot | Sort-Object Name | ForEach-Object {
                $candidates += $_.FullName
            }
        }
    }
    foreach ($ndk in ($candidates | Select-Object -Unique)) {
        $clang = Join-Path $ndk "toolchains\llvm\prebuilt\windows-x86_64\bin\x86_64-linux-android26-clang.cmd"
        if (Test-Path $clang) { return $clang }
    }
    return ""
}

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$OutBase = Join-Path $RepoRoot "android\app\src\main\jniLibs"
$Version = "mobile-dev"
try {
    $sha = git -C $RepoRoot rev-parse --short HEAD 2>$null
    if ($LASTEXITCODE -eq 0 -and $sha) {
        $Version = "mobile-$($sha.Trim())"
    }
} catch {}

Push-Location $RepoRoot
try {
    Write-Host "[1/3] Packing Magpie UI & data assets..."
    & $GoExe run ./build/assetpack internal/gui/assets internal/gui/assets.zip
    if ($LASTEXITCODE -ne 0) { throw "assetpack failed" }
    & $GoExe run ./build/datapack
    if ($LASTEXITCODE -ne 0) { throw "datapack failed" }
    & $GoExe run ./build/chatpack internal/gateway/chatpage/chat-demo-v0.1.1.zip internal/gateway/chatpage/chat-demo.packed.zip
    if ($LASTEXITCODE -ne 0) { throw "chatpack failed" }

    $targets = @(
        @{ Arch = "arm64"; Abi = "arm64-v8a"; NeedsCgo = $false },
        @{ Arch = "amd64"; Abi = "x86_64"; NeedsCgo = $true }
    )
    $prevCgo = $env:CGO_ENABLED
    $prevGoos = $env:GOOS
    $prevGoarch = $env:GOARCH
    $prevCc = $env:CC
    try {
        $env:GOOS = "android"
        foreach ($t in $targets) {
            $dir = Join-Path $OutBase $t.Abi
            New-Item -ItemType Directory -Force -Path $dir | Out-Null
            $out = Join-Path $dir "libmagpie.so"
            $env:GOARCH = $t.Arch
            if ($t.NeedsCgo) {
                $clang = Find-AndroidAmd64Clang -Hint $NdkPath
                if (-not $clang) {
                    throw "android/amd64 requires CGO + Android NDK x86_64-linux-android26-clang.cmd (set ANDROID_NDK_HOME or install NDK under ANDROID_HOME/ndk)."
                }
                $env:CGO_ENABLED = "1"
                $env:CC = $clang
                Write-Host "[2/3] Building android/$($t.Arch) (CGO=1, CC=$clang) -> $out (version=$Version)..."
            } else {
                $env:CGO_ENABLED = "0"
                Remove-Item Env:CC -ErrorAction SilentlyContinue
                Write-Host "[2/3] Building android/$($t.Arch) (CGO=0) -> $out (version=$Version)..."
            }
            & $GoExe build `
                -tags "nogui packedassets grpcnotrace" `
                -trimpath `
                -ldflags="-s -w -X main.version=$Version -checklinkname=0" `
                -o $out .
            if ($LASTEXITCODE -ne 0) { throw "go build android/$($t.Arch) failed" }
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
            Write-Host "    OK ($mb MB)"
        }
    } finally {
        $env:CGO_ENABLED = $prevCgo
        $env:GOOS = $prevGoos
        $env:GOARCH = $prevGoarch
        if ($null -eq $prevCc) { Remove-Item Env:CC -ErrorAction SilentlyContinue } else { $env:CC = $prevCc }
    }
} finally {
    Write-Host "[3/3] Cleaning temporary packed assets..."
    Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $RepoRoot "internal\gui\assets.zip")
    Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $RepoRoot "internal\gateway\chatpage\chat-demo.packed.zip")
    Get-ChildItem -Path (Join-Path $RepoRoot "internal") -Filter "*.json.gz" -Recurse -ErrorAction SilentlyContinue |
        Where-Object { $_.Directory.Parent.Name -eq "internal" } |
        Remove-Item -Force -ErrorAction SilentlyContinue
    Pop-Location
}
