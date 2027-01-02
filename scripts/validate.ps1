<#
.SYNOPSIS
    Selects deterministic, explicitly scoped validation without automatic model calls or heavy escalation.
.EXAMPLE
    powershell -NoProfile -File scripts/validate.ps1 -Profile Focused -Task 'Banner editing' -Files 'src/main/java/example.java;src/test/java/exampleTest.java' -Tests '*ExampleTest' -Apply -Plan
.DESCRIPTION
    Quick is for use while working: one Minecraft version, compilation and the selected tests only. A change is not finished
    before Focused or a heavier profile has passed.
#>
param(
    [Parameter(Mandatory = $true)][ValidateSet('Data', 'Quick', 'Focused', 'Analysis', 'Deep', 'Release')][string]$Profile,
    [Parameter(Mandatory = $true)][string]$Task,
    [Parameter(Mandatory = $true)][string[]]$Files,
    [string[]]$SourceSets,
    [string[]]$Versions,
    [string[]]$Tests,
    [string]$NoTestsReason,
    [string[]]$Artifacts,
    [switch]$Apply,
    [switch]$Plan,
    # Never send the check to another PC.
    [switch]$Local,
    [ValidateSet('Compact', 'Full', 'Json')][string]$OutputMode = 'Compact'
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
. (Join-Path $PSScriptRoot 'validation-scope.ps1')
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
    # A module is any src/<dir> or src/<dir>/<module> with its own java folder, shared or in a version folder.
    if ($File -notmatch '^(?:versions/[^/]+/)?src/((?:[^/]+/)*?[^/]+)/(?:versions/[^/]+/)?java/') { return }
    $directory = $Matches[1]
    foreach ($candidate in @("src/$directory") + @($projects | ForEach-Object { "$($_.Directory)/src/$directory" }))
    {
        $module = Join-Path $root "$candidate/fmu-module.gradle"
        if ((Test-Path -LiteralPath $module) -and (Get-Content -LiteralPath $module -Raw) -match "sourceSet:\s*'([^']+)'") { return $Matches[1] }
    }
    return $directory
}

# A shared file concerns every version, a file of a version folder only that one. Documents and tools concern none,
# so they add no version unless nothing else is selected.
$versionsGiven = $Versions.Count -gt 0
if (-not $versionsGiven)
{
    $built = @($selected | Where-Object { $_ -notmatch '\.md$' -and $_ -match '^(?:src|versions|gradle|libs)/|^[^/]+\.(?:gradle|properties)$' })
    $fileVersions = @($built | ForEach-Object { $own = Get-ValidationFileVersion $_; if ($own) { $own } else { '*' } } | Sort-Object -Unique)
    $Versions = @($projects.Version | Where-Object { -not $built.Count -or $fileVersions -contains '*' -or $fileVersions -contains $_ })
}
$projects = @($projects | Where-Object { $Versions -contains $_.Version })
if ($Profile -eq 'Quick' -and -not $versionsGiven) { $projects = @($projects[0]) }
$sharedProject = $projects[0]
$setsGiven = $SourceSets.Count -gt 0
$compiledSets = @{}
$analysedSets = @{}
foreach ($project in $projects)
{
    $compiled = @()
    $analysed = @()
    foreach ($file in $selected)
    {
        $source = Get-SourceSet $file
        if (-not $source) { continue }
        $own = Get-ValidationFileVersion $file
        if ($own -and $own -ne $project.Version) { continue }
        $compiled += $source
        if ($own -or $project -eq $sharedProject) { $analysed += $source }
    }
    if ($setsGiven)
    {
        $analysed = @(if ($project -eq $sharedProject) { $SourceSets } else { $analysed | Where-Object { $SourceSets -contains $_ } })
        $compiled = $SourceSets
    }
    $compiledSets[$project.Path] = @($compiled | Sort-Object -Unique)
    $analysedSets[$project.Path] = @($analysed | Sort-Object -Unique)
}
if (-not $setsGiven) { $SourceSets = @($compiledSets.Values | ForEach-Object { $_ } | Sort-Object -Unique) }

