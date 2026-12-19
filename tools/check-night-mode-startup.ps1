param(
    [Parameter(Mandatory = $true)][string]$MinecraftHome,
    [Parameter(Mandatory = $true)][string]$Version,
    [Parameter(Mandatory = $true)][string]$JavaHome,
    [string]$WorldSource,
    [switch]$AuroraCheck,
    [switch]$Benchmark
)
$ErrorActionPreference = 'Stop'
$nightProject = Split-Path $PSScriptRoot -Parent
$nightVersionDir = Join-Path $MinecraftHome "versions/$Version"
$nightVersion = Get-Content -Raw -LiteralPath (Join-Path $nightVersionDir "$Version.json") | ConvertFrom-Json
if ($nightVersion.inheritsFrom) { throw 'Use a complete installed version manifest, without inheritsFrom.' }
if ($nightVersion.mainClass -ne 'net.fabricmc.loader.impl.launch.knot.KnotClient') { throw 'A Fabric version is required.' }
$nightRun = Join-Path $nightProject ('build/night-mode-startup/' + [guid]::NewGuid().ToString('N'))
$nightClasses = Join-Path $nightRun 'fixture'
$nightMods = Join-Path $nightRun 'mods'
New-Item -ItemType Directory -Path $nightClasses, $nightMods -Force | Out-Null

# Resolve only the installed version's Windows libraries; no account/launcher credentials.
$nightClasspath = @()
foreach ($nightLibrary in $nightVersion.libraries) {
    $nightAllowed = -not $nightLibrary.rules
    foreach ($nightRule in $nightLibrary.rules) {
        $nightMatches = (-not $nightRule.os -or -not $nightRule.os.name -or $nightRule.os.name -eq 'windows')
        if ($nightRule.os.arch) { $nightMatches = $nightMatches -and ('amd64' -match $nightRule.os.arch) }
        if ($nightRule.features) { $nightMatches = $false }
        if ($nightMatches) { $nightAllowed = $nightRule.action -eq 'allow' }
    }
    if (-not $nightAllowed) { continue }
    $nightLibraryPath = $nightLibrary.downloads.artifact.path
    if (-not $nightLibraryPath) {
        $nightParts = $nightLibrary.name.Split(':')
        $nightClassifier = if ($nightParts.Length -gt 3) { '-' + $nightParts[3] } else { '' }
        $nightLibraryPath = $nightParts[0].Replace('.', '/') + '/' + $nightParts[1] + '/' + $nightParts[2] + '/' +
            $nightParts[1] + '-' + $nightParts[2] + $nightClassifier + '.jar'
    }
    $nightLibraryFile = Join-Path $MinecraftHome "libraries/$nightLibraryPath"
    if (-not (Test-Path -LiteralPath $nightLibraryFile)) { throw "Missing installed library: $nightLibraryFile" }
    $nightClasspath += $nightLibraryFile
}
$nightGameJar = Join-Path $nightVersionDir "$Version.jar"
if (-not (Test-Path -LiteralPath $nightGameJar)) { throw "Missing game jar: $nightGameJar" }
$nightClasspath += $nightGameJar
$nightMeteorJar = Join-Path $nightProject 'build/libs/xiaohansense-26.4.1.jar'
Copy-Item -LiteralPath $nightMeteorJar -Destination $nightMods
$nightFabricApi = @(Get-ChildItem -LiteralPath (Join-Path $nightVersionDir 'mods') -Filter 'fabric-api-*.jar')
if ($nightFabricApi.Count -ne 1) { throw 'Expected one installed Fabric API jar.' }
Copy-Item -LiteralPath $nightFabricApi[0].FullName -Destination $nightMods

