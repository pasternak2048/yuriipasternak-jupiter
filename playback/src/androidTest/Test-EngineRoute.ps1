# One muted diagnostic cell per invocation. Install the playback test APK once first.
[CmdletBinding(DefaultParameterSetName='Device')]
param(
    [Parameter(ParameterSetName='Device')][ValidateRange(0,12)][int]$Seconds = 1,
    [Parameter(ParameterSetName='Device')][ValidateRange(1,1000)][int]$Runs = 1,
    [Parameter(ParameterSetName='Device')][switch]$DisableGapless,
    [Parameter(ParameterSetName='Device')][string]$Adb = 'adb',
    [Parameter(ParameterSetName='Replay',Mandatory)][string[]]$Replay
)
$ErrorActionPreference = 'Stop'
if ($PSCmdlet.ParameterSetName -eq 'Device') {
    $folder = Join-Path $PSScriptRoot "../../build/route-$Seconds-$(Get-Date -Format yyyyMMdd-HHmmssfff)"
    $folder = (New-Item -ItemType Directory -Path $folder).FullName
    Write-Host "Retaining muted traces in $folder"
    $package = 'com.yp.jupiter.playback.test'
    $gapless = (!$DisableGapless).ToString().ToLowerInvariant()
    $Replay = foreach ($run in 1..$Runs) {
        $result = & $Adb shell am instrument -w -r -e class com.yp.jupiter.playback.EngineRouteTest `
            -e jupiterOutput trace -e jupiterFadeSeconds $Seconds -e jupiterGapless $gapless `
            "$package/androidx.test.runner.AndroidJUnitRunner"
        $log = $result -join "`n"
        if ($LASTEXITCODE -ne 0 -or $log -notmatch 'OK \(1 test\)' -or
            $log -notmatch 'jupiter_route_dir=(EngineRoute-\d+)') {
            throw "Run $run failed. $log"
        }
        $path = Join-Path $folder "$run.csv"
        & $Adb exec-out run-as $package cat "files/$($Matches[1])/timing.csv" |
            Set-Content -LiteralPath $path -Encoding utf8
        if ($LASTEXITCODE -ne 0) { throw "Capture failed on run $run" }
        $path
    }
}

# Reject duplicated captures or mixed configurations instead of silently pooling them.
$seen = @{}
$cell = $null
$results = foreach ($path in $Replay) {
    $row = & "$PSScriptRoot/Measure-EngineRoute.ps1" -Path $path
    $header = Get-Content -LiteralPath $path -TotalCount 2
    $key = ($header -join ' ') + " route=$($row.RouteType)"
    if ($cell -and $cell -ne $key) { throw 'Mixed device, fixture, setting or route' }
    $cell = $key
    $hash = (Get-FileHash -LiteralPath $path).Hash
    if ($seen[$hash]) { throw "Duplicate capture at $path" }
    $seen[$hash] = $true
    $row
}
$results = @($results)
if (!$results.Count) { throw 'No traces supplied' }
Write-Host "$cell, runs=$($results.Count), maximum underruns=$(($results | Measure-Object ObservedUnderruns -Maximum).Maximum)"
if ($results.Count -lt 30) { Write-Host 'Fewer than 30 trials. Diagnostic only.' }

function Get-TimingSummary([string]$Metric, [double[]]$Values) {
    $sorted = @($Values | ForEach-Object { [Math]::Abs($_) } | Sort-Object)
    [pscustomobject]@{
        AbsoluteMilliseconds = $Metric
        P50 = $sorted[[int][Math]::Ceiling(0.5 * $sorted.Count) - 1]
        P95 = $sorted[[int][Math]::Ceiling(0.95 * $sorted.Count) - 1]
        Max = $sorted[-1]
    }
}
if ($results[0].RequestedMs -gt 0) {
    Get-TimingSummary 'Overlap error' ($results | ForEach-Object {
        [Math]::Round($_.EstimatedOverlapMs - $_.RequestedMs, 2)
    })
}
Get-TimingSummary 'Handoff skew' $results.HandoffMinusEstimatedOnsetMs
Get-TimingSummary 'Position error' $results.PositionMinusEstimatedElapsedMs
Get-TimingSummary 'Anchor spread' $results.MaximumAnchorSpreadMs
