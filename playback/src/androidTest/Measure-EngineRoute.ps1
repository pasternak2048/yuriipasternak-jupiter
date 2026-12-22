# Read a timing.csv captured by EngineRouteTest. No ADB access, device writes or microphone.
param([Parameter(Mandatory)][string]$Path)
$ErrorActionPreference = 'Stop'
$lines = Get-Content -LiteralPath $Path
$metadata = $lines | Where-Object { $_ -match '^# gapless=' } | Select-Object -First 1
if ($metadata -notmatch 'fadeSeconds=(\d+),sourceFrames=(\d+)') { throw 'Missing fixture dimensions' }
$targetMs = [int]$Matches[1] * 1000
$lengthMs = [long]$Matches[2] / 48.0
$handoff = $lines | Where-Object { $_ -match '^# split, handoff=' } | Select-Object -First 1
if ($handoff -notmatch 'positionMs=(\d+), timeNs=(\d+)') { throw 'Missing handoff' }
$positionMs = [long]$Matches[1]
$handoffMs = [long]$Matches[2] / 1000000.0
$rows = $lines | Where-Object { $_ -notmatch '^#' } | ConvertFrom-Csv
$split = $rows | Where-Object { $_.phase -eq 'split' }
if ($handoff -notmatch 'issue=null$') { throw "Engine reported a transition issue: $handoff" }
$routes = @($split | Where-Object { [int]$_.routeType -gt 0 } | Select-Object -ExpandProperty routeType -Unique)
if ($routes.Count -ne 1) { throw 'Missing or changing route' }

# Each advancing frame timestamp estimates frame zero on the same monotonic clock.
function Get-DeckAnchor([int]$Deck) {
    $config = @($lines | Where-Object { $_ -match "^# split,$Deck,[0-9]+,rate=" })
    if ($config.Count -ne 1 -or $config[0] -notmatch 'rate=48000,') {
        throw 'Expected a single 48 kHz output per deck'
    }
    $points = @($split | Where-Object {
        [int]$_.deck -eq $Deck -and [long]$_.trackFrame -gt 0 -and [long]$_.trackNanoTime -gt 0
    } | ForEach-Object {
        [long]$_.trackNanoTime / 1000000.0 - [long]$_.trackFrame / 48.0
    } | Sort-Object)
    if ($points.Count -lt 3) { throw 'Insufficient timestamps' }
    $middle = [int][Math]::Floor($points.Count / 2)
    $median = ($points[$middle] + $points[$points.Count - 1 - $middle]) / 2
    if ($config[0] -notmatch 'playNs=(\d+)') { throw 'Missing output start' }
    [pscustomobject]@{
        Start = $median
        Spread = $points[-1] - $points[0]
        Startup = $median - [long]$Matches[1] / 1000000.0
    }
}

$a = Get-DeckAnchor 0
$bStart = $a.Start + $lengthMs
$spread = $a.Spread
if ($targetMs -gt 0) {
    $b = Get-DeckAnchor 1
    $bStart = $b.Start
    $spread = [Math]::Max($spread, $b.Spread)
}
$overlap = $a.Start + $lengthMs - $bStart
[pscustomobject]@{
    RouteType = [int]$routes[0]
    RequestedMs = $targetMs
    OutgoingStartupMs = [Math]::Round($a.Startup, 2)
    IncomingStartupMs = if ($targetMs -gt 0) { [Math]::Round($b.Startup, 2) }
    EstimatedOverlapMs = if ($targetMs -gt 0) { [Math]::Round($overlap, 2) }
    HandoffMinusEstimatedOnsetMs = [Math]::Round($handoffMs - $bStart, 2)
    PositionMinusEstimatedElapsedMs = [Math]::Round($positionMs - ($handoffMs - $bStart), 2)
    MaximumAnchorSpreadMs = [Math]::Round($spread, 2)
    ObservedUnderruns = ($split | ForEach-Object { [int]$_.underruns } | Measure-Object -Maximum).Maximum
}
