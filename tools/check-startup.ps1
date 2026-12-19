param(
    [Parameter(Mandatory = $true)][string]$MinecraftHome,
    [Parameter(Mandatory = $true)][string]$Version,
    [Parameter(Mandatory = $true)][string]$JavaHome,
    [ValidateSet('vulkan', 'opengl')][string]$Backend = 'vulkan'
)
$ErrorActionPreference = 'Stop'
$startupProject = Split-Path $PSScriptRoot -Parent
$startupVersionDir = Join-Path $MinecraftHome "versions/$Version"
$startupManifest = Get-Content -Raw -LiteralPath (Join-Path $startupVersionDir "$Version.json") | ConvertFrom-Json
if ($startupManifest.inheritsFrom -or $startupManifest.mainClass -ne 'net.fabricmc.loader.impl.launch.knot.KnotClient') {
    throw 'Use a complete installed Fabric version manifest.'
}
$startupRun = Join-Path $startupProject ('build/startup-check/' + [guid]::NewGuid().ToString('N'))
$startupClasses = Join-Path $startupRun 'fixture'
$startupMods = Join-Path $startupRun 'mods'
New-Item -ItemType Directory -Path $startupClasses, $startupMods -Force | Out-Null
$startupClasspath = @()
foreach ($startupLibrary in $startupManifest.libraries) {
    $startupAllowed = -not $startupLibrary.rules
    foreach ($startupRule in $startupLibrary.rules) {
        $startupMatches = -not $startupRule.os -or -not $startupRule.os.name -or $startupRule.os.name -eq 'windows'
        if ($startupRule.os.arch) { $startupMatches = $startupMatches -and ('amd64' -match $startupRule.os.arch) }
        if ($startupRule.features) { $startupMatches = $false }
        if ($startupMatches) { $startupAllowed = $startupRule.action -eq 'allow' }
    }
    if (-not $startupAllowed) { continue }
    $startupLibraryPath = $startupLibrary.downloads.artifact.path
    if (-not $startupLibraryPath) {
        $startupParts = $startupLibrary.name.Split(':')
        $startupClassifier = if ($startupParts.Length -gt 3) { '-' + $startupParts[3] } else { '' }
        $startupLibraryPath = $startupParts[0].Replace('.', '/') + '/' + $startupParts[1] + '/' +
            $startupParts[2] + '/' + $startupParts[1] + '-' + $startupParts[2] + $startupClassifier + '.jar'
    }
    $startupLibraryFile = Join-Path $MinecraftHome "libraries/$startupLibraryPath"
    if (-not (Test-Path -LiteralPath $startupLibraryFile)) { throw "Missing installed library: $startupLibraryFile" }
    $startupClasspath += $startupLibraryFile
}
$startupClasspath += Join-Path $startupVersionDir "$Version.jar"
$startupMeteor = Join-Path $startupProject 'build/libs/xiaohansense-26.4.1.jar'
Copy-Item -LiteralPath $startupMeteor -Destination $startupMods
$startupApi = @(Get-ChildItem -LiteralPath (Join-Path $startupVersionDir 'mods') -Filter 'fabric-api-*.jar')
if ($startupApi.Count -ne 1) { throw 'Expected one installed Fabric API jar.' }
Copy-Item -LiteralPath $startupApi[0].FullName -Destination $startupMods
& (Join-Path $JavaHome 'bin/javac.exe') -proc:none -cp (($startupClasspath + $startupMeteor) -join ';') `
    -d $startupClasses (Join-Path $PSScriptRoot 'StartupGameCheck.java') (Join-Path $PSScriptRoot 'StartupCheckMixins.java')
if ($LASTEXITCODE -ne 0) { throw 'Could not compile startup fixture.' }
@{
    schemaVersion = 1; id = 'xiaohan-startup-check'; version = '1.0.0'; environment = 'client'
    mixins = @('startup-check.mixins.json')
    depends = @{ 'meteor-client' = '*'; fabricloader = '*' }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $startupClasses 'fabric.mod.json') -Encoding utf8
@{
    required = $true; package = 'startupcheck.mixin'; compatibilityLevel = 'JAVA_25'
    client = @('StartupOverlayCheckMixin', 'StartupFrameCheckMixin', 'StartupDrawCheckMixin'); injectors = @{ defaultRequire = 1 }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $startupClasses 'startup-check.mixins.json') -Encoding utf8
& (Join-Path $JavaHome 'bin/jar.exe') --create --file (Join-Path $startupMods 'startup-check.jar') -C $startupClasses .
if ($LASTEXITCODE -ne 0) { throw 'Could not package startup fixture.' }
@("preferredGraphicsBackend:`"$Backend`"", 'fullscreen:false', 'pauseOnLostFocus:false',
    'maxFps:60', 'soundCategory_master:0.0', 'onboardAccessibility:false') |
    Set-Content -LiteralPath (Join-Path $startupRun 'options.txt') -Encoding utf8
$startupArguments = @(
    '-Xmx2G', '--enable-native-access=ALL-UNNAMED',
    '-cp', ($startupClasspath -join ';'), $startupManifest.mainClass,
    '--username', 'StartupCheck', '--version', $Version, '--gameDir', $startupRun,
    '--assetsDir', (Join-Path $MinecraftHome 'assets'), '--assetIndex', $startupManifest.assetIndex.id,
    '--uuid', '00000000000000000000000000000002', '--accessToken', '0', '--userType', 'legacy',
    '--width', '1200', '--height', '800'
)
$startupArgumentFile = Join-Path $startupRun 'launch.args'
$startupArguments | ForEach-Object { '"' + $_.Replace('\', '/').Replace('"', '\"') + '"' } |
    Set-Content -LiteralPath $startupArgumentFile -Encoding utf8
$startupProcess = Start-Process -FilePath (Join-Path $JavaHome 'bin/java.exe') `
    -ArgumentList ('@"' + $startupArgumentFile + '"') -WorkingDirectory $startupRun -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $startupRun 'stdout.log') `
    -RedirectStandardError (Join-Path $startupRun 'stderr.log') -PassThru
[PSCustomObject]@{ ProcessId = $startupProcess.Id; RunDirectory = $startupRun } | ConvertTo-Json -Compress
