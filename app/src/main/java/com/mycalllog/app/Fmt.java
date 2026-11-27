package com.mycalllog.app;

import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class Fmt {

    public static String dur(long sec) {
        if (sec <= 0) return "0 ث";
        long h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        if (h > 0) return h + " س " + m + " د " + s + " ث";
        if (m > 0) return m + " د " + s + " ث";
        return s + " ث";
    }

    private static SimpleDateFormat df;

    public static synchronized String date(long ms) {
        if (df == null) {
            DateFormatSymbols sym = new DateFormatSymbols(Locale.US);
            sym.setAmPmStrings(new String[]{"ص", "م"});
            df = new SimpleDateFormat("yyyy/MM/dd  h:mm a", sym);
        }
        return df.format(new Date(ms));
    }

    public static String type(int t) {
        switch (t) {
            case 1: return "وارد";
            case 2: return "صادر";
            case 3: return "فائت";
            case 4: return "بريد صوتي";
            case 5: return "مرفوض";
            case 6: return "محظور";
            case 7: return "وارد (جهاز آخر)";
            default: return "أخرى";
        }
    }

    public static int color(int t) {
        switch (t) {
            case 1: case 7: return 0xFF1565C0; // blue
            case 2: return 0xFF2E7D32;        // green
            case 3: case 5: case 6: return 0xFFC62828; // red
            default: return 0xFF616161;
        }
    }

    public static final String[] PERIODS = {"كل الوقت", "اليوم", "آخر 7 أيام", "هالشهر", "آخر 30 يوم", "هالسنة"};

    public static long periodStart(int i) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        switch (i) {
            case 1: return c.getTimeInMillis();
            case 2: c.add(Calendar.DAY_OF_MONTH, -6); return c.getTimeInMillis();
            case 3: c.set(Calendar.DAY_OF_MONTH, 1); return c.getTimeInMillis();
            case 4: c.add(Calendar.DAY_OF_MONTH, -29); return c.getTimeInMillis();
            case 5: c.set(Calendar.DAY_OF_YEAR, 1); return c.getTimeInMillis();
            default: return 0;
        }
    }
}
