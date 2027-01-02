# Machine-wide queues of the checks, shared by all worktrees of this PC. Every place and every ticket is a file that its
# process keeps open, so Windows frees it even when the process is killed.
function Get-CheckDirectory
{
    $directory = if ($env:FMU_CHECK_DIRECTORY) { $env:FMU_CHECK_DIRECTORY } else { Join-Path $env:USERPROFILE '.fmu\checks' }
    $null = New-Item -ItemType Directory -Force $directory
    $directory
}

# Slots and Cores per check, from settings.json in that directory or from the number of logical processors.
function Get-CheckLimits
{
    $file = Join-Path (Get-CheckDirectory) 'settings.json'
    $settings = if (Test-Path -LiteralPath $file) { Get-Content -LiteralPath $file -Raw | ConvertFrom-Json }
    $processors = [Environment]::ProcessorCount
    $slots = if ($settings.Slots) { [int]$settings.Slots } else { [Math]::Max(1, [Math]::Floor($processors / 6)) }
    $cores = if ($settings.Cores) { [int]$settings.Cores } else { [Math]::Max(2, [Math]::Ceiling($processors / $slots)) }
    [pscustomobject]@{ Slots = [int]$slots; Cores = [int]$cores }
}

function Open-CheckPlace([string]$Queue, [int]$Places)
{
    foreach ($number in 1..$Places)
    {
        try { return [IO.File]::Open((Join-Path (Get-CheckDirectory) "$Queue-$number.lock"), 'OpenOrCreate', 'ReadWrite', 'Read') }
        catch [IO.IOException] { }
    }
}

# The tickets of a queue in their order. One whose process is gone without cleaning up can be deleted, a live one cannot.
function Get-CheckTickets([string]$Queue)
{
    foreach ($ticket in @(Get-ChildItem -LiteralPath (Get-CheckDirectory) -Filter "$Queue-*.ticket" -ErrorAction SilentlyContinue | Sort-Object Name))
    {
        try { [IO.File]::Delete($ticket.FullName) } catch { $ticket }
    }
}

# What the holders of the places wrote down about themselves.
function Get-CheckHolders([string]$Queue)
{
    foreach ($file in @(Get-ChildItem -LiteralPath (Get-CheckDirectory) -Filter "$Queue-*.lock" -ErrorAction SilentlyContinue | Sort-Object Name))
    {
        try { [IO.File]::Open($file.FullName, 'Open', 'ReadWrite', 'Read').Dispose() }
        catch
        {
            try
            {
                $stream = [IO.File]::Open($file.FullName, 'Open', 'Read', 'ReadWrite')
                try { [IO.StreamReader]::new($stream).ReadToEnd() } finally { $stream.Dispose() }
            }
            catch { }
        }
    }
}

function Test-CheckPlaceFree([string]$Queue, [int]$Places)
{
    if (@(Get-CheckTickets $Queue).Count) { return $false }
    $place = Open-CheckPlace $Queue $Places
    if (-not $place) { return $false }
    $place.Dispose()
    $true
}

# Waits for a place, first come first served, and returns the open file that holds it. A landing goes first, because
# other landings wait for it.
function Enter-CheckQueue([string]$Queue, [int]$Places, [string]$Task, [int]$WaitSeconds, [int]$StatusSeconds = 30)
{
    $priority = if ($env:FMU_CHECK_PRIORITY -eq 'landing') { 0 } else { 1 }
    $ticketFile = Join-Path (Get-CheckDirectory) ('{0}-{1}-{2:D19}-{3}.ticket' -f $Queue, $priority, [DateTime]::UtcNow.Ticks, $PID)
    $ticket = [IO.FileStream]::new($ticketFile, [IO.FileMode]::CreateNew, [IO.FileAccess]::ReadWrite, [IO.FileShare]::Read, 4096, [IO.FileOptions]::DeleteOnClose)
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $nextStatus = 1
    try
    {
        while ($true)
        {
            $names = @(Get-CheckTickets $Queue | ForEach-Object { $_.Name })
            if ($names[0] -eq (Split-Path $ticketFile -Leaf))
            {
                $place = Open-CheckPlace $Queue $Places
                if ($place)
                {
                    $text = [Text.Encoding]::UTF8.GetBytes("$Task (PID $PID, since $(Get-Date -Format 'HH:mm:ss'))")
                    $place.SetLength(0)
                    $place.Write($text, 0, $text.Length)
                    $place.Flush()
                    return $place
                }
            }
            if ($clock.Elapsed.TotalSeconds -ge $WaitSeconds) { throw "Timed out after ${WaitSeconds}s waiting for a $Queue place on this PC; no tool was started." }
            if ($clock.Elapsed.TotalSeconds -ge $nextStatus)
            {
                $ahead = [Math]::Max(0, [Array]::IndexOf($names, (Split-Path $ticketFile -Leaf)))
                [Console]::Error.WriteLine("$Task waiting for a $Queue place on this PC: $([int]$clock.Elapsed.TotalSeconds)s / ${WaitSeconds}s, $ahead ahead. Running: $(@(Get-CheckHolders $Queue) -join '; ')")
                $nextStatus += $StatusSeconds
            }
            Start-Sleep -Milliseconds 300
        }
    }
    finally { $ticket.Dispose() }
}

