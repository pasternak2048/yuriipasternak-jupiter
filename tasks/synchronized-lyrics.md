# Synchronized lyrics

Implemented locally in the offline debug build. Player → ⋮ → Lyrics follows the playback clock and seeks by queue entry. Untimed lyrics remain readable. No scanning or playback engine changes.

Manual timed LRC imports are private per-track copies. Use automatic removes the override. Automatic lookup checks readable same-name LRC siblings via SAF or MediaStore, then embedded tags (ID3 USLT and millisecond SYLT, FLAC/Ogg comments, MP4 ©lyr). Android can hide non-audio siblings. The picker accepts UTF-8 or BOM-marked UTF-16 up to 512 KiB.

Manual dragging suspends automatic scrolling until Current line or a timed line is tapped. The clock adjusts timing per track from −5 to +5 seconds in 50 ms increments. Positive values delay highlighting and seek targets.

Validated eight JVM cases and the synthetic player flow on Pixel 9a in portrait and landscape, including manual scrolling, return, adjustment, seeking and reset. LyricsPersistenceTest passed in separate save and restore processes after deleting the source LRC and force-stopping the test package. Verified the private copy, rejected invalid replacement, per-track timing and reset. Installed offline debug.

Isolated Pixel library check read 7,203 tracks and detected 306 plain and five timed embedded texts. Verified plain loading and a 92-cue embedded track with real playback. No LRC files were present under Music. A temporary timestamp file imported via the catalog verified natural highlighting, forward and backward line taps and reset to the embedded cues. Removed temporary data and isolated packages. Picker interaction, sibling discovery and subjective vocal alignment remain unverified.
