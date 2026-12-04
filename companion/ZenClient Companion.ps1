# Opens the ZenClient Companion window for the game that is running (the Companion module, in Utility, must be on).
# The mod writes its port and session key to config/zenclient/companion.json in the game folder; the newest one wins.
$candidates = @(
    "$env:APPDATA\.dawn\profiles\*\.minecraft\config\zenclient\companion.json",
    "$env:APPDATA\.minecraft\config\zenclient\companion.json",
    "$env:APPDATA\PrismLauncher\instances\*\.minecraft\config\zenclient\companion.json",
    "$env:APPDATA\PrismLauncher\instances\*\minecraft\config\zenclient\companion.json",
    "$env:APPDATA\ModrinthApp\profiles\*\config\zenclient\companion.json",
    "$env:USERPROFILE\curseforge\minecraft\Instances\*\config\zenclient\companion.json"
)
$file = Get-ChildItem -Path $candidates -Force -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $file) {
    Add-Type -AssemblyName PresentationFramework
    [System.Windows.MessageBox]::Show("Start Minecraft with ZenClient and switch on the Companion module (Utility), then open this again.", "ZenClient Companion") | Out-Null
    exit 1
}
$info = Get-Content -LiteralPath $file.FullName -Raw | ConvertFrom-Json
$browsers = @(
    "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe",
    "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe",
    "$env:ProgramFiles\Google\Chrome\Application\chrome.exe",
    "$env:LOCALAPPDATA\Google\Chrome\Application\chrome.exe"
)
$browser = $browsers | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if ($browser) {
    # app mode: its own window with no tabs or address bar
    Start-Process -FilePath $browser -ArgumentList "--app=$($info.url)", "--window-size=1180,800"
} else {
    Start-Process $info.url
}
