# Exercises the machine-wide queues and the landing with throwaway repositories and a fake check; no Gradle is started.
$ErrorActionPreference = 'Stop'
$fixture = Join-Path (Split-Path $PSScriptRoot -Parent) ('.gradle/check-slots-' + [Guid]::NewGuid().ToString('N'))
$env:FMU_CHECK_DIRECTORY = Join-Path $fixture 'queue'
$null = New-Item -ItemType Directory -Force $env:FMU_CHECK_DIRECTORY
[IO.File]::WriteAllText("$env:FMU_CHECK_DIRECTORY/settings.json", '{ "Slots": 2, "Cores": 5 }')
. (Join-Path $PSScriptRoot 'check-slots.ps1')
function Assert([bool]$Condition, [string]$Message) { if (-not $Condition) { throw $Message } }

$limits = Get-CheckLimits
Assert ($limits.Slots -eq 2 -and $limits.Cores -eq 5) 'The settings were ignored'
$first = Enter-CheckQueue 'check' 2 'first' 1
Assert (Test-CheckPlaceFree 'check' 2) 'The second slot was not free'
$second = Enter-CheckQueue 'check' 2 'second' 1
Assert (-not (Test-CheckPlaceFree 'check' 2)) 'A third check found a slot'
Assert ((Get-CheckHolders 'check') -join ' ' -match 'first.*second') 'The holders are not readable'
$timedOut = $false
try { $null = Enter-CheckQueue 'check' 2 'third' 1 } catch { $timedOut = $_.Exception.Message -match 'Timed out' }
Assert $timedOut 'A full queue did not time out'
Assert (-not @(Get-CheckTickets 'check').Count) 'The ticket of the timed-out check stayed'
[IO.File]::WriteAllText("$env:FMU_CHECK_DIRECTORY/check-0-0000000000000000001-1.ticket", '')
$first.Dispose()
$again = Enter-CheckQueue 'check' 2 'after a stale ticket' 2
$again.Dispose()
$second.Dispose()
'PASS: limited slots, readable holders, timeout, and recovery from stale tickets'

