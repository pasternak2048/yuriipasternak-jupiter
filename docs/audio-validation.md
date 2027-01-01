# Audio engine decision and validation plan

## Hardware offload investigation — Pixel 9a, API 37, KOSS Porta Pro Wireless

**Closed. PCM remains the only production mode.** Offload reduced CPU time without demonstrating battery savings. PCM preserves Jupiter’s gapless trimming, crossfade, EQ, ReplayGain and visualization.

Media3 1.11.1 advertised stereo gapless offload for MP3 and AAC-LC at 44.1 and 48 kHz and Opus at 48 kHz. FLAC and Vorbis were unsupported. Muted pairs of 640 ms mono fixtures at 48 kHz showed:

- PCM completed every pair. Stock Media3 offloaded MP3 and AAC, confirmed via `AudioTrack.isOffloadedPlayback`. FLAC and Ogg Opus used PCM.
- Jupiter’s renderer with offload requested stalled around 110 ms on the first MP3 and AAC items. Restricting the EngineTrim lookahead guard to non-null codecs in a disposable build let both pairs finish. Other bypass paths can also have a null codec. Production retains the original guard.

### Two-hour Bluetooth comparison

An isolated release harness restarted the same 30-track local MP3 queue for four 30-minute blocks in PCM → offload → offload → PCM order. The Pixel was locked and unplugged with fixed volume and KOSS A2DP. Both modes used one deck without effects or crossfade.

| Mode (60 min total) | Process CPU (% of one core) | Whole-phone charge used |
| --- | ---: | ---: |
| PCM | 9.35% | 85 mAh |
| Experimental offload | ~2.58% | ~87.5 mAh |

CPU fell about 72%. The first offload block lacked a final sample, so its charge estimate uses the next block’s start. The small charge difference cannot establish a battery advantage for either mode.

No stalls or underruns were logged during sampled playback. After six transitions, offload reported a position about 25 seconds behind PCM at comparable elapsed time. Clock drift and audible gaps were not distinguished. Offload gaplessness remains unverified. Experimental code was removed.

## v0.4.1 background playback

For long tracks, Jupiter resolves the next source early and prepares the second decoder 15 seconds before the earliest possible crossfade. Pause, seek and queue changes trigger a fresh timing check. The gain ramp and five-second playback checkpoints remain unchanged.

The Pixel 9a passed 20 device checks, including delayed preload, crossfade and 60 gapless joins. In two one-hour KOSS runs, the phone lost two percentage points of charge each time. These tests showed no measurable battery or temperature improvement. Use process CPU counters for comparisons because Android battery accounting can attribute additional screen-off work to wake-lock holders. See the [measurement record](../tasks/implementation.md) for test conditions and limitations.

**Integrated validation · 2026-12-22 · preliminary device evidence.** The owner authorized Media3/ExoPlayer inside `:playback`. Both gapless and adjustable crossfade are mandatory. Keep rendering replaceable until the required cases pass.

## Crossfade retest · Pixel 9a · 2026-12-27

The 40 ms miss matched one mixer period. Reusing cold-start timing could place a primed deck near a mixer boundary. For PCM16, DeckClock now uses accepted frames beyond buffer capacity to estimate the mixer phase. It keeps the previous estimate if the new lead differs by more than one cycle or timing evidence is missing.

Muted speaker, 30 one-second fades (local traces in `playback/build/route-1-20261227-150511774`). Absolute overlap error p50/p95/max was 0.01/0.09/0.13 ms. Single 5 s and 12 s checks each measured 0.03 ms. Zero observed underruns across 32 trials. These are timestamp estimates on one route.

Muted KOSS Porta Pro Wireless (A2DP, route 8), 30 one-second fades (`playback/build/route-1-20261227-153454753`). Absolute overlap error p50/p95/max was 0.01/0.06/0.06 ms. Single 5 s and 12 s checks measured 0.05 and 0.02 ms respectively. Zero observed underruns across 32 trials. AudioTrack timestamps exclude any unobserved headphone-side effects.

Audible synthetic reference and split pairs on the same A2DP route (master 0.15) measured estimated overlaps of 1000.00, 4999.99 and 12000.00 ms with zero observed underruns. The listener reported smooth transitions with no clicks, gaps, distortion or unexpected volume changes. No external capture.

