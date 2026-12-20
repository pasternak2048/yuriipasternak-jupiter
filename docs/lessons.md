# Verified lessons
Record reusable lessons with task ID and evidence.

## 2026-12-20 · [architecture-discovery](../tasks/architecture-discovery.md)

These are source checks. Device behavior remains unmeasured.

- **Separate trim from output continuity.** [Media3 1.11.1 DefaultAudioSink](https://raw.githubusercontent.com/androidx/media/1.11.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/audio/DefaultAudioSink.java) configures trim at lines 716–717. Lines 875–905 drain pending audio and may flush the output. Inspect the output across configuration changes as well as the decoded frames.
- **Check platform reporting defaults.** [ExoPlayer 1.11.1](https://raw.githubusercontent.com/androidx/media/1.11.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/ExoPlayer.java) defaults to platform diagnostics at line 513. The [builder documentation](https://developer.android.com/reference/androidx/media3/exoplayer/ExoPlayer.Builder#setUsePlatformDiagnostics(boolean)) describes the data path to Android. Audit each player factory as well as network permissions.
- **Test chains of fades.** Two 1 s fades on either side of a 2 s middle track consume its whole playback time. The [readiness calculation](audio-validation.md) leaves no time to recycle the outgoing decoder after the first fade. Whether a particular device can meet that deadline remains unmeasured.
- **Compare generations only within a provider version.** [MediaStore](https://developer.android.com/reference/android/provider/MediaStore) documents volume-specific generations for additions and modifications and a full synchronization on version change. Reconcile a live ID inventory separately to detect absences.
- **Review backup rules for local-only data.** [Android Auto Backup](https://developer.android.com/identity/data/autobackup) includes databases by default. Device transfer can differ from cloud backup on some devices. Verify both before claiming that listening data stays on one device.
- **Use both design sources.** [DESIGN.md](design/DESIGN.md) requires track info, while the [v0.0.1 HTML](design/Jupiter-prototype-v0.0.1.html) menu at line 32 lacks it. Keep the action in scope and request the missing presentation.
