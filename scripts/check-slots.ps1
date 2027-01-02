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
