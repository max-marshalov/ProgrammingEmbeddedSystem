# Program the Discovery and keep its GDB server open for external GDB clients.
[CmdletBinding(SupportsShouldProcess=$true, ConfirmImpact='High', DefaultParameterSetName='Program')]
param([string]$OpenOcd, [string]$Scripts,
      [Parameter(ParameterSetName='Config')][switch]$CheckConfig,
      [Parameter(ParameterSetName='Reset')][switch]$CheckReset)

$ErrorActionPreference = 'Stop'
$image = Join-Path $PSScriptRoot 'build/f4discovery-debugger.elf'
if (!$CheckConfig -and !$CheckReset -and !(Test-Path -LiteralPath $image -PathType Leaf)) { throw "Build the firmware first: $image" }

if (!$OpenOcd) {
    $installed = Get-Command openocd.exe -CommandType Application -ErrorAction SilentlyContinue
    if ($installed) {
        $OpenOcd = ($installed | Select-Object -First 1).Source
    } else {
        $plugins = Get-ChildItem 'C:/ST/STM32CubeIDE_*/STM32CubeIDE/plugins/com.st.stm32cube.ide.mcu.externaltools.openocd.win32_*' -Directory -ErrorAction SilentlyContinue |
            Sort-Object LastWriteTime -Descending | Select-Object -First 1
        if (!$plugins) { throw 'Supply -OpenOcd and, if needed, -Scripts for your OpenOCD installation.' }
        $OpenOcd = Join-Path $plugins.FullName 'tools/bin/openocd.exe'
    }
}
$OpenOcd = (Get-Command $OpenOcd -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
$bin = Get-Item -LiteralPath (Split-Path -Parent $OpenOcd)
$plugin = $bin.Parent.Parent
$cube = $plugin.Name -like 'com.st.stm32cube.ide.mcu.externaltools.openocd.*'
if ($cube -and !$Scripts) {
    $Scripts = Get-ChildItem (Join-Path $plugin.Parent.FullName 'com.st.stm32cube.ide.mcu.debug.openocd_*/resources/openocd/st_scripts') -Directory |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName
}
$serverArgs = @('-c','bindto 127.0.0.1','-c','gdb_port 3333','-c','tcl_port disabled','-c','telnet_port disabled')
if ($Scripts) { $serverArgs += @('-s', $Scripts) }
if ($cube -or ($Scripts -and (Split-Path -Leaf $Scripts) -eq 'st_scripts')) {
    $serverArgs += @('-c','set LUCH_STLINK_DAP 1')
}
$serverArgs += @('-f','openocd.cfg')
if ($CheckConfig) {
    $serverArgs += @('-c','echo [target names]','-c','reset_config','-c','shutdown')
    $logName = 'openocd-config.log'
} elseif ($CheckReset) {
    if (!$PSCmdlet.ShouldProcess('STM32F407 Discovery', 'Reset the board and leave the CPU halted; no flash write')) { return }
    $serverArgs += @('-c','init','-c','reset init','-c','wait_halt 2000','-c','echo RESET_HALT_OK','-c','shutdown')
    $logName = 'openocd-reset.log'
} else {
    if (!$PSCmdlet.ShouldProcess('STM32F407 Discovery', "Replace firmware with $image, verify and start GDB on localhost:3333")) { return }
    $serverArgs += @('-c','program build/f4discovery-debugger.elf verify','-c','reset halt')
    $logName = 'openocd-flash.log'
}
Push-Location $PSScriptRoot
try {
    [void][IO.Directory]::CreateDirectory((Join-Path $PSScriptRoot 'build'))
    $log = Join-Path (Join-Path $PSScriptRoot 'build') $logName
    Write-Host "OpenOCD log: $log"
    # Windows PowerShell wraps native stderr in ErrorRecord objects, including
    # ordinary OpenOCD progress. Use the process exit code for success/failure.
    $ErrorActionPreference = 'Continue'
    & $OpenOcd @serverArgs 2>&1 | ForEach-Object { $_.ToString() } | Tee-Object -FilePath $log
    if ($LASTEXITCODE) { throw "OpenOCD exited with code $LASTEXITCODE. See $log" }
} finally { Pop-Location }
