# Decisions
Record ID, date, status, context, decision, consequences and evidence.

## ADR-001 — Android mobile boundaries

**2026-12-20 · Proposed, awaiting owner approval** · [architecture-discovery](../tasks/architecture-discovery.md)

- **Context** — The full [offline mobile MVP](product.md) must preserve local data, support background playback and leave room for a TV UI and local Artist Graph.
- **Proposed decision** — Use Kotlin with five modules. Keep a pure core, Compose mobile presentation, local Room/MediaStore adapters and a service-owned Media3 session behind interfaces. Wire them with Hilt. Use coroutines for bounded work and Flow for observable state.
- **Consequences** — The app owns wiring, the service owns playback and local files remain authoritative. Explicit dependency boundaries and migration tests cost more up front. No future product modules or network services are required.
- **Evidence** — [Technology comparison, contracts and storage](architecture.md), [coverage and unresolved design](mvp-coverage.md).

## ADR-002 — Audio engine selection

**2026-12-20 · Proposed, engine undecided** · [architecture-discovery](../tasks/architecture-discovery.md)

- **Context** — Both gapless playback and adjustable crossfade are mandatory. An API for sequential playlists alone cannot establish measured continuity or overlap.
- **Proposed decision** — Keep one logical Player and one focus owner. Compare the ExoPlayer playlist control and coordinated overlap against the approved signal and lifecycle criteria. If necessary evaluate two decode paths feeding one PCM output.
- **Consequences** — The engine remains open until required cases pass. The spike needs separate permission. Failed cases must return for review before accepting any change in compatibility.
- **Evidence** — [Versioned sources, proposed policy and planned measurements](audio-validation.md). No device measurements exist for this task.
