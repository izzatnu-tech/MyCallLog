package com.mycalllog.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.List;

/** All calls with one number, with totals. */
public class NumberActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private String key;
    private int period;
    private String number;
    private TextView hName, hNumber, hTotal, hDetails;

    private final Ui.ListAdapter<Db.Call> adapter = new Ui.ListAdapter<Db.Call>() {
        @Override
        public View getView(int i, View v, ViewGroup parent) {
            Db.Call c = getItem(i);
            return Ui.row(NumberActivity.this, v, Fmt.dur(c.duration), Fmt.date(c.date),
                    Fmt.type(c.type), Fmt.color(c.type));
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        key = getIntent().getStringExtra("key");
        period = getIntent().getIntExtra("period", 0);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 12);
        root.setPadding(p, p, p, 0);
        root.setBackgroundColor(0xFFF4F6F5);

        LinearLayout card = Ui.card(this);
        hName = Ui.text(this, 20, Color.WHITE, true);
        hNumber = Ui.text(this, 15, 0xCCFFFFFF, false);
        hNumber.setTextDirection(View.TEXT_DIRECTION_LTR);
        hNumber.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);
        hTotal = Ui.text(this, 26, Color.WHITE, true);
        hDetails = Ui.text(this, 14, 0xE6FFFFFF, false);
        card.addView(hName);
        card.addView(hNumber);
        card.addView(hTotal);
        card.addView(hDetails);
        root.addView(card);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Spinner sp = new Spinner(this);
        sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Fmt.PERIODS));
        sp.setSelection(period);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                period = pos;
                load();
            }
            @Override public void onNothingSelected(AdapterView<?> a) { }
        });
        Button call = new Button(this);
        call.setText("اتصال");
        call.setOnClickListener(v -> {
            if (number != null && !number.isEmpty())
                startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))));
        });
        row.addView(sp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(call);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 8);
        root.addView(row, rlp);

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        load();
    }

    private void load() {
        final int per = period;
        new Thread(() -> {
            long from = Fmt.periodStart(per);
            Db db = Db.get(getApplicationContext());
            final Db.Totals t = db.totals(from, key);
            final List<Db.Call> calls = db.calls(from, key);
            // name/number from the whole history, not only this period
            final List<Db.Call> all = calls.isEmpty() ? db.calls(0, key) : calls;
            ui.post(() -> {
                String name = null;
                for (Db.Call c : all) if (c.name != null && !c.name.isEmpty()) { name = c.name; break; }
                number = all.isEmpty() ? "" : all.get(0).number;
                setTitle(Ui.title(name, number));
                hName.setText(Ui.title(name, number));
                hNumber.setText(name != null ? number : "");
                hTotal.setText(Fmt.dur(t.total));
                long answered = t.count - t.missed;
                String avg = answered > 0 ? Fmt.dur(t.total / answered) : "-";
                hDetails.setText(t.count + " مكالمة   •   فائتة/مرفوضة: " + t.missed +
                        "\nصادر: " + Fmt.dur(t.out) + " (" + t.outCount + ")   •   وارد: " + Fmt.dur(t.in) + " (" + t.inCount + ")" +
                        "\nمعدل المكالمة: " + avg + "   •   أطول مكالمة: " + Fmt.dur(t.longest));
                adapter.set(calls);
            });
        }).start();
    }
}
