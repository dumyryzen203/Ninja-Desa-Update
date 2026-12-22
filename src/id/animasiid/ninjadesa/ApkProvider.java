package id.animasiid.ninjadesa;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Penyedia berkas APK hasil pembaruan untuk pemasang Android.
 * Hanya melayani satu berkas tetap di cacheDir/updates/, baca saja,
 * tanpa AndroidX. Akses dari aplikasi lain hanya lewat izin URI
 * yang diberikan saat intent instalasi (exported=false).
 */
public class ApkProvider extends ContentProvider {
    public static final String AUTHORITY = "id.animasiid.ninjadesa.apkprovider";
    static final String FILE_NAME = "NinjaDesa-update.apk";

    private File updateFile() {
        return new File(new File(getContext().getCacheDir(), "updates"), FILE_NAME);
    }

    private void checkUri(Uri uri) {
        String name = uri.getLastPathSegment();
        if (!FILE_NAME.equals(name))
            throw new IllegalArgumentException("berkas tidak dikenal");
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        checkUri(uri);
        if (!"r".equals(mode)) throw new FileNotFoundException("hanya baca");
        File f = updateFile();
        if (!f.isFile()) throw new FileNotFoundException("APK pembaruan belum ada");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        checkUri(uri);
        File f = updateFile();
        MatrixCursor cursor = new MatrixCursor(
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{FILE_NAME, f.isFile() ? f.length() : 0L});
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        checkUri(uri);
        return "application/vnd.android.package-archive";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("hanya baca");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("hanya baca");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("hanya baca");
    }
}
