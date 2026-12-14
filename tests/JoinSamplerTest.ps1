# No live counters or game required.
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../diagnostics/YIA-Join-Sampler.ps1')
Set-StrictMode -Version Latest
function Check-YiaValue($Actual, $Expected) {
    if ("$Actual" -cne "$Expected") { throw "Expected $Expected, got $Actual" }
}
Check-YiaValue (Convert-YiaNumber 0.0041 1000000) 4100
Check-YiaValue (Convert-YiaNumber 2048 (1/1024)) 2
Check-YiaValue (Convert-YiaNumber ([double]::NaN)) '-'
Check-YiaValue (Convert-YiaNumber $null) '-'
Check-YiaValue (Convert-YiaNumber 'do-not-print') '-'
Check-YiaValue (Read-YiaCounter $null) '-'
$folder = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid().ToString())
[void][IO.Directory]::CreateDirectory($folder)
try {
    $old = Join-Path $folder 'YIA-Join-Samples-001.txt'
    [IO.File]::WriteAllText($old, 'do-not-print')
    $script:step = 0
    $script:disposed = 0
    function New-YiaReading([string]$Category,[string]$Name,[string]$Instance='') {
        $script:step++
        if ($script:step -eq 3) { return $null }
        $val=@(2301,63,0,500,4096,0.012,1024,0.001)[$script:step-1]
        $counter=[pscustomobject]@{ value=$val }
        $counter | Add-Member ScriptMethod NextValue { return $this.value }
        $counter | Add-Member ScriptMethod Dispose { $script:disposed++ }
        return $counter
    }
    function Read-YiaGame { return '6000 7100 8123' }
    function Start-Sleep([int]$Seconds) {
        Check-YiaValue $Seconds 2
        if ($script:step -gt 8) { throw 'end-test' }
        $script:step++
    }
    try {
        Start-YiaSampling $folder 1
        throw 'Missing simulated stop'
    } catch {
        if ($_.Exception.Message -ne 'end-test') { throw }
    }
    Check-YiaValue $script:disposed 7
    Check-YiaValue ([IO.File]::ReadAllText($old)) 'do-not-print'
    $report = [IO.File]::ReadAllLines((Join-Path $folder 'YIA-Join-Samples-002.txt'))
    Check-YiaValue $report.Length 5
    if ($report[4] -notmatch '^\d+ 2301 63 - 500 4 12000 1 1000 6000 7100 8123$') {
        throw 'Wrong counter columns'
    }
    if (($report -join '') -match 'do-not-print|[\\/][\\/]|[a-zA-Z]:\\') { throw 'Unexpected content' }
    Write-Host 'Join sampler tests passed'
} finally {
    [IO.Directory]::Delete($folder,$true)
}
