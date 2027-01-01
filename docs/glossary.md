# Glossary

Terms used in [architecture discovery](../tasks/architecture-discovery.md).

| Term | Meaning |
| --- | --- |
| Queue context | The collection or ordered result from which playback starts, such as an album, shelf, search or playlist. |
| Track ID | Stable local identity of a catalog item, independent of its current source locator. |
| Queue entry | One occurrence of a track in a queue. Two occurrences of the same track have different entry IDs. |
| Effective order | The sequence a listener will hear after shuffle and explicit edits. The canonical order is the underlying unshuffled sequence. |
| Logical player | The single player exposed to the UI and system session, even when two audio sources are active. |
| Deck | A private playback instance assigned to one side of a transition. |
| Handoff | The point at which the incoming entry becomes current for playback, controls, metadata and listening history. |
| Gapless playback | Consecutive playable audio without inserted gaps, dropped content or overlapping tracks. Authored silence remains intact. |
| Crossfade | A timed overlap in which the outgoing audio fades down as the incoming audio fades up. |
| PCM frame | One sample per channel at one instant in a decoded audio stream. |
| Scan watermark | The last MediaStore generation covered by a committed scan for one volume and provider version. |
| Orbit | Four-moon planet on the launcher and About screen. Missing album covers use a music note. |
| Cast receiver | A device that retrieves and decodes the original file served by the optional Cast edition. |
| Handoff skew | Time difference between the application handoff callback and estimated incoming audio onset. It does not directly measure a gap. |
| Underrun | The audio output runs out of buffered data before more frames are available. |
