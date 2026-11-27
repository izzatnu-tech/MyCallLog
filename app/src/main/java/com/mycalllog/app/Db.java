package com.mycalllog.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * The app's own permanent copy of every call. Nothing is ever deleted from here
 * automatically, so the phone's own call-log limit does not matter.
 */
public class Db extends SQLiteOpenHelper {

    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) {
        super(c, "calls.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE calls (" +
                "_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "number TEXT," +
                "num_key TEXT NOT NULL," +
                "name TEXT," +
                "type INTEGER," +
                "date INTEGER NOT NULL," +
                "duration INTEGER NOT NULL DEFAULT 0," +
                "UNIQUE(date, num_key))");
        db.execSQL("CREATE INDEX idx_key_date ON calls(num_key, date)");
        db.execSQL("CREATE INDEX idx_date ON calls(date)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) { }

    /** Same person written as 079..., +96279..., 0096279... gets one key. */
    public static String key(String number) {
        if (number == null || number.trim().isEmpty()) return "unknown";
        StringBuilder d = new StringBuilder();
        for (char ch : number.toCharArray()) if (ch >= '0' && ch <= '9') d.append(ch);
        String s = d.toString();
        if (s.isEmpty()) return number.trim();
        if (s.length() > 8) s = s.substring(s.length() - 8);
        return s;
    }

    /** Returns true if this call was new. Existing calls are never overwritten. */
    public static boolean insert(SQLiteDatabase db, String number, String name, int type, long date, long duration) {
        String k = key(number);
        ContentValues v = new ContentValues();
        v.put("number", number == null ? "" : number);
        v.put("num_key", k);
        v.put("name", name);
        v.put("type", type);
        v.put("date", date);
        v.put("duration", Math.max(0, duration));
        long id = db.insertWithOnConflict("calls", null, v, SQLiteDatabase.CONFLICT_IGNORE);
        if (id == -1 && name != null && !name.isEmpty()) {
            db.execSQL("UPDATE calls SET name=? WHERE date=? AND num_key=? AND (name IS NULL OR name='')",
                    new Object[]{name, date, k});
        }
        return id != -1;
    }

    public long maxDate() {
        Cursor c = getReadableDatabase().rawQuery("SELECT MAX(date) FROM calls", null);
        try {
            return c.moveToFirst() ? c.getLong(0) : 0;
        } finally {
            c.close();
        }
    }

    // ---------- reading ----------

    public static class Call {
        public String number, name, key;
        public int type;
        public long date, duration;
    }

    public static class Group {
        public String key, number, name;
        public int count, missed;
        public long total, out, in, last, longest;
    }

    public static class Totals {
        public int count, missed, outCount, inCount;
        public long total, out, in, longest;
    }

    public List<Call> calls(long from, String keyOrNull) {
        List<Call> list = new ArrayList<>();
        String sql = "SELECT number,name,type,date,duration,num_key FROM calls WHERE date>=?" +
                (keyOrNull != null ? " AND num_key=?" : "") + " ORDER BY date DESC";
        String[] args = keyOrNull != null
                ? new String[]{String.valueOf(from), keyOrNull}
                : new String[]{String.valueOf(from)};
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try {
            while (c.moveToNext()) {
                Call x = new Call();
                x.number = c.getString(0);
                x.name = c.getString(1);
                x.type = c.getInt(2);
                x.date = c.getLong(3);
                x.duration = c.getLong(4);
                x.key = c.getString(5);
                list.add(x);
            }
        } finally {
            c.close();
        }
        return list;
    }

    public List<Group> groups(long from) {
        List<Group> list = new ArrayList<>();
        String sql = "SELECT num_key, COUNT(*), SUM(duration), MAX(date), " +
                "SUM(CASE WHEN type=2 THEN duration ELSE 0 END), " +
                "SUM(CASE WHEN type=2 THEN 0 ELSE duration END), " +
                "SUM(CASE WHEN type IN (3,5) THEN 1 ELSE 0 END), MAX(duration), " +
                "(SELECT number FROM calls b WHERE b.num_key=a.num_key ORDER BY date DESC LIMIT 1), " +
                "(SELECT name FROM calls b WHERE b.num_key=a.num_key AND name IS NOT NULL AND name<>'' ORDER BY date DESC LIMIT 1) " +
                "FROM calls a WHERE date>=? GROUP BY num_key ORDER BY SUM(duration) DESC, COUNT(*) DESC";
        Cursor c = getReadableDatabase().rawQuery(sql, new String[]{String.valueOf(from)});
        try {
            while (c.moveToNext()) {
                Group g = new Group();
                g.key = c.getString(0);
                g.count = c.getInt(1);
                g.total = c.getLong(2);
                g.last = c.getLong(3);
                g.out = c.getLong(4);
                g.in = c.getLong(5);
                g.missed = c.getInt(6);
                g.longest = c.getLong(7);
                g.number = c.getString(8);
                g.name = c.getString(9);
                list.add(g);
            }
        } finally {
            c.close();
        }
        return list;
    }

    public Totals totals(long from, String keyOrNull) {
        Totals t = new Totals();
        String sql = "SELECT COUNT(*), IFNULL(SUM(duration),0), " +
                "IFNULL(SUM(CASE WHEN type=2 THEN duration ELSE 0 END),0), " +
                "IFNULL(SUM(CASE WHEN type=2 THEN 0 ELSE duration END),0), " +
                "IFNULL(SUM(CASE WHEN type IN (3,5) THEN 1 ELSE 0 END),0), " +
                "IFNULL(SUM(CASE WHEN type=2 THEN 1 ELSE 0 END),0), " +
                "IFNULL(SUM(CASE WHEN type IN (1,7) THEN 1 ELSE 0 END),0), " +
                "IFNULL(MAX(duration),0) FROM calls WHERE date>=?" +
                (keyOrNull != null ? " AND num_key=?" : "");
        String[] args = keyOrNull != null
                ? new String[]{String.valueOf(from), keyOrNull}
                : new String[]{String.valueOf(from)};
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try {
            if (c.moveToFirst()) {
                t.count = c.getInt(0);
                t.total = c.getLong(1);
                t.out = c.getLong(2);
                t.in = c.getLong(3);
                t.missed = c.getInt(4);
                t.outCount = c.getInt(5);
                t.inCount = c.getInt(6);
                t.longest = c.getLong(7);
            }
        } finally {
            c.close();
        }
        return t;
    }
}