# Time budgets: the kind of a run ignores filters and files, and the expectation follows the runs that passed.
$key = Get-DurationKey 'Gradle' @(':b:test', '--rerun', '--tests', '*OneTest', ':a:compileJava', '--init-script', 'scope.gradle')
Assert ($key -eq 'Gradle :a:compileJava :b:test') "Unexpected kind of run: $key"
Assert ($key -eq (Get-DurationKey 'Gradle' @(':a:compileJava', ':b:test', '--tests', '*OtherTest'))) 'Another test filter made another kind of run'
Assert ($null -eq (Get-RunBudget $key)) 'A run without history has a budget'
Assert ((Format-RunBudget $null) -match 'no earlier run') 'A missing budget is not said'
foreach ($seconds in 100, 300, 120) { Save-RunDuration $key $seconds }
$budget = Get-RunBudget $key
Assert ($budget.Expected -eq 120 -and $budget.Runs -eq 3) "Expected the median of three runs, got $($budget.Expected) of $($budget.Runs)"
Assert ($budget.Limit -eq 360) "The limit does not cover the slowest run: $($budget.Limit)"
Save-RunDuration 'Data' 10
Assert ((Get-RunBudget 'Data').Limit -eq 130) 'A short run is overdue too early'
Assert ((Format-RunBudget $budget) -eq 'expected about 2 min (3 earlier runs), look into it after 6 min') "Unexpected wording: $(Format-RunBudget $budget)"
Assert ((Format-Duration 45) -eq '45 s' -and (Format-Duration 5400) -eq '1 h 30 min') 'Durations are not readable'
Assert (-not @(Get-CheckTickets 'check').Count -and -not @(Get-CheckHolders 'check').Count) 'The history counts as a ticket or a holder'
'PASS: time budgets from earlier runs'
# Order: a landing overtakes waiting checks, which otherwise run in the order they came. A killed holder frees its slot.
[IO.File]::WriteAllText("$fixture/waiter.ps1", @'
param([string]$Name, [string]$Priority, [int]$Hold)
$env:FMU_CHECK_PRIORITY = $Priority
. '__SLOTS__'
$place = Enter-CheckQueue 'order' 1 $Name 600
[IO.File]::WriteAllText("$env:FMU_CHECK_DIRECTORY/$Name.started", [DateTime]::UtcNow.Ticks)
Start-Sleep -Seconds $Hold
$place.Dispose()
'@.Replace('__SLOTS__', (Join-Path $PSScriptRoot 'check-slots.ps1')))
function Start-Waiter([string]$Name, [string]$Priority, [int]$Hold)
{
    Start-Process powershell -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$fixture/waiter.ps1`" -Name $Name -Priority $Priority -Hold $Hold" -PassThru -WindowStyle Hidden
}
function Wait-For([scriptblock]$Condition, [string]$Message)
{
    $clock = [Diagnostics.Stopwatch]::StartNew()
    while (-not (& $Condition)) { if ($clock.Elapsed.TotalSeconds -gt 240) { throw $Message }; Start-Sleep -Milliseconds 100 }
}
$holder = Start-Waiter holder none 120
Wait-For { Test-Path "$env:FMU_CHECK_DIRECTORY/holder.started" } 'The holder did not start'
$one = Start-Waiter one none 0
Wait-For { @(Get-CheckTickets 'order').Count -eq 1 } 'The first waiter took no ticket'
$two = Start-Waiter two none 0
Wait-For { @(Get-CheckTickets 'order').Count -eq 2 } 'The second waiter took no ticket'
$landing = Start-Waiter landing landing 0
Wait-For { @(Get-CheckTickets 'order').Count -eq 3 } 'The landing took no ticket'
Stop-Process -Id $holder.Id -Force
foreach ($process in $one, $two, $landing) { Assert $process.WaitForExit(240000) 'A waiter did not finish after the holder was killed' }
$times = 'landing', 'one', 'two' | ForEach-Object { [long][IO.File]::ReadAllText("$env:FMU_CHECK_DIRECTORY/$_.started") }
Assert ($times[0] -lt $times[1] -and $times[1] -lt $times[2]) 'The queue lost its order'
'PASS: first come first served, landings first, and a killed holder frees its slot'

# A main repository with a nested pack, each with a worktree, like a dev worktree.
function Invoke-FixtureGit { $ErrorActionPreference = 'Continue'; & git -c user.name=Fixture -c user.email=fixture@example.invalid -c commit.gpgSign=false -c core.hooksPath=.git/hooks @args 2>&1 | Out-Null; if ($LASTEXITCODE -ne 0) { throw "git $args" } }
$main = "$fixture/main"
$dev = "$fixture/dev"
$pack = "$main/src/pack"
$null = New-Item -ItemType Directory -Force "$main/scripts", $pack
foreach ($name in 'land.ps1', 'check-slots.ps1') { Copy-Item -LiteralPath (Join-Path $PSScriptRoot $name) -Destination "$main/scripts" }
[IO.File]::WriteAllText("$main/scripts/validate.ps1", "Add-Content -LiteralPath '$fixture/checks.log' (`$args -join ' ')`nif (Test-Path '$fixture/fail') { exit 3 }`n")
[IO.File]::WriteAllText("$main/.gitignore", "/src/pack/`n")
# A check during which another PC lands: it pushes a commit of the clone $fixture/other to origin.
Add-Content -LiteralPath "$main/scripts/validate.ps1" -Value "if (Test-Path '$fixture/land-elsewhere') { [IO.File]::Delete('$fixture/land-elsewhere'); Set-Content '$fixture/other/during.txt' x; git -C '$fixture/other' add during.txt; git -C '$fixture/other' -c user.name=Fixture -c user.email=fixture@example.invalid -c commit.gpgSign=false commit -q -m during; git -C '$fixture/other' push -q origin master 2>&1 | Out-Null }"
# A check during which another worktree lands.
Add-Content -LiteralPath "$main/scripts/validate.ps1" -Value "if (Test-Path '$fixture/land-meanwhile') { `$file = (Get-Content '$fixture/land-meanwhile').Trim(); Remove-Item '$fixture/land-meanwhile'; Set-Content ('$main/' + `$file) x; git -C '$main' add `$file; git -C '$main' -c core.hooksPath=.git/hooks commit -q -m `$file }; exit 0"
foreach ($repository in $main, $pack)
{
    Invoke-FixtureGit init -q -b master $repository
    foreach ($setting in 'user.name=Fixture', 'user.email=fixture@example.invalid', 'commit.gpgSign=false') { $key, $value = $setting.Split('='); Invoke-FixtureGit -C $repository config $key $value }
    [IO.File]::WriteAllText("$repository/base.txt", "base`n")
    Invoke-FixtureGit -C $repository add -A
    Invoke-FixtureGit -C $repository commit -q -m base
    Invoke-FixtureGit init -q --bare "$repository-origin"
    Invoke-FixtureGit -C $repository remote add origin "$repository-origin"
}
[IO.File]::WriteAllText("$main/.git/info/exclude", "/src/`n")
Invoke-FixtureGit -C $main worktree add -q --detach $dev master
Invoke-FixtureGit -C $pack worktree add -q --detach "$dev/src/pack" master
function Add-Commit([string]$Repository, [string]$File) { [IO.File]::WriteAllText("$Repository/$File", "$File`n"); Invoke-FixtureGit -C $Repository add $File; Invoke-FixtureGit -C $Repository commit -q -m $File }
function Start-Landing([string[]]$Options, [string]$Profile = 'Focused')
{
    $ErrorActionPreference = 'Continue'
    $script:landingOutput = @(& powershell -NoProfile -ExecutionPolicy Bypass -File "$dev/scripts/land.ps1" @Options -Profile $Profile -Task 'two words' 2>&1 | ForEach-Object { "$_" }) -join "`n"
    $LASTEXITCODE
}
function Get-Checks { @(Get-Content "$fixture/checks.log" -ErrorAction SilentlyContinue).Count }
function Get-Commit([string]$Repository, [string]$Name) { & git -C $Repository rev-parse $Name }

Invoke-FixtureGit -C $dev switch -q -c feature
Invoke-FixtureGit -C "$dev/src/pack" switch -q -c feature
Add-Commit $dev feature.txt
Add-Commit "$dev/src/pack" pack.txt
Assert ((Start-Landing @('-Checked')) -eq 0) "Landing failed: $landingOutput"
Assert ((Get-Checks) -eq 0) 'An unchanged, checked commit was checked again'
Assert ((Test-Path "$main/feature.txt") -and (Test-Path "$pack/pack.txt")) 'The commits did not reach the main checkout'
Assert ((Get-Commit $main master) -eq (Get-Commit "$main-origin" master) -and (Get-Commit $pack master) -eq (Get-Commit "$pack-origin" master)) 'master was not pushed'
Assert (-not (& git -C $dev branch --show-current) -and -not (& git -C $dev branch --list feature)) 'The branch was not cleaned up'

Invoke-FixtureGit -C $dev switch -q -c second
Add-Commit $dev second.txt
Add-Commit $main other.txt
[IO.File]::WriteAllText("$fixture/fail", '')
$before = Get-Commit $main master
Assert ((Start-Landing @('-Checked')) -ne 0) 'A failed check landed'
Assert ((Get-Checks) -eq 1 -and (Get-Commit $main master) -eq $before) 'A moved master was not checked again, or the failed check changed it'
Remove-Item "$fixture/fail"
[IO.File]::WriteAllText("$main/second.txt", 'edit of someone else')
Assert ((Start-Landing @()) -ne 0 -and $landingOutput -match 'block the merge' -and (Get-Commit $main master) -eq $before) 'Edits in the main checkout were not respected'
Remove-Item "$main/second.txt"
Assert ((Start-Landing @('-KeepBranch')) -eq 0 -and (& git -C $dev branch --show-current) -eq 'second') "Landing with a kept branch failed: $landingOutput"
Assert ((Get-Content "$fixture/checks.log" -Tail 1) -match '-Profile Focused -Task two words') 'The options of the check were not forwarded'

# The full check runs before the queue, and only a short one in it if something to build has landed meanwhile.
foreach ($case in @{ File = 'landed.txt'; Checks = 2 }, @{ File = 'landed.md'; Checks = 1 })
{
    Add-Commit $dev "own-$($case.Checks).txt"
    [IO.File]::WriteAllText("$fixture/land-meanwhile", $case.File)
    $count = Get-Checks
    Assert ((Start-Landing @('-KeepBranch') 'Analysis') -eq 0) "Landing after $($case.File) failed: $landingOutput"
    Assert ((Get-Checks) - $count -eq $case.Checks) "$($case.File) landed meanwhile, but $((Get-Checks) - $count) checks ran"
    $ran = @(Get-Content "$fixture/checks.log" -Tail $case.Checks)
    Assert ($ran[0] -match 'Profile Analysis' -and ($case.Checks -eq 1 -or $ran[1] -match 'Profile Focused')) "Wrong checks: $ran"
    Assert ((Test-Path "$main/own-$($case.Checks).txt") -and (Test-Path "$main/$($case.File)")) 'A commit is missing on master'
}
Add-Commit $dev waiting.txt
$occupied = Enter-CheckQueue 'landing' 1 'Fixture' 5
$count = Get-Checks
$early = Start-Process powershell -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$dev/scripts/land.ps1`" -KeepBranch -Profile Focused -Task early" -PassThru -WindowStyle Hidden
$null = $early.Handle
$clock = [Diagnostics.Stopwatch]::StartNew()
while (-not @(Get-CheckTickets 'landing').Count) { if ($clock.Elapsed.TotalSeconds -gt 120) { throw 'The landing did not queue' }; Start-Sleep -Milliseconds 100 }
Assert ((Get-Checks) -eq $count + 1) 'The full check waited for the landing queue'
$occupied.Dispose()
Assert ($early.WaitForExit(120000) -and $early.ExitCode -eq 0 -and (Get-Checks) -eq $count + 1 -and (Test-Path "$main/waiting.txt")) 'The waiting landing failed or checked twice'

# Another PC lands through origin: its commits are taken over during the turn, also when they arrive during the short check.
$other = "$fixture/other"
Invoke-FixtureGit clone -q -b master "$main-origin" $other
function Add-Elsewhere([string]$File) { Invoke-FixtureGit -C $other pull -q --ff-only origin master; Add-Commit $other $File; Invoke-FixtureGit -C $other push -q origin master }
function Assert-Landed([string[]]$Files, [string]$Message)
{
    Assert (-not @($Files | Where-Object { -not (Test-Path "$main/$_") }).Count -and (Get-Commit $main master) -eq (Get-Commit "$main-origin" master)) "${Message}: $landingOutput"
}
Add-Commit $dev third.txt
Add-Elsewhere elsewhere.txt
$count = Get-Checks
Assert ((Start-Landing @('-Checked', '-KeepBranch')) -eq 0) "Landing after another PC failed: $landingOutput"
Assert ((Get-Checks) -eq $count + 1) 'Commits of another PC were taken over without a short check'
Assert-Landed @('third.txt', 'elsewhere.txt') 'The main checkout and origin do not hold both landings'

Add-Commit $dev fourth.txt
Add-Elsewhere before.txt
[IO.File]::WriteAllText("$fixture/land-elsewhere", '')
$count = Get-Checks
Assert ((Start-Landing @('-Checked', '-KeepBranch')) -eq 0) "Landing while another PC landed failed: $landingOutput"
Assert ((Get-Checks) -eq $count + 2) 'A landing of another PC during the short check did not start the turn again'
Assert-Landed @('fourth.txt', 'before.txt', 'during.txt') 'A landing of another PC during the short check was lost'

Add-Elsewhere sync.txt
Assert ((Start-Landing @('-SyncOnly')) -eq 0 -and (Test-Path "$main/sync.txt")) "The main checkout was not updated from origin: $landingOutput"
[IO.File]::WriteAllText("$main/later.txt", 'edit of someone else')
Add-Elsewhere later.txt
$before = Get-Commit $main master
Assert ((Start-Landing @('-SyncOnly')) -ne 0 -and $landingOutput -match 'block the update' -and (Get-Commit $main master) -eq $before) 'An update from origin overwrote edits in the main checkout'
Remove-Item "$main/later.txt"
Assert ((Start-Landing @('-SyncOnly')) -eq 0 -and (Test-Path "$main/later.txt")) "The update from origin did not follow once the edit was gone: $landingOutput"
Invoke-FixtureGit -C $dev merge -q --ff-only master

[IO.File]::WriteAllText("$main/base.txt", "main`n"); Invoke-FixtureGit -C $main commit -q -am main
[IO.File]::WriteAllText("$dev/base.txt", "dev`n"); Invoke-FixtureGit -C $dev commit -q -am dev
$own = Get-Commit $dev HEAD
Assert ((Start-Landing @()) -ne 0 -and (Get-Commit $dev HEAD) -eq $own -and -not (& git -C $dev status --porcelain)) 'A conflict was not rolled back'
'PASS: landing of a pack with its main commit, full checks before the queue, a short one after a rebase, refusals without side effects, push and clean-up'
Remove-Item -LiteralPath $fixture -Recurse -Force
