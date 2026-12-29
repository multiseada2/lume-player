$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$version = (Select-String '^version = "([^"]+)"' "$root/Cargo.toml").Matches[0].Groups[1].Value
if ($env:LUME_DESKTOP_VERSION) { $version = $env:LUME_DESKTOP_VERSION }
$out = New-Item -ItemType Directory -Force -Path "$root/dist/windows"
$portable = Join-Path $out "Lume-$version-windows-x86_64.exe"
$setup = Join-Path $out "Lume-$version-windows-x86_64-Setup.exe"
Copy-Item "$root/target/release/Rustify.exe" $portable -Force
if ([string]::IsNullOrWhiteSpace($env:LUME_SIGNING_THUMBPRINT)) {
    Copy-Item $portable $setup -Force
    [IO.File]::AppendAllText($setup, "Lume.Setup.v1", [Text.Encoding]::ASCII)
    Get-Item $portable, $setup
    return
}
& "$PSScriptRoot/sign-windows.ps1" -Path $portable
# Embed the entire signed portable file in an unsigned launcher. Sign the installer last.
Copy-Item "$root/target/release/Rustify.exe" $setup -Force
$payload = [IO.File]::ReadAllBytes($portable)
$stream = [IO.File]::Open($setup, [IO.FileMode]::Append)
try {
    $stream.Write($payload, 0, $payload.Length)
    $length = [BitConverter]::GetBytes([uint64]$payload.Length)
    $stream.Write($length, 0, $length.Length)
    $marker = [Text.Encoding]::ASCII.GetBytes("Lume.Setup.v2")
    $stream.Write($marker, 0, $marker.Length)
    $stream.Flush($true)
} finally { $stream.Dispose() }
& "$PSScriptRoot/sign-windows.ps1" -Path $setup
Get-Item $portable, $setup
