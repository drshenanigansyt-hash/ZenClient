<# : ZenClient Launcher.bat: the cmd lines below run the PowerShell part of this same file, under the closing tag
@echo off
set "ZC_SELF=%~f0"
set "ZC_ARGS=%*"
powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -Command "iex ([IO.File]::ReadAllText($env:ZC_SELF))"
exit /b
#>

# Starts "ZenClient Launcher.jar" (next to this file) on any Windows PC: with the newest Java 21+ it finds, else with the
# Java carried inside the launcher jar (bundled/attach-java.zip), unpacked once into %LOCALAPPDATA%\ZenClient Launcher\java-<hash>,
# the same folder the launcher's injector uses, so injecting needs nothing installed either.
$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $env:ZC_SELF
$jar = Join-Path $here 'ZenClient Launcher.jar'
$base = if ($env:LOCALAPPDATA) { $env:LOCALAPPDATA } else { $env:TEMP }
$cache = Join-Path $base 'ZenClient Launcher'

function Show-Problem([string]$text) {
    Add-Type -AssemblyName System.Windows.Forms
    [void][System.Windows.Forms.MessageBox]::Show($text, 'ZenClient Launcher', 'OK', 'Error')
}

# The major version from a Java home's "release" file (JAVA_VERSION="21.0.5"), or 0
function Get-JavaMajor([string]$javaHome) {
    try {
        $release = Join-Path $javaHome 'release'
        if (-not (Test-Path -LiteralPath $release)) { return 0 }
        $line = Get-Content -LiteralPath $release | Where-Object { $_ -like 'JAVA_VERSION=*' } | Select-Object -First 1
        if (-not $line) { return 0 }
        $parts = $line.Substring(13).Trim('"') -split '[._+-]'
        $major = [int]$parts[0]
        if ($major -eq 1 -and $parts.Count -gt 1) { $major = [int]$parts[1] }
        return $major
    } catch { return 0 }
}

