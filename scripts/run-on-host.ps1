<#
.SYNOPSIS
    The part of run-on.ps1 that runs on the other PC. run-on.ps1 copies it there with every job; do not call it yourself.
.DESCRIPTION
    Follow runs in the SSH session: it starts Work on the desktop of the logged-in user, because a program started over
    SSH cannot open a game window, prints the output of the job and keeps its heartbeat fresh.
    Work takes a slot, checks out the snapshot and runs Gradle. It stops the game when the heartbeat ends, so that no
    game outlives the session that asked for it, or when a file named stop appears in the job directory.
#>
param(
    [Parameter(Mandatory = $true)][ValidateSet('Follow', 'Work')][string]$Action,
    [Parameter(Mandatory = $true)][string]$JobDirectory
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$jobFile = Join-Path $JobDirectory 'job.json'
$stateFile = Join-Path $JobDirectory 'state.json'
$resultFile = Join-Path $JobDirectory 'result.json'
$heartbeat = Join-Path $JobDirectory 'heartbeat'
$stopFile = Join-Path $JobDirectory 'stop'
$output = Join-Path $JobDirectory 'output.log'
$job = Get-Content -LiteralPath $jobFile -Raw | ConvertFrom-Json
$heartbeatLimitSeconds = 120

function Write-Log([string]$Text) { [IO.File]::AppendAllText($output, "$Text`r`n") }

function Open-Lock([string]$Path)
{
    try { return [IO.File]::Open($Path, 'OpenOrCreate', 'ReadWrite', 'None') }
    catch [IO.IOException] { return $null }
}

function Test-StopRequested
{
    if (Test-Path -LiteralPath $stopFile) { return 'stop requested' }
    if (((Get-Date) - (Get-Item -LiteralPath $heartbeat).LastWriteTime).TotalSeconds -gt $heartbeatLimitSeconds) { return 'the calling PC is gone' }
}

# Waits for a lock, but not for longer than the job is wanted.
function Wait-Lock([string[]]$Paths, [int]$Minutes)
{
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $told = $false
    while ($true)
    {
        foreach ($path in $Paths)
        {
            $lock = Open-Lock $path
            if ($lock) { return [pscustomobject]@{ Path = $path; Lock = $lock } }
        }
        $reason = Test-StopRequested
        if ($reason) { throw "Stopped while waiting: $reason." }
        if ($clock.Elapsed.TotalMinutes -ge $Minutes) { throw "Still occupied after $Minutes minutes: $($Paths -join ', ')" }
        if (-not $told) { Write-Log "==> Waiting up to $Minutes minutes for other jobs on $env:COMPUTERNAME."; $told = $true }
        Start-Sleep -Seconds 2
    }
}

function Invoke-Git
{
    # Windows PowerShell turns stderr lines of native programs into errors, which Stop would make fatal.
    $ErrorActionPreference = 'Continue'
    $lines = @(& git @args 2>&1 | ForEach-Object { "$_" })
    if ($LASTEXITCODE -ne 0) { throw "git $args failed ($LASTEXITCODE): $($lines -join ' ')" }
    $lines
}

# Brings one repository of the slot to the commit of the snapshot.
function Update-Repository($Repository, [string]$Slot)
{
    $clone = if ($Repository.Path -eq '.') { $job.Checkout } else { Join-Path $job.Checkout $Repository.Path }
    $target = if ($Repository.Path -eq '.') { $Slot } else { Join-Path $Slot $Repository.Path }
    if (-not (Test-Path -LiteralPath (Join-Path $clone '.git')))
    {
        $null = Invoke-Git init -q $clone
        $null = Invoke-Git -C $clone config core.longpaths true
        $null = Invoke-Git -C $clone config core.autocrlf false
        if ($Repository.Path -ne '.') { Add-Content -LiteralPath (Join-Path $job.Checkout '.git/info/exclude') "/$($Repository.Path)/" }
    }
    if ($Repository.Bundle) { $null = Invoke-Git -C $clone fetch -q --no-tags (Join-Path $JobDirectory $Repository.Bundle) "+$($job.Ref):refs/fmu/base" }
    if (Test-Path -LiteralPath (Join-Path $target '.git'))
    {
        $null = Invoke-Git -C $target checkout -q --detach --force $Repository.Commit
        # Ignored files stay: build output and game directories make the next start faster.
        $null = Invoke-Git -C $target clean -fdq
    }
    else
    {
        $null = Invoke-Git -C $clone worktree prune
        $null = Invoke-Git -C $clone -c core.longpaths=true worktree add -q --detach $target $Repository.Commit
    }
}

# Starts Gradle through the validation coordinator, whose Windows job stops every descendant with it.
function Invoke-SlotGradle([string]$Slot, [string[]]$Arguments)
{
    $log = Join-Path $JobDirectory 'gradle.log'
    $coordinator = Join-Path $Slot 'scripts/run-validation.ps1'
    $line = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $coordinator, '-OutputMode', 'Full', '-StatusSeconds', '3600',
        '-TimeoutSeconds', $job.TimeoutSeconds, '-Task', $job.Id, 'Gradle') + $Arguments | ForEach-Object { '"' + $_ + '"' }
    $process = Start-Process powershell -ArgumentList $line -WorkingDirectory $Slot -WindowStyle Hidden -PassThru -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    $null = $process.Handle # Without it ExitCode stays empty.
    $position = 0L
    $cancelled = $false
    while ($true)
    {
        $ended = $process.WaitForExit(1000)
        $stream = [IO.File]::Open($log, 'Open', 'Read', 'ReadWrite')
        try
        {
            $null = $stream.Seek($position, 'Begin')
            $text = [IO.StreamReader]::new($stream).ReadToEnd()
            $position = $stream.Position
        }
        finally { $stream.Dispose() }
        if ($text) { [IO.File]::AppendAllText($output, $text) }
        if ($ended) { break }
        $reason = Test-StopRequested
        if ($reason -and -not $cancelled)
        {
            Write-Log "==> Stopping the game: $reason."
            $cancelled = $true
            $status = & powershell -NoProfile -ExecutionPolicy Bypass -File $coordinator -OutputMode Json Status | ConvertFrom-Json
            if ($status.runId) { $null = & powershell -NoProfile -ExecutionPolicy Bypass -File $coordinator -RunId $status.runId Cancel }
            # Ending the supervisor closes its Windows job, which ends the game as well.
            if (-not $process.WaitForExit(30000)) { $process.Kill() }
        }
    }
    $errors = Get-Content -LiteralPath "$log.err" -Raw
    if ($errors) { Write-Log $errors.TrimEnd() }
    if ($cancelled) { return 130 }
    return $process.ExitCode
}

