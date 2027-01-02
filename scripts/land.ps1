<#
.SYNOPSIS
    Brings the finished commits of this worktree and its packs onto master: rebase, check, update from origin, push, fast-forward.
.EXAMPLE
    powershell -NoProfile -File scripts/land.ps1 -Profile Focused -Task 'Banner editing' -Files 'src/main/java/Example.java' -Tests '*ExampleTest'
    powershell -NoProfile -File scripts/land.ps1 -Checked -Profile Focused -Task 'Banner editing' -Files 'src/main/java/Example.java' -Tests '*ExampleTest'
    powershell -NoProfile -File scripts/land.ps1 -SyncOnly
.DESCRIPTION
    The check of the commits runs before the landing queue, at the same time as those of other worktrees. One worktree lands at a time.
    If master has moved since the check, a short one runs there: compilation and the selected tests, without SonarLint or inspections.
    Other PCs land through origin: during its turn a landing first takes over what origin has, and starts its turn again if origin moves
    before its push. The options after those of this script go to validate.ps1. Packs with commits of their own are found by themselves and land together with the main repository.
#>
param(
    # The commits have passed this check already: only the short one runs, if the rebase brings in something new.
    [switch]$Checked,
    # Stay on the branch instead of deleting it and returning to a detached master.
    [switch]$KeepBranch,
    # Neither asks origin nor pushes: for tests and work without a network.
    [switch]$NoPush,
    # Only bring master of the main checkout and its packs up to origin, as before taking a dev worktree.
    [switch]$SyncOnly,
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

# What origin has and master of the main checkout lacks: $true if there is something, after a fetch.
function Test-OriginAhead($Repository)
{
    $null = Invoke-Git -C $Repository.Main fetch -q origin
    & git -C $Repository.Main rev-parse -q --verify refs/remotes/origin/master | Out-Null
    # An origin without master has nothing to take over.
    if ($LASTEXITCODE -ne 0) { return $false }
    -not (Test-Ancestor $Repository.Main origin/master master)
}

# Takes over what another PC has landed. Only during the turn in the landing queue, since it moves master of the main checkout.
function Sync-Master($Repository)
{
    if (-not (Test-OriginAhead $Repository)) { return }
    $mainPath = $Repository.Main
    if (-not (Test-Ancestor $mainPath master origin/master)) { throw "master in $mainPath and on origin have both moved on. Bring them together by hand; nothing was changed." }
    if ("$(Invoke-Git -C $mainPath branch --show-current)" -ne 'master') { throw "$mainPath is not on master; it was not updated from origin." }
    $edited = @(Invoke-Git -C $mainPath status --porcelain | ForEach-Object { $_.Substring(3).Trim('"') })
    $blocked = @(Invoke-Git -C $mainPath diff --name-only master origin/master | Where-Object { $edited -contains $_ })
    if ($blocked.Count) { throw "Uncommitted edits in $mainPath block the update from origin, nothing was changed: $($blocked -join ', ')" }
    $null = Invoke-Git -C $mainPath merge -q --ff-only origin/master
    [Console]::Error.WriteLine("Updated $mainPath from origin: $(Invoke-Git -C $mainPath log -1 --format='%h %s')")
}

if (-not $SyncOnly)
{
    if (-not $Validation) { throw 'Give the options of validate.ps1 for the check, such as -Profile, -Task, -Files and -Tests.' }
    if ($Validation -contains '-Apply') { throw 'Format and commit before landing; -Apply would leave changes behind.' }
    if ($Validation -contains 'Quick') { throw 'Quick checks one Minecraft version only. Land with Focused or a heavier profile.' }
}
$main = (Invoke-Git -C $root worktree list --porcelain | Where-Object { $_ -like 'worktree *' } | Select-Object -First 1).Substring(9)
if (-not $SyncOnly -and (Resolve-Path -LiteralPath $main).Path -eq $root) { throw 'Run this in a dev worktree. The main checkout only receives commits.' }

$repositories = @([pscustomobject]@{ Path = $root; Main = $main; Branch = $null })
foreach ($directory in @(Get-ChildItem -LiteralPath (Join-Path $root 'src') -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName '.git') }))
{
    $repositories += [pscustomobject]@{ Path = $directory.FullName; Main = (Join-Path $main "src/$($directory.Name)"); Branch = $null }
}
if ($SyncOnly)
{
    # Behind a landing there is nothing to do: it takes over origin itself, and master must not move under it.
    try { $place = Enter-CheckQueue 'landing' 1 "Update of master from origin in $(Split-Path $root -Leaf)" ([Math]::Min($WaitSeconds, 60)) }
    catch { 'A landing is running on this PC; it updates master from origin itself.'; exit 0 }
    try { foreach ($repository in $repositories) { Sync-Master $repository } }
    finally { $place.Dispose() }
    exit 0
}
# Brings the worktree up to master. True if that brought in anything that can affect a build.
function Update-Repositories
{
    $moved = $false
    foreach ($repository in $repositories)
    {
        $path = $repository.Path
        $branch = "$(Invoke-Git -C $path branch --show-current)"
        $own = -not (Test-Ancestor $path HEAD master)
        if ($own)
        {
            if (-not $branch -or $branch -eq 'master') { throw "$path has commits that are on no feature branch." }
            $repository.Branch = $branch
        }
        if (Test-Ancestor $path master HEAD) { continue }
        if (@(Invoke-Git -C $path diff --name-only HEAD...master | Where-Object { $_ -notmatch '\.(md|ps1)"?$' }).Count) { $moved = $true }
        if (-not $own)
        {
            # Nothing of its own: only keep it up to date. A branch without commits stays as it is.
            if ($branch) { $null = Invoke-Git -C $path merge -q --ff-only master } else { $null = Invoke-Git -C $path switch -q --detach master }
            continue
        }
        try { $null = Invoke-Git -C $path rebase master }
        catch
        {
            $problem = $_.Exception.Message
            try { $null = Invoke-Git -C $path rebase --abort } catch { }
            throw "Rebase $branch in $path on master yourself, then land again. $problem"
        }
        [Console]::Error.WriteLine("Rebased $branch in $path")
    }
    if (-not @($repositories | Where-Object { $_.Branch }).Count) { throw 'Nothing to land: no repository has commits that master lacks.' }
    $moved
}

