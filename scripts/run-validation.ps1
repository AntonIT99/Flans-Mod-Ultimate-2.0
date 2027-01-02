<#
.SYNOPSIS
    Queues validation, keeps complete logs, and reports bounded results for coding agents.
.EXAMPLE
    powershell -NoProfile -File scripts/run-validation.ps1 -Task 'Banner edit' Gradle compileJava
    powershell -NoProfile -File scripts/run-validation.ps1 Status
    powershell -NoProfile -File scripts/run-validation.ps1 -RunId <id from Status> Cancel
.DESCRIPTION
    A checkout runs one tool at a time. Gradle and Qodana also need a slot of this PC, which all worktrees share, and only
    one analysis runs at a time. Games take no slot, since they last for hours. Remote sends a check to another PC.
#>
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [ValidateSet('Gradle', 'Qodana', 'Idea', 'Data', 'Remote', 'Status', 'Cancel')][string]$Tool,
    [ValidateRange(0, 86400)][int]$WaitSeconds = 3600,
    [ValidateRange(1, 86400)][int]$TimeoutSeconds = 1800,
    [ValidateRange(1, 3600)][int]$StatusSeconds = 30,
    [string]$Task = 'Validation',
    [string]$RunId,
    [ValidateSet('Compact', 'Full', 'Json')][string]$OutputMode = 'Compact',
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$ToolArguments
)

$ErrorActionPreference = 'Stop'
$checkoutRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$stateDirectory = Join-Path $checkoutRoot '.gradle/validation'
$ownerFile = Join-Path $stateDirectory 'owner.json'
. (Join-Path $PSScriptRoot 'check-slots.ps1')
if ($Tool -eq 'Status' -and $OutputMode -ne 'Json')
{
    foreach ($queue in @('landing', 'analysis', 'check'))
    {
        $holders = @(Get-CheckHolders $queue)
        $waiting = @(Get-CheckTickets $queue).Count
        if ($holders.Count -or $waiting) { "This PC, ${queue}: $($holders.Count) running, $waiting waiting. $($holders -join '; ')" }
    }
}
if ($Tool -in @('Status', 'Cancel'))
{
    if (-not (Test-Path -LiteralPath $ownerFile))
    {
        if ($Tool -eq 'Cancel') { throw 'No validation is running.' }
        if ($OutputMode -eq 'Json') { '{"state":"idle"}' } else { 'Validation idle.' }
        exit 0
    }
    $owner = Get-Content -LiteralPath $ownerFile -Raw | ConvertFrom-Json
    # The named event, rather than a possibly recycled PID, identifies the exact invocation.
    try { $cancelEvent = [Threading.EventWaitHandle]::OpenExisting($owner.cancelEvent) }
    catch
    {
        if ($Tool -eq 'Cancel') { throw 'That validation is no longer running; no process was stopped.' }
        if ($OutputMode -eq 'Json') { '{"state":"inactive"}' } else { 'Validation inactive (stale owner record).' }
        exit 0
    }
    try
    {
        if ($Tool -eq 'Cancel')
        {
            if (-not $RunId -or $RunId -ne $owner.runId) { throw 'Cancel requires the exact -RunId reported by Status; no process was stopped.' }
            $null = $cancelEvent.Set()
            "Cancellation requested for $($owner.task) [$RunId]; the supervisor will stop its descendants before releasing the queue."
        }
        else
        {
            $runtime = $null
            try { $runtime = Get-Content -LiteralPath $owner.runtime -Raw | ConvertFrom-Json } catch { }
            $status = @{ state = 'running'; runId = $owner.runId; task = $owner.task; pid = $owner.pid; command = $owner.command; started = $owner.started; expectedSeconds = $owner.expectedSeconds; limitSeconds = $owner.limitSeconds; runtime = $runtime }
            if ($OutputMode -eq 'Json') { $status | ConvertTo-Json -Depth 4 -Compress }
            else
            {
                $budget = 'no expectation'
                if ($owner.limitSeconds)
                {
                    $budget = "expected about $(Format-Duration $owner.expectedSeconds)"
                    if ([double]$runtime.elapsedSeconds -gt $owner.limitSeconds) { $budget += ", OVERDUE: past $(Format-Duration $owner.limitSeconds), look at the phase and the logs" }
                }
                "$($owner.task) [$($owner.runId)] | $($owner.command) | PID $($owner.pid) | phase $($runtime.phase) | elapsed $($runtime.elapsedSeconds)s ($budget) | quiet $($runtime.quietSeconds)s (liveness only)"
            }
        }
    }
    finally { $cancelEvent.Dispose() }
    exit 0
}

