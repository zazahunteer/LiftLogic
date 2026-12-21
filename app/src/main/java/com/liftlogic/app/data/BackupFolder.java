package com.liftlogic.app.data;

import android.content.ContentResolver;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import com.liftlogic.app.core.export.BackupRun;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** The folder the user chose, on this phone or in another app. Android gives access to this folder only. */
public final class BackupFolder implements BackupRun.Folder {
    private static final int BUFFER = 16 * 1024;
    /** The app of Android that shows the storage of the phone. */
    private static final String PHONE = "com.android.externalstorage.documents";

    private final ContentResolver resolver;
    private final Uri tree;
    private final Uri root;

    public BackupFolder(ContentResolver resolver, String address) {
        this.resolver = resolver;
        tree = Uri.parse(address);
        root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
    }

    static boolean isAllowed(ContentResolver resolver, String address) {
        for (UriPermission permission : resolver.getPersistedUriPermissions()) {
            if (permission.getUri().toString().equals(address) && permission.isWritePermission()) {
                return true;
            }
        }
        return false;
    }

    /** False when the folder was deleted, or the right to use it was taken back. */
    public boolean isThere() {
        return isAllowed(resolver, tree.toString()) && nameOf(root) != null;
    }

    /** "Documents / LiftLogic" for a folder of this phone, else the name its app gives it. */
    String name() {
        String inside = DocumentsContract.getTreeDocumentId(tree).replaceFirst("^[^:]*:", "");
        return PHONE.equals(tree.getAuthority()) && !inside.isEmpty() ? inside.replace("/", " / ") : nameOf(root);
    }

    /** Asks the app that owns the folder. It answers a missing file with an empty table or with an error. */
    private String nameOf(Uri file) {
        String[] column = {DocumentsContract.Document.COLUMN_DISPLAY_NAME};
        try (Cursor row = resolver.query(file, column, null, null, null)) {
            return row != null && row.moveToFirst() ? row.getString(0) : null;
        } catch (RuntimeException gone) {
            return null;
        }
    }

    @Override
    public String create(String name, String type) throws IOException {
        Uri file = DocumentsContract.createDocument(resolver, root, type, name);
        if (file == null) {
            throw new FileNotFoundException("No new file in the folder");
        }
        return file.toString();
    }

    @Override
    public void write(String file, byte[] content) throws IOException {
        try (OutputStream out = resolver.openOutputStream(Uri.parse(file), "wt")) {
            if (out == null) {
                throw new FileNotFoundException("The file can not be opened");
            }
            out.write(content);
        }
    }

    @Override
    public byte[] read(String file) throws IOException {
        try (InputStream in = resolver.openInputStream(Uri.parse(file))) {
            if (in == null) {
                throw new FileNotFoundException("The file can not be opened");
            }
            ByteArrayOutputStream content = new ByteArrayOutputStream();
            byte[] part = new byte[BUFFER];
            for (int length = in.read(part); length >= 0; length = in.read(part)) {
                content.write(part, 0, length);
            }
            return content.toByteArray();
        }
    }

    @Override
    public boolean exists(String file) {
        return nameOf(Uri.parse(file)) != null;
    }

    @Override
    public boolean delete(String file) {
        try {
            return DocumentsContract.deleteDocument(resolver, Uri.parse(file));
        } catch (FileNotFoundException | RuntimeException gone) {
            return false;
        }
    }
}
