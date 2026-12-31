# Decisions
Record ID, date, status, context, decision, consequences and evidence.

## ADR-001 — Android mobile boundaries

**2026-12-20 · Approved, minimum SDK 29** · [architecture-discovery](../tasks/architecture-discovery.md)

- **Context** — The full [offline mobile MVP](product.md) must preserve local data, support background playback and leave room for a TV UI and local Artist Graph.
- **Decision** — Use Kotlin with five modules. Keep a pure core, Compose mobile presentation, local Room/MediaStore adapters and a service-owned Media3 session behind interfaces. Wire them with Hilt. Use coroutines for bounded work and Flow for observable state.
- **Consequences** — The app owns wiring, the service owns playback and local files remain authoritative. Explicit dependency boundaries and migration tests cost more up front. No future product modules or network services are required.
- **Evidence** — [Technology comparison, contracts and storage](architecture.md), [coverage and unresolved design](mvp-coverage.md).

## ADR-002 — Audio engine selection

**2026-12-20 · Initial implementation approved, device validation pending** · [architecture-discovery](../tasks/architecture-discovery.md)

- **Context** — Both gapless playback and adjustable crossfade are mandatory. An API for sequential playlists alone cannot establish measured continuity or overlap.
- **Decision** — Implement Media3 with ExoPlayer in `:playback`. Keep one logical Player and one focus owner. Crossfade takes priority over gapless. Run validation in this module, without a separate experimental application.
- **Consequences** — If ExoPlayer fails a required case, investigate alternatives behind the engine boundary. Final engine acceptance requires measurements.
- **Evidence** — [Versioned sources, Pixel diagnostics and outstanding measurements](audio-validation.md). Final route and endurance gates remain open.

## ADR-003 — Device-local state

**2026-12-20 · Approved** · [Implementation](../tasks/implementation.md)

- **Context** — The owner specified local discovery, listening statistics and paused recovery.
- **Decision** — Scan MediaStore and manually selected folders incrementally. Persist queue order, shuffle, repeat, current item and position at key events and every 5 seconds. Restore paused after restart. Record starts and actual listening time separately. Qualify once at the earlier of 30 seconds and half the duration.
- **Consequences** — Reconcile overlapping sources before treating a track as unavailable. Exclude paused, buffering, seeking and preloading intervals from listening time. Disable platform diagnostics, analytics and cloud backup.
- **Evidence** — [Product baseline](product.md) and [core contracts](../core/src/main/kotlin/com/yp/jupiter/core/).

## ADR-004 — Isolate Google Cast

**2026-12-27 · Shipped in v0.2.10** · [Implementation](../tasks/implementation.md)

- **Context** — The optional sender requires network access and Google Play services. The standard edition must remain usable without either.
- **Decision** — Keep Cast dependencies, permissions and integration in Cast builds of `:app` and `:playback`. Use `com.yp.jupiter` for Offline and `com.yp.jupiter.cast` for Google Cast. One [release workflow](../.github/workflows/release.yml) builds both signed APKs from a tag, with a separate update manifest for each.
- **Consequences** — Both apps can coexist. They cannot update one another or share private storage. The Cast edition discloses Google SDK diagnostics and uses unencrypted local HTTP on a trusted network. Keep network permissions and the Cast SDK out of the offline APK.
- **Evidence** — See the [implementation record](../tasks/implementation.md) for permission checks, Pixel and Google TV Streamer tests, and remaining device coverage.

## ADR-005 — Process local audio per playback deck

**2026-12-29 · Approved for v0.2.19**

- **Decision** — Share immutable sound preferences across decks. Keep ReplayGain metadata, EQ history and pending output separate per deck. Apply processing after codec trimming, before the platform sink.
- **Consequences** — Overlapping tracks retain their own gain values. Retries reuse the processed buffer. Neutral settings and unsupported PCM encodings bypass processing. Cast receivers decode the original file.
- **Evidence** — SoundProcessorTest checks peak handling, metadata fallback and individual bands. EnginePlaybackTest checks tagged FLAC and EQ at the decoded output on Pixel 9a.

## ADR-006 — Portable library data and manual backups

**Approved for v0.3.0**

Room versions 5 and 6 preserve track IDs and mark old metadata for a one-time refresh on rescan. Sampled audio identities identify potential duplicates. The maintenance screen receives track IDs only.

Backups reference tracks independently of device-local IDs. Match samples, disambiguate by path and skip ambiguous references. Revalidate matches before the Room transaction. Serialize replacement with paused playback checkpoints, then reload the retained listening event. Preferences outside Room apply separately, so surface partial failures. No scheduled backup or network service is introduced.
