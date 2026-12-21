param(
    [Parameter(Mandatory)] [string]$Apk,
    [string]$Sdk = $env:ANDROID_HOME
)
$ErrorActionPreference = 'Stop'
# Public certificate of the APK distributed with 4.0.0-square05.
$expected = 'ae0eea1ec384d829aa7b16334e2bf90dd585df77cc6793ed108ae721ccbedecb'
$result = & "$Sdk/build-tools/36.0.0/apksigner.bat" verify --print-certs $Apk
if ($LASTEXITCODE -ne 0) { throw 'Invalid APK signature' }
$signers = @($result | Where-Object { $_ -match '^Signer #\d+ certificate SHA-256 digest:' })
if ($signers.Count -ne 1 -or $signers[0].Split(' ')[-1] -ne $expected) {
    throw 'Signing certificate differs from the installed Lume distribution'
}
Get-FileHash -Algorithm SHA256 -LiteralPath $Apk
