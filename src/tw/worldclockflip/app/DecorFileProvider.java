package tw.worldclockflip.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/** Read-only provider for the exported decor pack zip (share sheet).
 *  Serves exactly one file from the app cache; no path traversal. */
public class DecorFileProvider extends ContentProvider {
    public static final String AUTHORITY = "tw.worldclockflip.app.files";

    public static Uri packUri() {
        return Uri.parse("content://" + AUTHORITY + "/worldclock-decor-pack.zip");
    }

    private File packFile() {
        return new File(getContext().getCacheDir(), "worldclock-decor-pack.zip");
    }

    /**
     * Resolve the one servable file, or null. The URI path must match
     * exactly and the canonical file must sit directly inside the
     * canonical cache dir -- no traversal variant can escape.
     * (Manifest: exported=false, grantUriPermissions=true; the share
     * intent grants read on this single URI only.)
     */
    private File resolve(Uri uri) {
        if (uri == null
                || !"/worldclock-decor-pack.zip".equals(uri.getPath())) {
            return null;
        }
        try {
            File cache = getContext().getCacheDir().getCanonicalFile();
            File f = packFile().getCanonicalFile();
            if (!cache.equals(f.getParentFile())
                    || !"worldclock-decor-pack.zip".equals(f.getName())) {
                return null;
            }
            return f;
        } catch (IOException e) {
            return null;
        }
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        File f = resolve(uri);
        if (!"r".equals(mode) || f == null || !f.isFile()) {
            throw new FileNotFoundException(String.valueOf(uri));
        }
        return ParcelFileDescriptor.open(f,
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        MatrixCursor c = new MatrixCursor(new String[]{
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        File f = resolve(uri);
        c.addRow(new Object[]{"worldclock-decor-pack.zip",
                f != null && f.isFile() ? f.length() : 0});
        return c;
    }

    @Override public String getType(Uri uri) {
        return resolve(uri) != null ? "application/zip" : null;
    }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s,
                                 String[] a) { return 0; }
}
