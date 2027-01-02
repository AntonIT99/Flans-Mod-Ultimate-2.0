<#
.SYNOPSIS
    Runs a Gradle task, usually a game client or test server, on another PC in the LAN, so that this one stays free.
.EXAMPLE
    powershell -NoProfile -File scripts/run-on.ps1 -Status
    powershell -NoProfile -File scripts/run-on.ps1 auto :forge-1.20.1:runClientBridge
    powershell -NoProfile -File scripts/run-on.ps1 panther -Stop <job id>
    powershell -NoProfile -File scripts/run-on.ps1 panther -Log <job id>
    powershell -NoProfile -File scripts/run-on.ps1 panther -Fetch <job id> run/bridge/logs/latest.log [more paths]
.DESCRIPTION
    auto takes the first PC of the host list that is reachable, not in use and has a free slot, and this PC otherwise.
    local is always this PC, but needs a -Reason while another one is usable. The command lasts as long as the task;
    if it ends early, the game is stopped too.

    The job gets the working tree as it is, uncommitted changes and nested pack repositories included. It travels over
    SSH as git bundles into a slot, a worktree next to the clone on that PC. Slots are reused and keep their builds.
    The ports of the test tools are forwarded, so the MCP servers and HTTP calls of this PC reach the game as if it ran
    here. See docs/second-pc.md for the host list and the setup of a PC.
#>
param(
    # auto, local or the Name of a PC in the host list.
    [Parameter(Position = 0)][string]$Target,
    [switch]$Status,
    [switch]$Stop,
    [switch]$Log,
    # Copies files or folders of the job's slot to build/run-on/<job id>, several at the same time.
    [switch]$Fetch,
    # Stops the task after this time.
    [int]$TimeoutSeconds = 7200,
    # Why the task must run on this PC although another one is free. Only for local.
    [string]$Reason,
    # A check instead of a game: leaves a slot free for games, and ends with 75 instead of running on this PC.
    [switch]$Check,
    # An init script for Gradle that is not part of the working tree.
    [string]$InitScript,
    # More ports of the game to forward, separated by commas.
    [string]$Ports,
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$Rest
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$hostListFile = Join-Path $env:USERPROFILE '.fmu\hosts.json'
# Enough to start one more job. A client takes about 6 GB, its Gradle build up to as much again for a while.
$minimumFreeGb = 8
# Above this GPU load, with no job of ours running, someone plays or works there.
$busyGpuPercent = 40
$sshOptions = @('-o', 'BatchMode=yes', '-o', 'ConnectTimeout=6', '-o', 'ServerAliveInterval=15', '-o', 'LogLevel=ERROR')

function ConvertTo-Literal([string]$Text) { "'" + $Text.Replace("'", "''") + "'" }

function Get-SshCommand([string]$Code)
{
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes("`$ProgressPreference = 'SilentlyContinue'`n$Code"))
    # cmd.exe, the default shell of Windows' SSH server, accepts at most 8191 characters.
    if ($encoded.Length -gt 7800) { throw 'The remote command is too long.' }
    "powershell -NoProfile -ExecutionPolicy Bypass -EncodedCommand $encoded"
}

# Runs PowerShell code on the PC and returns its output lines; $LASTEXITCODE is its exit code.
function Invoke-OnHost($Entry, [string]$Code)
{
    $ErrorActionPreference = 'Continue'
    & ssh -n @sshOptions $Entry.Ssh (Get-SshCommand $Code) 2>$null
}

function Invoke-Git
{
    $ErrorActionPreference = 'Continue'
    $lines = @(& git @args 2>$null)
    if ($LASTEXITCODE -ne 0) { throw "git $args failed ($LASTEXITCODE)" }
    $lines
}

# Whether the repository has the commit. Git reports a missing one as an error, which 'Stop' would make fatal.
function Test-Commit([string]$Repository, [string]$Commit)
{
    $ErrorActionPreference = 'Continue'
    & git -C $Repository cat-file -e "$Commit^{commit}" 2>$null
    $LASTEXITCODE -eq 0
}