function Invoke-Check([string[]]$Options)
{
    & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'validate.ps1') @Options | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "The check failed ($LASTEXITCODE); nothing was landed." }
    Assert-Clean $repositories
}

function Get-Heads { @($repositories | ForEach-Object { Invoke-Git -C $_.Path rev-parse HEAD }) -join ' ' }

$checkedHeads = $null
if (-not $Checked)
{
    Assert-Clean $repositories
    $null = Update-Repositories
    $heads = Get-Heads
    Invoke-Check $Validation
    $checkedHeads = $heads
}

# What the full check looks for beyond compilation and the selected tests does not depend on the commits of others.
$shortCheck = @($Validation)
$profileAt = [Array]::IndexOf($shortCheck, '-Profile')
if ($profileAt -ge 0 -and $profileAt + 1 -lt $shortCheck.Count -and $shortCheck[$profileAt + 1] -in @('Analysis', 'Deep')) { $shortCheck[$profileAt + 1] = 'Focused' }
$durationKey = "Landing with a short check, $(if ($profileAt -ge 0 -and $profileAt + 1 -lt $shortCheck.Count) { $shortCheck[$profileAt + 1] })"
$budget = Get-RunBudget $durationKey
$place = Enter-CheckQueue 'landing' 1 "Landing of $(Split-Path $root -Leaf)$(if ($budget) { ", expected about $(Format-Duration $budget.Expected)" })" $WaitSeconds
$savedPriority = $env:FMU_CHECK_PRIORITY
$ranCheck = $false
$clock = [Diagnostics.Stopwatch]::StartNew()
try
{
    [Console]::Error.WriteLine("Landing started $(Get-Date -Format 'HH:mm:ss'), with a short check: $(Format-RunBudget $budget). Without one it takes under a minute.")
    Assert-Clean $repositories
    # Commits added while it waited have not been checked either.
    $added = $checkedHeads -and $checkedHeads -ne (Get-Heads)
    for ($attempt = 1; ; $attempt++)
    {
        # Another PC may have landed: its commits come first, and ours are rebased on them.
        if (-not $NoPush) { foreach ($repository in $repositories) { Sync-Master $repository } }
        $moved = Update-Repositories
        $landing = @($repositories | Where-Object { $_.Branch })

        if ($moved -or $added)
        {
            $ranCheck = $true
            $added = $false
            $env:FMU_CHECK_PRIORITY = 'landing'
            Invoke-Check $shortCheck
        }
        else { 'master has brought nothing new to build since the check; it is not repeated.' }
        if (-not $NoPush -and @($repositories | Where-Object { Test-OriginAhead $_ }).Count)
        {
            if ($attempt -ge 3) { throw 'origin moved during each of three turns; nothing was landed. Land again when the other PC is done.' }
            'Another PC landed meanwhile: taking its commits over.'
            continue
        }

        # Everything that can stop a merge is looked at before the first one, so that no pack lands without its main commit.
        foreach ($repository in $landing)
        {
            if ("$(Invoke-Git -C $repository.Main branch --show-current)" -ne 'master') { throw "$($repository.Main) is not on master; nothing was landed." }
            if (-not (Test-Ancestor $repository.Path master HEAD)) { throw "master moved in $($repository.Main) although the landing queue was held; land again." }
            $edited = @(Invoke-Git -C $repository.Main status --porcelain | ForEach-Object { $_.Substring(3).Trim('"') })
            $blocked = @(Invoke-Git -C $repository.Path diff --name-only master HEAD | Where-Object { $edited -contains $_ })
            if ($blocked.Count) { throw "Uncommitted edits in $($repository.Main) block the merge, nothing was landed: $($blocked -join ', ')" }
        }
        # Packs first: a main commit may need them. The push comes before the merge, because only origin can refuse.
        $refused = $false
        if (-not $NoPush)
        {
            foreach ($repository in @($landing | Sort-Object { $_.Path -eq $root }))
            {
                try { $null = Invoke-Git -C $repository.Path push origin HEAD:master }
                catch
                {
                    if ($attempt -ge 3 -or $_.Exception.Message -notmatch 'rejected|fetch first|non-fast-forward') { throw }
                    $refused = $true
                    break
                }
            }
        }
        if ($refused) { 'Another PC landed just before the push: taking its commits over.'; continue }
        foreach ($repository in @($landing | Sort-Object { $_.Path -eq $root }))
        {
            $null = Invoke-Git -C $repository.Main merge --ff-only $repository.Branch
            "Landed $($repository.Branch) in $($repository.Main): $(Invoke-Git -C $repository.Main log -1 --format='%h %s')"
        }
        break
    }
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
