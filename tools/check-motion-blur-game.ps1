param(
    [Parameter(Mandatory = $true)][string]$MinecraftHome,
    [Parameter(Mandatory = $true)][string]$Version,
    [Parameter(Mandatory = $true)][string]$JavaHome,
    [ValidateSet("opengl", "vulkan")][string]$Backend = "vulkan",
    [string]$SodiumJar = "",
    [switch]$SkipBenchmark
)
$ErrorActionPreference = 'Stop'
$motionProject = Split-Path $PSScriptRoot -Parent
$motionVersionDir = Join-Path $MinecraftHome "versions/$Version"
$motionVersion = Get-Content -Raw -LiteralPath (Join-Path $motionVersionDir "$Version.json") | ConvertFrom-Json
if ($motionVersion.inheritsFrom -or $motionVersion.mainClass -ne 'net.fabricmc.loader.impl.launch.knot.KnotClient') {
    throw 'Use a complete installed Fabric version manifest.'
}
$motionRoot = Join-Path $motionProject ('build/motion-blur-check/' + [guid]::NewGuid().ToString('N'))
$motionRun = Join-Path $motionRoot 'run'
$motionClasses = Join-Path $motionRoot 'classes'
$motionMods = Join-Path $motionRun 'mods'
$motionDeps = Join-Path $motionRoot 'compile-deps'
New-Item -ItemType Directory -Force -Path $motionClasses, $motionMods, $motionDeps | Out-Null
$motionClasspath = @()
foreach ($motionLibrary in $motionVersion.libraries) {
    $motionAllowed = -not $motionLibrary.rules
    foreach ($motionRule in $motionLibrary.rules) {
        $motionMatches = -not $motionRule.os -or -not $motionRule.os.name -or $motionRule.os.name -eq 'windows'
        if ($motionRule.os.arch) { $motionMatches = $motionMatches -and ('amd64' -match $motionRule.os.arch) }
        if ($motionRule.features) { $motionMatches = $false }
        if ($motionMatches) { $motionAllowed = $motionRule.action -eq 'allow' }
    }
    if (-not $motionAllowed) { continue }
    $motionPath = $motionLibrary.downloads.artifact.path
    if (-not $motionPath) {
        $motionParts = $motionLibrary.name.Split(':')
        $motionClassifier = if ($motionParts.Length -gt 3) { '-' + $motionParts[3] } else { '' }
        $motionPath = $motionParts[0].Replace('.', '/') + '/' + $motionParts[1] + '/' + $motionParts[2] + '/' +
            $motionParts[1] + '-' + $motionParts[2] + $motionClassifier + '.jar'
    }
    $motionLibraryFile = Join-Path $MinecraftHome "libraries/$motionPath"
    if (-not (Test-Path -LiteralPath $motionLibraryFile)) { throw "Missing library: $motionLibraryFile" }
    $motionClasspath += $motionLibraryFile
}
$motionClasspath += Join-Path $motionVersionDir "$Version.jar"
$motionMeteor = Join-Path $motionProject 'build/libs/xiaohansense-26.4.1.jar'
Copy-Item -LiteralPath $motionMeteor -Destination $motionMods
if ($SodiumJar) { Copy-Item -LiteralPath $SodiumJar -Destination $motionMods }
$motionApi = @(Get-ChildItem -LiteralPath (Join-Path $motionVersionDir 'mods') -Filter 'fabric-api-*.jar')
if ($motionApi.Count -ne 1) { throw 'Expected one installed Fabric API jar.' }
Copy-Item -LiteralPath $motionApi[0].FullName -Destination $motionMods