if ($Tool -in @('Qodana', 'Idea') -and -not $PSBoundParameters.ContainsKey('TimeoutSeconds')) { $TimeoutSeconds = 1800 }
if ($Tool -eq 'Data' -and -not $PSBoundParameters.ContainsKey('TimeoutSeconds')) { $TimeoutSeconds = 120 }
# Preserve the existing raw JSON inspection interface; -OutputMode Json instead returns a run envelope.
if ($Tool -in @('Qodana', 'Idea') -and $ToolArguments -contains '-Json' -and -not $PSBoundParameters.ContainsKey('OutputMode')) { $OutputMode = 'Full' }
. (Join-Path $PSScriptRoot 'validation-process.ps1')
$lockKey = $checkoutRoot.Replace('\', '/').TrimEnd('/').ToLowerInvariant()
$hasher = [Security.Cryptography.SHA256]::Create()
try { $lockHash = [BitConverter]::ToString($hasher.ComputeHash([Text.Encoding]::UTF8.GetBytes($lockKey))).Replace('-', '') }
finally { $hasher.Dispose() }
$validationMutex = [Threading.Mutex]::new($false, "FlansModUltimateValidation-$lockHash")
$ownsLock = $false
$cancelEvent = $null
$toolExitCode = 1
$places = @()
$savedJavaOptions = $env:JAVA_TOOL_OPTIONS
$game = $Tool -eq 'Gradle' -and @($ToolArguments | Where-Object { $_ -match '(^|:)run(Client|Server)\w*$' }).Count
$waitClock = [Diagnostics.Stopwatch]::StartNew()
$nextWaitStatus = 0
try
{
    while (-not $ownsLock -and $Tool -ne 'Remote')
    {
        try { $ownsLock = $validationMutex.WaitOne(0) }
        catch [Threading.AbandonedMutexException] { $ownsLock = $true }
        if ($ownsLock) { break }
        if ($waitClock.Elapsed.TotalSeconds -ge $WaitSeconds) { throw "Timed out waiting for validation in '$checkoutRoot'; no tool was started." }
        if ($waitClock.Elapsed.TotalSeconds -ge $nextWaitStatus)
        {
            $ownerDescription = 'Owner details unavailable.'
            try
            {
                $owner = Get-Content -LiteralPath $ownerFile -Raw | ConvertFrom-Json
                $elapsed = [int]([DateTime]::UtcNow - [DateTime]::Parse($owner.started).ToUniversalTime()).TotalSeconds
                $ownerDescription = "Owner PID $($owner.pid), task $($owner.task), command $($owner.command), running ${elapsed}s$(if ($owner.limitSeconds) { " of about $($owner.expectedSeconds)s expected$(if ($elapsed -gt $owner.limitSeconds) { ', OVERDUE' })" })."
            }
            catch { }
            [Console]::Error.WriteLine("$Task waiting: $([int]$waitClock.Elapsed.TotalSeconds)s / ${WaitSeconds}s. $ownerDescription")
            $nextWaitStatus += $StatusSeconds
        }
        Start-Sleep -Milliseconds 200
    }
    # A game lasts as long as its test, and a Data check a few seconds: neither has a budget.
    $durationKey = if (-not $game -and $Tool -ne 'Data') { Get-DurationKey $(if ($Tool -eq 'Idea') { 'Qodana' } else { $Tool }) $ToolArguments }
    $budget = if ($durationKey) { Get-RunBudget $durationKey }
    # Only the one whose turn it is in this checkout queues for the PC, so that no slot is held by someone who still waits.
    if (-not $game -and $Tool -in @('Gradle', 'Qodana', 'Idea'))
    {
        $limits = Get-CheckLimits
        $queueTask = "$Task in $(Split-Path $checkoutRoot -Leaf)$(if ($budget) { ", expected about $(Format-Duration $budget.Expected)" })"
        $remaining = { [Math]::Max(0, $WaitSeconds - [int]$waitClock.Elapsed.TotalSeconds) }
        if ($Tool -ne 'Gradle' -or @($ToolArguments | Where-Object { $_ -match '(^|:)(sonarlint[A-Z]\w*|staticAnalysis)$' }).Count)
        {
            $places += Enter-CheckQueue 'analysis' 1 $queueTask (& $remaining) $StatusSeconds
        }
        $places += Enter-CheckQueue 'check' $limits.Slots $queueTask (& $remaining) $StatusSeconds
        if ($Tool -eq 'Gradle')
        {
            if (-not @($ToolArguments | Where-Object { $_ -like '--max-workers*' }).Count) { $ToolArguments += "--max-workers=$($limits.Cores)" }
            # Low keeps the PC responsive, but made compiling take about 40 % longer. Others wait for a landing, and only one runs at a time.
            $processPriority = if ($env:FMU_CHECK_PRIORITY -eq 'landing') { 'normal' } else { 'low' }
            if (-not @($ToolArguments | Where-Object { $_ -like '--priority*' }).Count) { $ToolArguments += "--priority=$processPriority" }
            # Compilers and tests run in Java processes of their own, which would each size their thread pools for the whole PC.
            if ($env:JAVA_TOOL_OPTIONS -notmatch 'ActiveProcessorCount') { $env:JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -XX:ActiveProcessorCount=$($limits.Cores)".Trim() }
        }
    }
    Push-Location $checkoutRoot
    try
    {
        $RunId = [Guid]::NewGuid().ToString('N')
        $runDirectory = Join-Path $checkoutRoot ".gradle/validation-runs/$RunId"
        $null = New-Item -ItemType Directory -Force $stateDirectory, $runDirectory
        $stdout = Join-Path $runDirectory 'stdout.log'
        $stderr = Join-Path $runDirectory 'stderr.log'
        $runtime = Join-Path $runDirectory 'runtime.json'
        $cancelName = "FmuValidationCancel-$RunId"
        $cancelEvent = [Threading.EventWaitHandle]::new($false, [Threading.EventResetMode]::ManualReset, $cancelName)
        # A check on another PC does not occupy this checkout.
        $ownerTemporary = "$ownerFile.$RunId.tmp"
        if ($durationKey) { [Console]::Error.WriteLine("$Task [$RunId] | $Tool started $(Get-Date -Format 'HH:mm:ss'): $(Format-RunBudget $budget).") }
        @{ runId = $RunId; task = $Task; pid = $PID; command = "$Tool $($ToolArguments -join ' ')"; started = [DateTime]::UtcNow.ToString('o'); runtime = $runtime; cancelEvent = $cancelName; expectedSeconds = [int]$budget.Expected; limitSeconds = [int]$budget.Limit } |
            ConvertTo-Json -Compress | Set-Content -LiteralPath $ownerTemporary -Encoding UTF8
        if ($Tool -eq 'Remote') { Remove-Item -LiteralPath $ownerTemporary } else { Move-Item -LiteralPath $ownerTemporary -Destination $ownerFile -Force }
        $runClock = [Diagnostics.Stopwatch]::StartNew()
        $failure = $null
        $terminationState = 'failed'
        try
        {
            $processOptions = @{ TimeoutSeconds = $TimeoutSeconds; StatusSeconds = $StatusSeconds; Label = "$Task [$RunId] | $Tool"; StandardOutput = $stdout; StandardError = $stderr; QuietOutput = ($OutputMode -ne 'Full'); StateFile = $runtime; CancellationEvent = $cancelEvent }
            if ($Tool -eq 'Gradle')
            {
                if ($ToolArguments -contains '--daemon') { throw 'Queued validation uses --no-daemon for safe cancellation. Remove --daemon.' }
                $toolExitCode = Invoke-ValidationProcess -FilePath (Join-Path $checkoutRoot 'gradlew.bat') -Arguments (@($ToolArguments) + @('--no-daemon', '--console=plain')) @processOptions
            }
            elseif ($Tool -eq 'Remote')
            {
                $toolExitCode = Invoke-ValidationProcess -FilePath 'powershell' -Arguments (@('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', (Join-Path $PSScriptRoot 'run-on.ps1')) + $ToolArguments) @processOptions
                # Without a verdict of Gradle the check has not run: no PC was free, or the connection broke.
                $verdict = Select-String -LiteralPath $stdout -Pattern '^BUILD (SUCCESSFUL|FAILED)' -Quiet
                if (-not $verdict) { $toolExitCode = 75; $terminationState = 'not-run' }
            }
            elseif ($Tool -in @('Qodana', 'Idea'))
            {
                if ($ToolArguments -contains '-StateFile' -or $ToolArguments -contains '-RunId') { throw 'StateFile and RunId are reserved for the inspection supervisor.' }
                @{ phase = 'inspection worker setup'; elapsedSeconds = 0; quietSeconds = 0 } | ConvertTo-Json -Compress | Set-Content -LiteralPath $runtime -Encoding UTF8
                # The inner Gradle supervisor owns actual phase/output timestamps, rather than outer heartbeat traffic.
                $processOptions.StateFile = ''
                $processOptions.ProgressFile = $runtime
                $inspectionArguments = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', (Join-Path $PSScriptRoot 'qodana-inspect.ps1')) + $ToolArguments + @('-StateFile', $runtime, '-RunId', $RunId)
                $toolExitCode = Invoke-ValidationProcess -FilePath 'powershell' -Arguments $inspectionArguments @processOptions
            }
            else
            {
                $toolExitCode = Invoke-ValidationProcess -FilePath 'powershell' -Arguments (@('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', (Join-Path $PSScriptRoot 'validation-data.ps1')) + $ToolArguments) @processOptions
            }
        }
        catch
        {
            $failure = $_.Exception.Message
            $toolExitCode = 1
            if ($_.Exception -is [OperationCanceledException]) { $terminationState = 'cancelled'; $toolExitCode = 130 }
            elseif ($_.Exception -is [TimeoutException]) { $terminationState = 'timed-out'; $toolExitCode = 124 }
        }
        $findings = $null
        $analysisTasks = @($ToolArguments | Where-Object { $_ -match '^(:[^:]+:)?sonarlint[A-Z][A-Za-z0-9]*$' } | Sort-Object -Unique)
        if ($Tool -eq 'Gradle' -and $toolExitCode -eq 0 -and $analysisTasks.Count)
        {
            try
            {
                . (Join-Path $PSScriptRoot 'validation-reports.ps1')
                # A task without a project runs in every version that has it, so each of them owes a report.
                $projects = @(Get-ValidationProjects $checkoutRoot)
                $analysisTasks = @($analysisTasks | ForEach-Object {
                    $analysisTask = $_
                    if ($analysisTask.StartsWith(':')) { return $analysisTask }
                    if (-not $projects.Count) { return ":$analysisTask" }
                    $ran = @($projects | Where-Object { Select-String -LiteralPath $stdout -Pattern ('^> Task ' + [regex]::Escape("$($_.Path):$analysisTask") + '( |$)') -Quiet })
                    if (-not $ran.Count) { $ran = $projects }
                    $ran | ForEach-Object { "$($_.Path):$analysisTask" }
                })
                $completedTasks = @($analysisTasks | Where-Object {
                    -not (Select-String -LiteralPath $stdout -Pattern ('^> Task ' + [regex]::Escape($_) + ' (NO-SOURCE|SKIPPED)$') -Quiet)
                })
                if ($completedTasks.Count) { $findings = Get-ValidationFindings -Root $checkoutRoot -Tasks $completedTasks }
            }
            catch { $failure = $_.Exception.Message; $toolExitCode = 1 }
        }
        $diagnostics = @()
        if ($toolExitCode -ne 0)
        {
            $diagnostics = @(@(Get-Content -LiteralPath $stdout -Tail 25 -ErrorAction SilentlyContinue) + @(Get-Content -LiteralPath $stderr -Tail 15 -ErrorAction SilentlyContinue) |
                Where-Object { $_ -and $_ -notmatch '^Picked up JAVA_TOOL_OPTIONS' } | Select-Object -Unique | ForEach-Object { if ($_.Length -gt 600) { $_.Substring(0, 600) + '...' } else { $_ } })
        }
        elseif ($Tool -in @('Qodana', 'Idea') -and $OutputMode -ne 'Full')
        {
            $diagnostics = @(Get-Content -LiteralPath $stdout -TotalCount 30)
            $reportSummary = Get-Content -LiteralPath $stdout -Tail 1
            if ($reportSummary -and $diagnostics -notcontains $reportSummary) { $diagnostics += $reportSummary }
        }
        $result = @{ runId = $RunId; task = $Task; tool = $Tool; command = @($ToolArguments); state = $(if ($toolExitCode -eq 0) { 'passed' } else { $terminationState }); exitCode = $toolExitCode; elapsedSeconds = [Math]::Round($runClock.Elapsed.TotalSeconds, 1); stdout = $stdout; stderr = $stderr; error = $failure; diagnostics = $diagnostics; analysis = $findings }
        $result | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $runDirectory 'result.json') -Encoding UTF8
        if ($durationKey -and $toolExitCode -eq 0) { Save-RunDuration $durationKey $runClock.Elapsed.TotalSeconds }
        if ($OutputMode -eq 'Json') { $result | ConvertTo-Json -Depth 5 -Compress }
        else
        {
            $summary = "$Task [$RunId] | $Tool $($result.state) | $($result.elapsedSeconds)s | logs: $runDirectory"
            if ($OutputMode -eq 'Full') { [Console]::Error.WriteLine($summary) }
            else
            {
                $summary
                if ($failure) { [Console]::Error.WriteLine($failure) }
                $diagnostics
                if ($findings)
                {
                    "SonarLint: $($findings.Count) unique findings (unclassified; review introduced vs existing before fixing)."
                    $findings.Findings | ForEach-Object { "$($_.File):$($_.Line): $($_.Rule): $($_.Message)" }
                    "Showing at most 20 findings; complete reports: $($findings.Reports -join '; ')"
                }
                if ($diagnostics.Count) { 'Excerpt only; complete output is in the logs.' }
            }
        }
    }
    finally { Pop-Location }
}
finally
{
    if ($cancelEvent) { $cancelEvent.Dispose() }
    $env:JAVA_TOOL_OPTIONS = $savedJavaOptions
    foreach ($place in $places) { $place.Dispose() }
    if ($ownsLock)
    {
        Remove-Item -LiteralPath $ownerFile -ErrorAction SilentlyContinue
        $validationMutex.ReleaseMutex()
    }
    $validationMutex.Dispose()
}
exit $toolExitCode
