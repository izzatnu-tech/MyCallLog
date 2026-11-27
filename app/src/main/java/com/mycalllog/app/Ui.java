package com.mycalllog.app;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Small helpers to build the screens in code (no layout files needed). */
public class Ui {

    static final int GREEN = 0xFF1E6B52;

    static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    static TextView text(Context c, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        t.setGravity(Gravity.START);
        return t;
    }

    /** Green summary card. */
    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 14);
        l.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(GREEN);
        bg.setCornerRadius(dp(c, 14));
        l.setBackground(bg);
        return l;
    }

    static String title(String name, String number) {
        if (name != null && !name.isEmpty()) return name;
        if (number == null || number.isEmpty()) return "رقم مخفي";
        return number;
    }

    /** Two-line row: title on top, details below, optional colored tag. */
    static View row(Context c, View convert, String title, String sub, String tag, int tagColor) {
        LinearLayout l;
        TextView t1, t2, t3;
        if (convert instanceof LinearLayout && convert.getTag() instanceof TextView[]) {
            l = (LinearLayout) convert;
            TextView[] tv = (TextView[]) convert.getTag();
            t1 = tv[0];
            t2 = tv[1];
            t3 = tv[2];
        } else {
            l = new LinearLayout(c);
            l.setOrientation(LinearLayout.VERTICAL);
            int p = dp(c, 12);
            l.setPadding(p, dp(c, 10), p, dp(c, 10));
            LinearLayout top = new LinearLayout(c);
            top.setOrientation(LinearLayout.HORIZONTAL);
            t1 = text(c, 17, 0xFF212121, true);
            t3 = text(c, 13, 0xFF616161, true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            top.addView(t1, lp);
            top.addView(t3);
            t2 = text(c, 14, 0xFF555555, false);
            l.addView(top);
            l.addView(t2);
            l.setTag(new TextView[]{t1, t2, t3});
        }
        t1.setText(title);
        t2.setText(sub);
        t3.setText(tag == null ? "" : tag);
        t3.setTextColor(tagColor);
        return l;
    }

    /** Simple adapter for any list. */
    static abstract class ListAdapter<T> extends BaseAdapter {
        final List<T> items = new ArrayList<>();

        void set(List<T> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @Override public int getCount() { return items.size(); }
        @Override public T getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }
    }
}