if ($Action -eq 'Work')
{
    $slotLock = $null
    $result = @{ exitCode = 1; error = $null }
    try
    {
        $slots = @(1..[int]$job.Slots | ForEach-Object { "$($job.Checkout)-run$_" })
        $taken = Wait-Lock @($slots | ForEach-Object { "$_.lock" }) 10
        $slotLock = $taken.Lock
        $slot = $taken.Path -replace '\.lock$', ''
        @{ Slot = $slot; Pid = $PID } | ConvertTo-Json -Compress | Set-Content -LiteralPath $stateFile -Encoding ASCII
        Write-Log "==> $env:COMPUTERNAME, $slot"

        # The slots share the clones, so only one job at a time changes them.
        $gitLock = (Wait-Lock @("$($job.Checkout)-git.lock") 10).Lock
        try
        {
            foreach ($repository in $job.Repositories) { Update-Repository $repository $slot }
            $wanted = @($job.Repositories | ForEach-Object { $_.Path })
            foreach ($directory in Get-ChildItem -LiteralPath (Join-Path $slot 'src') -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName '.git') })
            {
                if ("src/$($directory.Name)" -notin $wanted) { $null = Invoke-Git -C (Join-Path $job.Checkout "src/$($directory.Name)") worktree remove --force $directory.FullName }
            }
        }
        finally { $gitLock.Dispose() }
        Write-Log '==> Snapshot checked out.'

        # The game would silently move to another port and the caller would talk to the wrong game.
        $used = @([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() | ForEach-Object { $_.Port })
        foreach ($port in $job.Ports) { if ($used -contains $port) { throw "Port $port is already used on $env:COMPUTERNAME. For a second client of the same version use runClient2 -PwithMinecraftMcp." } }

        if ($job.JavaHome) { $env:JAVA_HOME = $job.JavaHome }
        $code = 0
        if ($job.McpProject)
        {
            $version = $job.McpProject -replace '^[^-]+-', ''
            if (-not (Get-ChildItem -Path (Join-Path $slot "versions/$version/build/minecraft-mcp") -Filter '*.jar' -Recurse -ErrorAction SilentlyContinue))
            {
                $code = Invoke-SlotGradle $slot @(":$($job.McpProject):prepareMinecraftMcp", '-PwithoutMinecraftMcp')
            }
        }
        if ($code -eq 0) { $code = Invoke-SlotGradle $slot @($job.Arguments) }
        $result.exitCode = $code
    }
    catch
    {
        $result.error = $_.Exception.Message
        Write-Log "==> $($_.Exception.Message)"
    }
    finally
    {
        if ($slotLock) { $slotLock.Dispose() }
        $result | ConvertTo-Json -Compress | Set-Content -LiteralPath "$resultFile.tmp" -Encoding ASCII
        Move-Item -LiteralPath "$resultFile.tmp" -Destination $resultFile
    }
    exit $result.exitCode
}

