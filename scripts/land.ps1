<#
.SYNOPSIS
    Pushes the commits of this worktree and its packs to master on origin. The push is the only lock: nothing queues and nothing is checked here.
.EXAMPLE
    powershell -NoProfile -File scripts/land.ps1 -Start banner-editing    # before the first edit: newest master, on a branch
    powershell -NoProfile -File scripts/land.ps1                          # after the commit: rebase, push, free the worktree
.DESCRIPTION
    If origin has moved, the commits are rebased and pushed again. Afterwards the worktree is back on a detached master, and
    scripts/verify.ps1 starts in the background: it compiles the newest master and moves the main checkout to it when that passes.
    The tests run on GitHub.
#>
param(
    # Take this worktree for a task: fetch, then a branch of this name at origin's master, the packs detached at theirs.
    [string]$Start,
    # Stay on the branch after the push.
    [switch]$KeepBranch,
    # Only fetch and put a free worktree on origin's master.
    [switch]$SyncOnly,
    # Options of the earlier landing, accepted so that old commands still work.
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$Ignored
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

function Invoke-Git
{
    # Git reports progress as errors, which Stop would make fatal.
    $ErrorActionPreference = 'Continue'
    $lines = @(& git @args 2>&1 | ForEach-Object { "$_" })
    if ($LASTEXITCODE -ne 0) { throw "git $($args -join ' ') failed: $($lines -join ' ')" }
    $lines
}
function Test-Git
{
    $ErrorActionPreference = 'Continue'
    $null = & git @args 2>&1
    $LASTEXITCODE -eq 0
}

# The same git command in every repository at the same time: asked one after another, they take minutes on a busy PC.
# Returns the output lines of each repository by its path.
function Invoke-GitEverywhere([string]$Arguments)
{
    $running = foreach ($repository in $repositories)
    {
        $start = New-Object Diagnostics.ProcessStartInfo 'git', "-C `"$repository`" $Arguments"
        $start.UseShellExecute = $false
        $start.CreateNoWindow = $true
        $start.RedirectStandardOutput = $true
        $start.RedirectStandardError = $true
        $process = [Diagnostics.Process]::Start($start)
        @{ Repository = $repository; Process = $process; Output = $process.StandardOutput.ReadToEndAsync(); Errors = $process.StandardError.ReadToEndAsync() }
    }
    $results = @{}
    $problems = @()
    foreach ($run in $running)
    {
        $run.Process.WaitForExit()
        $results[$run.Repository] = @($run.Output.Result -split "`r?`n" | Where-Object { $_ })
        if ($run.Process.ExitCode -ne 0) { $problems += "git $Arguments failed in $($run.Repository): $($run.Errors.Result.Trim())" }
    }
    if ($problems.Count) { throw ($problems -join "`n") }
    $results
}

# Packs first, so that the main commit never reaches origin before the pack commit it needs.
$repositories = @(Get-ChildItem -LiteralPath (Join-Path $root 'src') -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName '.git') } | ForEach-Object { $_.FullName }) + @($root)
$main = (@(Invoke-Git -C $root worktree list --porcelain)[0] -replace '^worktree ', '').Replace('/', '\')
if ($root -eq $main) { throw 'This is the main checkout, which only follows verified commits. Work and push from a dev worktree.' }
$changes = Invoke-GitEverywhere 'status --porcelain'
foreach ($repository in $repositories)
{
    if ($changes[$repository].Count) { throw "Uncommitted changes in $repository. Commit them, or remove them if they are not yours to keep." }
}
Invoke-GitEverywhere 'fetch -q origin master' | Out-Null

if ($Start -or $SyncOnly)
{
    foreach ($repository in $repositories)
    {
        if (@(Invoke-Git -C $repository rev-list origin/master..HEAD).Count) { throw "$repository holds commits that are not on origin's master: the worktree is not free." }
        if ($Start -and $repository -eq $root) { Invoke-Git -C $repository switch -q -c $Start origin/master | Out-Null }
        else { Invoke-Git -C $repository switch -q --detach origin/master | Out-Null }
    }
    if ($Start)
    {
        # Compiles the new state now, so that the first check of the task finds Gradle running and little left to do. The same tasks and
        # options as in validate.ps1, which waits for this process instead of starting a second Gradle beside it.
        . (Join-Path $PSScriptRoot 'validation-scope.ps1')
        $project = @(Get-ValidationProjects $root)[0]
        $null = New-Item -ItemType Directory -Force (Join-Path $root '.gradle')
        $warmUp = Start-Process -FilePath "$env:ComSpec" -ArgumentList "/c `"`"$root\gradlew.bat`" :spotlessApply $($project.Path):compileJava -q --console=plain > `"$root\.gradle\warm-up.log`" 2>&1`"" -WorkingDirectory $root -WindowStyle Hidden -PassThru
        [IO.File]::WriteAllText((Join-Path $root '.gradle/warm-up.pid'), "$($warmUp.Id)")
    }
    "Ready on $(Invoke-Git -C $root log -1 --format='%h %s')$(if ($Start) { ", branch $Start" })."
    exit 0
}

$pushed = @()
foreach ($repository in $repositories)
{
    for ($attempt = 1; ; $attempt++)
    {
        if ($attempt -gt 1) { Invoke-Git -C $repository fetch -q origin master | Out-Null }
        $count = @(Invoke-Git -C $repository rev-list origin/master..HEAD).Count
        if (-not $count) { break }
        if (-not (Test-Git -C $repository rebase -q origin/master))
        {
            $conflicts = @(Invoke-Git -C $repository diff --name-only --diff-filter=U) -join ', '
            Test-Git -C $repository rebase --abort | Out-Null
            throw "Your commits in $repository conflict with master in: $conflicts. Rebase on origin/master, resolve, compile and run this again."
        }
        if (Test-Git -C $repository push -q origin HEAD:master)
        {
            $pushed += "$(Split-Path $repository -Leaf) +$count"
            break
        }
        if ($attempt -ge 5) { throw "origin refused the push of $repository five times." }
    }
}
if (-not $KeepBranch)
{
    foreach ($repository in $repositories)
    {
        $branch = @(Invoke-Git -C $repository branch --show-current)[0]
        Invoke-Git -C $repository switch -q --detach origin/master | Out-Null
        if ($branch -and $branch -ne 'master') { Invoke-Git -C $repository branch -q -D $branch | Out-Null }
    }
}
if (-not $pushed.Count) { 'Nothing to push: every commit is on master already.'; exit 0 }
Start-Process -FilePath powershell -ArgumentList @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$(Join-Path $PSScriptRoot 'verify.ps1')`"", '-Main', "`"$main`"") -WindowStyle Hidden
"Pushed to master: $($pushed -join ', '). It is compiled in the background, see scripts/verify.ps1 -Status; the tests run on GitHub."
