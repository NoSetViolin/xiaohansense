param(
    [Parameter(Mandatory = $true)][string]$MinecraftHome,
    [Parameter(Mandatory = $true)][string]$Version,
    [Parameter(Mandatory = $true)][string]$JavaHome,
    [Parameter(Mandatory = $true)][string]$WorldSource,
    [ValidateSet("vulkan", "opengl")][string]$Backend = "vulkan"
)
$ErrorActionPreference = 'Stop'
$cameraProject = Split-Path $PSScriptRoot -Parent
$cameraVersionDir = Join-Path $MinecraftHome "versions/$Version"
$cameraVersion = Get-Content -Raw -LiteralPath (Join-Path $cameraVersionDir "$Version.json") | ConvertFrom-Json
if ($cameraVersion.inheritsFrom) { throw 'Use a complete installed version manifest, without inheritsFrom.' }
if ($cameraVersion.mainClass -ne 'net.fabricmc.loader.impl.launch.knot.KnotClient') { throw 'A Fabric version is required.' }
$cameraRun = Join-Path $cameraProject ('build/camera-mode-startup/' + [guid]::NewGuid().ToString('N'))
$cameraClasses = Join-Path $cameraRun 'fixture'
$cameraMods = Join-Path $cameraRun 'mods'
New-Item -ItemType Directory -Path $cameraClasses, $cameraMods -Force | Out-Null

# Resolve only the installed version's Windows libraries; no account/launcher credentials.
$cameraClasspath = @()
foreach ($cameraLibrary in $cameraVersion.libraries) {
    $cameraAllowed = -not $cameraLibrary.rules
    foreach ($cameraRule in $cameraLibrary.rules) {
        $cameraMatches = (-not $cameraRule.os -or -not $cameraRule.os.name -or $cameraRule.os.name -eq 'windows')
        if ($cameraRule.os.arch) { $cameraMatches = $cameraMatches -and ('amd64' -match $cameraRule.os.arch) }
        if ($cameraRule.features) { $cameraMatches = $false }
        if ($cameraMatches) { $cameraAllowed = $cameraRule.action -eq 'allow' }
    }
    if (-not $cameraAllowed) { continue }
    $cameraLibraryPath = $cameraLibrary.downloads.artifact.path
    if (-not $cameraLibraryPath) {
        $cameraParts = $cameraLibrary.name.Split(':')
        $cameraClassifier = if ($cameraParts.Length -gt 3) { '-' + $cameraParts[3] } else { '' }
        $cameraLibraryPath = $cameraParts[0].Replace('.', '/') + '/' + $cameraParts[1] + '/' + $cameraParts[2] + '/' +
            $cameraParts[1] + '-' + $cameraParts[2] + $cameraClassifier + '.jar'
    }
    $cameraLibraryFile = Join-Path $MinecraftHome "libraries/$cameraLibraryPath"
    if (-not (Test-Path -LiteralPath $cameraLibraryFile)) { throw "Missing installed library: $cameraLibraryFile" }
    $cameraClasspath += $cameraLibraryFile
}
$cameraGameJar = Join-Path $cameraVersionDir "$Version.jar"
if (-not (Test-Path -LiteralPath $cameraGameJar)) { throw "Missing game jar: $cameraGameJar" }
$cameraClasspath += $cameraGameJar
$cameraModJar = Join-Path $cameraProject 'build/libs/xiaohansense-26.4.1.jar'
Copy-Item -LiteralPath $cameraModJar -Destination $cameraMods
$cameraFabricApi = @(Get-ChildItem -LiteralPath (Join-Path $cameraVersionDir 'mods') -Filter 'fabric-api-*.jar')
if ($cameraFabricApi.Count -ne 1) { throw 'Expected one installed Fabric API jar.' }
Copy-Item -LiteralPath $cameraFabricApi[0].FullName -Destination $cameraMods

