param(
    [Parameter(Mandatory = $true)][string]$MinecraftHome,
    [Parameter(Mandatory = $true)][string]$Version,
    [Parameter(Mandatory = $true)][string]$JavaHome
)
$ErrorActionPreference = 'Stop'
$notifyProject = Split-Path $PSScriptRoot -Parent
$notifyVersionDir = Join-Path $MinecraftHome "versions/$Version"
$notifyVersion = Get-Content -Raw -LiteralPath (Join-Path $notifyVersionDir "$Version.json") | ConvertFrom-Json
if ($notifyVersion.inheritsFrom -or $notifyVersion.mainClass -ne 'net.fabricmc.loader.impl.launch.knot.KnotClient') {
    throw 'Use a complete installed Fabric version manifest.'
}
$notifyRoot = Join-Path $notifyProject ('build/module-notifications-check/' + [guid]::NewGuid().ToString('N'))
$notifyRun = Join-Path $notifyRoot 'run'
$notifyClasses = Join-Path $notifyRoot 'classes'
$notifyMods = Join-Path $notifyRun 'mods'
$notifyDeps = Join-Path $notifyRoot 'compile-deps'
New-Item -ItemType Directory -Force -Path $notifyClasses, $notifyMods, $notifyDeps | Out-Null
$notifyClasspath = @()
foreach ($notifyLibrary in $notifyVersion.libraries) {
    $notifyAllowed = -not $notifyLibrary.rules
    foreach ($notifyRule in $notifyLibrary.rules) {
        $notifyMatches = -not $notifyRule.os -or -not $notifyRule.os.name -or $notifyRule.os.name -eq 'windows'
        if ($notifyRule.os.arch) { $notifyMatches = $notifyMatches -and ('amd64' -match $notifyRule.os.arch) }
        if ($notifyRule.features) { $notifyMatches = $false }
        if ($notifyMatches) { $notifyAllowed = $notifyRule.action -eq 'allow' }
    }
    if (-not $notifyAllowed) { continue }
    $notifyPath = $notifyLibrary.downloads.artifact.path
    if (-not $notifyPath) {
        $notifyParts = $notifyLibrary.name.Split(':')
        $notifyClassifier = if ($notifyParts.Length -gt 3) { '-' + $notifyParts[3] } else { '' }
        $notifyPath = $notifyParts[0].Replace('.', '/') + '/' + $notifyParts[1] + '/' + $notifyParts[2] + '/' +
            $notifyParts[1] + '-' + $notifyParts[2] + $notifyClassifier + '.jar'
    }
    $notifyLibraryFile = Join-Path $MinecraftHome "libraries/$notifyPath"
    if (-not (Test-Path -LiteralPath $notifyLibraryFile)) { throw "Missing library: $notifyLibraryFile" }
    $notifyClasspath += $notifyLibraryFile
}
$notifyClasspath += Join-Path $notifyVersionDir "$Version.jar"
$notifyMeteor = Join-Path $notifyProject 'build/libs/xiaohansense-26.4.1.jar'
Copy-Item -LiteralPath $notifyMeteor -Destination $notifyMods
$notifyApi = @(Get-ChildItem -LiteralPath (Join-Path $notifyVersionDir 'mods') -Filter 'fabric-api-*.jar')
if ($notifyApi.Count -ne 1) { throw 'Expected one installed Fabric API jar.' }
Copy-Item -LiteralPath $notifyApi[0].FullName -Destination $notifyMods

# Nested Fabric API jars are needed only by javac; the game loads the installed API mod.
Add-Type -AssemblyName System.IO.Compression.FileSystem
$notifyZip = [System.IO.Compression.ZipFile]::OpenRead($notifyApi[0].FullName)
try {
    foreach ($notifyEntry in $notifyZip.Entries) {
        if ($notifyEntry.FullName -notlike 'META-INF/jars/*.jar') { continue }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($notifyEntry, (Join-Path $notifyDeps $notifyEntry.Name))
    }
} finally {
    $notifyZip.Dispose()
}
$notifyCompileClasspath = $notifyClasspath + $notifyMeteor + @(Get-ChildItem -LiteralPath $notifyDeps -Filter '*.jar' | Select-Object -ExpandProperty FullName)
& (Join-Path $JavaHome 'bin/javac.exe') -encoding UTF-8 -cp ($notifyCompileClasspath -join ';') -d $notifyClasses (Join-Path $PSScriptRoot 'ModuleNotificationsCheck.java')
if ($LASTEXITCODE -ne 0) { throw 'Could not compile notification check.' }
@{
    schemaVersion = 1; id = 'module-notifications-check'; version = '1.0.0'; environment = 'client'
    entrypoints = @{ client = @('ModuleNotificationsCheck') }
    depends = @{ 'meteor-client' = '*' }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $notifyClasses 'fabric.mod.json') -Encoding utf8
& (Join-Path $JavaHome 'bin/jar.exe') --create --file (Join-Path $notifyMods 'module-notifications-check.jar') -C $notifyClasses .
if ($LASTEXITCODE -ne 0) { throw 'Could not package notification check.' }
@('preferredGraphicsBackend:"vulkan"', 'fullscreen:false', 'maxFps:60', 'renderDistance:2',
    'simulationDistance:5', 'soundCategory_master:0.0') |
    Set-Content -LiteralPath (Join-Path $notifyRun 'options.txt') -Encoding utf8
$notifyArguments = @(
    '-Xmx2G', '--enable-native-access=ALL-UNNAMED', '-cp', ($notifyClasspath -join ';'), $notifyVersion.mainClass,
    '--username', 'NotifyCheck', '--version', $Version, '--gameDir', $notifyRun,
    '--assetsDir', (Join-Path $MinecraftHome 'assets'), '--assetIndex', $notifyVersion.assetIndex.id,
    '--uuid', '00000000000000000000000000000001', '--accessToken', '0', '--userType', 'legacy',
    '--offlineDeveloperMode', '--width', '1280', '--height', '800'
)
$notifyArgsFile = Join-Path $notifyRoot 'client.args'
$notifyArguments | ForEach-Object { '"' + $_.Replace('\', '/').Replace('"', '\"') + '"' } |
    Set-Content -LiteralPath $notifyArgsFile -Encoding utf8
$notifyProcess = Start-Process -FilePath (Join-Path $JavaHome 'bin/java.exe') -ArgumentList ('@"' + $notifyArgsFile + '"') `
    -WorkingDirectory $notifyRun -WindowStyle Hidden -RedirectStandardOutput (Join-Path $notifyRoot 'stdout.log') `
    -RedirectStandardError (Join-Path $notifyRoot 'stderr.log') -PassThru
[PSCustomObject]@{ ProcessId = $notifyProcess.Id; RunDirectory = $notifyRun; Log = (Join-Path $notifyRoot 'stdout.log') } | ConvertTo-Json -Compress
