# Meowguard Spotify bridge (Windows only). Reads what Spotify is playing the same way zk does: from
# Windows' own media controls (what the volume flyout shows), so nothing has to be linked or installed.
# One process for the whole game (not a new one every second): it prints one line a second and looks
# for prev / next / toggle in a small file the mod writes. Talks to nothing on the network, and stops
# by itself when Minecraft closes.
param([int]$Parent, [string]$Art, [string]$Cmd)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await([object] $op, [type] $type) {
    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
    if (-not $task.Wait(2000)) { throw 'timeout' }
    return $task.Result
}
$mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]
$propType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]
$rasType = [Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime]
$readerType = [Windows.Storage.Streams.DataReader,Windows.Storage.Streams,ContentType=WindowsRuntime]
$manager = Await ($mgrType::RequestAsync()) $mgrType
$sep = [char]31
$inv = [Globalization.CultureInfo]::InvariantCulture
$lastKey = ''; $artLeft = 0; $artSeq = 0; $loops = 0

function Find-Session {
    foreach ($c in $manager.GetSessions()) { if ($c.SourceAppUserModelId -like '*Spotify*') { return $c } }
    return $null
}
function Clean([string] $s) { return $s.Replace([char]13, ' ').Replace([char]10, ' ').Replace([string]$sep, ' ') }

while ($true) {
    $loops++
    if (($loops % 5) -eq 0 -and -not (Get-Process -Id $Parent -ErrorAction SilentlyContinue)) { exit }
    $line = 'NONE'
    try {
        $session = Find-Session
        if ($null -ne $session) {
            $props = Await ($session.TryGetMediaPropertiesAsync()) $propType
            $status = [string] $session.GetPlaybackInfo().PlaybackStatus
            $title = Clean ([string] $props.Title)
            $artist = Clean ([string] $props.Artist)
            $position = 0.0; $end = 0.0
            try {
                $timeline = $session.GetTimelineProperties()
                $position = $timeline.Position.TotalSeconds
                $end = $timeline.EndTime.TotalSeconds
                if ($status -eq 'Playing') {
                    $since = ([DateTimeOffset]::UtcNow - $timeline.LastUpdatedTime).TotalSeconds
                    if ($since -gt 0 -and $since -lt 20) { $position += $since }
                }
                if ($end -gt 0.5 -and $position -gt $end) { $position = $end }
            } catch {}
            # the cover: read a few times after a song changes (Windows can be a moment late with it), then left alone
            $key = "$title|$artist"
            if ($key -ne $lastKey) { $lastKey = $key; $artLeft = 3 }
            if ($artLeft -gt 0) {
                $artLeft--
                try {
                    if ($null -ne $props.Thumbnail) {
                        $ras = Await ($props.Thumbnail.OpenReadAsync()) $rasType
                        $reader = [System.Activator]::CreateInstance($readerType, $ras)
                        $loaded = Await ($reader.LoadAsync([uint32]2097152)) ([uint32])
                        if ($loaded -gt 0) {
                            $bytes = New-Object byte[] ([int]$loaded)
                            $reader.ReadBytes($bytes)
                            [System.IO.File]::WriteAllBytes($Art, $bytes)
                            $artSeq++
                        }
                        $reader.Dispose(); $ras.Dispose()
                    }
                } catch {}
            }
            $line = "$status$sep$title$sep$artist$sep$($position.ToString($inv))$sep$($end.ToString($inv))$sep$artSeq"
        }
    } catch { $line = 'NONE' }
    [Console]::Out.WriteLine($line)   # fails once Minecraft is gone, which ends this script
    for ($i = 0; $i -lt 5; $i++) {
        if (Test-Path -LiteralPath $Cmd) {
            $c = ''
            try { $c = ([System.IO.File]::ReadAllText($Cmd)).Trim(); Remove-Item -LiteralPath $Cmd -Force } catch {}
            try {
                $s = Find-Session
                if ($null -ne $s) {
                    switch ($c) {
                        'prev'   { [void](Await ($s.TrySkipPreviousAsync()) ([bool])) }
                        'next'   { [void](Await ($s.TrySkipNextAsync()) ([bool])) }
                        'toggle' { [void](Await ($s.TryTogglePlayPauseAsync()) ([bool])) }
                    }
                }
            } catch {}
            break   # report the change straight away
        }
        Start-Sleep -Milliseconds 200
    }
}
