package com.mycalllog.app;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

/** Once a day, writes a full CSV copy of the log into a folder the user picked. */
public class AutoBackup {

    static final String FILE_NAME = "MyCallLog-backup.csv";
    private static final long DAY = 24L * 3600 * 1000;

    public static void maybeRun(Context ctx) {
        SharedPreferences p = CallSync.prefs(ctx);
        String tree = p.getString("backup_tree", null);
        if (tree == null) return;
        long last = p.getLong("backup_last", 0);
        if (System.currentTimeMillis() - last < DAY) return;
        try {
            runNow(ctx, Uri.parse(tree));
            p.edit().putLong("backup_last", System.currentTimeMillis()).apply();
        } catch (Exception ignored) { }
    }

    public static int runNow(Context ctx, Uri treeUri) throws Exception {
        ContentResolver cr = ctx.getContentResolver();
        String parentId = DocumentsContract.getTreeDocumentId(treeUri);
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId);
        Uri target = null;
        Cursor c = cr.query(children, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
        if (c != null) {
            try {
                while (c.moveToNext()) {
                    if (FILE_NAME.equals(c.getString(1))) {
                        target = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(0));
                        break;
                    }
                }
            } finally {
                c.close();
            }
        }
        if (target == null) {
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId);
            target = DocumentsContract.createDocument(cr, parent, "text/csv", FILE_NAME);
        }
        if (target == null) throw new Exception("cannot create backup file");
        return BackupIO.exportTo(ctx, target);
    }
}