## Gapless stability · Pixel 9a and KOSS A2DP · 2026-12-27

All 30 muted WAV pairs matched the expected PCM with zero observed underruns (`playback/build/route-0-20261227-155641220`). Handoff callback skew p50/p95/max was 32.26/37.30/37.32 ms, not a measure of audible silence. The new uninterrupted 61-item WAV test passed all 60 joins using one output.

15/17 playback cases passed. Across the initial suite and five targeted reruns, AAC/M4A fell short by 1,024 or 2,048 frames in 5/6 runs (21.3 or 42.7 ms at 48 kHz). The repeat/duplicate WAV case used multiple outputs in 5/6 runs, preventing its single-output PCM comparison. Neither result proves a headphone-side gap. The initial audible WAV check was inconclusive because the fixture included timing dips.

**Audible WAV retest after fixes.** On Pixel 9a with KOSS Porta Pro Wireless (A2DP), the listener heard both four-second 450 Hz tones clearly without interruptions, including the midpoint join in the second tone. Zero observed underruns. Reproduce with `-e jupiterOutput calibrated -e jupiterFadeSeconds 0 -e jupiterSteady true`. This is a listening result for this route and fixture, not a calibrated capture.

**Retest after fixes.** A repeated same-period PCM configuration could reapply encoder delay. The sink now ignores equivalent trim configurations until reset or period change. A short successor could also reach EOS before the playlist append on Bluetooth. The renderer now limits excess lookahead during the handoff while the sink has pending audio.

On Pixel 9a with KOSS, both cases passed six consecutive paired reruns. All 24 AAC/MP3 pair comparisons had zero total frame delta. Each repeat/duplicate run used one output with exact PCM and zero observed underruns. The full muted playback suite passed 17/17, including 60 consecutive joins. Frame counts alone cannot prove audible continuity or exact lossy trim placement.

## v0.2.12 stability check · Pixel 9a · 2026-12-27

At 0965cdc on Android 17, all 16 playback instrumentation cases passed. The isolated 8,001-track scan, playback and paused checkpoint passed twice. The first app suite exposed an outdated About version assertion. After updating it to include the edition, all six app cases passed. Separate save and restore processes with the two-track fixture confirmed paused recovery with shuffle and repeat. No production code changed.

Muted speaker route (type 2), gapless enabled. All 37 trace runs reported zero observed underruns. Two gapless runs had at most 34.36 ms handoff skew. The 1/5/12 s fade checks (3/1/1 runs) had maximum estimated absolute overlap errors of 0.02/0.00/0.05 ms respectively.

A separate 30-run 1 s batch measured absolute overlap error p50/p95/max of 0.02/0.13/40.00 ms. Trial 20 estimated 1,040 ms of overlap, with outgoing/incoming startup times 235.67/154.05 ms. This repeats the earlier 40 ms outlier within the proposed 50 ms limit. Maximum handoff skew was 21.97 ms, position error 1.53 ms and anchor spread 2.94 ms. Local evidence is in `playback/build/route-1-20261227-145404351`. These timestamp estimates do not establish audible continuity or gain accuracy. This baseline predates the Bluetooth retests above. Calibrated captures and long uninterrupted playback remain open.

## Pixel 9a diagnostics

Android 17, API 37, Media3 1.11.1. Tests exercised real decoders and AudioTrack under an output wrapper that sets zero gain. No system volume change, microphone or music permission was required. Reported frame counts refer to PCM accepted by the outputs. External acoustic continuity, absolute gains after mixing and audible Bluetooth output remain unverified.

