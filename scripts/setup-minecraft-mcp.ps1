# Prepares Minecraft MCP for the given Minecraft versions, by default for all of them.
param([string[]]$Versions, [switch]$RegisterCodex)

$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
$directory = Join-Path $repo 'tools/minecraft-mcp'
$targets = Get-Content (Join-Path $repo 'tools/targets.json') -Raw | ConvertFrom-Json
$Versions = @($Versions | ForEach-Object { $_ -split '[;,]' } | Where-Object { $_ })
if (-not $Versions.Count) { $Versions = @($targets.PSObject.Properties.Name) }
foreach ($version in $Versions) { if (-not $targets.$version) { throw "Unknown Minecraft version: $version" } }

& npm.cmd ci --prefix $directory --ignore-scripts --no-audit --no-fund
if ($LASTEXITCODE -ne 0) { throw 'Installing the Minecraft MCP dependencies failed.' }

Push-Location $repo
try
{
    & ./gradlew.bat @($Versions | ForEach-Object { ":$($targets.$_.project):prepareMinecraftMcp" }) -PwithoutMinecraftMcp
    if ($LASTEXITCODE -ne 0) { throw 'Preparing the Minecraft MCP mod failed.' }
}
finally { Pop-Location }

if ($RegisterCodex)
{
    $node = (Get-Command node.exe).Source
    foreach ($version in $Versions)
    {
        & codex mcp add ('minecraft_' + $version.Replace('.', '_')) -- $node (Join-Path $directory 'bridge.mjs') $version
        if ($LASTEXITCODE -ne 0) { throw "Registering the Minecraft MCP server for $version failed." }
    }
}

foreach ($version in $Versions)
{
    $target = $targets.$version
    "Ready: Minecraft $version / $($target.loader), port $($target.minecraftMcp.port). Launch: ./gradlew.bat :$($target.project):runClientMcp"
}
'Refresh the Gradle project to update IDE launches. Both clients use the normal run directory of their version.'
