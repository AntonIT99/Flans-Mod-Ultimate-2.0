<#
.SYNOPSIS
    Starts a development client that loads one content pack module and the modules it requires.
.DESCRIPTION
    Asks for whatever is not given. The modules are those with an fmu-module.gradle below src/.
.EXAMPLE
    powershell -NoProfile -File scripts/start-pack-client.ps1 -Version 1.20.1 -Module wolffgermanypack
#>
param(
    [ValidateSet('1.20.1', '1.21.1')][string]$Version,
    [string]$Module,
    # Prints the Gradle task instead of starting it.
    [switch]$Plan
)

$ErrorActionPreference = 'Stop'
$checkoutRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

function Select-Entry([string]$Title, [string[]]$Labels)
{
    Write-Host "`n$Title"
    for ($i = 0; $i -lt $Labels.Count; $i++) { Write-Host ('{0,3}  {1}' -f ($i + 1), $Labels[$i]) }
    while ($true)
    {
        $number = 0
        if ([int]::TryParse((Read-Host 'Number'), [ref]$number) -and $number -ge 1 -and $number -le $Labels.Count) { return $number - 1 }
        Write-Host "Enter a number from 1 to $($Labels.Count)."
    }
}

$sourceRoot = Join-Path $checkoutRoot 'src'
$modules = @(Get-ChildItem -Path "$sourceRoot/*/fmu-module.gradle", "$sourceRoot/*/*/fmu-module.gradle" | ForEach-Object {
    $text = Get-Content -LiteralPath $_.FullName -Raw
    # A file without a source set only includes the modules below it.
    if ($text -match "sourceSet:\s*'([^']+)'")
    {
        $name = $Matches[1]
        $title = if ($text -match 'displayName:\s*"([^"]+)"') { $Matches[1] -replace "^Flan's Mod Ultimate:? ", '' } else { $name }
        [pscustomobject]@{ Name = $name; Title = $title }
    }
} | Sort-Object Title)

if (-not $Version)
{
    $versions = @('1.20.1', '1.21.1')
    $Version = $versions[(Select-Entry 'Minecraft version' $versions)]
}
if (-not $Module) { $Module = $modules[(Select-Entry 'Content pack' @($modules.Title))].Name }
$selected = $modules | Where-Object { $_.Name -eq $Module }
if (-not $selected) { throw "Unknown module '$Module'. Available: $($modules.Name -join ', ')" }

$project = if ($Version -eq '1.20.1') { 'forge-1.20.1' } else { 'neoforge-1.21.1' }
$task = ":${project}:runClientOnly$($selected.Name.Substring(0, 1).ToUpperInvariant())$($selected.Name.Substring(1))"
if ($Plan) { return $task }
Write-Host "`nStarting Minecraft $Version with $($selected.Title). The first start can take several minutes."
& (Join-Path $checkoutRoot 'gradlew.bat') -p $checkoutRoot $task
exit $LASTEXITCODE
