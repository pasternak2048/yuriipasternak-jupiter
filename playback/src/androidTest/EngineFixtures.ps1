# Regenerate the eight tiny offline Android fixtures with PowerShell 7 and FFmpeg.
# Use -VerifyOnly to print hashes, packet trim information and independent decode sizes.
# Reference build N-123522-gac4d50cb26-20260317. No input files or microphone.
param([switch]$VerifyOnly)

$ErrorActionPreference = 'Stop'
$assetDir = Join-Path $PSScriptRoot 'assets'
[void][System.IO.Directory]::CreateDirectory($assetDir)

function Write-EngineFixture([byte[]]$pcm, [string]$name, [string[]]$encoder) {
    if ($VerifyOnly) { return }
    $start = [System.Diagnostics.ProcessStartInfo]::new('ffmpeg')
    $start.UseShellExecute = $false
    $start.RedirectStandardInput = $true
    $options = @(
        '-v', 'error', '-y', '-f', 's16le', '-ar', '48000', '-ac', '1', '-i', 'pipe:0',
        '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact'
    ) + $encoder + (Join-Path $assetDir $name)
    foreach ($option in $options) { $start.ArgumentList.Add($option) }
    $process = [System.Diagnostics.Process]::Start($start)
    try {
        $process.StandardInput.BaseStream.Write($pcm, 0, $pcm.Length)
        $process.StandardInput.Close()
        $process.WaitForExit()
        if ($process.ExitCode -ne 0) { throw "Encoding failed for $name" }
    } finally {
        $process.Dispose()
    }
}

# Two independently encoded halves of a continuous 443 Hz triangle. The second
# begins at a nonzero sample. EngineFixtures.referencePcm constructs the same bytes.
foreach ($part in 0, 1) {
    $frames = 30720
    $samples = [short[]]::new($frames)
    for ($i = 0; $i -lt $frames; $i++) {
        $phase = (($part * $frames + $i) * 443 + 7000) % 48000
        $samples[$i] = [Math]::Abs($phase - 24000) - 12000
    }
    $pcm = [byte[]]::new(2 * $frames)
    [Buffer]::BlockCopy($samples, 0, $pcm, 0, $pcm.Length)
    Write-EngineFixture $pcm "Engine$part.flac" @('-c:a', 'flac', '-compression_level', '8', '-metadata_header_padding', '0')
    Write-EngineFixture $pcm "Engine$part.mp3" @('-c:a', 'libmp3lame', '-q:a', '4', '-write_xing', '1', '-id3v2_version', '0')
    Write-EngineFixture $pcm "Engine$part.m4a" @('-c:a', 'aac', '-profile:a', 'aac_low', '-b:a', '96k', '-use_editlist', '1')
    Write-EngineFixture $pcm "Engine$part.ogg" @('-c:a', 'libopus', '-b:a', '64k', '-vbr', 'on', '-frame_duration', '20')

    foreach ($extension in 'flac', 'mp3', 'm4a', 'ogg') {
        $path = Join-Path $assetDir "Engine$part.$extension"
        $probe = ffprobe -v error -select_streams a:0 -show_packets -of json $path | ConvertFrom-Json
        if ($LASTEXITCODE -ne 0) { throw "Packet inspection failed for $path" }
        $trim = $probe.packets.side_data_list | Where-Object { $_.side_data_type -eq 'Skip Samples' }
        $rows = ffmpeg -v error -i $path -c:a pcm_s16le -f framecrc -
        if ($LASTEXITCODE -ne 0) { throw "Decoding failed for $path" }
        $decoded = $rows | Where-Object { $_ -notmatch '^#' } | ForEach-Object {
            [int]$_.Split(',')[3]
        } | Measure-Object -Sum
        if ($decoded.Sum -ne $frames) { throw "Unexpected decoded frame count for $path" }
        [pscustomobject]@{
            Fixture = "Engine$part.$extension"
            Packets = $probe.packets.Count
            Skip = [int]($trim.skip_samples | Measure-Object -Sum).Sum
            Discard = [int]($trim.discard_padding | Measure-Object -Sum).Sum
            Decoded = $decoded.Sum
            SHA256 = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash
        }
    }
}
