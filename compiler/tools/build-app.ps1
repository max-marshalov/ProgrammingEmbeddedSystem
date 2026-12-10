param([string]$OutputDirectory = '')
$ErrorActionPreference = 'Stop'
$projectDir = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
if (-not $OutputDirectory) { $OutputDirectory = Join-Path $projectDir 'dist/windows' }
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$outputPath = (Resolve-Path -LiteralPath $OutputDirectory).Path
if (Test-Path -LiteralPath (Join-Path $outputPath 'luch')) {
    throw "Output already exists: $outputPath\luch. Choose another output directory."
}
if ($env:JAVA_HOME) { $jpackage = Join-Path $env:JAVA_HOME 'bin/jpackage.exe' }
else { $command = Get-Command jpackage.exe -ErrorAction SilentlyContinue; $jpackage = if ($command) { $command.Source } else { '' } }
if (-not $jpackage -or -not (Test-Path -LiteralPath $jpackage -PathType Leaf)) {
    throw 'JDK 17+ with jpackage is required; set JAVA_HOME.'
}
$staging = Join-Path ([IO.Path]::GetTempPath()) ('luch-app-input-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $staging | Out-Null
Push-Location $projectDir
try {
    & .\mvnw.cmd -B -ntp verify '-Dkotlin.compiler.daemon=false'
    if ($LASTEXITCODE -ne 0) { throw "Maven verify failed ($LASTEXITCODE)." }
    Copy-Item -LiteralPath 'target/compiler-0.1.0-SNAPSHOT.jar' -Destination $staging
    Copy-Item -LiteralPath 'tools/luch_debug.py' -Destination $staging
    Copy-Item -LiteralPath 'tools/luch_rtos_gdb.py', 'tools/luch_rtos_analysis.py' -Destination $staging
    Copy-Item -LiteralPath 'runtime' -Destination (Join-Path $staging 'runtime') -Recurse
    & $jpackage --type app-image --name luch --app-version 0.1.0 --win-console --dest $outputPath `
        --input $staging --main-jar compiler-0.1.0-SNAPSHOT.jar --main-class luch.Main
    if ($LASTEXITCODE -ne 0) { throw "jpackage failed ($LASTEXITCODE)." }
    Write-Output "Compiler: $outputPath\luch\luch.exe"
} finally {
    Pop-Location
    if (Test-Path -LiteralPath $staging) {
        $resolved = (Resolve-Path -LiteralPath $staging).Path
        $tempRoot = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
        if (-not $resolved.StartsWith($tempRoot, [StringComparison]::OrdinalIgnoreCase)) { throw 'Unsafe temporary path.' }
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
