param(
    [Parameter(Mandatory = $true)][string]$MinecraftHome,
    [Parameter(Mandatory = $true)][string]$Version,
    [Parameter(Mandatory = $true)][string]$JavaHome,
    [ValidateSet('ColorPickerCheck', 'ProfileMenuCheck', 'ProfileManagerCheck', 'MenuFadeCheck', 'RegistryDropdownCheck')][string]$Fixture = 'ColorPickerCheck',
    [ValidateSet('vulkan', 'opengl')][string]$Backend = 'vulkan',
    [string]$WorldSource,
    [string]$Language = 'en_us'
)
$ErrorActionPreference = 'Stop'
$pickerProject = Split-Path $PSScriptRoot -Parent
$pickerVersionDir = Join-Path $MinecraftHome "versions/$Version"
$pickerVersion = Get-Content -Raw -LiteralPath (Join-Path $pickerVersionDir "$Version.json") | ConvertFrom-Json
if ($pickerVersion.inheritsFrom -or $pickerVersion.mainClass -ne 'net.fabricmc.loader.impl.launch.knot.KnotClient') {
    throw 'Use a complete installed Fabric version manifest.'
}
switch ($Fixture) {
    'ProfileMenuCheck' { $checkId = 'profile-menu-check'; $checkUser = 'ProfileCheck' }
    'ProfileManagerCheck' { $checkId = 'profile-manager-check'; $checkUser = 'ProfileTest' }
    'RegistryDropdownCheck' { $checkId = 'registry-dropdown-check'; $checkUser = 'SelectorTest' }
    'MenuFadeCheck' { $checkId = 'menu-fade-check'; $checkUser = 'FadeCheck' }
    default { $checkId = 'color-picker-check'; $checkUser = 'PickerCheck' }
}
if ($WorldSource -and ($Fixture -notin @('ProfileMenuCheck', 'ProfileManagerCheck', 'RegistryDropdownCheck') -or !(Test-Path -LiteralPath (Join-Path $WorldSource 'level.dat')))) {
    throw 'WorldSource requires a supported UI fixture and a test world containing level.dat.'
}
$pickerRoot = Join-Path $pickerProject ("build/$checkId/" + [guid]::NewGuid().ToString('N'))
$pickerRun = Join-Path $pickerRoot 'run'
$pickerClasses = Join-Path $pickerRoot 'classes'
$pickerMods = Join-Path $pickerRun 'mods'
$pickerDeps = Join-Path $pickerRoot 'compile-deps'
New-Item -ItemType Directory -Force -Path $pickerClasses, $pickerMods, $pickerDeps | Out-Null
$pickerClasspath = @()
foreach ($pickerLibrary in $pickerVersion.libraries) {
    $pickerAllowed = -not $pickerLibrary.rules
    foreach ($pickerRule in $pickerLibrary.rules) {
        $pickerMatches = -not $pickerRule.os -or -not $pickerRule.os.name -or $pickerRule.os.name -eq 'windows'
        if ($pickerRule.os.arch) { $pickerMatches = $pickerMatches -and ('amd64' -match $pickerRule.os.arch) }
        if ($pickerRule.features) { $pickerMatches = $false }
        if ($pickerMatches) { $pickerAllowed = $pickerRule.action -eq 'allow' }
    }
    if (-not $pickerAllowed) { continue }
    $pickerPath = $pickerLibrary.downloads.artifact.path
    if (-not $pickerPath) {
        $pickerParts = $pickerLibrary.name.Split(':')
        $pickerClassifier = if ($pickerParts.Length -gt 3) { '-' + $pickerParts[3] } else { '' }
        $pickerPath = $pickerParts[0].Replace('.', '/') + '/' + $pickerParts[1] + '/' + $pickerParts[2] + '/' +
            $pickerParts[1] + '-' + $pickerParts[2] + $pickerClassifier + '.jar'
    }
    $pickerLibraryFile = Join-Path $MinecraftHome "libraries/$pickerPath"
    if (-not (Test-Path -LiteralPath $pickerLibraryFile)) { throw "Missing library: $pickerLibraryFile" }
    $pickerClasspath += $pickerLibraryFile
}
$pickerClasspath += Join-Path $pickerVersionDir "$Version.jar"
$pickerMeteor = Join-Path $pickerProject 'build/libs/xiaohansense-26.4.1.jar'
Copy-Item -LiteralPath $pickerMeteor -Destination $pickerMods
$pickerApi = @(Get-ChildItem -LiteralPath (Join-Path $pickerVersionDir 'mods') -Filter 'fabric-api-*.jar')
if ($pickerApi.Count -ne 1) { throw 'Expected one installed Fabric API jar.' }
Copy-Item -LiteralPath $pickerApi[0].FullName -Destination $pickerMods

