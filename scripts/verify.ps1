<#
.SYNOPSIS
    Compiles the newest master, all versions and packs, in a worktree of its own, after the push and without anyone waiting for it.
.EXAMPLE
    powershell -NoProfile -File scripts/verify.ps1 -Status
.DESCRIPTION
    scripts/land.ps1 starts it after every push. One runs per PC; it always takes the newest master of origin, so many pushes cost
    one run. When master passes, the main checkout and its packs are fast-forwarded to it: the main checkout only ever holds
    commits that compile. The tests run on GitHub. When it fails, -Status names the commits since the last verified state and the errors.
#>
param([switch]$Status, [string]$Main, [string[]]$Tasks)
$ErrorActionPreference = 'Stop'
$state = Join-Path $env:USERPROFILE '.fmu\verify'
$null = New-Item -ItemType Directory -Force $state
$statusFile = Join-Path $state 'status.json'

function Invoke-Git
{
    $ErrorActionPreference = 'Continue'
    $lines = @(& git -c core.longpaths=true @args 2>&1 | ForEach-Object { "$_" })
    if ($LASTEXITCODE -ne 0) { throw "git $($args -join ' ') failed: $($lines -join ' ')" }
    $lines
}
function Read-Status { if (Test-Path -LiteralPath $statusFile) { Get-Content -LiteralPath $statusFile -Raw -Encoding UTF8 | ConvertFrom-Json } }
function Write-Status($Value) { [IO.File]::WriteAllText($statusFile, ($Value | ConvertTo-Json -Depth 4), [Text.UTF8Encoding]::new($false)) }

if ($Status)
{
    $last = Read-Status
    $problem = Join-Path $state 'error.txt'
    if (Test-Path -LiteralPath $problem) { 'The last run stopped with an error of the script itself:'; Get-Content -LiteralPath $problem }
    if (-not $last) { 'No master has been verified on this PC yet.'; exit 0 }
    $running = $null
    $free = [Threading.Mutex]::TryOpenExisting('Global\fmu-verify', [ref]$running)
    "master $($last.head): $($last.state.ToUpperInvariant()) at $($last.time), after $($last.seconds) s.$(if ($free) { ' A newer master is being verified now.' })"
    if ($last.state -eq 'red')
    {
        'Commits since the last verified master:'; $last.commits
        'Errors:'; $last.errors
        "Whole output: $($last.log)"
        exit 1
    }
    exit 0
}

if (-not $Main) { $Main = (@(Invoke-Git -C (Join-Path $PSScriptRoot '..') worktree list --porcelain)[0] -replace '^worktree ', '') }
$Main = $Main.Replace('/', '\').TrimEnd('\')
$mutex = New-Object Threading.Mutex($false, 'Global\fmu-verify')
try { if (-not $mutex.WaitOne(0)) { exit 0 } } catch [Threading.AbandonedMutexException] { }
try
{
    $packs = @(Get-ChildItem -LiteralPath (Join-Path $Main 'src') -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName '.git') } | ForEach-Object { $_.Name })
    # A short name: some pack files are close to the longest path Windows takes.
    $work = "$Main-v"
    while ($true)
    {
        # The state to verify: origin's master of the main repository and of every pack.
        $heads = [ordered]@{}
        foreach ($name in @('') + $packs)
        {
            $repository = if ($name) { Join-Path $Main "src\$name" } else { $Main }
            Invoke-Git -C $repository fetch -q origin master | Out-Null
            $heads[$name] = @(Invoke-Git -C $repository rev-parse origin/master)[0]
        }
        $key = ($heads.Values -join ' ')
        $last = Read-Status
        if ($last -and $last.key -eq $key -and $last.state -eq 'red') { break }
        if (-not $last -or $last.key -ne $key)
        {
            foreach ($name in $heads.Keys)
            {
                $source = if ($name) { Join-Path $Main "src\$name" } else { $Main }
                $target = if ($name) { Join-Path $work "src\$name" } else { $work }
                if (-not (Test-Path -LiteralPath (Join-Path $target '.git'))) { Invoke-Git -C $source worktree add -q -f --detach $target $heads[$name] | Out-Null }
                else { Invoke-Git -C $target checkout -q -f --detach $heads[$name] | Out-Null }
            }
            $log = Join-Path $state 'last.log'
            $run = if ($Tasks) { $Tasks -join ' ' } else { 'compileAll' }
            $watch = [Diagnostics.Stopwatch]::StartNew()
            $process = Start-Process -FilePath "$env:ComSpec" -ArgumentList "/c `"`"$work\gradlew.bat`" $run --console=plain --continue --priority=low > `"$log`" 2>&1`"" -WorkingDirectory $work -WindowStyle Hidden -PassThru
            $process.WaitForExit()
            $result = [ordered]@{ key = $key; head = $heads[''].Substring(0, 9); time = (Get-Date -Format 'yyyy-MM-dd HH:mm'); seconds = [int]$watch.Elapsed.TotalSeconds; log = $log }
            if ($process.ExitCode -eq 0) { $result.state = 'green' }
            else
            {
                $result.state = 'red'
                $green = if ($last -and $last.green) { $last.green } else { '' }
                $result.commits = @(if ($green) { Invoke-Git -C $Main log --format='%h %s' "$green..$($heads[''])" | Select-Object -First 30 } else { Invoke-Git -C $Main log -5 --format='%h %s' $heads[''] })
                $lines = @(Get-Content -LiteralPath $log)
                $errors = @($lines | Where-Object { $_ -match 'error:|FAILED|^\* What went wrong|Exception' } | Select-Object -First 40)
                $result.errors = @(if ($errors.Count) { $errors } else { $lines | Select-Object -Last 25 })
            }
            $result.green = if ($result.state -eq 'green') { $heads[''] } elseif ($last) { $last.green } else { '' }
            Remove-Item -LiteralPath (Join-Path $state 'error.txt') -ErrorAction SilentlyContinue
            Write-Status $result
            if ($result.state -ne 'green') { continue }
        }
        # Verified: the main checkout and its packs follow, unless someone's edits there are in the way.
        foreach ($name in $heads.Keys)
        {
            $repository = if ($name) { Join-Path $Main "src\$name" } else { $Main }
            if (@(Invoke-Git -C $repository branch --show-current)[0] -ne 'master') { continue }
            $ErrorActionPreference = 'Continue'
            $null = & git -C $repository merge -q --ff-only $heads[$name] 2>&1
            $ErrorActionPreference = 'Stop'
        }
        # Go on only if origin moved during the run.
        Invoke-Git -C $Main fetch -q origin master | Out-Null
        if (@(Invoke-Git -C $Main rev-parse origin/master)[0] -eq $heads['']) { break }
    }
}
catch
{
    # Nobody watches this process: what stopped it has to be readable afterwards.
    [IO.File]::WriteAllText((Join-Path $state 'error.txt'), "$(Get-Date -Format 'yyyy-MM-dd HH:mm') $_
$($_.ScriptStackTrace)
")
    throw
}
finally { $mutex.ReleaseMutex(); $mutex.Dispose() }
