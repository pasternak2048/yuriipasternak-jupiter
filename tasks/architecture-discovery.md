# Architecture discovery

Status: approved for investigation, not implementation.
Owner: Juno. Galileo designs; Callisto independently reviews.

Read AGENTS.md, docs/product.md, docs/design/DESIGN.md and the approved prototype.

Evaluate Kotlin, Compose, Media3, Room, MediaStore, Hilt, Coroutines and Flow. Do not assume these are final choices. Investigate actual gapless and configurable crossfade support, including decoder transitions, mixed sample rates, queue changes, seeking, audio focus and background playback. Compare alternatives if necessary. Specify a measurable audio validation spike; do not claim unrun tests passed.

Propose module boundaries, dependency graph, application contracts, playback state ownership, persistence schema, manual incremental indexing, and testing strategy. Demonstrate future TV UI and Artist Graph extension without speculative modules. Cover every mandatory MVP feature. Record tradeoffs and unresolved risks.

Callisto must review independently. Return findings and architecture proposal to the user for approval before application implementation. No production code authorized by this task.
