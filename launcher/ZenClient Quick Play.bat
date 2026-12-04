@echo off
rem ZenClient Quick Play: the launcher's compact window with one big Play button.
rem ZenClient Launcher.bat (same folder) finds a Java 21+ or uses the one inside the launcher jar.
if not exist "%~dp0ZenClient Launcher.bat" (
    powershell -NoProfile -Command "Add-Type -AssemblyName System.Windows.Forms; [void][System.Windows.Forms.MessageBox]::Show('ZenClient Launcher.bat is missing: keep it in the same folder as ZenClient Quick Play.bat.', 'ZenClient Quick Play', 'OK', 'Error')"
    exit /b 1
)
call "%~dp0ZenClient Launcher.bat" --quick %*