# Orbit is nested in the mod, so expose it only to javac for the test fixture.
$nightFixtureLibraries = Join-Path $nightRun 'fixture-libraries'
New-Item -ItemType Directory -Path $nightFixtureLibraries -Force | Out-Null
$nightArchive = [System.IO.Compression.ZipFile]::OpenRead($nightMeteorJar)
try {
    foreach ($nightEntry in $nightArchive.Entries) {
        if ($nightEntry.FullName -match '^META-INF/jars/orbit-.*\.jar$') {
            $nightOrbit = Join-Path $nightFixtureLibraries $nightEntry.Name
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($nightEntry, $nightOrbit)
        }
    }
} finally { $nightArchive.Dispose() }
& (Join-Path $JavaHome 'bin/javac.exe') -cp (($nightClasspath + $nightMeteorJar + $nightOrbit) -join ';') -d $nightClasses `
    (Join-Path $PSScriptRoot 'NightModeStartupCheck.java') (Join-Path $PSScriptRoot 'NightModeWorldCheck.java') `
    (Join-Path $PSScriptRoot 'NightAuroraWorldCheck.java') (Join-Path $PSScriptRoot 'NightAuroraTiming.java') `
    (Join-Path $PSScriptRoot 'NightAuroraTimingMixins.java') (Join-Path $PSScriptRoot 'NightAuroraCamera.java')
if ($LASTEXITCODE -ne 0) { throw 'Could not compile startup fixture.' }
@{
    schemaVersion = 1; id = 'night-mode-startup-check'; version = '1.0.0'; environment = 'client'
    entrypoints = @{ client = @('NightModeStartupCheck') }
    mixins = @('night-timing.mixins.json')
    depends = @{ 'meteor-client' = '*'; fabricloader = '*' }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $nightClasses 'fabric.mod.json') -Encoding utf8
@{
    required = $true; package = 'nightcheck.mixin'; compatibilityLevel = 'JAVA_25'
    client = @('FrameTimingMixin', 'CameraLockMixin'); injectors = @{ defaultRequire = 1 }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $nightClasses 'night-timing.mixins.json') -Encoding utf8
& (Join-Path $JavaHome 'bin/jar.exe') --create --file (Join-Path $nightMods 'night-mode-startup-check.jar') -C $nightClasses .
if ($LASTEXITCODE -ne 0) { throw 'Could not package startup fixture.' }

@('preferredGraphicsBackend:"vulkan"', 'fullscreen:false', 'pauseOnLostFocus:false', $(if ($Benchmark) { 'maxFps:120' } else { 'maxFps:30' }), 'renderDistance:12',
    'simulationDistance:5', 'soundCategory_master:0.0') |
    Set-Content -LiteralPath (Join-Path $nightRun 'options.txt') -Encoding utf8
$nightArguments = @(
    '-Xmx3G', '--enable-native-access=ALL-UNNAMED', "-Dnightmode.worldCheck=$([bool]$WorldSource)",
    "-Dnightmode.auroraCheck=$([bool]$AuroraCheck)",
    "-Dnightmode.benchmark=$([bool]$Benchmark)",
    '-cp', ($nightClasspath -join ';'), $nightVersion.mainClass,
    '--username', 'NightModeCheck', '--version', $Version,
    '--gameDir', $nightRun, '--assetsDir', (Join-Path $MinecraftHome 'assets'),
    '--assetIndex', $nightVersion.assetIndex.id, '--uuid', '00000000000000000000000000000001',
    '--accessToken', '0', '--userType', 'legacy', '--width', '854', '--height', '480'
)
if ($WorldSource) {
    $nightWorld = Join-Path $nightRun 'saves/night-mode-fixture'
    New-Item -ItemType Directory -Path $nightWorld -Force | Out-Null
    Get-ChildItem -LiteralPath (Resolve-Path -LiteralPath $WorldSource).Path -Force |
        Where-Object Name -ne 'session.lock' | Copy-Item -Destination $nightWorld -Recurse
    $nightArguments += @('--quickPlaySingleplayer', 'night-mode-fixture')
}
$nightArgumentFile = Join-Path $nightRun 'launch.args'
$nightArguments | ForEach-Object { '"' + $_.Replace('\', '/').Replace('"', '\"') + '"' } |
    Set-Content -LiteralPath $nightArgumentFile -Encoding utf8
$nightProcess = Start-Process -FilePath (Join-Path $JavaHome 'bin/java.exe') `
    -ArgumentList ('@"' + $nightArgumentFile + '"') -WorkingDirectory $nightRun -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $nightRun 'stdout.log') `
    -RedirectStandardError (Join-Path $nightRun 'stderr.log') -PassThru
[PSCustomObject]@{ ProcessId = $nightProcess.Id; RunDirectory = $nightRun } | ConvertTo-Json -Compress