# A test class in a version folder exists in that version only, and Gradle fails on a filter that matches nothing.
function Get-ProjectTests($Project)
{
    foreach ($testFilter in $Tests)
    {
        $class = @($testFilter -split '\.' | ForEach-Object { $_.TrimStart('*') } | Where-Object { $_ -cmatch '^[A-Z][A-Za-z0-9_]*$' })
        $owners = @()
        if ($class.Count -and -not (Get-ChildItem -Path (Join-Path $root 'src/test/java') -Filter "$($class[0]).java" -Recurse -ErrorAction SilentlyContinue))
        {
            $owners = @(Get-ValidationProjects $root | Where-Object {
                Get-ChildItem -Path (Join-Path $root "$($_.Directory)/src/test/java") -Filter "$($class[0]).java" -Recurse -ErrorAction SilentlyContinue
            } | ForEach-Object { $_.Version })
        }
        if (-not $owners.Count -or $owners -contains $Project.Version) { $testFilter }
    }
}
foreach ($source in $SourceSets) { if ($source -notmatch '^[A-Za-z][A-Za-z0-9]*$') { throw "Invalid source set: $source" } }
foreach ($artifact in $Artifacts) { if ($artifact -notmatch '^[A-Za-z][A-Za-z0-9]*Jar$' -and $artifact -ne 'jar') { throw "Select explicit jar tasks, not arbitrary commands: $artifact" } }
if ($Profile -eq 'Data' -and ($selected -match '\.(java|kt|gradle|properties)$')) { throw 'Data does not validate Java or build configuration; select a compilation/build profile.' }
if ($Profile -eq 'Release' -and ($Tests.Count -or $NoTestsReason)) { throw 'Release runs the full suite; do not pass test filters or an omission reason.' }
if ($Profile -ne 'Data' -and $Profile -ne 'Release' -and -not $SourceSets.Count) { throw 'Select affected -SourceSets, or use Data for documentation/data/tooling syntax.' }
if ($Profile -in @('Quick', 'Focused', 'Analysis', 'Deep') -and -not $Tests.Count -and -not $NoTestsReason) { throw 'Provide focused -Tests or an explicit -NoTestsReason; tests are never silently omitted.' }
$tasks = @()
if ($Profile -ne 'Data')
{
    if ($Apply) { $tasks += ':spotlessApply' }
    if ($Profile -ne 'Quick') { $tasks += ':spotlessCheck' }
    $testsSelected = $false
    foreach ($project in $projects)
    {
        foreach ($source in $compiledSets[$project.Path])
        {
            $tasks += "$($project.Path):" + $(if ($source -eq 'main') { 'compileJava' } else { 'compile' + $source.Substring(0, 1).ToUpperInvariant() + $source.Substring(1) + 'Java' })
        }
        if ($Profile -eq 'Release') { $tasks += "$($project.Path):build" }
        else
        {
            $projectTests = @(Get-ProjectTests $project)
            if ($projectTests.Count)
            {
                $testsSelected = $true
                # Many tests read files of the repository Gradle does not know, such as content packs, and would count as up to date.
                $tasks += @("$($project.Path):test", '--rerun')
                foreach ($testFilter in $projectTests) { $tasks += @('--tests', $testFilter) }
            }
        }
        if ($Profile -in @('Analysis', 'Deep'))
        {
            foreach ($source in $analysedSets[$project.Path]) { $tasks += "$($project.Path):sonarlint" + $source.Substring(0, 1).ToUpperInvariant() + $source.Substring(1) }
        }
        foreach ($artifact in $Artifacts) { $tasks += "$($project.Path):$artifact" }
    }
    if ($Tests.Count -and -not $testsSelected) { throw "No selected version ($($projects.Version -join ', ')) has the tests: $($Tests -join ', ')" }
    if ($Profile -in @('Analysis', 'Deep')) { $tasks += "-PsonarlintSharedProject=$($sharedProject.Path.TrimStart(':'))" }
}
$javaFiles = @($selected | Where-Object { $_ -match '\.(java|kt)$' -and (Test-Path -LiteralPath (Join-Path $root $_)) })
if ($Profile -eq 'Deep' -and -not $javaFiles.Count) { throw 'Deep requires existing Java/Kotlin files for inspections.' }
$planResult = @{ profile = $Profile; task = $Task; files = $selected; versions = @($projects.Version); sourceSets = $SourceSets; gradle = $tasks; inspections = ($Profile -eq 'Deep'); inspectionBackend = $(if ($Profile -eq 'Deep') { 'Qodana' } else { $null }); testsOmittedReason = $NoTestsReason; apply = [bool]$Apply }
if ($Plan) { $planResult | ConvertTo-Json -Depth 5; exit 0 }
$checks = if ($Profile -eq 'Data') { 'format/syntax/diff' } else { $tasks -join ' ' }
[Console]::Error.WriteLine("$Task | $Profile | $($selected.Count) paths | $($projects.Version -join ' + ') | $checks$(if ($NoTestsReason) { " | tests omitted: $NoTestsReason" })")
$coordinator = Join-Path $PSScriptRoot 'run-validation.ps1'
if ($Profile -ne 'Data')
{
    $scopeDirectory = Join-Path $root '.gradle/validation-scopes'
    $null = New-Item -ItemType Directory -Force $scopeDirectory
    $paths = @($selected | ForEach-Object { "'" + $_.Replace("'", "\'") + "'" }) -join ', '
    $scopeTemplate = @'
gradle.projectsEvaluated {
    def owned = [__PATHS__].collect { rootProject.file(it).path.replace('\\', '/') }
    rootProject.spotless {
        java { target(owned.findAll { it.endsWith('.java') }) }
        format('json') { target(owned.findAll { it ==~ /.*\/src\/(?:[^\/]+\/)+?resources\/.*\.json/ }) }
        format('misc') { target(owned.findAll { it.endsWith('.md') || it.endsWith('.gradle') || it.endsWith('.properties') || it.endsWith('/.gitignore') }) }
    }
    def canonical = owned.collect { new File(it).canonicalPath } as Set
    rootProject.subprojects {
        tasks.matching { it.name.startsWith('sonarlint') }.configureEach {
            exclude { !it.directory && !canonical.contains(it.file.canonicalPath) }
        }
    }
}
'@
    $scope = $scopeTemplate.Replace('__PATHS__', $paths)
    # Named after its content, because Gradle only reuses its stored configuration for the same init script.
    $hasher = [Security.Cryptography.SHA256]::Create()
    try { $scopeName = [BitConverter]::ToString($hasher.ComputeHash([Text.Encoding]::UTF8.GetBytes($scope))).Replace('-', '').Substring(0, 24).ToLowerInvariant() }
    finally { $hasher.Dispose() }
    $scopeFile = Join-Path $scopeDirectory "$scopeName.gradle"
    Get-ChildItem -LiteralPath $scopeDirectory -Filter *.gradle | Where-Object { $_.LastWriteTime -lt (Get-Date).AddDays(-3) -and $_.FullName -ne $scopeFile } | Remove-Item -ErrorAction SilentlyContinue
    if (-not (Test-Path -LiteralPath $scopeFile)) { [IO.File]::WriteAllText($scopeFile, $scope, [Text.UTF8Encoding]::new($false)) }

    # A check that would have to wait here goes to another PC if one is free. Formatting, analysis reports and jars are
    # needed in this checkout, so checks that make them stay.
    $exitCode = 75
    . (Join-Path $PSScriptRoot 'check-slots.ps1')
    if (-not $Local -and -not $Apply -and -not $Artifacts.Count -and $Profile -in @('Quick', 'Focused') -and (Test-Path -LiteralPath (Join-Path $PSScriptRoot 'run-on.ps1')) -and
        -not (Test-CheckPlaceFree 'check' (Get-CheckLimits).Slots))
    {
        & $coordinator -Task "$Task | $Profile | other PC" -OutputMode $OutputMode Remote -Check -InitScript $scopeFile auto @tasks
        $exitCode = $LASTEXITCODE
        if ($exitCode -eq 75) { [Console]::Error.WriteLine("$Task | no other PC took the check; it waits for a slot here.") }
    }
    if ($exitCode -eq 75)
    {
        & $coordinator -Task "$Task | $Profile" -OutputMode $OutputMode Gradle @tasks --init-script $scopeFile
        $exitCode = $LASTEXITCODE
    }
    if ($exitCode -ne 0) { exit $exitCode }
}
if ($Profile -eq 'Quick') { exit 0 }
$dataArguments = @('-Files', ($selected -join ';'))
if ($Apply) { $dataArguments += '-Apply' }
& $coordinator -Task "$Task | $Profile | syntax/diff" -OutputMode $OutputMode Data @dataArguments
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
if ($Profile -eq 'Deep')
{
    & $coordinator -Task "$Task | Deep | inspections" -OutputMode $OutputMode Qodana -Files ($javaFiles -join ';')
    exit $LASTEXITCODE
}
exit 0
