package com.yp.jupiter.core

import java.io.InputStream
import java.io.OutputStream

data class BackupExtras(
    val sound: SoundSettings,
    val language: String,
    val followSystem: Boolean,
    val folders: Set<String>,
    val orders: Map<String, String>,
)

interface BackupPreview {
    val matched: Int
    val missing: Int
    val playlists: Int
    val favorites: Int
    val extras: BackupExtras
}

/** The caller owns the document streams. A preview is valid only for the library it matched. */
interface LibraryBackup {
    suspend fun export(output: OutputStream, extras: BackupExtras)
    suspend fun preview(input: InputStream): BackupPreview
    suspend fun restore(preview: BackupPreview)
}
