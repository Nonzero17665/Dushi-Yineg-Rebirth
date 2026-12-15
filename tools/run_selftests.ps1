# One-shot regression: boot runServer, run `/dsh selftest all`, parse the PASS/FAIL table, exit with the failure count.
#
# Why a script: `selftest all` has 20+ items and half of them wait on ticks. Doing that by hand
# every commit is not reproducible. This collapses it into one command and one exit code.
#
# Usage:
#   powershell -NoProfile -File tools/run_selftests.ps1            # build first, then full run
#   powershell -NoProfile -File tools/run_selftests.ps1 -Quick     # sync tests only (~5s)
#   powershell -NoProfile -File tools/run_selftests.ps1 -NoBuild   # skip gradlew build
#
# Exit code = number of failed tests; 99 means build failed / server never came up / timeout.
# Requires JAVA_HOME to point at the JDK used by the Gradle toolchain; this script only passes it through.
#
# ASCII only on purpose: the script is invoked by both Windows PowerShell 5.1 and pwsh 7,
# and non-ASCII text in a .ps1 is a reliable source of encoding bugs.

param(
	[switch]$Quick,
	[switch]$NoBuild,
	[int]$TimeoutSeconds = 300,
	[string]$Command = "dsh selftest all"
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if ($Quick -and -not $PSBoundParameters.ContainsKey('Command')) {
	$Command = "dsh selftest all quick"
}

$gradlew = Join-Path $root 'gradlew.bat'
if (-not (Test-Path $gradlew)) {
	Write-Host "gradlew.bat not found: $gradlew"
	exit 99
}

if (-not $NoBuild) {
	Write-Host "[selftest] gradlew build ..."
	& $gradlew build --console=plain | Out-Null
	if ($LASTEXITCODE -ne 0) {
		Write-Host "[selftest] build failed; fix compilation before running the suite."
		exit 99
	}
}

$log = Join-Path $root 'run\logs\latest.log'
$start = Get-Date

$psi = New-Object System.Diagnostics.ProcessStartInfo
$psi.FileName = 'cmd.exe'
$psi.Arguments = '/c "gradlew.bat runServer --console=plain"'
$psi.WorkingDirectory = $root
$psi.UseShellExecute = $false
$psi.RedirectStandardInput = $true
$psi.RedirectStandardOutput = $true
$psi.RedirectStandardError = $true
$psi.CreateNoWindow = $true

Write-Host "[selftest] starting runServer ..."
$process = [System.Diagnostics.Process]::Start($psi)
# Async reads are mandatory: a synchronous ReadToEnd occupies the pipe and the server blocks once it fills up.
$stdout = $process.StandardOutput.ReadToEndAsync()
$stderr = $process.StandardError.ReadToEndAsync()

# The server keeps writing this file; reads can hit a half-written line. Retry a few times.
function Read-LogTail {
	param([string]$Path, [int]$Tail = 60)
	for ($attempt = 0; $attempt -lt 8; $attempt++) {
		try {
			return Get-Content $Path -Tail $Tail -Encoding Default -ErrorAction Stop
		} catch {
			Start-Sleep -Milliseconds 120
		}
	}
	return @()
}

function Find-Summary {
	param([string]$Path)
	for ($attempt = 0; $attempt -lt 8; $attempt++) {
		try {
			return Select-String -Path $Path -Pattern '\[selftest-all\].*PASS=(\d+) FAIL=(\d+) SKIP=(\d+)' -ErrorAction Stop |
				Select-Object -Last 1
		} catch {
			Start-Sleep -Milliseconds 120
		}
	}
	return $null
}
function Stop-RunServer {
	param($proc)
	try {
		$proc.StandardInput.WriteLine('stop')
		$proc.StandardInput.Flush()
	} catch { }
	if (-not $proc.WaitForExit(60000)) {
		try { $proc.Kill($true) } catch { }
	}
}

# Only trust output written after this launch: latest.log is overwritten every run.
$ready = $false
$deadline = (Get-Date).AddSeconds(180)
while ((Get-Date) -lt $deadline) {
	if (Test-Path $log) {
		$info = Get-Item $log
		if ($info.LastWriteTime -ge $start.AddSeconds(-2)) {
			$tail = Read-LogTail -Path $log
			if (($tail -join "`n") -match 'Done \(\d') { $ready = $true; break }
		}
	}
	Start-Sleep -Milliseconds 400
}

if (-not $ready) {
	Write-Host "[selftest] server did not become ready within 180s."
	Stop-RunServer $process
	exit 99
}

Write-Host "[selftest] running $Command"
$process.StandardInput.WriteLine($Command)
$process.StandardInput.Flush()

# Match on ASCII anchors only: the log encoding follows the JVM default charset,
# so Chinese literals inside a regex can silently never match.
$summary = $null
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while ((Get-Date) -lt $deadline) {
	Start-Sleep -Milliseconds 500
	if (Test-Path $log) {
		$match = Find-Summary -Path $log
		if ($match) {
			$summary = $match.Matches[0]
			break
		}
	}
}

Stop-RunServer $process

if (-not $summary) {
	Write-Host "[selftest] no summary line within $TimeoutSeconds s; treating as timeout."
	exit 99
}

$passCount = [int]$summary.Groups[1].Value
$failCount = [int]$summary.Groups[2].Value
$skipCount = [int]$summary.Groups[3].Value

Write-Host ""
Write-Host "===== selftest all ====="
Get-Content $log -Encoding Default |
	Select-String -Pattern '\[selftest-all\] (PASS|FAIL) (\w+)' |
	ForEach-Object {
		$m = $_.Matches[0]
		$state = $m.Groups[1].Value
		$name = $m.Groups[2].Value
		$color = if ($state -eq 'PASS') { 'Green' } else { 'Red' }
		Write-Host ("  {0,-4} {1}" -f $state, $name) -ForegroundColor $color
	}
Write-Host ""
Write-Host ("PASS={0} FAIL={1} SKIP={2}" -f $passCount, $failCount, $skipCount)
if ($skipCount -gt 0) {
	Write-Host "SKIP items need a player source; run their commands in-game."
}

$reportDir = Join-Path $root 'build'
if (-not (Test-Path $reportDir)) { New-Item -ItemType Directory -Path $reportDir | Out-Null }
$report = Join-Path $reportDir 'selftest-report.txt'
Get-Content $log -Encoding Default |
	Select-String -Pattern '\[selftest-all\]' |
	ForEach-Object { $_.Line } |
	Set-Content -Path $report -Encoding UTF8
Write-Host "log summary written to $report"

exit $failCount
