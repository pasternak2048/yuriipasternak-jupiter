# Local playlist files

Collection → Import previews ordered, unique local matches before creating a named playlist. Android supplies the document URI. Entries only match the existing library. Jupiter never opens listed paths or URLs. Limit input to 8 MiB and 100,000 entries. Decode UTF-8, with a Windows-1252/1251 fallback for legacy M3U based on match count.

Playlist ⋮ → Export writes UTF-8 extended M3U or M3U8 with relative paths for known primary storage directories and Android storage paths otherwise. Audio files are never copied.

Five JVM tests passed. Pixel 9a portrait and landscape tests passed for temporary MediaStore documents in both formats, preview, cancellation, creation, export options and existing playlist management. Installed offline debug locally.

An isolated Pixel install indexed 7,202 available tracks with filenames. Android DocumentsUI saved M3U and M3U8 files to Downloads and opened both through the import picker. Both previews matched 3 tracks and skipped 0. After renaming and creating each playlist, the stored track IDs and order matched the original.