- **Sequential path.** Independent FFmpeg decoding confirmed 30,720 frames for each half at 48 kHz. Initial traces had 431 extra samples with a final MP3 and 648 extra per Ogg Opus stream. The adapter now handles declared MP3 padding on final drain and the Ogg granule endpoint. After correction, targeted pairs met the one-frame total-length tolerance. Lossless comparisons include one Media3 startup ramp. The short three-item repeat chain originally restarted its sink. Reducing the target PCM buffer from 500 to 200 ms delivered all 92,160 frames through one output on this phone.
- **Opus discontinuities.** A 200 ms start originally lost 648 frames of content and added the same amount of padding. Seeking to 320 ms lost 2,880 frames. The revised extractor, renderer and sink passed paused restore at 200 ms and live seeks at 320 and 327 ms into FLAC. The test checks total length, the last 20 ms of Opus against the source and the entire FLAC successor. Recheck decoder recreation cost and time origins on other devices and every Media3 upgrade.
- **Two outputs.** The original media-position trigger measured approximately 720, 4,720 and 11,760 ms of overlap for the 1, 5 and 12 second cases. Both submission and startup contributed. Using the outgoing startup delay alone overcorrected by about 40 ms. Changing the platform start threshold did not remove that error and was discarded. The revised scheduling estimate uses advancing timestamps, observed output cadence and the actual prefill interval. It falls back to media positions without reliable timing. Re-evaluate after route changes, pauses and seeks.
- **Alternative.** If independent captures fail the timing gates, move concatenation and overlap onto a single sample clock using the bounded PCM path below. This removes separate sink startup and gain timing from the join. It adds resampling, decoder scheduling, buffering and power risks. Keep the service, session, queue and contracts unchanged. No separate app is required.

### Muted speaker timing diagnostics

