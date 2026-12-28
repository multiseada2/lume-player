param([Parameter(Mandatory=$true)][string]$Path)
$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($env:LUME_SIGNING_THUMBPRINT)) { return }
$thumbprint = $env:LUME_SIGNING_THUMBPRINT.Replace(' ', '')
$certificate = Get-Item "Cert:\CurrentUser\My\$thumbprint"
if (-not $certificate.HasPrivateKey -or $certificate.NotAfter -le (Get-Date)) { throw 'A valid code-signing certificate and private key are required.' }
if (-not ($certificate.EnhancedKeyUsageList.ObjectId -contains '1.3.6.1.5.5.7.3.3')) { throw 'Certificate does not permit code signing.' }
$tool = Get-ChildItem "${env:ProgramFiles(x86)}\Windows Kits\10\bin\*\x64\signtool.exe" -ErrorAction SilentlyContinue | Sort-Object FullName -Descending | Select-Object -First 1
if (-not $tool) { $tool = Get-Command signtool.exe -ErrorAction Stop }
$toolPath = if ($tool -is [System.IO.FileInfo]) { $tool.FullName } else { $tool.Source }
$timestamp = if ($env:LUME_SIGNING_TIMESTAMP) { $env:LUME_SIGNING_TIMESTAMP } else { 'http://timestamp.digicert.com' }
& $toolPath sign /sha1 $thumbprint /fd SHA256 /tr $timestamp /td SHA256 $Path
if ($LASTEXITCODE -ne 0) { throw 'Authenticode signing failed.' }
& $toolPath verify /pa /all /v $Path
if ($LASTEXITCODE -ne 0) { throw 'Authenticode verification failed.' }
$signature = Get-AuthenticodeSignature $Path
if ($signature.Status -ne 'Valid' -or -not $signature.TimeStamperCertificate -or $signature.SignerCertificate.Thumbprint -ne $thumbprint) { throw 'Signature, signer or timestamp validation failed.' }
