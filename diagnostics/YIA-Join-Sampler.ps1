#Requires -Version 5.1
# Years in Autumn. Optional Windows sampler for a regular Project Zomboid join.
# Start this before opening the game. Ctrl+C stops it in this window.
# No network, configuration changes, log access, or administrator rights.
[CmdletBinding()]
param([ValidateRange(1,60)][int]$Minutes = 30)

function New-YiaReading([string]$Category, [string]$Name, [string]$Instance = '') {
    $counter = $null
    try {
        $counter = [System.Diagnostics.PerformanceCounter]::new($Category, $Name, $Instance, $true)
        # Rate counters need an earlier sample. Do not record that first value.
        [void]$counter.NextValue()
        return $counter
    } catch {
        if ($null -ne $counter) { $counter.Dispose() }
        return $null
    }
}

function Convert-YiaNumber($Value, [double]$Scale = 1) {
    if ($null -eq $Value) { return '-' }
    try {
        $number = [double]$Value * $Scale
        if ($number -ge 0 -and $number -lt 1e13) {
            return [string][long][Math]::Round($number)
        }
    } catch { }
    return '-'
}

function Read-YiaCounter($Counter, [double]$Scale = 1) {
    if ($null -ne $Counter) {
        try { return Convert-YiaNumber ($Counter.NextValue()) $Scale } catch { }
    }
    return '-'
}

function Read-YiaGame {
    # A direct Java launch may have no distinct game process name.
    # Leave those columns empty instead of inspecting unrelated Java processes.
    $games = @()
    try {
        $games = @([System.Diagnostics.Process]::GetProcessesByName('ProjectZomboid64'))
        if ($games.Count -eq 1) {
            $game = $games[0]
            $ram = Convert-YiaNumber $game.WorkingSet64 (1 / 1MB)
            $privateBytes = Convert-YiaNumber $game.PrivateMemorySize64 (1 / 1MB)
            $cpu = Convert-YiaNumber $game.TotalProcessorTime.TotalMilliseconds
            return "$ram $privateBytes $cpu"
        }
    } catch {
        # It is normal for a game to close between samples.
    } finally {
        foreach ($game in $games) { $game.Dispose() }
    }
    return '- - -'
}

function New-YiaReportFile([string]$Directory) {
    for ($n=1; $n -le 999; $n++) {
        $path = Join-Path $Directory ('YIA-Join-Samples-{0:000}.txt' -f $n)
        try {
            return [System.IO.File]::Open($path, 'CreateNew', 'Write', 'Read')
        } catch [System.IO.IOException] {
            if (-not [System.IO.File]::Exists($path)) { throw }
        }
    }
    throw 'No unused report name. Save the script in a new folder.'
}

function Start-YiaSampling([string]$Directory, [int]$Duration) {
    $stream = $null
    $writer = $null
    $counters = @()
    try {
        $counters = @(
            (New-YiaReading 'Memory' 'Available MBytes')
            (New-YiaReading 'Memory' '% Committed Bytes In Use')
            (New-YiaReading 'Memory' 'Pages Input/sec')
            (New-YiaReading 'Memory' 'Pages Output/sec')
            (New-YiaReading 'PhysicalDisk' 'Disk Read Bytes/sec' '_Total')
            (New-YiaReading 'PhysicalDisk' 'Avg. Disk sec/Read' '_Total')
            (New-YiaReading 'PhysicalDisk' 'Disk Write Bytes/sec' '_Total')
            (New-YiaReading 'PhysicalDisk' 'Avg. Disk sec/Write' '_Total')
        )
        $scales = @(1, 1, 1, 1, (1/1024), 1000000, (1/1024), 1000000)
        $stream = New-YiaReportFile $Directory
        $writer = [System.IO.StreamWriter]::new($stream, [System.Text.Encoding]::ASCII)
        $writer.AutoFlush = $true
        $writer.WriteLine('Years in Autumn | Windows join samples 1')
        $writer.WriteLine('Times from sampler start. Dash means unavailable. Disk and memory counters cover the whole PC.')
        $writer.WriteLine('Game CPU time is cumulative across all threads. Private memory is committed memory.')
        $writer.WriteLine('Elapsed_ms Free_MiB Commit_pct Pages_in_s Pages_out_s Read_KiB_s Read_us Write_KiB_s Write_us Game_RAM_MiB Game_private_MiB Game_CPU_ms')
        Write-Host ('Saving ' + [System.IO.Path]::GetFileName($stream.Name) + ' beside the script.')
        Write-Host 'Start Project Zomboid normally now. When the world responds, return here and press Ctrl+C.'
        Write-Host "Automatic stop in $Duration min."
        $watch = [System.Diagnostics.Stopwatch]::StartNew()
        while ($watch.Elapsed.TotalMinutes -lt $Duration) {
            Start-Sleep -Seconds 2
            $time = $watch.ElapsedMilliseconds
            $row = for ($i=0; $i -lt 8; $i++) { Read-YiaCounter $counters[$i] $scales[$i] }
            $game = Read-YiaGame
            $writer.WriteLine("$time " + ($row -join ' ') + ' ' + $game)
            if ($time -lt 4000 -or ($time % 30000) -lt 2000) {
                Write-Host ('{0,4}s   Available RAM {1} MiB   Commit {2}%   Disk read {3} us' -f [int]($time/1000), $row[0], $row[1], $row[5])
            }
        }
    } finally {
        if ($null -ne $writer) { $writer.Dispose() }
        if ($null -ne $stream) { $stream.Dispose() }
        foreach ($counter in $counters) { if ($null -ne $counter) { $counter.Dispose() } }
    }
}

if ($MyInvocation.InvocationName -ne '.') {
    if ([Environment]::OSVersion.Platform -ne [PlatformID]::Win32NT) {
        Write-Host 'This optional sampler is for Windows. The offline join report works on either platform.'
        return
    }
    Write-Host 'YEARS IN AUTUMN  /  Join sampler'
    Write-Host 'Records numbers for RAM, paging, disk activity and Project Zomboid. No log files or account details.'
    Write-Host 'The report stays in this folder. Only share it after reviewing it.'
    [void](Read-Host 'Press Enter to start, or Ctrl+C to cancel')
    try {
        Start-YiaSampling $PSScriptRoot $Minutes
    } catch {
        Write-Host 'Sampling stopped. Run from a local folder where you can create a text file.'
        [void](Read-Host 'Press Enter to close')
    }
}