# Orbit is nested in the mod, so expose it only to javac for the test fixture.
$cameraFixtureLibraries = Join-Path $cameraRun 'fixture-libraries'
New-Item -ItemType Directory -Path $cameraFixtureLibraries -Force | Out-Null
$cameraArchive = [System.IO.Compression.ZipFile]::OpenRead($cameraModJar)
try {
    foreach ($cameraEntry in $cameraArchive.Entries) {
        if ($cameraEntry.FullName -match '^META-INF/jars/orbit-.*\.jar$') {
            $cameraOrbit = Join-Path $cameraFixtureLibraries $cameraEntry.Name
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($cameraEntry, $cameraOrbit)
        }
    }
} finally { $cameraArchive.Dispose() }
& (Join-Path $JavaHome 'bin/javac.exe') -proc:none -encoding UTF-8 -cp (($cameraClasspath + $cameraModJar + $cameraOrbit) -join ';') -d $cameraClasses `
    (Join-Path $PSScriptRoot 'ThirdPersonPlusGameCheck.java')
if ($LASTEXITCODE -ne 0) { throw 'Could not compile startup fixture.' }
@{
    schemaVersion = 1; id = 'camera-mode-startup-check'; version = '1.0.0'; environment = 'client'
    entrypoints = @{ client = @('ThirdPersonPlusGameCheck') }
    depends = @{ 'meteor-client' = '*'; fabricloader = '*' }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $cameraClasses 'fabric.mod.json') -Encoding utf8
& (Join-Path $JavaHome 'bin/jar.exe') --create --file (Join-Path $cameraMods 'camera-mode-startup-check.jar') -C $cameraClasses .
if ($LASTEXITCODE -ne 0) { throw 'Could not package startup fixture.' }

@(('preferredGraphicsBackend:"' + $Backend + '"'), 'fullscreen:false', 'pauseOnLostFocus:false', 'maxFps:30', 'renderDistance:12',
    'simulationDistance:5', 'soundCategory_master:0.0') |
    Set-Content -LiteralPath (Join-Path $cameraRun 'options.txt') -Encoding utf8
$cameraArguments = @(
    '-Xmx3G', '--enable-native-access=ALL-UNNAMED',
    '-cp', ($cameraClasspath -join ';'), $cameraVersion.mainClass,
    '--username', 'CameraCheck', '--version', $Version,
    '--gameDir', $cameraRun, '--assetsDir', (Join-Path $MinecraftHome 'assets'),
    '--assetIndex', $cameraVersion.assetIndex.id, '--uuid', '00000000000000000000000000000001',
    '--offlineDeveloperMode', '--graphicsBackend', $Backend.ToUpperInvariant(), '--accessToken', '0', '--userType', 'legacy', '--width', '854', '--height', '480'
)
if ($WorldSource) {
    $cameraWorld = Join-Path $cameraRun 'saves/camera-mode-fixture'
    New-Item -ItemType Directory -Path $cameraWorld -Force | Out-Null
    Get-ChildItem -LiteralPath (Resolve-Path -LiteralPath $WorldSource).Path -Force |
        Where-Object Name -ne 'session.lock' | Copy-Item -Destination $cameraWorld -Recurse
    $cameraArguments += @('--quickPlaySingleplayer', 'camera-mode-fixture')
}
$cameraArgumentFile = Join-Path $cameraRun 'launch.args'
$cameraArguments | ForEach-Object { '"' + $_.Replace('\', '/').Replace('"', '\"') + '"' } |
    Set-Content -LiteralPath $cameraArgumentFile -Encoding utf8
$cameraProcess = Start-Process -FilePath (Join-Path $JavaHome 'bin/java.exe') `
    -ArgumentList ('@"' + $cameraArgumentFile + '"') -WorkingDirectory $cameraRun -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $cameraRun 'stdout.log') `
    -RedirectStandardError (Join-Path $cameraRun 'stderr.log') -PassThru
[PSCustomObject]@{ ProcessId = $cameraProcess.Id; RunDirectory = $cameraRun } | ConvertTo-Json -Compress