# Time budgets: how long earlier runs of the same kind took on this PC, so that a run can say what to expect and from
# when on it is worth a look. They never stop a check: every failure here is swallowed.
function Get-DurationFile([string]$Key)
{
    $hasher = [Security.Cryptography.SHA256]::Create()
    try { $name = [BitConverter]::ToString($hasher.ComputeHash([Text.Encoding]::UTF8.GetBytes($Key.ToLowerInvariant()))).Replace('-', '').Substring(0, 16).ToLowerInvariant() }
    finally { $hasher.Dispose() }
    Join-Path (Get-CheckDirectory) "duration-$name.txt"
}

# The kind of a run: its tool and Gradle tasks, without options, test filters and files, which differ from task to task.
function Get-DurationKey([string]$Tool, [string[]]$Arguments)
{
    $tasks = @()
    $skip = $false
    foreach ($argument in @($Arguments))
    {
        if ($skip) { $skip = $false; continue }
        if ($argument -in @('--tests', '--init-script', '-InitScript', '-Files', '-x')) { $skip = $true; continue }
        if ($argument -and -not $argument.StartsWith('-')) { $tasks += $argument }
    }
    "$Tool $(@($tasks | Sort-Object -Unique) -join ' ')".Trim()
}

function Save-RunDuration([string]$Key, [double]$Seconds)
{
    try
    {
        $file = Get-DurationFile $Key
        Add-Content -LiteralPath $file -Value ('{0}|{1}|{2}' -f [int][Math]::Round($Seconds), (Get-Date -Format 'yyyy-MM-dd HH:mm'), $Key) -Encoding UTF8
        $lines = @(Get-Content -LiteralPath $file)
        if ($lines.Count -gt 100) { Set-Content -LiteralPath $file -Value ($lines | Select-Object -Last 20) -Encoding UTF8 }
    }
    catch { }
}

# Expected is the median of the last runs that passed. Limit is the time after which the run should be looked at:
# twice the median, but not before the slowest of them plus a fifth, and never less than two minutes more.
function Get-RunBudget([string]$Key)
{
    try
    {
        $file = Get-DurationFile $Key
        if (-not (Test-Path -LiteralPath $file)) { return $null }
        $seconds = @(Get-Content -LiteralPath $file | Select-Object -Last 9 | ForEach-Object { [int]($_ -split '\|')[0] } | Sort-Object)
        if (-not $seconds.Count) { return $null }
        $expected = $seconds[[int][Math]::Floor(($seconds.Count - 1) / 2)]
        $limit = [int](@(($expected * 2), ($seconds[-1] * 1.2), ($expected + 120)) | Measure-Object -Maximum).Maximum
        [pscustomobject]@{ Expected = $expected; Limit = $limit; Runs = $seconds.Count }
    }
    catch { $null }
}

function Format-Duration([double]$Seconds)
{
    if ($Seconds -lt 90) { return "$([int]$Seconds) s" }
    $minutes = [int][Math]::Round($Seconds / 60)
    if ($minutes -lt 90) { return "$minutes min" }
    "$([int][Math]::Floor($minutes / 60)) h $($minutes % 60) min"
}

function Format-RunBudget($Budget)
{
    if (-not $Budget) { return 'no earlier run of this kind to compare with' }
    "expected about $(Format-Duration $Budget.Expected) ($($Budget.Runs) earlier runs), look into it after $(Format-Duration $Budget.Limit)"
}
