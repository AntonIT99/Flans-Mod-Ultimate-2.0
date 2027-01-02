<#
.SYNOPSIS
    The check before a push: formats the given files and compiles what they belong to, in one Minecraft version. Nothing queues.
.EXAMPLE
    powershell -NoProfile -File scripts/validate.ps1 -Files 'src/main/java/Example.java;src/test/java/ExampleTest.java' -Tests '*ExampleTest'
.DESCRIPTION
    Gradle keeps running between checks, so a second check of a worktree takes seconds. -Full compiles both Minecraft versions.
    -Sonar adds SonarLint for the given files and gives up without failing when it takes longer than -SonarSeconds.
    After the push, scripts/verify.ps1 compiles both versions and GitHub runs all tests.
#>
param(
    [Parameter(Mandatory = $true)][string[]]$Files,
    [string[]]$Tests,
    [switch]$Full,
    [switch]$Sonar,
    [int]$SonarSeconds = 90,
    [string[]]$SourceSets,
    [string[]]$Versions,
    [string[]]$Artifacts,
    [switch]$Plan,
    # Earlier options, accepted so that old commands still work.
    [string]$Profile, [string]$Task, [string]$NoTestsReason, [switch]$Apply, [switch]$Local, [string]$OutputMode
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
. (Join-Path $PSScriptRoot 'validation-scope.ps1')
if ($Profile -in @('Focused', 'Analysis', 'Deep', 'Release')) { $Full = $true }
$selected = @(Resolve-ValidationFiles $root $Files)
$Tests = @($Tests | ForEach-Object { $_ -split '[;,]' } | Where-Object { $_ })
$Artifacts = @($Artifacts | ForEach-Object { $_ -split '[;,]' } | Where-Object { $_ })
$SourceSets = @($SourceSets | ForEach-Object { $_ -split '[;,]' } | Where-Object { $_ })
$Versions = @($Versions | ForEach-Object { $_ -split '[;,]' } | Where-Object { $_ })
$projects = @(Get-ValidationProjects $root)
if (-not $projects.Count) { throw 'settings.gradle declares no version projects.' }
foreach ($version in $Versions) { if ($projects.Version -notcontains $version) { throw "Unknown Minecraft version: $version. Known: $($projects.Version -join ', ')" } }

# The source set of a file, or nothing for a file outside the java folders.
function Get-SourceSet([string]$File)
{
    if ($File -notmatch '^(?:versions/[^/]+/)?src/((?:[^/]+/)*?[^/]+)/(?:versions/[^/]+/)?java/') { return }
    $directory = $Matches[1]
    # Tests of a module are in its folder test/java and form a source set of their own.
    $suffix = if ($directory -match '/test$') { 'Test' } else { '' }
    $directory = $directory -replace '(?:/versions/[^/]+)?/test$', ''
    foreach ($candidate in @("src/$directory") + @($projects | ForEach-Object { "$($_.Directory)/src/$directory" }))
    {
        $module = Join-Path $root "$candidate/fmu-module.gradle"
        if ((Test-Path -LiteralPath $module) -and (Get-Content -LiteralPath $module -Raw) -match "sourceSet:\s*'([^']+)'") { return $Matches[1] + $suffix }
    }
    return $directory + $suffix
}

# The test tasks with the filters that name a test of theirs. A task without one would fail, and would be compiled for nothing.
function Select-TestTasks($Project)
{
    $names = @{}
    $version = $Project.Version
    foreach ($root in @('src', "$($Project.Directory)/src"))
    {
        foreach ($folder in @(Get-Item -Path (Join-Path $script:root "$root/test/java"), (Join-Path $script:root "$root/*/test/java"), (Join-Path $script:root "$root/*/versions/$version/test/java") -ErrorAction SilentlyContinue))
        {
            $task = Get-SourceSet ($folder.FullName.Substring($script:root.Length + 1).Replace('\', '/') + '/')
            $start = $folder.FullName.Length + 1
            $names[$task] = @($names[$task]) + @([IO.Directory]::EnumerateFiles($folder.FullName, '*.java', 'AllDirectories') | ForEach-Object { $_.Substring($start, $_.Length - $start - 5).Replace('\', '.') })
        }
    }
    $selection = [ordered]@{}
    foreach ($filter in $Tests)
    {
        # Gradle takes a class with or without its package, followed by a nested class or a method if wanted.
        $class = $filter -replace '\$.*$', ''
        $tasks = @()
        foreach ($pattern in @($class, ($class -replace '\.[^.]*$', '')))
        {
            $tasks = @($names.Keys | Where-Object { @($names[$_] | Where-Object { $_ -clike $pattern -or ($_ -split '\.')[-1] -clike $pattern }).Count } | Sort-Object)
            if ($tasks.Count) { break }
        }
        if (-not $tasks.Count) { continue }
        foreach ($task in $tasks) { $selection[$task] = @($selection[$task] | Where-Object { $_ }) + $filter }
    }
    return $selection
}
function Get-TaskName([string]$Prefix, [string]$Source, [string]$Suffix)
{
    if ($Source -eq 'main' -and $Prefix -eq 'compile') { return 'compileJava' }
    $Prefix + $Source.Substring(0, 1).ToUpperInvariant() + $Source.Substring(1) + $Suffix
}

# A file of a version folder is compiled in its version. Shared files are compiled in the first version, with -Full in all.
$own = @($selected | ForEach-Object { Get-ValidationFileVersion $_ } | Where-Object { $_ } | Sort-Object -Unique)
if (-not $Versions.Count) { $Versions = @(if ($Full) { $projects.Version } elseif ($own.Count) { $own } else { $projects[0].Version }) }
$projects = @($projects | Where-Object { $Versions -contains $_.Version })
$tasks = @()
$found = @()
$analysis = @()
foreach ($project in $projects)
{
    $sets = @(if ($SourceSets.Count) { $SourceSets } else {
        $selected | Where-Object { -not (Get-ValidationFileVersion $_) -or (Get-ValidationFileVersion $_) -eq $project.Version } | ForEach-Object { Get-SourceSet $_ } | Where-Object { $_ } | Sort-Object -Unique })
    foreach ($source in $sets)
    {
        if ($source -notmatch '^[A-Za-z][A-Za-z0-9]*$') { throw "Invalid source set: $source" }
        $tasks += "$($project.Path):$(Get-TaskName 'compile' $source 'Java')"
        if ($Sonar -and $project -eq $projects[0]) { $analysis += "$($project.Path):$(Get-TaskName 'sonarlint' $source '')" }
    }
    if ($Profile -eq 'Release') { $tasks += "$($project.Path):build" }
    elseif ($Tests.Count)
    {
        # Many tests read files of the repository Gradle does not know, such as content packs, and would count as up to date.
        $selection = Select-TestTasks $project
        $found += @($selection.Values | ForEach-Object { $_ })
        foreach ($task in $selection.Keys)
        {
            $tasks += @("$($project.Path):$task", '--rerun')
            foreach ($filter in $selection[$task]) { $tasks += @('--tests', $filter) }
        }
    }
    foreach ($artifact in $Artifacts)
    {
        if ($artifact -notmatch '^[A-Za-z][A-Za-z0-9]*Jar$' -and $artifact -ne 'jar') { throw "Select explicit jar tasks, not arbitrary commands: $artifact" }
        $tasks += "$($project.Path):$artifact"
    }
}
if ($Profile -ne 'Release') { foreach ($filter in $Tests) { if ($found -notcontains $filter) { throw "No test class matches: $filter" } } }
# Gradle starts only for Java: documents, data and scripts are checked without it, in under a second.
$formatted = @($selected | Where-Object { $_ -match '\.java$' })
if ($formatted.Count) { $tasks = @(':spotlessApply') + $tasks }
if ($Plan) { @{ files = $selected; versions = @($projects.Version); gradle = $tasks; analysis = $analysis } | ConvertTo-Json -Depth 4; exit 0 }

function Invoke-Gradle([string[]]$Arguments, [int]$TimeoutSeconds)
{
    $log = Join-Path $root ".gradle/validate-$PID.log"
    $null = New-Item -ItemType Directory -Force (Split-Path $log)
    $quoted = @($Arguments | ForEach-Object { if ($_ -match '[\s*]') { '"' + $_ + '"' } else { $_ } }) -join ' '
    $process = Start-Process -FilePath "$env:ComSpec" -ArgumentList "/c `"`"$root\gradlew.bat`" $quoted --console=plain > `"$log`" 2>&1`"" -WorkingDirectory $root -WindowStyle Hidden -PassThru
    $finished = if ($TimeoutSeconds) { $process.WaitForExit($TimeoutSeconds * 1000) } else { $process.WaitForExit(); $true }
    if (-not $finished) { & taskkill /T /F /PID $process.Id 2>&1 | Out-Null; return @{ Code = -1; Log = $log } }
    @{ Code = $process.ExitCode; Log = $log }
}
function Write-Failure($Result)
{
    $lines = @(Get-Content -LiteralPath $Result.Log)
    $errors = @($lines | Where-Object { $_ -match 'error:|FAILED|^\* What went wrong|^> |Exception|\.java:\d+' } | Select-Object -First 40)
    if (-not $errors.Count) { $errors = @($lines | Select-Object -Last 25) }
    $errors | ForEach-Object { [Console]::Error.WriteLine($_) }
    [Console]::Error.WriteLine("Whole output: $($Result.Log)")
}

$watch = [Diagnostics.Stopwatch]::StartNew()
$scopeFile = $null
# Only SonarLint is narrowed to the given files: an init script per file set would make Gradle configure the build again each time.
if ($analysis.Count)
{
    $paths = @($selected | ForEach-Object { "'" + $_.Replace("'", "\'") + "'" }) -join ', '
    $scope = @'
gradle.projectsEvaluated {
    def owned = [__PATHS__].collect { rootProject.file(it).path.replace('\\', '/') }
    def canonical = owned.collect { new File(it).canonicalPath } as Set
    rootProject.subprojects {
        tasks.matching { it.name.startsWith('sonarlint') }.configureEach {
            exclude { !it.directory && !canonical.contains(it.file.canonicalPath) }
        }
    }
}
'@.Replace('__PATHS__', $paths)
    # Named after its content, because Gradle only reuses its stored configuration for the same init script.
    $hasher = [Security.Cryptography.SHA256]::Create()
    try { $name = [BitConverter]::ToString($hasher.ComputeHash([Text.Encoding]::UTF8.GetBytes($scope))).Replace('-', '').Substring(0, 24).ToLowerInvariant() }
    finally { $hasher.Dispose() }
    $scopeDirectory = Join-Path $root '.gradle/validation-scopes'
    $null = New-Item -ItemType Directory -Force $scopeDirectory
    $scopeFile = Join-Path $scopeDirectory "$name.gradle"
    if (-not (Test-Path -LiteralPath $scopeFile)) { [IO.File]::WriteAllText($scopeFile, $scope, [Text.UTF8Encoding]::new($false)) }
}
if ($tasks.Count)
{
    # land.ps1 -Start compiles in the background. A second Gradle beside it would start from nothing and do the same work again.
    $warmUpFile = Join-Path $root '.gradle/warm-up.pid'
    if (Test-Path -LiteralPath $warmUpFile)
    {
        $warmUp = Get-Process -Id ([int](Get-Content -LiteralPath $warmUpFile -Raw)) -ErrorAction SilentlyContinue
        # Windows gives the number of an ended process to another one.
        if ($warmUp -and $warmUp.ProcessName -eq 'cmd' -and [Math]::Abs(($warmUp.StartTime - (Get-Item -LiteralPath $warmUpFile).LastWriteTime).TotalSeconds) -lt 10) { $null = $warmUp.WaitForExit(90000) }
        Remove-Item -LiteralPath $warmUpFile -ErrorAction SilentlyContinue
    }
    # The only files the formatter may touch; build.gradle reads this list and formats nothing without it.
    $formatList = Join-Path $root '.gradle/format-files.txt'
    $null = New-Item -ItemType Directory -Force (Split-Path $formatList)
    $paths = @($formatted | ForEach-Object { Join-Path $root $_ } | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf })
    [IO.File]::WriteAllLines($formatList, [string[]]$paths, [Text.UTF8Encoding]::new($false))
    try { $result = Invoke-Gradle (@($tasks) + @('-q')) 0 }
    finally { Remove-Item -LiteralPath $formatList -ErrorAction SilentlyContinue }
    if ($result.Code -ne 0) { Write-Failure $result; [Console]::Error.WriteLine("FAILED after $([int]$watch.Elapsed.TotalSeconds) s: $($tasks -join ' ')"); exit 1 }
    Remove-Item -LiteralPath $result.Log -ErrorAction SilentlyContinue
}
& (Join-Path $PSScriptRoot 'validation-data.ps1') -Files ($selected -join ';') -Apply | Out-Null
$note = ''
if ($analysis.Count)
{
    $result = Invoke-Gradle (@($analysis) + @('--init-script', $scopeFile, '-q', "-PsonarlintSharedProject=$($projects[0].Path.TrimStart(':'))")) $SonarSeconds
    if ($result.Code -eq -1) { $note = " SonarLint skipped: it took longer than $SonarSeconds s." }
    elseif ($result.Code -ne 0) { Write-Failure $result; [Console]::Error.WriteLine('SonarLint found issues in the given files.'); exit 1 }
    else { $note = ' SonarLint clean.' }
}
"PASS in $([int]$watch.Elapsed.TotalSeconds) s: $($selected.Count) files, $($projects.Version -join ' + ')$(if ($tasks.Count) { ', ' + (($tasks | Where-Object { $_ -like ':*' }) -join ' ') }).$note"