Pixel 9a, API 37, route type 2, mono PCM16 at 48 kHz. One run per setting in the final prefill comparison. The single-output gapless control had zero observed underruns and a handoff 31.57 ms after its expected boundary. The paired tests used 3, 11 and 25 second halves respectively. Values below are derived from [AudioTrack timestamps](https://developer.android.com/reference/android/media/AudioTrack#getTimestamp(android.media.AudioTimestamp)) via [Measure-EngineRoute.ps1](../playback/src/androidTest/Measure-EngineRoute.ps1).

| Requested overlap | Estimated overlap | Handoff after estimated onset | Largest anchor spread | Observed underruns |
| --- | --- | --- | --- | --- |
| 1,000 ms | 999.94 ms | 5.26 ms | 0.93 ms | 0 |
| 5,000 ms | 4,999.97 ms | 8.55 ms | 2.87 ms | 0 |
| 12,000 ms | 11,999.99 ms | 5.68 ms | 3.40 ms | 0 |

The displayed precision is computational. The differences from target are smaller than the observed timestamp spread. A single trial cannot establish repeatability, p95 error, click-free playback, final mix gain or acoustic alignment. The cadence estimate is a heuristic based on the common divisor of observed frame steps. Test other routes and OEMs before relying on it.

**Handoff correction.** The incoming media clock could run 106.74 ms ahead of estimated playback. The engine now uses predicted onset until the first advancing timestamp. The next three muted runs produced the following values. Positive overlap error means B started early.

| Target | Overlap error | Handoff skew | Reported position minus estimated elapsed | Startup A / B |
| --- | --- | --- | --- | --- |
| 1 s | +40.03 ms | +16.49 ms | −0.49 ms | 236.38 / 155.35 ms |
| 5 s | −0.08 ms | +3.92 ms | −0.92 ms | 221.99 / 180.82 ms |
| 12 s | −0.06 ms | +6.01 ms | −1.01 ms | 226.54 / 185.26 ms |

There were zero observed underruns. In the 1 s trial startup times differed by 81.03 ms, roughly twice the cycle allowed for by the estimate. Keep this observation separate from subsequent repetitions.

**Repeated 1 s fade, 2026-12-22.** Both settings on, 30 fresh muted instrumentation runs, the same Pixel and speaker route. The test compared the PCM submitted on each deck with its expected samples and observed zero underruns. The earlier 40.03 ms error did not recur. This batch covers one setting and one device. The anchor spread exceeds the measured overlap errors, so these estimates cannot establish sub-millisecond accuracy.

| Absolute value (ms) | p50 | p95 | Maximum |
| --- | --- | --- | --- |
| Estimated overlap error | 0.06 | 0.22 | 0.23 |
| Handoff skew | 6.27 | 9.94 | 10.56 |
| Position error | 0.68 | 1.21 | 1.24 |
| Anchor spread | 1.08 | 2.86 | 8.55 |

**Mode controls.** One further muted trial per remaining combination passed the submitted PCM comparison. Gapless alone and both off used the sequential path, with absolute handoff skews of 32.81 and 31.14 ms respectively. Crossfade alone at 1 s had 0.02 ms absolute estimated overlap error and 4.80 ms handoff skew. All three reported zero underruns. A sequential handoff skew measures the metadata timing, not a silent gap.

**Longer fades, Pixel 9a, 2026-12-22.** Three muted 5 s trials measured 5,000.11, 4,999.89 and 5,040.02 ms. The last trial had 245.59 / 164.14 ms startup delays, repeating the roughly 81 ms differential of the earlier 1 s outlier. A single 12 s trial had 0.05 ms absolute overlap error. All four showed zero underruns. Investigate startup variability before accepting the two-output scheduler. These samples are insufficient for a p95 decision.

**Bluetooth A2DP, Pixel 9a, 2026-12-22.** Route type 8 on all four muted split runs, zero reported underruns. The gapless control passed submitted PCM comparison with 29.66 ms absolute metadata handoff skew. Absolute estimated overlap errors for 1/5/12 s were 0.01/0.17/0.04 ms respectively. One trial each. Output timestamps cannot verify sound after Bluetooth encoding, transmission or speaker buffering.

## What the sources establish

| Evidence checked on 2026-12-20 | Implication for Jupiter |
| --- | --- |
| The [AndroidX release table and notes](https://developer.android.com/jetpack/androidx/releases/media3) list 1.11.1 stable and 1.12.0-rc01 as a release candidate. The 1.12 line includes a reversal of MP3 delay/padding handling, Opus end trimming, AAC MP4 edit-list fixes and offload changes. | Pin all Media3 artifacts to 1.11.1 for a reproducible control. Recheck availability at spike time, run the newer line separately and log the exact build. Do not assume fixes in the control. |
| [Playlists](https://developer.android.com/media/media3/exoplayer/playlists) support sequential transitions, live edits and duplicate items. [Format](https://developer.android.com/reference/androidx/media3/common/Format) carries encoder delay and padding. [1.11.1 DefaultAudioSink](https://raw.githubusercontent.com/androidx/media/1.11.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/audio/DefaultAudioSink.java) lines 716–717 configure trimming and 875–905 drain pending configuration and flush when output cannot be reused. | A prepared playlist is the gapless control. Correct trimming, timely decode and uninterrupted presentation each require separate proof. Disable offload, tunneling and silence skipping for the baseline. Preserve authored silence. |
| [Decoder reuse decisions](https://developer.android.com/reference/androidx/media3/exoplayer/DecoderReuseEvaluation) include changes of sample rate, encoding and channel count. [Format support](https://developer.android.com/media/media3/exoplayer/supported-formats?hl=en) depends on extractors and device decoders. [Concurrent instance limits](https://developer.android.com/reference/android/media/MediaCodecInfo.CodecCapabilities#getMaxSupportedInstances()) are upper bounds. | Log decoder reuse/recreation and output changes separately. A 44.1 → 48 kHz switch can lose continuity even if each item plays. A second decoder may fail under load. |
| The [Media3 fade request](https://github.com/androidx/media/issues/2) is open. No configurable overlap control was identified in the playlist API. The [Composition limitations](https://developer.android.com/media/media3/transformer/composition) also list audio crossfading. | Preloading addresses readiness. A volume ramp on a sequential stream cannot overlap distinct audio. Edit preview is a poor match for live queue changes and per-track control. |

## Engine candidates in test order

1. **Control.** Build every control and overlap deck through the same factory with `setUsePlatformDiagnostics(false)`. Keep measurement logs local to the spike. Use one ExoPlayer, active item plus the selected successor in one playlist. Avoid preparing a fresh player at each boundary. Test trimmed gapless first. Record native auto-advance against the coordinator's expected entry. This alone cannot qualify the MVP.
2. **First complete candidate.** Keep that path for sequential joins. For an overlap, prepare B paused at its playable start on a second ExoPlayer. A must end without automatic advancement to B. Start B at the target, adjust both gains against observed media clocks, then retire A and reuse its deck only if C can still be prepared before its deadline. Do not run two independent sessions, focus policies or shuffle algorithms. Test scheduling error, separate output latencies, decoder contention, and switching between playlist and overlap plans. A muted decoder must never consume the intro while waiting. A timer in the UI cannot drive audio.
3. **If either required mode fails.** Compare a single continuous PCM output. Decode ahead into bounded per-source buffers. Apply verified trim exactly once, normalize channels and resample to one route rate, compensate filter delay and carry fractional frames. Concatenate or mix at known frame indices into one `AudioTrack`. A buffered tail can permit sequential decoder reuse on constrained devices. Budget for extractors, read-ahead, underrun handling, route renegotiation, memory, DSP and power. Evaluate software codecs only for measured gaps after size and licensing review. Keep the same session, commands and tests.

Prefer the least complex candidate passing the whole approved matrix. A fallback that skips an eligible fade or drops gapless on a required transition fails that cell. If both fail, return traces and alternatives for a decision. No switch to a reduced MVP.

## Transition policy

The [prototype](design/Jupiter-prototype-v0.0.1.html) lines 32 and 42 start both switches on at 5 seconds. Store the independent booleans and integer 1–12 s value. At each automatic boundary resolve one operation.

| Gapless | Crossfade | Eligible pair | Ineligible for overlap |
| --- | --- | --- | --- |
| Off | Off | Ordinary sequential playback, no added silence | Same |
| On | Off | Contiguous trimmed join with no overlap | Same |
| Off | On | Overlap | Ordinary sequential playback |
| On | On | Overlap takes precedence | Contiguous trimmed join |

- Candidate eligibility requires a playable successor and known, positive playable lengths. Use `min(requested, lengthA / 2, lengthB / 2)` to prevent three simultaneously audible sources. That cap alone cannot guarantee decoder readiness. No implicit album exemption. Manual skips are immediate. A late seek or edit leaving insufficient time may use the configured non-overlap path, with the reason recorded. Unexpected readiness/resource failures on otherwise eligible transitions count as failures. Unknown trim metadata never licenses silence detection or guessing.
- Start at the playable end of A minus the effective overlap. Try complementary linear gains `1−x` and `x` over presented frames. Evaluate the audible midpoint dip. Equal-power gains require headroom for correlated signals. Freeze ramps with the audio clock when paused.
- A plan carries A/B occurrence IDs, queue revision and a generation. Invalidate stale callbacks when the chosen pair or its mode changes. Revalidate an unaffected plan on unrelated revisions. Until B is submitted, invalidate and reprepare on a changed successor, seek or settings change. No pair may be armed on both physical paths.
- **Handoff clock.** Mark B's first post-trim frame with positive planned gain, including authored silence. Estimate its presentation time from frame indices and advancing [AudioTrack timestamps](https://developer.android.com/reference/android/media/AudioTrack#getTimestamp(android.media.AudioTimestamp)) on a monotonic clock. Reports can be missing or refer to committed future frames. With no reliable output clock, use advancing engine position and a calibrated route delay if available, flag reduced confidence and re-anchor after route changes. A Media3 item callback alone cannot establish presentation time.
- **Publish once.** When the estimate crosses that marker during playback, update logical current, position anchor, session metadata and play ID together, even on a one-item repeat. Match events by plan generation. Use external capture to bound estimation error, including paths without sink access. A becomes a fading tail. Its end cannot advance the queue. Settings during overlap apply to the next pair.
- **Pending output.** If an edit or seek arrives between submission and the handoff callback, first reconcile the presentation estimate. Before the marker, invalidate B and flush cancellable frames only when the change invalidates the plan. If B is irrevocably queued, serialize affected edits against the committed transition, revalidate the target entry and reject any seek targeting a stale occurrence. Never advance metadata early. Pause, stop, clear and focus loss always interrupt immediately. Suppress invalidated callbacks and measure residual buffered sound.
- During overlap, seek collapses to B at the requested position. Next skips B exactly once. Previous selects by the logical order. Removing A silences its tail. Removing B stops both and advances once. Clear stops both. B failure before submission preserves A, invalidates B and replans. For already submitted B, reconcile committed frames first. After handoff keep B as the failed current, stop the tail and use the [service error policy](architecture.md). Never resurrect A silently.
- Focus loss and pause apply to both sources. Resume an intact plan from its frozen clocks, or discard the tail and resume the logical current after invalidation. On route loss stop output before replanning. Cold restore uses a single paused item. Confirm policy for unknown duration, late edits, short tracks, same-album boundaries with the owner.

## Reproducible in-module validation

With the Android SDK tools and FFmpeg available, use PowerShell from the repository root. The default instrumentation suite is silent. For retained timing evidence install the playback instrumentation APK directly because Gradle removes test packages on completion. Use a fresh run per route.

```powershell
.\playback\src\androidTest\EngineFixtures.ps1 -VerifyOnly
.\gradlew.bat :playback:testDebugUnitTest :playback:connectedDebugAndroidTest
adb install -r -t playback/build/outputs/apk/androidTest/debug/playback-debug-androidTest.apk
foreach ($seconds in 0,1,5,12) {
    .\playback\src\androidTest\Test-EngineRoute.ps1 -Seconds $seconds -Runs 1
}
```

Use `-Runs 30` per setting and repeat with `-DisableGapless`. [Test-EngineRoute.ps1](../playback/src/androidTest/Test-EngineRoute.ps1) saves each muted batch under `playback/build/route-*`. Supply `-Replay` with the CSV paths from one batch to recompute nearest-rank percentiles of absolute errors. Keep batches for distinct builds or physical devices separate even when model and software labels match. Preserve evidence before cleaning Gradle outputs.

The script uses the median of timestamp minus presented frames divided by sample rate for each deck. Subtracting the two inferred frame-zero times from the first file's duration estimates overlap. Anchor spread describes variation within a run, not absolute timing accuracy. For a gapless join the single output has no independent second anchor. Its handoff is compared to the known first-file length.

Use `jupiterOutput calibrated` only when the listener is ready or an external recording rig is prepared. For a subjective gapless comparison add `-e jupiterFadeSeconds 0 -e jupiterSteady true`. Compare the continuous reference with the split pair after the intentional one-second pause. Listen at the midpoint of the second tone. For quantitative capture, omit `jupiterSteady` to retain the correlation marks and use synchronized external recording. The calibrated mode enables audible output at 15% player gain, writes the reference PCM and logs timestamps. The user controls system volume and route. `jupiterFadeSeconds 0` selects the playlist path and `jupiterGapless false` disables the gapless setting. Repeat for speaker, wired and Bluetooth routes, retaining the raw files before uninstalling the test package.

**Execution.** Exercise the actual engine in `:playback` using JVM policy tests and Android instrumentation. Verify service, controller, Room recovery and real scan load through the main app. Do not create a separate experimental application.

**Proposed test floor.** Confirm the supported device, format and output combinations before running. A cell identifies the engine build, device/OS, route, ordered input pair, mode and duration. Record each as pass, fail, blocked or unmeasured. Include the following cases before proposing any compatibility claim.

| Dimension | Minimum proposed coverage |
| --- | --- |
| Fixtures | Generate a continuous, non-silent signal with known markers and split at a nonzero crossing. Encode halves independently. Include WAV PCM16 and FLAC, MP3 with LAME/Xing, AAC-LC/M4A with edit list, Ogg Opus with end trim. Add authored silence, VBR, untagged lossy, short, missing, malformed and truncated files as controls. Retain exact source frame counts and encoder settings. |
| Boundaries | Same-format pairs for each, WAV ↔ FLAC, MP3 ↔ AAC, FLAC ↔ Opus. Cover matched clocks, 44.1 ↔ 48 kHz and mono ↔ stereo in both directions where valid. Test both natural progression and repeat wrap, including identical track IDs with distinct entries, single-entry repeat and mixed-rate A → B → C chains with short and repeated middle tracks. |
| Hardware | Physical phones spanning the minimum API 29 and current target, at least two OEMs including a constrained device. Test internal speaker, wired/USB loopback and Bluetooth, plus route changes. Record device/build, actual sample rate, route, decoder, extensions, offload and thermal conditions. |
| Runs | Start with a short diagnostic run. For acceptance use 30 repetitions per required steady-state cell for gapless and 1/5/12 s fades. Exercise both-on and crossfade-only. Check every slider value on a reference pair and in policy tests. Include both-off and ineligible cases as controls. |
| Faults | Inject each of seek, skip, pause, current/next removal, reorder, play-next, append, shuffle, repeat, clear, settings change, decoder failure, missing file, access revocation and focus/route events before arming, after arming, between B submission and the handoff callback, during overlap and after the outgoing tail ends. Repeat with locked screen, notification and headset controls. Kill the process around checkpoint writes and reconnect. |

**Measure decoder readiness.** For A → B → C the time after A ends and before C must start is `lengthB − fadeAB − fadeBC`. A 2 s B between two 1 s fades leaves zero time to recycle A's decoder. Trace release, decoder creation and time to first usable C frame under load. Compare the available interval to the worst observed preparation time plus a proposed 50 ms scheduling margin. Test shorter, equal and longer intervals. Demonstrate sufficient buffered audio or another proven preparation path when reuse is too late. A missed deadline fails the candidate. Do not silently shorten or drop a fade to pass.

**Measure the signal.** Capture post-trim PCM with frame indices per stream, final mixed PCM where available and calibrated device output. For dual sinks, separate PCM taps alone miss output skew. Use synchronized loopback or a validated digital mix capture. Compare with independently decoded, delay-corrected reference files. Align markers by correlation, remove fixed capture latency and measure drift against a single-file control. If B begins with authored silence, identify a later marker and subtract its known frame offset to reconstruct the handoff. Silence alone cannot establish onset. Mark any unresolved estimate blocked. Test for lost, duplicated or inserted content, including preserved intentional silence. Measure overlap using two distinct tones and fit per-source gains over time. Include a correlated near-full-scale pair to expose clipping. Trace [output timestamps and underruns](https://developer.android.com/reference/android/media/AudioTrack), decoder init, position, session changes and queue events on one clock. Report capture resolution and uncertainty. Bluetooth or speaker recordings alone cannot establish frame accuracy.

**Proposed gates, final acceptance open**

| Check | Required result |
| --- | --- |
| Engine PCM, gapless | Matched lossless PCM has zero inserted, dropped or repeated frames. For tagged lossy and rate conversion, boundary timing differs by at most one output frame of rounding from the reference, with no cumulative drift. For untagged media report undecidable padding separately. |
| Route continuity | Use a level-matched single-file rendering of the intended join as a control on each route. On uninterrupted playback require zero underruns, no audible new gap or click, and no marker displacement over 1 ms after compensating fixed latency and drift. Compare peak first differences in a ±10 ms join window on the smooth fixture against the control, allowing at most 3 dB excess. Mark noisy or unresolved captures blocked. |
| Crossfade | Both tones actually overlap. Across repetitions, absolute overlap-duration error p95 ≤20 ms and maximum ≤50 ms versus the effective target. Estimate gains on 20 ms tone windows. Require absolute gain error ≤0.05 relative to the planned curves, monotonic within that tolerance, zero clipping, no lost intro, leaked tail or duplicate advance. Compare device timing with PCM traces. |
| Handoff | Proposed maximum absolute skew of 100 ms between captured B onset and the app's logical current/session metadata change. Apply the same bound to the reported position against the reference clock. Record controller and system UI propagation separately. Include muted preloading, authored silence, missing timestamps and an edit or seek during committed output. |
| Commands and recovery | Zero stale starts, incorrect current entries, duplicate events, unexpected auto-resumes or surviving audio after stop beyond measured output buffering. One session and one focus owner. Restore all acknowledged edits and the last committed position after process death. |
| Endurance | Two hours screen-off with repeated boundaries and the concurrent 8,000+ track scan workload. Zero crashes, ANRs, interruptions caused by the scan or growing decoder count. Compare CPU, memory, battery and thermal traces against the playlist control on the same hardware. Agree power limits before selection. |

Retain an offline report with fixture hashes, reference and capture method, raw frame/error counts, p50/p95/max, event timelines, reproducible failures and comparisons. Missing evidence or uncertainty larger than the tolerance leaves a gate open. Do not average away a failed cell. Require separate engine sign-off before proceeding.