# Nested Fabric API jars are needed only by javac; the game loads the installed API mod.
Add-Type -AssemblyName System.IO.Compression.FileSystem
$motionZip = [System.IO.Compression.ZipFile]::OpenRead($motionApi[0].FullName)
try {
    foreach ($motionEntry in $motionZip.Entries) {
        if ($motionEntry.FullName -notlike 'META-INF/jars/*.jar') { continue }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($motionEntry, (Join-Path $motionDeps $motionEntry.Name))
    }
} finally {
    $motionZip.Dispose()
}
$motionArchive = [System.IO.Compression.ZipFile]::OpenRead($motionMeteor)
try {
    foreach ($motionEntry in $motionArchive.Entries) {
        if ($motionEntry.FullName -notmatch '^META-INF/jars/orbit-.*\.jar$') { continue }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($motionEntry, (Join-Path $motionDeps $motionEntry.Name))
    }
} finally { $motionArchive.Dispose() }
$motionCompileClasspath = $motionClasspath + $motionMeteor + @(Get-ChildItem -LiteralPath $motionDeps -Filter '*.jar' | Select-Object -ExpandProperty FullName)
& (Join-Path $JavaHome 'bin/javac.exe') -proc:none -encoding UTF-8 -cp ($motionCompileClasspath -join ';') -d $motionClasses `
    (Join-Path $PSScriptRoot 'MotionBlurGameCheck.java') (Join-Path $PSScriptRoot 'MotionBlurTiming.java') (Join-Path $PSScriptRoot 'MotionBlurTimingMixins.java')
if ($LASTEXITCODE -ne 0) { throw 'Could not compile motion blur check.' }
@{
    schemaVersion = 1; id = 'motion-blur-check'; version = '1.0.0'; environment = 'client'
    entrypoints = @{ client = @('MotionBlurGameCheck') }
    mixins = @('motion-check.mixins.json')
    depends = @{ 'meteor-client' = '*' }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $motionClasses 'fabric.mod.json') -Encoding utf8
@{
    required = $true; package = 'motioncheck.mixin'; compatibilityLevel = 'JAVA_25'
    client = @('FrameTimingMixin', 'EffectTimingMixin'); injectors = @{ defaultRequire = 1 }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $motionClasses 'motion-check.mixins.json') -Encoding utf8
& (Join-Path $JavaHome 'bin/jar.exe') --create --file (Join-Path $motionMods 'motion-blur-check.jar') -C $motionClasses .
if ($LASTEXITCODE -ne 0) { throw 'Could not package motion blur check.' }
@(('preferredGraphicsBackend:"' + $Backend + '"'), 'fullscreen:false', 'maxFps:60', 'renderDistance:2',
    'simulationDistance:5', 'soundCategory_master:0.0') |
    Set-Content -LiteralPath (Join-Path $motionRun 'options.txt') -Encoding utf8
$motionArguments = @(
    '-Xmx2G', '--enable-native-access=ALL-UNNAMED', "-Dmotion.check.benchmark=$(-not $SkipBenchmark)",
    '-cp', ($motionClasspath -join ';'), $motionVersion.mainClass,
    '--username', 'MotionCheck', '--version', $Version, '--gameDir', $motionRun,
    '--assetsDir', (Join-Path $MinecraftHome 'assets'), '--assetIndex', $motionVersion.assetIndex.id,
    '--uuid', '00000000000000000000000000000001', '--accessToken', '0', '--userType', 'legacy',
    '--offlineDeveloperMode', '--graphicsBackend', $Backend.ToUpperInvariant(), '--width', '1280', '--height', '800'
)
$motionArgsFile = Join-Path $motionRoot 'client.args'
$motionArguments | ForEach-Object { '"' + $_.Replace('\', '/').Replace('"', '\"') + '"' } |
    Set-Content -LiteralPath $motionArgsFile -Encoding utf8
$motionProcess = Start-Process -FilePath (Join-Path $JavaHome 'bin/java.exe') -ArgumentList ('@"' + $motionArgsFile + '"') `
    -WorkingDirectory $motionRun -WindowStyle Hidden -RedirectStandardOutput (Join-Path $motionRoot 'stdout.log') `
    -RedirectStandardError (Join-Path $motionRoot 'stderr.log') -PassThru
[PSCustomObject]@{ ProcessId = $motionProcess.Id; RunDirectory = $motionRun; Log = (Join-Path $motionRoot 'stdout.log') } | ConvertTo-Json -Compress