[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
Set-Content -LiteralPath $heartbeat ''
Set-Content -LiteralPath $output '' -NoNewline
# Windows keeps this process running when the connection ends, so it watches the SSH server process it came from.
$connection = Get-CimInstance Win32_Process -Filter "ProcessId = $PID"
while ($connection -and $connection.Name -notlike 'sshd*') { $connection = Get-CimInstance Win32_Process -Filter "ProcessId = $($connection.ParentProcessId)" }
$name = "fmu-run-$($job.Id)"
$worker = '-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "{0}" -Action Work -JobDirectory "{1}"' -f $PSCommandPath, $JobDirectory
$principal = New-ScheduledTaskPrincipal -UserId "$env:COMPUTERNAME\$env:USERNAME" -LogonType Interactive
# Tasks run below normal priority by default, which would slow the game and distort profiles.
$settings = New-ScheduledTaskSettingsSet -Priority 4 -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
$null = Register-ScheduledTask -TaskName $name -Action (New-ScheduledTaskAction -Execute powershell.exe -Argument $worker) -Principal $principal -Settings $settings -Force
try
{
    Start-ScheduledTask -TaskName $name
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $position = 0L
    $code = $null
    $idle = 0
    while ($true)
    {
        if ($connection -and -not (Get-Process -Id $connection.ProcessId -ErrorAction SilentlyContinue))
        {
            # Nobody reads the output any more. The task must stay registered until the worker has stopped the game.
            Set-Content -LiteralPath $stopFile ''
            for ($i = 0; $i -lt 60 -and -not (Test-Path -LiteralPath $resultFile); $i++) { Start-Sleep -Seconds 1 }
            $code = 1
            break
        }
        $ended = Test-Path -LiteralPath $resultFile
        (Get-Item -LiteralPath $heartbeat).LastWriteTime = Get-Date
        $stream = [IO.File]::Open($output, 'Open', 'Read', 'ReadWrite')
        try
        {
            $null = $stream.Seek($position, 'Begin')
            [Console]::Out.Write([IO.StreamReader]::new($stream).ReadToEnd())
            [Console]::Out.Flush()
            $position = $stream.Position
        }
        finally { $stream.Dispose() }
        if ($ended) { $code = (Get-Content -LiteralPath $resultFile -Raw | ConvertFrom-Json).exitCode; break }
        # A single query may fail while the task runs, for example when another job registers its own task.
        if ((Get-ScheduledTask -TaskName $name -ErrorAction SilentlyContinue).State -eq 'Running') { $idle = 0 }
        else { $idle++ }
        if ($clock.Elapsed.TotalSeconds -gt 30 -and $idle -ge 15 -and -not (Test-Path -LiteralPath $resultFile))
        {
            [Console]::Out.WriteLine("==> The job ended without a result. Is $env:USERNAME logged in at the desktop of ${env:COMPUTERNAME}?")
            $code = 1
            break
        }
        Start-Sleep -Seconds 1
    }
}
finally { Unregister-ScheduledTask -TaskName $name -Confirm:$false }
exit $code
