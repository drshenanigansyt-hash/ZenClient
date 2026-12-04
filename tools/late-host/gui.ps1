# Usage: gui.ps1 <pid> <step>...   steps: "click X Y" | "wait S" | "shot NAME" | "key VK" | "type TEXT"
param([int]$ProcId, [string[]]$Steps)
$sp = Split-Path $MyInvocation.MyCommand.Path
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public class Ui3 {
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
  [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr hdc, uint flags);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint f, int dx, int dy, uint d, UIntPtr e);
  [DllImport("user32.dll")] public static extern void keybd_event(byte k, byte s, uint f, UIntPtr e);
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
  [DllImport("user32.dll")] public static extern uint MapVirtualKey(uint code, uint type);
  [DllImport("user32.dll")] public static extern bool MoveWindow(IntPtr h, int x, int y, int w, int ht, bool repaint);
  [StructLayout(LayoutKind.Sequential)] public struct RECT { public int L, T, R, B; }
}
"@
[Ui3]::SetProcessDPIAware() | Out-Null
$h = (Get-Process -Id $ProcId).MainWindowHandle
foreach ($s in $Steps) {
  $a = $s.Split(' ')
  $r = New-Object Ui3+RECT; [Ui3]::GetWindowRect($h, [ref]$r) | Out-Null
  switch ($a[0]) {
    'click' {
      [Ui3]::SetForegroundWindow($h) | Out-Null; Start-Sleep -Milliseconds 250
      if ([Ui3]::GetForegroundWindow() -ne $h) { "ABORT: game window is not in front"; exit 3 }
      $x = $r.L + [int]$a[1]; $y = $r.T + [int]$a[2]
      [Ui3]::SetCursorPos($x - 3, $y - 3) | Out-Null; Start-Sleep -Milliseconds 120
      [Ui3]::SetCursorPos($x, $y) | Out-Null; Start-Sleep -Milliseconds 150
      [Ui3]::mouse_event(2,0,0,0,[UIntPtr]::Zero); Start-Sleep -Milliseconds 90; [Ui3]::mouse_event(4,0,0,0,[UIntPtr]::Zero)
    }
    'mclick' {
      [Ui3]::SetForegroundWindow($h) | Out-Null; Start-Sleep -Milliseconds 250
      if ([Ui3]::GetForegroundWindow() -ne $h) { "ABORT: game window is not in front"; exit 3 }
      $x = $r.L + [int]$a[1]; $y = $r.T + [int]$a[2]
      [Ui3]::SetCursorPos($x - 3, $y - 3) | Out-Null; Start-Sleep -Milliseconds 120
      [Ui3]::SetCursorPos($x, $y) | Out-Null; Start-Sleep -Milliseconds 150
      [Ui3]::mouse_event(0x20,0,0,0,[UIntPtr]::Zero); Start-Sleep -Milliseconds 90; [Ui3]::mouse_event(0x40,0,0,0,[UIntPtr]::Zero)
    }
    'look' {
      [Ui3]::SetForegroundWindow($h) | Out-Null; Start-Sleep -Milliseconds 250
      if ([Ui3]::GetForegroundWindow() -ne $h) { "ABORT: game window is not in front"; exit 3 }
      $dx = [int]$a[1]; $dy = [int]$a[2]; $n = 30
      for ($i = 0; $i -lt $n; $i++) { [Ui3]::mouse_event(1, [int]($dx / $n), [int]($dy / $n), 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 25 }
    }
    'key' {
      [Ui3]::SetForegroundWindow($h) | Out-Null; Start-Sleep -Milliseconds 250
      if ([Ui3]::GetForegroundWindow() -ne $h) { "ABORT: game window is not in front"; exit 3 }
      $vk = [byte][int]$a[1]; $sc = 0; if ($a.Count -gt 2) { $sc = [byte][int]$a[2] }
      [Ui3]::keybd_event($vk,$sc,0,[UIntPtr]::Zero); Start-Sleep -Milliseconds 90; [Ui3]::keybd_event($vk,$sc,2,[UIntPtr]::Zero)
    }
    'type' {
      [Ui3]::SetForegroundWindow($h) | Out-Null; Start-Sleep -Milliseconds 250
      if ([Ui3]::GetForegroundWindow() -ne $h) { "ABORT: game window is not in front"; exit 3 }
      foreach ($ch in $a[1].ToUpper().ToCharArray()) {
        $vk = [byte][int]$ch; $sc = [byte][Ui3]::MapVirtualKey($vk, 0)
        [Ui3]::keybd_event($vk,$sc,0,[UIntPtr]::Zero); Start-Sleep -Milliseconds 60; [Ui3]::keybd_event($vk,$sc,2,[UIntPtr]::Zero); Start-Sleep -Milliseconds 60
      }
    }
    'wait' { Start-Sleep -Seconds ([double]$a[1]) }
    'size' { [Ui3]::MoveWindow($h, 80, 40, [int]$a[1], [int]$a[2], $true) | Out-Null; Start-Sleep -Milliseconds 800 }
    'shot' {
      $w = $r.R - $r.L; $ht = $r.B - $r.T
      $bmp = New-Object System.Drawing.Bitmap $w, $ht
      $g = [System.Drawing.Graphics]::FromImage($bmp); $hdc = $g.GetHdc()
      [Ui3]::PrintWindow($h, $hdc, 2) | Out-Null; $g.ReleaseHdc($hdc); $g.Dispose()
      $bmp.Save("$sp\$($a[1]).png"); $bmp.Dispose(); "shot $($a[1])"
    }
  }
}
