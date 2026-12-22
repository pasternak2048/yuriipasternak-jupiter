package com.yp.jupiter.app;

import android.content.BroadcastReceiver;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.RandomAccessFile;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Android launches the fixture APK separately from the Kotlin runtime in the app process. */
public final class FixtureProvider extends ContentProvider {
    public static final class Grant extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            context.getSharedPreferences("fixtures", Context.MODE_PRIVATE).edit()
                    .putBoolean("large", intent.getBooleanExtra("large", false)).apply();
            context.grantUriPermission("com.yp.jupiter.instrumented",
                    DocumentsContract.buildTreeDocumentUri("com.yp.jupiter.tests.audio", "root"),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        }
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        return "root".equals(uri.getLastPathSegment()) ? Document.MIME_TYPE_DIR : "audio/wav";
    }

    private int size(String id) { return 16000 * ("Alpha".equals(id) ? 24 : 30); }

    @Override public MatrixCursor query(Uri uri, String[] projection, String selection,
                                        String[] args, String sortOrder) {
        boolean children = "children".equals(uri.getLastPathSegment());
        boolean large = getContext().getSharedPreferences("fixtures", Context.MODE_PRIVATE).getBoolean("large", false);
        int count = children ? (large ? 8001 : 2) : 1;
        MatrixCursor cursor = new MatrixCursor(projection);
        for (int index = 0; index < count; index++) {
            String id = !children ? DocumentsContract.getDocumentId(uri)
                    : index == 0 ? "Alpha" : index == 1 ? "Beta" : "Track" + index;
            MatrixCursor.RowBuilder row = cursor.newRow();
            boolean root = "root".equals(id);
            for (String name : projection) {
                switch (name) {
                    case Document.COLUMN_DOCUMENT_ID: row.add(id); break;
                    case Document.COLUMN_DISPLAY_NAME: row.add(root ? "Test music" : id + ".wav"); break;
                    case Document.COLUMN_MIME_TYPE: row.add(root ? Document.MIME_TYPE_DIR : "audio/wav"); break;
                    case Document.COLUMN_LAST_MODIFIED: row.add(1000L); break;
                    case Document.COLUMN_SIZE: row.add(size(id) + 44); break;
                    default: row.add(null);
                }
            }
        }
        return cursor;
    }

    /** Distinct document IDs share two silent WAV payloads, bounding storage during stress tests. */
    @Override public synchronized ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String id = DocumentsContract.getDocumentId(uri);
        if (!"r".equals(mode) || !("Alpha".equals(id) || "Beta".equals(id) || id.matches("Track[0-9]{1,4}"))) {
            throw new FileNotFoundException();
        }
        File file = new File(getContext().getCacheDir(), "Alpha".equals(id) ? "Alpha.wav" : "Beta.wav");
        int bytes = size(id);
        if (file.length() != bytes + 44) {
            try (RandomAccessFile wav = new RandomAccessFile(file, "rw")) {
                wav.write(ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                        .put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + bytes)
                        .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
                        .putShort((short) 1).putShort((short) 1).putInt(8000).putInt(16000)
                        .putShort((short) 2).putShort((short) 16)
                        .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(bytes).array());
                wav.setLength(44 + bytes);
            } catch (IOException error) {
                throw new FileNotFoundException(error.getMessage());
            }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
}
