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
    $script:h = $p.MainWindowHandle
    [void][QA]::SetForegroundWindow($h)
}
Start-Lume '306d4dec07186ffa952c28ea6da37b2ec80d99afc864d52ec9b8167ccf883fec'
Start-Sleep 5
Capture-Lume 'setup'
$p.Kill()
$p.WaitForExit()
Start-Lume '56462d9f58192ab16826a102eceab1b30fb429d1f7663d7e88723285fe4a13bc'
Start-Sleep -Milliseconds 900
Capture-Lume 'intro'
[void][QA]::MoveWindow($h,0,0,1180,740,$true)
Start-Sleep 9
Capture-Lume 'wide'
[void][QA]::MoveWindow($h,0,0,680,660,$true)
Start-Sleep 4
Capture-Lume 'compact'
[void][QA]::PostMessage($h,16,0,0)
Start-Sleep 3
Capture-Lume 'exit'
if (!$p.HasExited) { $p.Kill() }
