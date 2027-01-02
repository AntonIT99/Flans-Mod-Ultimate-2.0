<#
.SYNOPSIS
    Says on which PC a new session should start: this one or another of %USERPROFILE%\.fmu\hosts.json.
.EXAMPLE
    powershell -NoProfile -File scripts/pick-pc.ps1
    powershell -NoProfile -File scripts/pick-pc.ps1 -Needs browser,games
    powershell -NoProfile -File scripts/pick-pc.ps1 -Json
.DESCRIPTION
    Measures the free processor threads and memory of each PC and prints one line with the choice and the figures, so that
    a session does not spend its own turns on measuring. A PC of hosts.json takes sessions only if its entry has a
    SessionFolder; SessionEnvironment names what to pick in the app, and Lacks lists what tasks cannot use there
    (default: browser, games, references). -Needs names what the task needs of that list.
#>
param(
    [string[]]$Needs = @(),
    # A PC must have this much more free threads than this one to be chosen, so that small differences do not move sessions.
    [int]$MarginThreads = 4,
    [int]$MinimumFreeGb = 12,
    [switch]$Json
)
$ErrorActionPreference = 'Stop'
$Needs = @($Needs | ForEach-Object { "$_".Split(',') } | ForEach-Object { $_.Trim().ToLowerInvariant() } | Where-Object { $_ })

# One sample of the load is noise, so the counter is read over three seconds.
$measure = @'
$ErrorActionPreference = 'SilentlyContinue'
$threads = [Environment]::ProcessorCount
$load = (Get-Counter '\Processor(_Total)\% Processor Time' -SampleInterval 1 -MaxSamples 3).CounterSamples | Measure-Object CookedValue -Average
if (-not $load.Count) { $load = Get-CimInstance Win32_Processor | Measure-Object LoadPercentage -Average }
$os = Get-CimInstance Win32_OperatingSystem
$sessions = @(Get-CimInstance Win32_Process -Filter "Name='claude.exe'" | Where-Object { $_.CommandLine -match 'stream-json|--print|remote' }).Count
'{"Threads":' + $threads + ',"Load":' + [int]$load.Average + ',"FreeGb":' + [int]($os.FreePhysicalMemory / 1MB) + ',"Java":' + @(Get-Process java, javaw).Count + ',"Sessions":' + $sessions + '}'
'@

function ConvertTo-State([string]$Name, $Lines, $Entry)
{
    $line = @($Lines | Where-Object { "$_".StartsWith('{') } | Select-Object -Last 1)
    if (-not $line.Count) { return [pscustomobject]@{ Name = $Name; Reachable = $false } }
    $state = $line[0] | ConvertFrom-Json
    [pscustomobject]@{
        Name = $Name; Reachable = $true; Threads = $state.Threads; Load = $state.Load; FreeGb = $state.FreeGb; Java = $state.Java; Sessions = $state.Sessions
        FreeThreads = [int][Math]::Round($state.Threads * (100 - $state.Load) / 100)
        Folder = $Entry.SessionFolder; Environment = $Entry.SessionEnvironment
        Lacks = @(if ($Entry -and $null -ne $Entry.Lacks) { $Entry.Lacks } elseif ($Entry) { 'browser', 'games', 'references' })
    }
}

function Format-State($State) { "$($State.Name): $($State.FreeThreads) of $($State.Threads) threads free, $($State.FreeGb) GB free" }

$here = ConvertTo-State 'this PC' (& powershell -NoProfile -Command $measure) $null
$others = @()
$hostList = Join-Path $env:USERPROFILE '.fmu\hosts.json'
if (Test-Path -LiteralPath $hostList)
{
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($measure))
    foreach ($entry in @((Get-Content -LiteralPath $hostList -Raw -Encoding UTF8 | ConvertFrom-Json).Hosts | Where-Object { $_.Ssh -and $_.SessionFolder }))
    {
        $ErrorActionPreference = 'Continue'
        $lines = @(& ssh -n -o BatchMode=yes -o ConnectTimeout=5 $entry.Ssh "powershell -NoProfile -EncodedCommand $encoded" 2>$null)
        $ErrorActionPreference = 'Stop'
        $others += ConvertTo-State $entry.Name $lines $entry
    }
}

$choice = $here
$reason = 'no other PC takes sessions'
foreach ($other in @($others | Sort-Object FreeThreads -Descending))
{
    $missing = @($Needs | Where-Object { $other.Lacks -contains $_ })
    $reason = if (-not $other.Reachable) { "$($other.Name) is not reachable" }
        elseif ($missing.Count) { "the task needs $($missing -join ', '), which $($other.Name) lacks" }
        elseif ($other.FreeGb -lt $MinimumFreeGb) { "$($other.Name) has too little free memory" }
        elseif ($other.FreeThreads -lt $here.FreeThreads + $MarginThreads) { "$($other.Name) is not clearly freer" }
        else { $null }
    if (-not $reason) { $choice = $other; $reason = "$($other.Name) is clearly freer"; break }
}

if ($Json) { [pscustomobject]@{ Choice = $choice.Name; Here = ($choice -eq $here); Folder = $choice.Folder; Environment = $choice.Environment; Reason = $reason; Measured = @($here) + $others } | ConvertTo-Json -Depth 4 -Compress; exit 0 }
$where = if ($choice -eq $here) { 'START HERE' } else { "START ON $($choice.Name), environment `"$($choice.Environment)`", folder $($choice.Folder)" }
"$where - $reason. $((@($here) + @($others | Where-Object Reachable) | ForEach-Object { Format-State $_ }) -join ' | ')"
