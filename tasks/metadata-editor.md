# Embedded metadata editor

Track ⋮ → Edit tags edits a single local file, including its artwork. Pause the active song first. Android 10 recoverable permission prompts and Android 11+ MediaStore write requests retry once after consent. SAF depends on the provider granting writable access.

The data module stages changes with io.github.kyant0:taglib:1.0.6. Edits share the catalog writer lock with indexing. Before writing, compare extracted audio packet digests and recheck source identity. Keep the first original in private no-backup storage until restoration or app data removal. Verify the written bytes, publish catalog metadata and source evidence in one Room transaction, and roll back if validation fails. Recovery requires the original source still be accessible. A full-file backup consumes space for each edited track.

Pixel 9a offline debug installed. Portrait and landscape editor tests passed. Disposable MP3, FLAC and M4A MediaStore tests passed for eight tags, cover replacement, retention and removal, rescan identity, stale edits, forced rollback, simulated interruption and byte-exact restoration. Eight lyrics regression cases passed. Other formats remain unverified.

Pixel 9a API 37, isolated package, shell-owned disposable MP3. Denying the Android write prompt left the file unchanged with no backup. On approval the editor embedded the external PNG selected in DocumentsUI as a 512 × 512 JPEG. Confirmed the catalog revision advanced, compressed audio SHA-256 was unchanged, and the recovery copy matched the entire original MP3. The Compose test clock must advance while handling permission results. No personal music edited.