# Nested Fabric API jars are needed only by javac; the game loads the installed API mod.
Add-Type -AssemblyName System.IO.Compression.FileSystem
$pickerZip = [System.IO.Compression.ZipFile]::OpenRead($pickerApi[0].FullName)
try {
    foreach ($pickerEntry in $pickerZip.Entries) {
        if ($pickerEntry.FullName -notlike 'META-INF/jars/*.jar') { continue }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($pickerEntry, (Join-Path $pickerDeps $pickerEntry.Name))
    }
} finally {
    $pickerZip.Dispose()
}
$pickerCompileClasspath = $pickerClasspath + $pickerMeteor + @(Get-ChildItem -LiteralPath $pickerDeps -Filter '*.jar' | Select-Object -ExpandProperty FullName)
& (Join-Path $JavaHome 'bin/javac.exe') -encoding UTF-8 -cp ($pickerCompileClasspath -join ';') -d $pickerClasses (Join-Path $PSScriptRoot "$Fixture.java")
if ($LASTEXITCODE -ne 0) { throw "Could not compile $Fixture." }
@{
    schemaVersion = 1; id = $checkId; version = '1.0.0'; environment = 'client'
    entrypoints = @{ client = @($Fixture) }
    depends = @{ 'meteor-client' = '*' }
} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $pickerClasses 'fabric.mod.json') -Encoding utf8
& (Join-Path $JavaHome 'bin/jar.exe') --create --file (Join-Path $pickerMods "$checkId.jar") -C $pickerClasses .
if ($LASTEXITCODE -ne 0) { throw "Could not package $Fixture." }
@(('preferredGraphicsBackend:"' + $Backend + '"'), 'fullscreen:false', ('lang:' + $Language), 'maxFps:60', 'renderDistance:2',
    'simulationDistance:5', 'soundCategory_master:0.0') |
    Set-Content -LiteralPath (Join-Path $pickerRun 'options.txt') -Encoding utf8
$pickerArguments = @(
    '-Xmx2G', '--enable-native-access=ALL-UNNAMED', '-cp', ($pickerClasspath -join ';'), $pickerVersion.mainClass,
    '--username', $checkUser, '--version', $Version, '--gameDir', $pickerRun,
    '--assetsDir', (Join-Path $MinecraftHome 'assets'), '--assetIndex', $pickerVersion.assetIndex.id,
    '--uuid', '00000000000000000000000000000001', '--accessToken', '0', '--userType', 'legacy',
    '--offlineDeveloperMode', '--graphicsBackend', $Backend.ToUpperInvariant(), '--width', '1280', '--height', '800'
)
if ($WorldSource) {
    $testWorld = Join-Path $pickerRun 'saves/profile-menu'
    New-Item -ItemType Directory -Path $testWorld -Force | Out-Null
    Get-ChildItem -LiteralPath $WorldSource -Force | Where-Object Name -ne 'session.lock' |
        Copy-Item -Destination $testWorld -Recurse
    $pickerArguments += @('--quickPlaySingleplayer', 'profile-menu')
}
$pickerArgsFile = Join-Path $pickerRoot 'client.args'
$pickerArguments | ForEach-Object { '"' + $_.Replace('\', '/').Replace('"', '\"') + '"' } |
    Set-Content -LiteralPath $pickerArgsFile -Encoding utf8
$pickerProcess = Start-Process -FilePath (Join-Path $JavaHome 'bin/java.exe') -ArgumentList ('@"' + $pickerArgsFile + '"') `
    -WorkingDirectory $pickerRun -WindowStyle Hidden -RedirectStandardOutput (Join-Path $pickerRoot 'stdout.log') `
    -RedirectStandardError (Join-Path $pickerRoot 'stderr.log') -PassThru
[PSCustomObject]@{ ProcessId = $pickerProcess.Id; RunDirectory = $pickerRun; Log = (Join-Path $pickerRoot 'stdout.log') } | ConvertTo-Json -Compress
