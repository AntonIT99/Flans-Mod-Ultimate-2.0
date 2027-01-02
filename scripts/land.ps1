<#
.SYNOPSIS
    Brings the finished commits of this worktree and its packs onto master: rebase, check, fast-forward, push.
.EXAMPLE
    powershell -NoProfile -File scripts/land.ps1 -Profile Focused -Task 'Banner editing' -Files 'src/main/java/Example.java' -Tests '*ExampleTest'
    powershell -NoProfile -File scripts/land.ps1 -Checked -Profile Focused -Task 'Banner editing' -Files 'src/main/java/Example.java' -Tests '*ExampleTest'
.DESCRIPTION
    One worktree lands at a time, so master does not move between the check and the merge. The options after those of this
    script go to validate.ps1. Packs with commits of their own are found by themselves and land together with the main repository.
#>
param(
    # The commits have passed this check already: repeat it only if the rebase brings in something new.
    [switch]$Checked,
    # Stay on the branch instead of deleting it and returning to a detached master.
    [switch]$KeepBranch,
    [switch]$NoPush,
    [int]$WaitSeconds = 7200,
    [Parameter(ValueFromRemainingArguments = $true)][string[]]$Validation
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
. (Join-Path $PSScriptRoot 'check-slots.ps1')

function Invoke-Git
{
    # Git reports progress as errors, which Stop would make fatal.
    $ErrorActionPreference = 'Continue'
    $lines = @(& git @args 2>&1 | ForEach-Object { "$_" })
    if ($LASTEXITCODE -ne 0) { throw "git $($args -join ' ') failed: $($lines -join ' ')" }
    $lines
}

function Test-Ancestor([string]$Repository, [string]$Ancestor, [string]$Commit)
{
    & git -C $Repository merge-base --is-ancestor $Ancestor $Commit
    $LASTEXITCODE -eq 0
}

function Assert-Clean($Repositories)
{
    foreach ($repository in $Repositories)
    {
        $changes = @(Invoke-Git -C $repository.Path status --porcelain)
        if ($changes.Count) { throw "Commit the changes in $($repository.Path) first: $($changes -join '; ')" }
    }
}

if (-not $Validation) { throw 'Give the options of validate.ps1 for the check, such as -Profile, -Task, -Files and -Tests.' }
if ($Validation -contains '-Apply') { throw 'Format and commit before landing; -Apply would leave changes behind.' }
if ($Validation -contains 'Quick') { throw 'Quick checks one Minecraft version only. Land with Focused or a heavier profile.' }
$main = (Invoke-Git -C $root worktree list --porcelain | Where-Object { $_ -like 'worktree *' } | Select-Object -First 1).Substring(9)
if ((Resolve-Path -LiteralPath $main).Path -eq $root) { throw 'Run this in a dev worktree. The main checkout only receives commits.' }

$repositories = @([pscustomobject]@{ Path = $root; Main = $main; Branch = $null })
foreach ($directory in @(Get-ChildItem -LiteralPath (Join-Path $root 'src') -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName '.git') }))
{
    $repositories += [pscustomobject]@{ Path = $directory.FullName; Main = (Join-Path $main "src/$($directory.Name)"); Branch = $null }
}
# A landing that repeats no check is a matter of seconds, so the two kinds are timed apart.
$profileAt = [Array]::IndexOf($Validation, '-Profile')
$durationKey = "Landing $(if ($profileAt -ge 0 -and $profileAt + 1 -lt $Validation.Count) { $Validation[$profileAt + 1] })"
$budget = Get-RunBudget $durationKey
$place = Enter-CheckQueue 'landing' 1 "Landing of $(Split-Path $root -Leaf)$(if ($budget) { ", expected about $(Format-Duration $budget.Expected)" })" $WaitSeconds
$savedPriority = $env:FMU_CHECK_PRIORITY
$ranCheck = $false
$clock = [Diagnostics.Stopwatch]::StartNew()
try
{
    [Console]::Error.WriteLine("Landing started $(Get-Date -Format 'HH:mm:ss'), with its check: $(Format-RunBudget $budget). Without one it takes under a minute.")
    Assert-Clean $repositories
    $moved = $false
    foreach ($repository in $repositories)
    {
        $path = $repository.Path
        $branch = "$(Invoke-Git -C $path branch --show-current)"
        if (Test-Ancestor $path HEAD master)
        {
            # Nothing of its own: only keep it up to date. A branch without commits stays as it is.
            if (-not (Test-Ancestor $path master HEAD))
            {
                $moved = $true
                if ($branch) { $null = Invoke-Git -C $path merge -q --ff-only master } else { $null = Invoke-Git -C $path switch -q --detach master }
            }
            continue
        }
        if (-not $branch -or $branch -eq 'master') { throw "$path has commits that are on no feature branch." }
        $repository.Branch = $branch
        if (Test-Ancestor $path master HEAD) { continue }
        $moved = $true
        try { $null = Invoke-Git -C $path rebase master }
        catch
        {
            $problem = $_.Exception.Message
            try { $null = Invoke-Git -C $path rebase --abort } catch { }
            throw "Rebase $branch in $path on master yourself, then land again. $problem"
        }
        "Rebased $branch in $path"
    }
    $landing = @($repositories | Where-Object { $_.Branch })
    if (-not $landing.Count) { throw 'Nothing to land: no repository has commits that master lacks.' }

    if ($moved -or -not $Checked)
    {
        $ranCheck = $true
        $env:FMU_CHECK_PRIORITY = 'landing'
        & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'validate.ps1') @Validation
        if ($LASTEXITCODE -ne 0) { throw "The check failed ($LASTEXITCODE); nothing was landed." }
        Assert-Clean $repositories
    }
    else { 'master has not moved since the check; it is not repeated.' }

    # Everything that can stop a merge is looked at before the first one, so that no pack lands without its main commit.
    foreach ($repository in $landing)
    {
        if ("$(Invoke-Git -C $repository.Main branch --show-current)" -ne 'master') { throw "$($repository.Main) is not on master; nothing was landed." }
        if (-not (Test-Ancestor $repository.Path master HEAD)) { throw "master moved in $($repository.Main) although the landing queue was held; land again." }
        $edited = @(Invoke-Git -C $repository.Main status --porcelain | ForEach-Object { $_.Substring(3).Trim('"') })
        $blocked = @(Invoke-Git -C $repository.Path diff --name-only master HEAD | Where-Object { $edited -contains $_ })
        if ($blocked.Count) { throw "Uncommitted edits in $($repository.Main) block the merge, nothing was landed: $($blocked -join ', ')" }
    }
    # Packs first: a main commit may need them.
    foreach ($repository in @($landing | Sort-Object { $_.Path -eq $root }))
    {
        $null = Invoke-Git -C $repository.Main merge --ff-only $repository.Branch
        "Landed $($repository.Branch) in $($repository.Main): $(Invoke-Git -C $repository.Main log -1 --format='%h %s')"
    }
    if (-not $NoPush) { foreach ($repository in $landing) { $null = Invoke-Git -C $repository.Main push origin master } }
    if (-not $KeepBranch)
    {
        foreach ($repository in $landing)
        {
            $null = Invoke-Git -C $repository.Path switch -q --detach master
            $null = Invoke-Git -C $repository.Path branch -d $repository.Branch
        }
    }
    if ($ranCheck) { Save-RunDuration $durationKey $clock.Elapsed.TotalSeconds }
}
finally
{
    $env:FMU_CHECK_PRIORITY = $savedPriority
    $place.Dispose()
}
