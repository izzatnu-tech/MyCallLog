package com.mycalllog.app;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Export / import of the app's own backup (CSV) and of "SMS Backup & Restore" call XML files. */
public class BackupIO {

    private static final Charset UTF8 = Charset.forName("UTF-8");

    public static int exportCsv(Context ctx, OutputStream os) throws Exception {
        Writer w = new BufferedWriter(new OutputStreamWriter(os, UTF8));
        w.write('﻿'); // so Excel shows Arabic correctly
        w.write("date_ms,readable_date,number,name,type,type_name,duration_seconds,duration\n");
        Cursor c = Db.get(ctx).getReadableDatabase()
                .rawQuery("SELECT date,number,name,type,duration FROM calls ORDER BY date", null);
        int n = 0;
        try {
            while (c.moveToNext()) {
                long date = c.getLong(0);
                int type = c.getInt(3);
                long dur = c.getLong(4);
                w.write(date + "," + q(Fmt.date(date)) + "," + q(c.getString(1)) + "," + q(c.getString(2)) + ","
                        + type + "," + q(Fmt.type(type)) + "," + dur + "," + q(Fmt.dur(dur)) + "\n");
                n++;
            }
        } finally {
            c.close();
        }
        w.flush();
        w.close();
        return n;
    }

    private static String q(String s) {
        if (s == null) return "";
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    /** Imports a CSV previously exported by this app. Returns number of new calls. */
    public static int importCsv(Context ctx, InputStream is) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(is, UTF8));
        String header = r.readLine();
        if (header == null) return 0;
        if (header.length() > 0 && header.charAt(0) == '﻿') header = header.substring(1);
        List<String> h = parseLine(header);
        int iDate = h.indexOf("date_ms"), iNum = h.indexOf("number"), iName = h.indexOf("name"),
                iType = h.indexOf("type"), iDur = h.indexOf("duration_seconds");
        if (iDate < 0 || iNum < 0 || iDur < 0) throw new Exception("bad file");
        SQLiteDatabase db = Db.get(ctx).getWritableDatabase();
        int added = 0;
        db.beginTransaction();
        try {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                List<String> f = parseLine(line);
                try {
                    long date = Long.parseLong(f.get(iDate).trim());
                    long dur = Long.parseLong(f.get(iDur).trim());
                    int type = iType >= 0 ? Integer.parseInt(f.get(iType).trim()) : 0;
                    String name = iName >= 0 && iName < f.size() ? f.get(iName) : null;
                    if (Db.insert(db, f.get(iNum), name, type, date, dur)) added++;
                } catch (Exception ignored) { }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
            r.close();
        }
        return added;
    }

    private static List<String> parseLine(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQ = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQ) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else inQ = false;
                } else cur.append(ch);
            } else if (ch == '"') inQ = true;
            else if (ch == ',') {
                out.add(cur.toString());
                cur.setLength(0);
            } else cur.append(ch);
        }
        out.add(cur.toString());
        return out;
    }

    /**
     * Imports the calls XML made by the "SMS Backup & Restore" app, e.g. a full backup
     * taken on the old Huawei phone. Returns number of new calls.
     */
    public static int importSmsBackupXml(Context ctx, InputStream is) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setInput(is, null);
        SQLiteDatabase db = Db.get(ctx).getWritableDatabase();
        int added = 0;
        db.beginTransaction();
        try {
            int ev;
            while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
                if (ev != XmlPullParser.START_TAG || !"call".equals(p.getName())) continue;
                Map<String, String> a = new HashMap<>();
                for (int i = 0; i < p.getAttributeCount(); i++) a.put(p.getAttributeName(i), p.getAttributeValue(i));
                try {
                    long date = Long.parseLong(a.get("date"));
                    long dur = a.get("duration") != null ? Long.parseLong(a.get("duration")) : 0;
                    int type = a.get("type") != null ? Integer.parseInt(a.get("type")) : 0;
                    String name = a.get("contact_name");
                    if (name != null && (name.equals("(Unknown)") || name.equals("null"))) name = null;
                    if (Db.insert(db, a.get("number"), name, type, date, dur)) added++;
                } catch (Exception ignored) { }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
            is.close();
        }
        return added;
    }

    public static int exportTo(Context ctx, Uri uri) throws Exception {
        OutputStream os = ctx.getContentResolver().openOutputStream(uri, "wt");
        if (os == null) throw new Exception("cannot open");
        return exportCsv(ctx, os);
    }
}
