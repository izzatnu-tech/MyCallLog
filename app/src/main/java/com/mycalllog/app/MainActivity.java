package com.mycalllog.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQ_PERM = 10;
    private static final int REQ_EXPORT = 11, REQ_IMPORT_CSV = 12, REQ_IMPORT_XML = 13, REQ_TREE = 14;
    private static final int M_SYNC = 1, M_EXPORT = 2, M_IMPORT = 3, M_IMPORT_XML = 4, M_AUTO = 5, M_BATTERY = 6;

    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView sumTotal, sumCount, sumSplit;
    private Button tabCalls, tabNumbers;
    private EditText search;
    private ListView list;
    private int period = 0;
    private boolean byNumber = false;

    private List<Db.Call> allCalls = new ArrayList<>();
    private List<Db.Group> allGroups = new ArrayList<>();

    private final Ui.ListAdapter<Db.Call> callAdapter = new Ui.ListAdapter<Db.Call>() {
        @Override
        public View getView(int i, View v, ViewGroup parent) {
            Db.Call c = getItem(i);
            return Ui.row(MainActivity.this, v, Ui.title(c.name, c.number),
                    Fmt.date(c.date) + "   •   المدة: " + Fmt.dur(c.duration),
                    Fmt.type(c.type), Fmt.color(c.type));
        }
    };

    private final Ui.ListAdapter<Db.Group> groupAdapter = new Ui.ListAdapter<Db.Group>() {
        @Override
        public View getView(int i, View v, ViewGroup parent) {
            Db.Group g = getItem(i);
            String sub = g.count + " مكالمة   •   صادر " + Fmt.dur(g.out) + "   •   وارد " + Fmt.dur(g.in)
                    + "\nآخر مكالمة: " + Fmt.date(g.last);
            return Ui.row(MainActivity.this, v, Ui.title(g.name, g.number), sub, Fmt.dur(g.total), Ui.GREEN);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 12);
        root.setPadding(p, p, p, 0);
        root.setBackgroundColor(0xFFF4F6F5);

        // Summary card
        LinearLayout card = Ui.card(this);
        TextView lbl = Ui.text(this, 14, 0xCCFFFFFF, false);
        lbl.setText("مجموع وقت الحكي");
        sumTotal = Ui.text(this, 28, Color.WHITE, true);
        sumCount = Ui.text(this, 15, Color.WHITE, false);
        sumSplit = Ui.text(this, 14, 0xE6FFFFFF, false);
        card.addView(lbl);
        card.addView(sumTotal);
        card.addView(sumCount);
        card.addView(sumSplit);
        root.addView(card);

        // Period selector
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> pa = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Fmt.PERIODS);
        sp.setAdapter(pa);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                if (pos != period) { period = pos; reload(); }
            }
            @Override public void onNothingSelected(AdapterView<?> a) { }
        });
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spLp.topMargin = Ui.dp(this, 8);
        root.addView(sp, spLp);

        // Tabs
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabCalls = new Button(this);
        tabCalls.setText("كل المكالمات");
        tabNumbers = new Button(this);
        tabNumbers.setText("حسب الرقم");
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tabs.addView(tabCalls, half);
        tabs.addView(tabNumbers, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabCalls.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { byNumber = false; showList(); }
        });
        tabNumbers.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { byNumber = true; showList(); }
        });
        root.addView(tabs);

        // Search
        search = new EditText(this);
        search.setHint("ابحث باسم أو رقم");
        search.setSingleLine(true);
        search.setTextDirection(View.TEXT_DIRECTION_RTL);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void afterTextChanged(Editable s) { showList(); }
        });
        root.addView(search);

        list = new ListView(this);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> a, View v, int pos, long id) {
                String key = byNumber ? groupAdapter.getItem(pos).key : callAdapter.getItem(pos).key;
                Intent it = new Intent(MainActivity.this, NumberActivity.class);
                it.putExtra("key", key);
                it.putExtra("period", period);
                startActivity(it);
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        askPermissions();
        CallSync.schedulePeriodic(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncAndReload(false);
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.READ_CALL_LOG);
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.READ_PHONE_STATE);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), REQ_PERM);
        else maybeAskBattery();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code != REQ_PERM) return;
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            new AlertDialog.Builder(this)
                    .setMessage("التطبيق بحاجة لإذن قراءة سجل المكالمات عشان يحفظه. اعطيه الإذن من الإعدادات.")
                    .setPositiveButton("فتح الإعدادات", (d, w) -> {
                        Intent it = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(it);
                    })
                    .setNegativeButton("لاحقًا", null)
                    .show();
        } else {
            syncAndReload(true);
            maybeAskBattery();
        }
    }

    private void maybeAskBattery() {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm == null || pm.isIgnoringBatteryOptimizations(getPackageName())) return;
        if (CallSync.prefs(this).getBoolean("battery_asked", false)) return;
        CallSync.prefs(this).edit().putBoolean("battery_asked", true).apply();
        showBatteryDialog();
    }

    private void showBatteryDialog() {
        new AlertDialog.Builder(this)
                .setTitle("خلي التطبيق يشتغل بالخلفية")
                .setMessage("عشان يحفظ كل مكالمة حتى لو ما فتحته، اسمحله يشتغل بدون قيود البطارية.\n\n" +
                        "بسامسونج كمان: الإعدادات ← التطبيقات ← سجلّي ← البطارية ← غير مقيّد.")
                .setPositiveButton("سماح", (d, w) -> {
                    try {
                        Intent it = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(it);
                    } catch (Exception e) {
                        startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                    }
                })
                .setNegativeButton("لاحقًا", null)
                .show();
    }

    private void syncAndReload(final boolean showToast) {
        bg.execute(() -> {
            final int added = CallSync.sync(getApplicationContext());
            ui.post(() -> {
                if (showToast) toast(added > 0 ? "انحفظت " + added + " مكالمة جديدة" : "ما في مكالمات جديدة");
                reload();
            });
        });
    }

    private void reload() {
        final int per = period;
        bg.execute(() -> {
            long from = Fmt.periodStart(per);
            Db db = Db.get(getApplicationContext());
            final Db.Totals t = db.totals(from, null);
            final List<Db.Call> calls = db.calls(from, null);
            final List<Db.Group> groups = db.groups(from);
            ui.post(() -> {
                sumTotal.setText(Fmt.dur(t.total));
                sumCount.setText(t.count + " مكالمة   •   فائتة/مرفوضة: " + t.missed);
                sumSplit.setText("صادر: " + Fmt.dur(t.out) + " (" + t.outCount + ")   •   وارد: "
                        + Fmt.dur(t.in) + " (" + t.inCount + ")\nأطول مكالمة: " + Fmt.dur(t.longest));
                allCalls = calls;
                allGroups = groups;
                showList();
            });
        });
    }

    private void showList() {
        tabCalls.setAlpha(byNumber ? 0.5f : 1f);
        tabNumbers.setAlpha(byNumber ? 1f : 0.5f);
        String q = search.getText().toString().trim();
        String qd = q.replaceAll("[^0-9]", "");
        if (byNumber) {
            List<Db.Group> out = new ArrayList<>();
            for (Db.Group g : allGroups) if (matches(q, qd, g.name, g.number)) out.add(g);
            groupAdapter.set(out);
            if (list.getAdapter() != groupAdapter) list.setAdapter(groupAdapter);
        } else {
            List<Db.Call> out = new ArrayList<>();
            for (Db.Call c : allCalls) if (matches(q, qd, c.name, c.number)) out.add(c);
            callAdapter.set(out);
            if (list.getAdapter() != callAdapter) list.setAdapter(callAdapter);
        }
    }

    private static boolean matches(String q, String qd, String name, String number) {
        if (q.isEmpty()) return true;
        if (name != null && name.toLowerCase().contains(q.toLowerCase())) return true;
        if (number != null) {
            if (number.contains(q)) return true;
            if (!qd.isEmpty()) {
                String nd = number.replaceAll("[^0-9]", "");
                if (nd.contains(qd)) return true;
                // 0791234567 should also match +962791234567
                if (qd.startsWith("0") && qd.length() > 1 && nd.contains(qd.substring(1))) return true;
            }
        }
        return false;
    }

    // ---------- menu ----------

    @Override
    public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, M_SYNC, 0, "حفظ المكالمات الآن");
        m.add(0, M_EXPORT, 0, "تصدير نسخة احتياطية");
        m.add(0, M_IMPORT, 0, "استرجاع نسخة احتياطية");
        m.add(0, M_IMPORT_XML, 0, "استيراد من SMS Backup & Restore");
        m.add(0, M_AUTO, 0, "نسخ احتياطي تلقائي يومي");
        m.add(0, M_BATTERY, 0, "إعدادات البطارية");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case M_SYNC:
                syncAndReload(true);
                return true;
            case M_EXPORT: {
                Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                it.addCategory(Intent.CATEGORY_OPENABLE);
                it.setType("text/csv");
                it.putExtra(Intent.EXTRA_TITLE, "MyCallLog-" + new java.text.SimpleDateFormat("yyyy-MM-dd",
                        java.util.Locale.US).format(new java.util.Date()) + ".csv");
                startActivityForResult(it, REQ_EXPORT);
                return true;
            }
            case M_IMPORT:
                openFile(REQ_IMPORT_CSV);
                return true;
            case M_IMPORT_XML:
                openFile(REQ_IMPORT_XML);
                return true;
            case M_AUTO:
                autoBackupDialog();
                return true;
            case M_BATTERY:
                showBatteryDialog();
                return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void openFile(int req) {
        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("*/*");
        startActivityForResult(it, req);
    }

    private void autoBackupDialog() {
        String cur = CallSync.prefs(this).getString("backup_tree", null);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("نسخ احتياطي تلقائي")
                .setMessage((cur == null ? "مش مفعّل." : "مفعّل ✓") +
                        "\n\nاختار مجلد (مثلاً Documents أو Download) والتطبيق رح يكتب فيه كل يوم ملف " +
                        AutoBackup.FILE_NAME + " فيه كل سجلّك. انسخ هالملف لمكان آمن من وقت للتاني (مثلاً Google Drive).")
                .setPositiveButton("اختيار مجلد", (d, w) -> {
                    Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    startActivityForResult(it, REQ_TREE);
                });
        if (cur != null) {
            b.setNegativeButton("إيقاف", (d, w) -> {
                CallSync.prefs(this).edit().remove("backup_tree").apply();
                toast("انوقف النسخ التلقائي");
            });
        }
        b.show();
    }

    @Override
    protected void onActivityResult(int req, int res, final Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (req == REQ_TREE) {
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) { }
            CallSync.prefs(this).edit().putString("backup_tree", uri.toString()).putLong("backup_last", 0).apply();
        }
        bg.execute(() -> {
            String msg;
            try {
                if (req == REQ_EXPORT) {
                    msg = "انحفظت " + BackupIO.exportTo(getApplicationContext(), uri) + " مكالمة بالملف";
                } else if (req == REQ_TREE) {
                    int n = AutoBackup.runNow(getApplicationContext(), uri);
                    CallSync.prefs(this).edit().putLong("backup_last", System.currentTimeMillis()).apply();
                    msg = "تفعّل النسخ التلقائي، وانحفظت " + n + " مكالمة";
                } else {
                    InputStream is = getContentResolver().openInputStream(uri);
                    int n = req == REQ_IMPORT_XML
                            ? BackupIO.importSmsBackupXml(getApplicationContext(), is)
                            : BackupIO.importCsv(getApplicationContext(), is);
                    msg = "انضافت " + n + " مكالمة (المكرر ما بنضاف مرتين)";
                }
            } catch (Exception e) {
                msg = "صار خطأ: الملف مش مناسب أو ما انفتح";
            }
            final String m = msg;
            ui.post(() -> {
                toast(m);
                reload();
            });
        });
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
