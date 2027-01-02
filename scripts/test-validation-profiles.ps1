# Policy and scope regression tests with fake Gradle; no IDE, Java build, or Minecraft is launched.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$fixture = Join-Path $root ('.gradle/validation-profiles-' + [Guid]::NewGuid().ToString('N'))
# Queues of its own, so that the test neither waits for real checks nor takes their slots.
$env:FMU_CHECK_DIRECTORY = Join-Path $fixture 'queue'
$null = New-Item -ItemType Directory -Force "$fixture/scripts", "$fixture/src/main/java", "$fixture/src/test/java", "$fixture/src/custom/java",
    "$fixture/versions/1.20.1/src/main/java", "$fixture/versions/1.21.1/src/main/java", "$fixture/versions/1.21.1/src/test/java", "$fixture/versions/1.21.1/src/moved", "$fixture/src/moved/java", "$fixture/src/custom/versions/1.21.1/java"
foreach ($name in @('validate.ps1', 'check-slots.ps1', 'run-validation.ps1', 'validation-process.ps1', 'validation-scope.ps1', 'validation-data.ps1', 'validation-reports.ps1'))
{
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot $name) -Destination "$fixture/scripts/$name"
}
[IO.File]::WriteAllText("$fixture/README.md", "# Fixture`n")
[IO.File]::WriteAllText("$fixture/src/main/java/Example.java", 'class Example {}')
[IO.File]::WriteAllText("$fixture/src/test/java/ExampleTest.java", 'class ExampleTest {}')
[IO.File]::WriteAllText("$fixture/src/custom/java/Custom.java", 'class Custom {}')
[IO.File]::WriteAllText("$fixture/src/custom/fmu-module.gradle", "sourceSet: 'named'")
[IO.File]::WriteAllText("$fixture/settings.gradle", "project(':forge-1.20.1').projectDir = file('versions/1.20.1')`nproject(':neoforge-1.21.1').projectDir = file('versions/1.21.1')`n")
[IO.File]::WriteAllText("$fixture/versions/1.20.1/src/main/java/Forge.java", 'class Forge {}')
[IO.File]::WriteAllText("$fixture/versions/1.21.1/src/main/java/Neo.java", 'class Neo {}')
[IO.File]::WriteAllText("$fixture/versions/1.21.1/src/test/java/NeoTest.java", 'class NeoTest {}')
[IO.File]::WriteAllText("$fixture/versions/1.21.1/src/moved/fmu-module.gradle", "sourceSet: 'relocated'")
[IO.File]::WriteAllText("$fixture/src/moved/java/Moved.java", 'class Moved {}')
[IO.File]::WriteAllText("$fixture/src/custom/versions/1.21.1/java/NeoCustom.java", 'class NeoCustom {}')
git -C $fixture init -q
git -C $fixture add README.md src settings.gradle versions
git -C $fixture -c user.name=Fixture -c user.email=fixture@example.invalid -c commit.gpgSign=false -c core.hooksPath=.git/hooks commit -q -m fixture
[IO.File]::WriteAllText("$fixture/unowned.json", '{invalid')
[IO.File]::WriteAllText("$fixture/README.md", "# Fixture  `r`n")
$fake = @'
param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Inputs)
$root = $PSScriptRoot
$Inputs | ConvertTo-Json | Set-Content "$root/fake-arguments.json"
$index = [Array]::IndexOf($Inputs, '--init-script')
if ($index -ge 0) { Copy-Item -LiteralPath $Inputs[$index + 1] -Destination "$root/observed-scope.gradle" }
foreach ($path in @($Inputs | Where-Object { $_ -match ':sonarlint[A-Z]' }))
{
    if (Test-Path "$root/omit-report") { continue }
    $task = $path.Split(':')[-1]
    $reports = "$root/versions/$($path.Split(':')[1].Split('-')[1])/build/reports/sonarLint/$task"
    $null = New-Item -ItemType Directory -Force $reports
    [IO.File]::WriteAllText("$reports/$task.xml", '<checkstyle><file name="Example.java"><error line="1" source="fixture:rule" message="Fixture finding"/></file></checkstyle>')
}
'> Task :forge-1.20.1:compileJava'
exit 0
'@
[IO.File]::WriteAllText("$fixture/fake-gradle.ps1", $fake)
[IO.File]::WriteAllText("$fixture/gradlew.bat", "@echo off`r`npowershell -NoProfile -File `"%~dp0fake-gradle.ps1`" %*`r`nexit /b %errorlevel%`r`n")
$runner = "$fixture/scripts/validate.ps1"
# Plans and rejections run in this process: starting PowerShell for each of them takes most of the test's time.
function Invoke-Runner([string[]]$Arguments)
{
    $options = @{}
    for ($i = 0; $i -lt $Arguments.Count; $i++)
    {
        $name = $Arguments[$i].TrimStart('-')
        if ($i + 1 -lt $Arguments.Count -and $Arguments[$i + 1] -notmatch '^-[A-Z]') { $options[$name] = $Arguments[++$i] }
        else { $options[$name] = $true }
    }
    & $runner @options
}
function Read-Plan([string]$Profile, [string]$Files, [string]$Tests = '*ExampleTest', [string]$Reason = '', [string]$Versions = '')
{
    $options = @('-Profile', $Profile, '-Task', 'Fixture', '-Files', $Files, '-Plan')
    if ($Tests) { $options += @('-Tests', $Tests) }
    if ($Reason) { $options += @('-NoTestsReason', $Reason) }
    if ($Versions) { $options += @('-Versions', $Versions) }
    $global:LASTEXITCODE = 0
    $result = Invoke-Runner $options
    if ($LASTEXITCODE -ne 0) { throw "Plan failed: $Profile" }
    return $result | ConvertFrom-Json
}
function Assert-Rejected([string[]]$Arguments)
{
    $global:LASTEXITCODE = 0
    try { Invoke-Runner $Arguments | Out-Null } catch { return }
    if ($LASTEXITCODE -eq 0) { throw "Invalid profile selection accepted: $Arguments" }
}
$data = Read-Plan Data README.md
if ($data.gradle.Count -or $data.inspections) { throw 'Data scheduled heavyweight tools' }
$focused = Read-Plan Focused 'src/main/java/Example.java;src/test/java/ExampleTest.java'
if (@(Compare-Object $focused.gradle @(':spotlessCheck', ':forge-1.20.1:compileJava', ':forge-1.20.1:compileTestJava', ':forge-1.20.1:test', '--rerun', '--tests', '*ExampleTest',
    ':neoforge-1.21.1:compileJava', ':neoforge-1.21.1:compileTestJava', ':neoforge-1.21.1:test', '--rerun', '--tests', '*ExampleTest')).Count -or $focused.inspections) { throw 'Focused validation escalated or omitted required tasks' }
$quick = Read-Plan Quick 'src/main/java/Example.java;src/test/java/ExampleTest.java'
if (@(Compare-Object $quick.gradle @(':forge-1.20.1:compileJava', ':forge-1.20.1:compileTestJava', ':forge-1.20.1:test', '--rerun', '--tests', '*ExampleTest')).Count) { throw 'Quick did more than compile and test one version' }
$analysis = Read-Plan Analysis src/main/java/Example.java
if ($analysis.gradle -notcontains ':forge-1.20.1:sonarlintMain' -or $analysis.gradle -contains ':neoforge-1.21.1:sonarlintMain' -or $analysis.gradle -notcontains '-PsonarlintSharedProject=forge-1.20.1' -or $analysis.inspections) { throw 'Analysis selected incorrect tools' }
$deep = Read-Plan Deep src/main/java/Example.java
if (-not $deep.inspections -or $deep.inspectionBackend -ne 'Qodana') { throw 'Deep omitted Gradle-managed Qodana inspections' }
$release = Read-Plan Release README.md ''
if ($release.gradle -notcontains ':forge-1.20.1:build' -or $release.gradle -notcontains ':neoforge-1.21.1:build') { throw 'Release omitted the build of a version' }
$custom = Read-Plan Focused src/custom/java/Custom.java
if ($custom.gradle -notcontains ':neoforge-1.21.1:compileNamedJava') { throw 'Module descriptor source-set mapping was lost' }
$moved = Read-Plan Focused src/moved/java/Moved.java
if ($moved.gradle -notcontains ':forge-1.20.1:compileRelocatedJava') { throw 'A module descriptor in a version folder was not found' }
$neo = Read-Plan Analysis 'versions/1.21.1/src/main/java/Neo.java;README.md'
if (($neo.gradle -match 'forge-1\.20\.1') -or $neo.gradle -notcontains ':neoforge-1.21.1:sonarlintMain' -or $neo.versions.Count -ne 1) { throw 'A file of one version was checked for another' }
$packFolder = Read-Plan Focused src/custom/versions/1.21.1/java/NeoCustom.java
if (($packFolder.gradle -match 'forge-1\.20\.1') -or $packFolder.gradle -notcontains ':neoforge-1.21.1:compileNamedJava') { throw 'The version folder of a pack was not recognized' }
$mixed = Read-Plan Analysis 'src/custom/java/Custom.java;versions/1.21.1/src/main/java/Neo.java'
if ($mixed.gradle -contains ':forge-1.20.1:compileJava' -or $mixed.gradle -notcontains ':forge-1.20.1:sonarlintNamed' -or
    $mixed.gradle -contains ':neoforge-1.21.1:sonarlintNamed' -or $mixed.gradle -notcontains ':neoforge-1.21.1:sonarlintMain') { throw 'Mixed files lost their versions, or shared code was analysed twice' }
$one = Read-Plan Analysis src/main/java/Example.java '*ExampleTest' '' 1.21.1
if (($one.gradle -match ':forge-1\.20\.1') -or $one.gradle -notcontains ':neoforge-1.21.1:sonarlintMain' -or $one.gradle -notcontains '-PsonarlintSharedProject=neoforge-1.21.1') { throw '-Versions did not select one version' }
$versionTest = Read-Plan Focused src/main/java/Example.java '*NeoTest'
if ($versionTest.gradle -contains ':forge-1.20.1:test' -or $versionTest.gradle -notcontains ':neoforge-1.21.1:test') { throw 'A test of one version was requested from the other' }
foreach ($arguments in @(
    @('-Profile', 'Data', '-Task', 'Fixture', '-Files', '../outside.md', '-Plan'),
    @('-Profile', 'Data', '-Task', 'Fixture', '-Files', 'missing.md', '-Plan'),
    @('-Profile', 'Data', '-Task', 'Fixture', '-Files', 'src/main/java/Example.java', '-Plan'),
    @('-Profile', 'Focused', '-Task', 'Fixture', '-Files', 'src/main/java/Example.java', '-Plan'),
    @('-Profile', 'Focused', '-Task', 'Fixture', '-Files', 'src/main/java/Example.java', '-Tests', '*ExampleTest', '-Versions', '1.12.2', '-Plan'),
    @('-Profile', 'Focused', '-Task', 'Fixture', '-Files', 'versions/1.20.1/src/main/java/Forge.java', '-Tests', '*NeoTest', '-Plan')
)) { Assert-Rejected $arguments }
& powershell -NoProfile -File $runner -Profile Data -Task 'Fixture data' -Files README.md -Apply
if ($LASTEXITCODE -ne 0 -or (Test-Path "$fixture/fake-arguments.json")) { throw 'Data started Gradle or failed' }
if ([IO.File]::ReadAllText("$fixture/README.md") -cne "# Fixture`n" -or [IO.File]::ReadAllText("$fixture/unowned.json") -cne '{invalid') { throw 'Data failed to limit edits/checks to the owned file' }
$null = New-Item -ItemType Directory -Force "$fixture/src/main/resources"
[IO.File]::WriteAllText("$fixture/src/main/resources/fixture.json", '{"numbers": [ 1 , 2 ], "text": "[1 , 2]"}')
& powershell -NoProfile -File $runner -Profile Data -Task 'Fixture JSON' -Files src/main/resources/fixture.json -Apply
if ($LASTEXITCODE -ne 0 -or [IO.File]::ReadAllText("$fixture/src/main/resources/fixture.json") -cne '{"numbers": [1, 2], "text": "[1 , 2]"}') { throw 'Resource JSON formatting changed a string or lost the existing array convention' }
Assert-Rejected @('-Profile', 'Data', '-Task', 'Fixture', '-Files', 'unowned.json')
[IO.File]::WriteAllText("$fixture/empty.json", '')
Assert-Rejected @('-Profile', 'Data', '-Task', 'Fixture', '-Files', 'empty.json')
[IO.File]::WriteAllText("$fixture/broken.ps1", 'if (')
Assert-Rejected @('-Profile', 'Data', '-Task', 'Fixture', '-Files', 'broken.ps1')
$nested = "$fixture/src/nested"
$null = New-Item -ItemType Directory -Force $nested
git -C $nested init -q
[IO.File]::WriteAllText("$nested/definition.txt", "Name Fixture`n")
git -C $nested add definition.txt
git -C $nested -c user.name=Fixture -c user.email=fixture@example.invalid -c commit.gpgSign=false -c core.hooksPath=.git/hooks commit -q -m fixture
[IO.File]::WriteAllText("$nested/definition.txt", "Name Fixture  `n")
Assert-Rejected @('-Profile', 'Data', '-Task', 'Fixture', '-Files', 'src/nested/definition.txt')
& powershell -NoProfile -File $runner -Profile Focused -Task 'Fixture focused' -Files src/main/java/Example.java -Tests '*ExampleTest' -Apply
if ($LASTEXITCODE -ne 0) { throw 'Focused fake validation failed' }
$arguments = Get-Content -Raw "$fixture/fake-arguments.json" | ConvertFrom-Json
$scope = Get-Content -Raw "$fixture/observed-scope.gradle"
if ($arguments -notcontains '--tests' -or $arguments -notcontains '*ExampleTest' -or $arguments -match ':build$' -or $scope -match 'unowned.json' -or $scope -notmatch 'Example.java') { throw 'Focused execution lost scope or test filters' }
$scopes = @(Get-ChildItem "$fixture/.gradle/validation-scopes")
& powershell -NoProfile -File $runner -Profile Focused -Task 'Fixture repeated' -Files src/main/java/Example.java -Tests '*ExampleTest' | Out-Null
if ($scopes.Count -ne 1 -or @(Get-ChildItem "$fixture/.gradle/validation-scopes").Count -ne 1) { throw 'A repeated check got another init script, so Gradle cannot reuse its configuration' }
# With every slot taken, the check goes to another PC, and waits here if none takes it.
. (Join-Path $PSScriptRoot 'check-slots.ps1')
[IO.File]::WriteAllText("$env:FMU_CHECK_DIRECTORY/settings.json", '{ "Slots": 1 }')
[IO.File]::WriteAllText("$fixture/scripts/run-on.ps1", "`$args -join ' ' | Set-Content '$fixture/remote.txt'`n'BUILD SUCCESSFUL in 1s'`nexit 0`n")
Remove-Item -LiteralPath "$fixture/fake-arguments.json"
$occupied = Enter-CheckQueue 'check' 1 'Fixture' 5
& powershell -NoProfile -File $runner -Profile Focused -Task 'Fixture remote' -Files src/main/java/Example.java -Tests '*ExampleTest' | Out-Null
if ($LASTEXITCODE -ne 0 -or (Test-Path "$fixture/fake-arguments.json") -or (Get-Content -Raw "$fixture/remote.txt") -notmatch '^-Check -InitScript \S+\.gradle auto :spotlessCheck .*--tests \*ExampleTest') { throw 'A full PC did not hand the check over' }
[IO.File]::WriteAllText("$fixture/scripts/run-on.ps1", "'BUILD FAILED in 1s'`nexit 1`n")
& powershell -NoProfile -File $runner -Profile Focused -Task 'Fixture remote failure' -Files src/main/java/Example.java -Tests '*ExampleTest' | Out-Null
if ($LASTEXITCODE -ne 1 -or (Test-Path "$fixture/fake-arguments.json")) { throw 'A failure on the other PC was lost or repeated here' }
[IO.File]::WriteAllText("$fixture/scripts/run-on.ps1", "exit 75`n")
$waiting = Start-Process powershell -ArgumentList "-NoProfile -File `"$runner`" -Profile Focused -Task Waiting -Files src/main/java/Example.java -Tests *ExampleTest" -PassThru -WindowStyle Hidden
$null = $waiting.Handle
$clock = [Diagnostics.Stopwatch]::StartNew()
while (-not @(Get-CheckTickets 'check').Count) { if ($clock.Elapsed.TotalSeconds -gt 240) { throw 'The check did not queue here after the other PC refused' }; Start-Sleep -Milliseconds 100 }
$occupied.Dispose()
if (-not $waiting.WaitForExit(240000) -or $waiting.ExitCode -ne 0 -or -not (Test-Path "$fixture/fake-arguments.json")) { throw 'The waiting check did not run here' }
if ((Get-Content -Raw "$fixture/fake-arguments.json") -notmatch '--max-workers=' ) { throw 'The check got no core limit' }
if ((Get-Content -Raw "$fixture/fake-arguments.json") -notmatch '--priority=low' ) { throw 'An ordinary check did not run at low priority' }
$env:FMU_CHECK_PRIORITY = 'landing'
& powershell -NoProfile -File $runner -Profile Focused -Task 'Fixture landing' -Files src/main/java/Example.java -Tests '*ExampleTest' | Out-Null
if ($LASTEXITCODE -ne 0 -or (Get-Content -Raw "$fixture/fake-arguments.json") -notmatch '--priority=normal' ) { throw 'The check of a landing did not run at normal priority' }
$env:FMU_CHECK_PRIORITY = $null
$envelopes = @(& powershell -NoProfile -File $runner -Profile Analysis -Task 'Fixture analysis' -Files src/main/java/Example.java -Tests '*ExampleTest' -OutputMode Json |
    ForEach-Object { $_ | ConvertFrom-Json })
if ($LASTEXITCODE -ne 0 -or $envelopes.Count -ne 2 -or $envelopes[0].analysis.Count -ne 1 -or $envelopes[0].analysis.Classification -ne 'unclassified') { throw 'Analysis lost findings in compact/JSON reporting' }
[IO.File]::WriteAllText("$fixture/scripts/qodana-inspect.ps1", @'
param([string]$Files, [string]$StateFile, [string]$RunId)
if (-not $StateFile -or -not $RunId) { throw 'Inspection supervisor context missing' }
[IO.File]::WriteAllText((Join-Path $PSScriptRoot '../qodana.called'), $Files)
'No Qodana problems in fixture.'
exit 0
'@)
$deepEnvelopes = @(& powershell -NoProfile -File $runner -Profile Deep -Task 'Fixture Deep' -Files src/main/java/Example.java -Tests '*ExampleTest' -OutputMode Json |
    ForEach-Object { $_ | ConvertFrom-Json })
if ($LASTEXITCODE -ne 0 -or $deepEnvelopes.Count -ne 3 -or $deepEnvelopes[2].tool -ne 'Qodana' -or
    (Get-Content -Raw "$fixture/qodana.called") -ne 'src/main/java/Example.java') { throw 'Deep did not route its exact scope to supervised Qodana' }
Remove-Item -LiteralPath "$fixture/versions/1.20.1/build/reports/sonarLint/sonarlintMain/sonarlintMain.xml"
[IO.File]::WriteAllText("$fixture/omit-report", 'true')
$coordinator = "$fixture/scripts/run-validation.ps1"
$missingReport = & powershell -NoProfile -File $coordinator -OutputMode Json Gradle sonarlintMain | ConvertFrom-Json
if ($LASTEXITCODE -eq 0 -or $missingReport.state -ne 'failed' -or $missingReport.error -notmatch 'no report') { throw 'Missing analysis report was accepted as clean' }
Remove-Item -LiteralPath "$fixture/src/main/java/Example.java"
$deletion = Read-Plan Focused src/main/java/Example.java
if ($deletion.files -notcontains 'src/main/java/Example.java') { throw 'Tracked deletions lost validation coverage' }
"PASS: profile gating, version selection, plans, explicit tests, module mapping, path boundaries/deletions, Data without Gradle, and scoped fake execution. Evidence: $fixture"
