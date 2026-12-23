# Prepares Mineflayer for the given Minecraft versions, by default for all of them.
param([string[]]$Versions, [switch]$RegisterCodex)

$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
$directory = Join-Path $repo 'tools/mineflayer'
$targets = Get-Content (Join-Path $repo 'tools/targets.json') -Raw | ConvertFrom-Json
$Versions = @($Versions | ForEach-Object { $_ -split '[;,]' } | Where-Object { $_ })
if (-not $Versions.Count) { $Versions = @($targets.PSObject.Properties.Name) }
foreach ($version in $Versions) { if (-not $targets.$version) { throw "Unknown Minecraft version: $version" } }

& npm.cmd ci --prefix $directory --ignore-scripts --no-audit --no-fund
if ($LASTEXITCODE -ne 0) { throw 'Installing the Mineflayer dependencies failed.' }

foreach ($version in $Versions)
{
    & node (Join-Path $directory 'prepare.mjs') $version
    if ($LASTEXITCODE -ne 0) { throw "Preparing the Mineflayer test server for $version failed." }
}

if ($RegisterCodex)
{
    $node = (Get-Command node.exe).Source
    foreach ($version in $Versions)
    {
        & codex mcp add ('mineflayer_' + $version.Replace('.', '_')) -- $node (Join-Path $directory 'bridge.mjs') $version
        if ($LASTEXITCODE -ne 0) { throw "Registering the Mineflayer server for $version failed." }
    }
}

foreach ($version in $Versions)
{
    $target = $targets.$version
    "Ready: Mineflayer for Minecraft $version / $($target.loader), port $($target.mineflayer.port). Launch: ./gradlew.bat :$($target.project):runServer -PwithMineflayer"
}
