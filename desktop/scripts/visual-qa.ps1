$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.Windows.Forms
Add-Type @'
using System;
using System.Runtime.InteropServices;
public class QA {
 [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr dc, uint flags);
 [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT rect);
 [DllImport("user32.dll")] public static extern bool MoveWindow(IntPtr h,int x,int y,int w,int height,bool repaint);
 [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
 [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
 [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h,uint msg,IntPtr a,IntPtr b);
 public struct RECT { public int x,y,r,b; }
}
'@
mkdir captures | Out-Null
$profileDir = Join-Path $env:LOCALAPPDATA rustify
if (Test-Path $profileDir) {throw 'Requires clean runner'}
mkdir $profileDir | Out-Null
'{"language":"pt-br","service":"YouTubeMusic","discord":false}' | Set-Content "$profileDir/interface.json" -Encoding ascii
function Capture-Lume($name) {
    $p.Refresh()
    $h = $p.MainWindowHandle
    if ($h -eq 0) { Write-Warning "Missing window $name"; return }
    $r = New-Object QA+RECT
    [void][QA]::GetWindowRect($h,[ref]$r)
    $image = [Drawing.Bitmap]::new(($r.r-$r.x),($r.b-$r.y))
    $g = [Drawing.Graphics]::FromImage($image)
    $dc = $g.GetHdc()
    try { [void][QA]::PrintWindow($h,$dc,2) } finally { $g.ReleaseHdc($dc) }
    $image.Save("$pwd/captures/$name.png")
    $g.Dispose()
    $image.Dispose()
}
function Start-Lume($hash) {
    $exe = Get-ChildItem bin -Filter *.exe -Recurse | Where-Object {(Get-FileHash $_.FullName).Hash -eq $hash}
    if (!$exe) { throw 'Unexpected binary' }
    $script:p = Start-Process $exe.FullName -PassThru -RedirectStandardError "$pwd/stderr.txt"
    for ($i=0;$i -lt 100;$i++) {
        Start-Sleep -Milliseconds 200
        $p.Refresh()
        if ($p.HasExited) { Get-Content stderr.txt -Tail 10; throw "Exit $($p.ExitCode)" }
        if ($p.MainWindowHandle -ne 0) { break }
    }
    Start-Sleep -Milliseconds 300
    $p.Refresh()
    $script:h = $p.MainWindowHandle
    [void][QA]::SetForegroundWindow($h)
}
Start-Lume 'f9376a6cad4ea575bd52269c7e00b188f2d9ffc4069e47ddef5b7dbb3d3f6626'
Start-Sleep 5
Capture-Lume 'setup'
$p.Kill()
$p.WaitForExit()
Start-Lume '5bd0e9a40b86cf694928aaed55bbd68f53543b8bf6043f7fd74a9a31f6fbee5e'
Start-Sleep -Milliseconds 900
Capture-Lume 'intro'
Start-Sleep 2
$p.Refresh()
$h = $p.MainWindowHandle
[void][QA]::MoveWindow($h,0,0,1180,740,$true)
Start-Sleep 9
Capture-Lume 'wide'
Start-Sleep 2
$p.Refresh()
$h = $p.MainWindowHandle
[void][QA]::MoveWindow($h,0,0,680,660,$true)
Start-Sleep 4
Capture-Lume 'compact'
[void][QA]::PostMessage($p.MainWindowHandle,16,0,0)
Start-Sleep 3
Capture-Lume 'exit'
if (!$p.HasExited) { $p.Kill() }
$p.WaitForExit()
foreach ($skin in @('Glass','Spotify')) {
    @{language='pt-br';service='YouTubeMusic';skin=$skin;discord=$false} | ConvertTo-Json | Set-Content "$profileDir/interface.json" -Encoding ascii
    Start-Lume '5bd0e9a40b86cf694928aaed55bbd68f53543b8bf6043f7fd74a9a31f6fbee5e'
    Start-Sleep 2
$p.Refresh()
$h = $p.MainWindowHandle
[void][QA]::MoveWindow($h,0,0,1180,740,$true)
    Start-Sleep 10
    Capture-Lume "$skin-wide"
    foreach ($item in @('queue','lyrics','close')) {
        $p.Refresh()
        $h = $p.MainWindowHandle
        [void][QA]::SetForegroundWindow($h)
        $vk,$sc = switch ($item) {
          'queue' {81,16}
          'lyrics' {76,38}
          'close' {27,1}
        }
        [void][QA]::PostMessage($h,256,$vk,(1+65536*$sc))
        Start-Sleep -Milliseconds 100
        [void][QA]::PostMessage($h,257,$vk,(-1073741823+65536*$sc))
        Start-Sleep 2
        if ($item -ne 'close') { Capture-Lume "$skin-$item" }
    }
    Start-Sleep 2
$p.Refresh()
$h = $p.MainWindowHandle
[void][QA]::MoveWindow($h,0,0,680,660,$true)
    Start-Sleep 4
    Capture-Lume "$skin-compact"
    if (!$p.HasExited) { $p.Kill() }
    $p.WaitForExit()
}