function Find-Java {
    $patterns = New-Object System.Collections.Generic.List[string]
    if ($env:JAVA_HOME) { $patterns.Add($env:JAVA_HOME.TrimEnd('\')) }
    $roots = @($env:ProgramFiles, $env:ProgramW6432, ${env:ProgramFiles(x86)}, (Join-Path $base 'Programs')) | Where-Object { $_ } | Select-Object -Unique
    foreach ($root in $roots) {
        foreach ($vendor in 'Java', 'Eclipse Adoptium', 'Zulu', 'Microsoft', 'Amazon Corretto', 'BellSoft', 'Semeru', 'OpenJDK') {
            $patterns.Add((Join-Path (Join-Path $root $vendor) '*'))
        }
    }
    $patterns.Add("$env:USERPROFILE\.jdks\*")
    # Java runtimes downloaded by game launchers (JREs: enough to run the launcher)
    $patterns.Add("$env:APPDATA\.dawn\cache\minecraft\cache\java-runtimes\*\windows\*\home")
    $patterns.Add("$env:APPDATA\.minecraft\runtime\*\windows-x64\*")
    $patterns.Add("${env:ProgramFiles(x86)}\Minecraft Launcher\runtime\*\windows-x64\*")
    $patterns.Add("$base\Packages\Microsoft.4297127D64EC6_8wekyb3d8bbwe\LocalCache\Local\runtime\*\windows-x64\*")
    $patterns.Add("$env:APPDATA\PrismLauncher\java\*")
    $patterns.Add("$env:APPDATA\ModrinthApp\meta\java_versions\*")
    foreach ($dir in ($env:PATH -split ';')) {
        $d = $dir.Trim().Trim('"')
        if ($d -and (Test-Path -LiteralPath (Join-Path $d 'javaw.exe'))) { $patterns.Add((Split-Path -Parent $d)) }
    }
    # a runtime this launcher unpacked before
    $patterns.Add("$cache\java-*")

    $best = $null
    $bestVersion = 0
    foreach ($p in $patterns) {
        foreach ($javaHome in (Resolve-Path -Path $p -ErrorAction SilentlyContinue | ForEach-Object { $_.ProviderPath })) {
            if ($javaHome -like '*.part') { continue }
            $javaw = Join-Path $javaHome 'bin\javaw.exe'
            $version = Get-JavaMajor $javaHome
            if ($version -ge 21 -and $version -gt $bestVersion -and (Test-Path -LiteralPath $javaw)) {
                $best = $javaw
                $bestVersion = $version
            }
        }
    }
    return $best
}

# Unpacks the Java inside the launcher jar; the folder is named like the injector names it (first 12 hex of the zip's SHA-1)
function Expand-BundledJava {
    Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
    $outer = [IO.Compression.ZipFile]::OpenRead($jar)
    try {
        $entry = $outer.GetEntry('bundled/attach-java.zip')
        if (-not $entry) { return $null }
        $sha = [Security.Cryptography.SHA1]::Create()
        $s = $entry.Open()
        try { $hash = -join ($sha.ComputeHash($s) | ForEach-Object { $_.ToString('x2') }) } finally { $s.Dispose() }
        $dir = Join-Path $cache ('java-' + $hash.Substring(0, 12))
        $javaw = Join-Path $dir 'bin\javaw.exe'
        if (Test-Path -LiteralPath $javaw) { return $javaw }

        New-Item -ItemType Directory -Force -Path $cache | Out-Null
        $part = "$dir.part"
        $temp = "$dir.zip.part"
        if (Test-Path -LiteralPath $part) { Remove-Item -LiteralPath $part -Recurse -Force }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $temp, $true)
        try {
            # refuses entries that would land outside the folder
            [IO.Compression.ZipFile]::ExtractToDirectory($temp, $part)
        } finally {
            Remove-Item -LiteralPath $temp -Force -ErrorAction SilentlyContinue
        }
        if (Test-Path -LiteralPath $dir) { Remove-Item -LiteralPath $dir -Recurse -Force }
        Move-Item -LiteralPath $part -Destination $dir
        if (Test-Path -LiteralPath $javaw) { return $javaw }
        return $null
    } finally {
        $outer.Dispose()
    }
}

try {
    if (-not (Test-Path -LiteralPath $jar)) {
        # a renamed copy: "ZenClient Launcher (1).jar" from a browser download, "ZenClient Launcher-PC.jar" from OneDrive...
        $other = Get-ChildItem -LiteralPath $here -Filter 'ZenClient Launcher*.jar' -File -ErrorAction SilentlyContinue |
            Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if ($other) { $jar = $other.FullName }
    }
    if (-not (Test-Path -LiteralPath $jar)) {
        $temp = [IO.Path]::GetFullPath($env:TEMP).TrimEnd('\') + '\'
        $inTemp = $here.StartsWith($temp, [StringComparison]::OrdinalIgnoreCase)
        if ($inTemp -and $here.Substring($temp.Length - 1) -match '(?i)\\(Temp\d+_[^\\]*\.zip|Rar\$[^\\]*|7z[^\\]*)(\\|$)') {
            # Explorer (Temp1_x.zip), WinRAR (Rar$EX..) and 7-Zip (7z..) copy only the clicked file out of a zip into %TEMP%
            Show-Problem "This was opened from inside a zip, so Windows copied only the .bat.`n`nRight-click the zip > Extract All, then open ZenClient Launcher.bat from the extracted folder."
        } else {
            $seen = (Get-ChildItem -LiteralPath $here -File -ErrorAction SilentlyContinue | Select-Object -First 15 | ForEach-Object { '  ' + $_.Name }) -join "`n"
            Show-Problem ("ZenClient Launcher.jar is not in this folder:`n$here`n`nPut it next to ZenClient Launcher.bat (if the folder is in OneDrive, wait until it has finished syncing).`n`nFiles here:`n" + $seen)
        }
        exit 1
    }
    $javaw = Find-Java
    if (-not $javaw) { $javaw = Expand-BundledJava }
    if (-not $javaw) {
        Show-Problem "No Java 21 or newer was found, and this ZenClient Launcher.jar carries none.`n`nInstall Java 21 (for example Eclipse Temurin 21), then open the launcher again."
        exit 1
    }
    $argLine = '-jar "' + $jar + '"'
    if ($env:ZC_ARGS) { $argLine += ' ' + $env:ZC_ARGS }
    Start-Process -FilePath $javaw -ArgumentList $argLine -WorkingDirectory $here
} catch {
    Show-Problem ("Could not start ZenClient Launcher:`n" + $_.Exception.Message)
    exit 1
}