function Get-HostList
{
    if (-not (Test-Path -LiteralPath $hostListFile)) { return }
    foreach ($entry in (Get-Content -LiteralPath $hostListFile -Raw | ConvertFrom-Json).Hosts)
    {
        if (-not $entry.Name -or -not $entry.Ssh -or -not $entry.Checkout) { throw "Every PC in $hostListFile needs Name, Ssh and Checkout." }
        # The checkout is part of command lines and scp paths on both sides.
        if ($entry.Checkout -match '[\s'']') { throw "The checkout path of $($entry.Name) must not contain spaces or quotes." }
        [pscustomobject]@{ Name = $entry.Name; Ssh = $entry.Ssh; Checkout = $entry.Checkout.Replace('\', '/').TrimEnd('/'); Slots = [Math]::Max(1, [int]$entry.Slots); JavaHome = $entry.JavaHome; BusyFile = $entry.BusyFile }
    }
}

function Find-Host([string]$Name)
{
    $entry = Get-HostList | Where-Object { $_.Name -eq $Name } | Select-Object -First 1
    if (-not $entry) { throw "No PC named '$Name' in $hostListFile." }
    $entry
}

$statusCode = @'
$checkout = __CHECKOUT__
$gpu = 0
if (Get-Command nvidia-smi -ErrorAction SilentlyContinue) { $gpu = [int]@(& nvidia-smi --query-gpu=utilization.gpu --format=csv,noheader,nounits)[0] }
$free = 0
foreach ($n in 1..__SLOTS__) { try { [IO.File]::Open("$checkout-run$n.lock", 'OpenOrCreate', 'ReadWrite', 'None').Dispose(); $free++ } catch { } }
$busyFile = [Environment]::ExpandEnvironmentVariables(__BUSYFILE__)
$marked = $busyFile -and (Test-Path $busyFile) -and (Get-Content $busyFile -Raw).Trim() -eq 'busy'
$jobs = @(Get-ChildItem "$checkout-jobs" -Directory -ErrorAction SilentlyContinue | Where-Object { (Test-Path "$($_.FullName)\heartbeat") -and -not (Test-Path "$($_.FullName)\result.json") -and (Get-Item "$($_.FullName)\heartbeat").LastWriteTime -gt (Get-Date).AddMinutes(-2) } | ForEach-Object {
    $job = Get-Content "$($_.FullName)\job.json" -Raw | ConvertFrom-Json
    [pscustomobject]@{ Id = $job.Id; From = $job.From; Command = $job.Arguments -join ' ' }
})
$desktop = [bool](Get-CimInstance Win32_ComputerSystem).UserName
[pscustomobject]@{ Checkout = Test-Path "$checkout\.git"; Desktop = $desktop; FreeGb = [Math]::Round((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory / 1MB, 1); Gpu = $gpu; Marked = [bool]$marked; FreeSlots = $free; Jobs = $jobs } | ConvertTo-Json -Compress -Depth 4
'@

function Get-HostStatus($Entry)
{
    $code = $statusCode.Replace('__CHECKOUT__', (ConvertTo-Literal $Entry.Checkout)).Replace('__SLOTS__', "$($Entry.Slots)").Replace('__BUSYFILE__', (ConvertTo-Literal "$($Entry.BusyFile)"))
    $lines = @(Invoke-OnHost $Entry $code)
    $json = $lines | Where-Object { "$_".StartsWith('{') } | Select-Object -Last 1
    if (-not $json) { return [pscustomobject]@{ Name = $Entry.Name; Usable = $false; Reason = 'not reachable'; FreeSlots = 0; FreeGb = $null; Gpu = $null; Jobs = @() } }
    $state = $json | ConvertFrom-Json
    $reason = if (-not $state.Checkout) { 'no checkout' }
        elseif (-not $state.Desktop) { 'nobody is logged in at its desktop' }
        elseif ($state.Marked) { 'marked as busy' }
        elseif ($state.FreeSlots -lt 1) { 'no free slot' }
        elseif ($state.FreeGb -lt $minimumFreeGb) { 'not enough free memory' }
        elseif ($state.Gpu -ge $busyGpuPercent -and -not @($state.Jobs).Count) { 'in use (GPU load)' }
    [pscustomobject]@{ Name = $Entry.Name; Usable = -not $reason; Reason = $reason; FreeSlots = $state.FreeSlots; FreeGb = $state.FreeGb; Gpu = $state.Gpu; Jobs = @($state.Jobs) }
}

function Get-JobDirectory($Entry, [string]$Id)
{
    if ($Id -notmatch '^[\w-]+$') { throw "'$Id' is not a job id. -Status lists the running jobs." }
    "$($Entry.Checkout)-jobs/$Id"
}

# The ports the started game listens on, from tools/targets.json and the task.
function Get-TaskPorts([string[]]$Arguments)
{
    $targets = Get-Content -LiteralPath (Join-Path $root 'tools/targets.json') -Raw | ConvertFrom-Json
    $line = $Arguments -join ' '
    foreach ($target in $targets.PSObject.Properties)
    {
        if ($line -notmatch [regex]::Escape($target.Name)) { continue }
        if ($line -match ':runClientBridge\b|-PwithTestBridge')
        {
            if ($line -match '-PbridgePort=(\d+)') { [int]$Matches[1] }
            elseif ($line -match ':runClient2\b') { $target.Value.testBridge.secondPort }
            else { $target.Value.testBridge.port }
        }
        if ($line -match ':runServer\b' -and $line -match '-PwithMineflayer') { $target.Value.mineflayer.port }
    }
    if ($Ports) { $Ports.Split(',') | ForEach-Object { [int]$_ } }
}

# A commit of the working tree on top of HEAD, untracked files included, without touching the branch or the index.
function Get-SnapshotCommit([string]$Repository)
{
    $head = Invoke-Git -C $Repository rev-parse HEAD
    if (-not (Invoke-Git -C $Repository status --porcelain)) { return $head }
    $gitDirectory = Invoke-Git -C $Repository rev-parse --absolute-git-dir
    $index = Join-Path $gitDirectory "run-on-$PID.index"
    # A copy of the real index keeps its file times, so only changed files are read again.
    Copy-Item -LiteralPath (Join-Path $gitDirectory 'index') -Destination $index
    try
    {
        $env:GIT_INDEX_FILE = $index
        $null = Invoke-Git -C $Repository add -A
        $tree = Invoke-Git -C $Repository write-tree
        return Invoke-Git -C $Repository commit-tree $tree -p HEAD -m 'run-on snapshot'
    }
    finally
    {
        Remove-Item Env:GIT_INDEX_FILE
        Remove-Item -LiteralPath $index, "$index.lock" -Force -ErrorAction SilentlyContinue
    }
}

function Invoke-Remote($Entry, [string[]]$Arguments)
{
    $forward = @(Get-TaskPorts $Arguments | Sort-Object -Unique)
    $used = @([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() | ForEach-Object { $_.Port })
    foreach ($port in $forward) { if ($used -contains $port) { throw "Port $port is already used on this PC, by a local game or another job. Give your client another one with -PbridgePort=." } }

    $id = '{0}-{1:yyyyMMdd-HHmmss}-{2}' -f $env:COMPUTERNAME.ToLowerInvariant(), (Get-Date), $PID
    $directory = Get-JobDirectory $Entry $id
    $prepare = @'
$checkout = __CHECKOUT__
Get-ChildItem "$checkout-jobs" -Directory -ErrorAction SilentlyContinue | Where-Object LastWriteTime -lt (Get-Date).AddDays(-3) | Remove-Item -Recurse -Force
$null = New-Item -ItemType Directory -Force __DIRECTORY__
foreach ($path in @('.') + @(Get-ChildItem "$checkout/src" -Directory | Where-Object { Test-Path "$($_.FullName)/.git" } | ForEach-Object { "src/$($_.Name)" })) {
    "KNOWN $path " + (@(git -C "$checkout/$path" for-each-ref '--format=%(objectname)' refs/heads/master refs/fmu/base) -join ' ')
}
'@
    $known = @{}
    Invoke-OnHost $Entry $prepare.Replace('__CHECKOUT__', (ConvertTo-Literal $Entry.Checkout)).Replace('__DIRECTORY__', (ConvertTo-Literal $directory)) |
        Where-Object { $_ -match '^KNOWN (\S+) (.*)$' } | ForEach-Object { $known[$Matches[1]] = @($Matches[2].Split(' ') | Where-Object { $_ }) }
    if (-not $known.Count) { throw "$($Entry.Name) is not reachable over SSH or has no checkout at $($Entry.Checkout)." }

    $ref = "refs/fmu-run/$id"
    $local = Join-Path $root "build/run-on/$id"
    $null = New-Item -ItemType Directory -Force $local
    $paths = @('.') + @(Get-ChildItem -LiteralPath (Join-Path $root 'src') -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName '.git') } | ForEach-Object { "src/$($_.Name)" })
    try
    {
        $repositories = foreach ($path in $paths)
        {
            $repository = Join-Path $root $path
            $commit = Get-SnapshotCommit $repository
            $bases = @($known[$path] | Where-Object { $_ } | Where-Object { Test-Commit $repository $_ })
            $bundle = $null
            # Nothing is missing if the PC has this commit, also below a newer one of its own; git refuses an empty bundle.
            if (Invoke-Git -C $repository rev-list --max-count=1 $commit @($bases | ForEach-Object { "^$_" }))
            {
                $bundle = "$(Split-Path $repository -Leaf).bundle"
                if ($path -eq '.') { $bundle = 'main.bundle' }
                $null = Invoke-Git -C $repository update-ref $ref $commit
                try { $null = Invoke-Git -C $repository bundle create -q (Join-Path $local $bundle) $ref @($bases | ForEach-Object { "^$_" }) }
                finally { $null = Invoke-Git -C $repository update-ref -d $ref }
            }
            [pscustomobject]@{ Path = $path; Commit = "$commit"; Bundle = $bundle }
        }
        $job = [pscustomobject]@{ Id = $id; From = $env:COMPUTERNAME; Checkout = $Entry.Checkout; Slots = $Entry.Slots; JavaHome = $Entry.JavaHome; Ref = $ref; Repositories = @($repositories)
            # Quoted, since an empty result would arrive as an object, which counts as a given script.
            InitScript = "$(if ($InitScript) { Split-Path $InitScript -Leaf })"; Arguments = @($Arguments); Ports = $forward; TimeoutSeconds = $TimeoutSeconds }
        [IO.File]::WriteAllText((Join-Path $local 'job.json'), ($job | ConvertTo-Json -Depth 4))
        Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'run-on-host.ps1') -Destination $local
        if ($InitScript) { Copy-Item -LiteralPath $InitScript -Destination $local }
        $files = @(Get-ChildItem -LiteralPath $local -File | ForEach-Object { $_.FullName })
        & scp -q @sshOptions @files "$($Entry.Ssh):$directory/"
        if ($LASTEXITCODE -ne 0) { throw "Could not copy the snapshot to $($Entry.Name)." }
    }
    finally { Remove-Item -LiteralPath $local -Recurse -Force -ErrorAction SilentlyContinue }

    Write-Host "==> Job $id on $($Entry.Name)$(if ($forward) { ", forwarded ports $($forward -join ', ')" })"
    $tunnels = @($forward | ForEach-Object { '-L'; "127.0.0.1:${_}:127.0.0.1:$_" })
    $command = Get-SshCommand "& $(ConvertTo-Literal "$directory/run-on-host.ps1") -Action Follow -JobDirectory $(ConvertTo-Literal $directory); exit `$LASTEXITCODE"
    $ErrorActionPreference = 'Continue'
    & ssh -n @sshOptions -o ExitOnForwardFailure=yes @tunnels $Entry.Ssh $command | ForEach-Object {
        # Remembers the slot, so that -Fetch need not ask for it over a connection of its own.
        if ("$_" -match '^==> \S+, (\S+-run\d+)\s*$') { [IO.File]::WriteAllText("$local.slot", $Matches[1]) }
        $_
    } | Out-Host
    $LASTEXITCODE
}

if ($Status)
{
    $statuses = @(Get-HostList | ForEach-Object { Get-HostStatus $_ })
    if (-not $statuses.Count) { "No PCs in $hostListFile; everything runs here."; exit 0 }
    $statuses | Format-Table Name, Usable, Reason, FreeSlots, FreeGb, Gpu -AutoSize | Out-String | Write-Output
    foreach ($pc in $statuses) { foreach ($job in $pc.Jobs) { "$($pc.Name) | $($job.Id) | from $($job.From) | $($job.Command)" } }
    exit 0
}
if (-not $Target -or -not $Rest) { throw 'Usage: run-on.ps1 <auto|local|PC> <Gradle task> [Gradle arguments], or -Status. See Get-Help scripts/run-on.ps1.' }

if ($Stop -or $Log -or $Fetch)
{
    $entry = Find-Host $Target
    $directory = Get-JobDirectory $entry $Rest[0]
    if ($Stop) { Invoke-OnHost $entry "`$null = New-Item -ItemType File -Force $(ConvertTo-Literal "$directory/stop") -ErrorAction Stop; 'Stop requested.'" }
    elseif ($Log) { Invoke-OnHost $entry "Get-Content -LiteralPath $(ConvertTo-Literal "$directory/output.log") -Tail 200" }
    else
    {
        $wanted = @($Rest | Select-Object -Skip 1)
        if (-not $wanted.Count -or @($wanted | Where-Object { -not $_ -or $_ -match '\.\.|:|"' }).Count) { throw 'Name paths inside the slot, such as run/bridge/logs/latest.log.' }
        $destination = Join-Path $root "build/run-on/$($Rest[0])"
        $slotFile = "$destination.slot"
        if (-not (Test-Path -LiteralPath $slotFile))
        {
            # Started from another worktree.
            $state = Invoke-OnHost $entry "Get-Content -LiteralPath $(ConvertTo-Literal "$directory/state.json")" | ConvertFrom-Json
            if (-not $state) { throw "$($entry.Name) has no slot for job $($Rest[0])." }
            $null = New-Item -ItemType Directory -Force (Split-Path $slotFile)
            [IO.File]::WriteAllText($slotFile, $state.Slot)
        }
        $slot = [IO.File]::ReadAllText($slotFile).Trim().Replace('\', '/')
        $null = New-Item -ItemType Directory -Force $destination
        # scp connects once per path, so the paths are copied side by side; an SSH server refuses more than ten new connections at once.
        $failed = @()
        for ($first = 0; $first -lt $wanted.Count; $first += 6)
        {
            $copies = foreach ($path in @($wanted | Select-Object -Skip $first -First 6))
            {
                $copy = Start-Process scp -ArgumentList (@('-q', '-r') + $sshOptions + @("`"$($entry.Ssh):$slot/$($path.Replace('\', '/'))`"", "`"$destination`"")) -NoNewWindow -PassThru
                $null = $copy.Handle # Without it ExitCode stays empty.
                [pscustomobject]@{ Path = $path; Process = $copy }
            }
            foreach ($copy in $copies) { $copy.Process.WaitForExit(); if ($copy.Process.ExitCode -ne 0) { $failed += $copy.Path } }
        }
        if ($failed.Count) { [Console]::Error.WriteLine("Not copied: $($failed -join ', ')"); exit 1 }
        "Copied to $destination"
        exit 0
    }
    exit $LASTEXITCODE
}

$entry = $null
if ($Target -eq 'local' -and "$Reason".Trim()) { Write-Host "==> Running on this PC: $($Reason.Trim())" }
elseif ($Target -in 'auto', 'local')
{
    foreach ($candidate in Get-HostList)
    {
        $state = Get-HostStatus $candidate
        if ($state.Usable -and $Check -and $state.FreeSlots -lt 2) { $state.Reason = 'its last free slot is kept for games' }
        elseif ($state.Usable) { $entry = $candidate; break }
        Write-Host "$($candidate.Name): $($state.Reason)."
    }
    if (-not $entry -and $Check) { exit 75 }
    if (-not $entry) { Write-Host '==> No other PC is available: running on this PC.' }
    elseif ($Target -eq 'local')
    {
        throw "Not started: $($entry.Name) is free, and this PC should stay free. Use 'auto' instead of 'local'. If the task cannot run there, add -Reason '<why>' before the task."
    }
}
else { $entry = Find-Host $Target }

if ($entry) { exit (Invoke-Remote $entry $Rest) }
& powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'run-validation.ps1') -TimeoutSeconds $TimeoutSeconds -Task "$($Rest[0]) on this PC" Gradle @Rest
exit $LASTEXITCODE
