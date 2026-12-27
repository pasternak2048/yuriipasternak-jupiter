# Verified lessons
Record reusable lessons with task ID and evidence.

## 2026-12-27 · [implementation](../tasks/implementation.md)

- A median can conceal a one-cycle crossfade miss. Retain per-route distributions and maxima. The [Pixel retest](audio-validation.md) reduced the worst speaker estimate from 40.00 to 0.13 ms across comparable 30-run batches.
- Timing markers sound like volume dips. Use the steady fixture for listening and the marked fixture for synchronized measurements. Neither zero underruns nor matching frame totals alone proves audible continuity.
- Serialize isolated and regular app builds during screenshot export. Both write the debug APK path. Check the application ID in output metadata before installing, and verify PNG headers before replacing tracked assets.

## 2026-12-21 · [implementation](../tasks/implementation.md)

- **Separate observations from acceptance.** A decoded frame count can match the reference while a missing intro is replaced by trailing padding. The nonzero Opus diagnostic exposed this on the Pixel. Inspect the actual join as well as total duration.
- **Keep app tests isolated.** Connected testing removes its app at the end. Use the isolated application ID and a private document provider. The provider runs in a separate test process without the target app's Kotlin libraries.
- **Check the exact device toolchain.** On API 37 the initial Compose test setup failed before the first interaction. The explicit Espresso 3.7.0 dependency and application-context resource lookup allowed all nine UI cases to finish.
- **Time playback events when sampled.** Capture the listening clock and playing flag before queueing a tick. Otherwise a Room suspension can make a queued tick count silence after a stop. The delayed-checkpoint regression holds the write for 12 s after 300 ms of playback.

## 2026-12-20 · [architecture-discovery](../tasks/architecture-discovery.md)

These are source checks. Device behavior remains unmeasured.

- **Separate trim from output continuity.** [Media3 1.11.1 DefaultAudioSink](https://raw.githubusercontent.com/androidx/media/1.11.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/audio/DefaultAudioSink.java) configures trim at lines 716–717. Lines 875–905 drain pending audio and may flush the output. Inspect the output across configuration changes as well as the decoded frames.
- **Check platform reporting defaults.** [ExoPlayer 1.11.1](https://raw.githubusercontent.com/androidx/media/1.11.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/ExoPlayer.java) defaults to platform diagnostics at line 513. The [builder documentation](https://developer.android.com/reference/androidx/media3/exoplayer/ExoPlayer.Builder#setUsePlatformDiagnostics(boolean)) describes the data path to Android. Audit each player factory as well as network permissions.
- **Test chains of fades.** Two 1 s fades on either side of a 2 s middle track consume its whole playback time. The [readiness calculation](audio-validation.md) leaves no time to recycle the outgoing decoder after the first fade. Whether a particular device can meet that deadline remains unmeasured.
- **Compare generations only within a provider version.** [MediaStore](https://developer.android.com/reference/android/provider/MediaStore) documents volume-specific generations for additions and modifications and a full synchronization on version change. Reconcile a live ID inventory separately to detect absences.
- **Review backup rules for local-only data.** [Android Auto Backup](https://developer.android.com/identity/data/autobackup) includes databases by default. Device transfer can differ from cloud backup on some devices. Verify both before claiming that listening data stays on one device.
- **Use both design sources.** [DESIGN.md](design/DESIGN.md) requires track info, while the [v0.0.1 HTML](design/Jupiter-prototype-v0.0.1.html) menu at line 32 lacks it. Keep the action in scope and request the missing presentation.
