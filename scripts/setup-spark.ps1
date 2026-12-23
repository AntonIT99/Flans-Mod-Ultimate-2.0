# Prepares spark for the given Minecraft versions, by default for all of them.
param([string[]]$Versions, [switch]$RegisterCodex)

$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
$directory = Join-Path $repo 'tools/spark'
$targets = Get-Content (Join-Path $repo 'tools/targets.json') -Raw | ConvertFrom-Json
$Versions = @($Versions | ForEach-Object { $_ -split '[;,]' } | Where-Object { $_ })
if (-not $Versions.Count) { $Versions = @($targets.PSObject.Properties.Name) }
foreach ($version in $Versions) { if (-not $targets.$version) { throw "Unknown Minecraft version: $version" } }

& npm.cmd ci --prefix $directory --ignore-scripts --no-audit --no-fund
if ($LASTEXITCODE -ne 0) { throw 'Installing the spark dependencies failed.' }

Push-Location $repo
try
{
    & ./gradlew.bat @($Versions | ForEach-Object { ":$($targets.$_.project):prepareSpark" })
    if ($LASTEXITCODE -ne 0) { throw 'Preparing the spark mod failed.' }
    foreach ($version in $Versions)
    {
        & node (Join-Path $directory 'smoke.mjs') $version
        if ($LASTEXITCODE -ne 0) { throw "The spark analysis smoke check for $version failed." }
    }
}
finally { Pop-Location }

if ($RegisterCodex)
{
    $node = (Get-Command node.exe).Source
    foreach ($version in $Versions)
    {
        & codex mcp add ('spark_' + $version.Replace('.', '_')) -- $node (Join-Path $directory 'bridge.mjs') $version
        if ($LASTEXITCODE -ne 0) { throw "Registering the spark server for $version failed." }
    }
}

foreach ($version in $Versions)
{
    $target = $targets.$version
    "Ready: spark $($target.spark.modVersion) for Minecraft $version / $($target.loader). It loads in every development run."
}
