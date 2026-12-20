# Architecture discovery

Status: discovery and independent review complete. Awaiting owner approval. No implementation authorized.
Owner: Juno. Galileo designs; Callisto independently reviews.

Read AGENTS.md, docs/product.md, docs/design/DESIGN.md and the approved prototype.

Evaluate Kotlin, Compose, Media3, Room, MediaStore, Hilt, Coroutines and Flow. Do not assume these are final choices. Investigate actual gapless and configurable crossfade support, including decoder transitions, mixed sample rates, queue changes, seeking, audio focus and background playback. Compare alternatives if necessary. Specify a measurable audio validation spike; do not claim unrun tests passed.

Propose module boundaries, dependency graph, application contracts, playback state ownership, persistence schema, manual incremental indexing, and testing strategy. Demonstrate future TV UI and Artist Graph extension without speculative modules. Cover every mandatory MVP feature. Record tradeoffs and unresolved risks.

Callisto must review independently. Return findings and architecture proposal to the user for approval before application implementation. No production code authorized by this task.

## Task record

- **ID and goal** — `architecture-discovery`. Choose a reviewable mobile architecture and a way to prove both audio requirements before committing to an engine.
- **Acceptance** — Compare the eight candidate technologies, document boundaries, contracts, storage, scan and lifecycle, trace the full prototype and product scope to tests, give measurable audio gates and extension scenarios, record independent findings and unresolved decisions.
- **Non-goals** — No application, spike execution, UI changes or release promises. The 8,000-track milestone is a subset of MVP.
- **Allowed paths** — Juno writes this record, `docs/architecture.md`, `docs/audio-validation.md`, `docs/mvp-coverage.md` and the decisions, glossary and lessons records. Galileo and Callisto are read-only.
- **References** — [Instructions](../AGENTS.md), [workflow](../docs/workflow.md), [product](../docs/product.md), [design](../docs/design/DESIGN.md), [tokens](../docs/design/tokens.json), [approved HTML](../docs/design/Jupiter-prototype-v0.0.1.html), [agent roles](../.codex/agents/).

## Work history

- **2026-12-20 · Juno** — Started on clean `main` at `1fc9fe4`. Read the repository and specialist instructions, product, workflow and design sources. Inspected v0.0.1 (approved iteration v0.12) markup, styles, state and handlers, including lines 29–46. Prototype SHA-256 `49F5E52E94041203AD33D36279299E45FD65946D189733C3E4CEBCC9DC970DA4`. Source inspection only.
- **2026-12-20 · Galileo** — Designed the five-module graph, one service-owned logical player, replaceable rendering, local persistence and incremental indexing. Compared engine candidates and proposed an audio gate. Returned a read-only design to Juno.
- **2026-12-20 · Juno** — Checked primary Android and versioned Media3 sources, traced the prototype, integrated the design in three documents and recorded two proposals. No engine selected.
- **2026-12-20 · Callisto** — Independently compared the written draft with product, design, prototype, task and platform sources. Recommended revision on three high and four medium findings. Confirmed the prototype fingerprint and 22 named SVG classes.
- **2026-12-20 · Juno** — Revised the proposal on all seven findings and requested an independent follow-up on the revised files.
- **2026-12-20 · Callisto** — Rechecked the three revised documents. All seven findings closed at proposal level. Ready for owner review. No runtime verification implied.
- **2026-12-20 · Juno** — Added Callisto's final measurement clarification. For authored silence, locate a later marker with a known offset and block unresolved captures.
- **2026-12-20 · Juno** — The owner authorized committing and pushing the discovery documents. Architecture approval, the audio experiment and application implementation remain separate decisions.

## Independent review

| Priority | Callisto finding | Revision by Juno |
| --- | --- | --- |
| High | ExoPlayer reports platform diagnostics by default | Require explicit opt-out in every player factory and test the assembled manifest. |
| High | Back-to-back fades can leave no preparation time | Test A → B → C, short tracks and repeats. Check the preparation deadline. A missed eligible fade fails. |
| High | Playback callbacks and output presentation can diverge | Define a frame-based estimate, missing-clock fallback, committed-output races and separate PCM, route, gain and handoff limits. |
| Medium | Unrelated storage changes can starve a scan | Recheck audio-specific revisions under the captured watermark and test unchanged remounts. |
| Medium | Shuffle could briefly play the original first track | Add one atomic shuffled-context command and a deterministic first-play assertion. |
| Medium | Controller trust and cold restart were underspecified | Limit shared metadata, guard private commands by identity and document opt-in media-button recovery separately from the System UI resumption card. |
| Medium | A preimplementation experiment depended on the full app | Use a disposable service, journal and scan workload first. Repeat against the real integration before release. |

## Handoff

- **Changes** — [Proposed architecture](../docs/architecture.md), [audio evidence and validation plan](../docs/audio-validation.md), [MVP acceptance matrix](../docs/mvp-coverage.md), [ADR-001 and ADR-002](../docs/decisions.md), [verified lessons](../docs/lessons.md) and [glossary](../docs/glossary.md). This file remains the single task record.
- **Verification** — Reviewed the tracked diff and the three new documents. Checked Markdown rendering, table structure, link targets, prototype fingerprint, tokens, 22 distinct icon names, seven swatches, two audio defaults, duration range and M01–M14 identifiers. Checked the Android and Media3 sources cited in the proposal. Ran `git diff --check` and a separate whitespace check covering new files.
- **Unverified** — No browser interaction, application build, automated app tests, device playback, audio capture or 8,000-track benchmark. No application code was written.
- **Blockers to implementation** — Owner decisions on scope and policies, separate spike permission, measured engine feasibility and approval, missing design treatments, and explicit application authorization. No mobile feature was dropped.
- **Next step** — Request approval of the architecture and proposed validation criteria. If separately authorized, run the isolated audio experiment against an agreed support matrix and return its evidence for engine selection.
