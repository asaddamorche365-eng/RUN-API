package com.zcode.app;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.Locale;

public class RunActivity extends Activity {
    private static final String[] MODELS = {"gpt-6.3-astra", "gpt-6.2-astra"};
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private TextView status, steps, tokens, start, work;
    private ProgressBar progress;
    private final Runnable tick = new Runnable() {
        public void run() {
            update();
            ui.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("chat", MODE_PRIVATE);
        getWindow().setStatusBarColor(0xff07070a);
        getWindow().setNavigationBarColor(0xff07070a);

        Runner.select(prefs.getBoolean("rox", false));
        FrameLayout root = new FrameLayout(this);
        root.addView(new AgentView(this));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), 0, dp(20), dp(14));
        column.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(shape(0xee111117, 20));
        work = link("", v -> pickWork());
        card.addView(work);
        status = text(14, 0xffffffff);
        card.addView(status);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(Runner.STEPS.length);
        progress.setProgressTintList(ColorStateList.valueOf(0xff7c5cff));
        card.addView(progress, new LinearLayout.LayoutParams(-1, dp(18)));
        steps = text(13, 0xffb8b8c6);
        card.addView(steps);
        tokens = text(12, 0xff8b8b99);
        tokens.setPadding(0, dp(8), 0, 0);
        card.addView(tokens);
        column.addView(card);

        start = text(18, 0xffffffff);
        start.setGravity(Gravity.CENTER);
        start.setBackground(shape(0xff7c5cff, 28));
        start.setOnClickListener(v -> press());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(56));
        p.setMargins(0, dp(12), 0, dp(6));
        column.addView(start, p);
        LinearLayout row = new LinearLayout(this);
        row.addView(link("⚙ Key / token", v -> settings()), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(link("📄 File dekho", v -> review()), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(link("Chat", v -> startActivity(new Intent(this, ChatActivity.class))), new LinearLayout.LayoutParams(0, -2, 1));
        column.addView(row);
        root.addView(column);
        setContentView(root);
        permissions();
    }

    @Override protected void onResume() { super.onResume(); tick.run(); }
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView text(int size, int color) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private TextView link(String label, View.OnClickListener click) {
        TextView t = text(14, 0xffd0d0da);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(10), 0, dp(10));
        t.setOnClickListener(click);
        return t;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private void update() {
        int done = prefs.getInt(Runner.doneKey(), 0), count = 0;
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < Runner.STEPS.length; i++) {
            boolean ok = (done & 1 << i) != 0;
            if (ok) count++;
            if (ok && i < Runner.STEPS.length - 6) continue;
            list.append(ok ? "● " : "○ ").append(Runner.STEPS[i][0]).append(i < Runner.STEPS.length - 1 ? "\n" : "");
        }
        steps.setText(list);
        progress.setMax(Runner.STEPS.length);
        progress.setProgress(count);
        work.setText("Work: " + (Runner.rox() ? "ROXSLOB" : "MEMOO") + "  ▾");
        status.setText(Runner.running ? Runner.status : count + "/" + Runner.STEPS.length + " · " + Runner.status);
        tokens.setText(String.format(Locale.US, "Aj: %,d / %,d token · 6 AM e reset", Budget.used(this), Budget.cap(this)));
        start.setText(Runner.running ? "■ Stop" : Budget.left(this) < 100000 ? "Force start" : next(done));
    }

    private void pickWork() {
        if (Runner.running) { toast("Age Stop koro"); return; }
        dialog("Kon Work?").setItems(new String[]{"MEMOO", "ROXSLOB"}, (d, w) -> {
            prefs.edit().putBoolean("rox", w == 1).apply();
            Runner.select(w == 1);
            update();
        }).show();
    }

    private String next(int done) {
        if (done == 0) return "▶ Start";
        for (int i = 0; i < Runner.STEPS.length; i++)
            if ((done & 1 << i) == 0) return "▶ Next: " + Runner.STEPS[i][0];
        return "▶ Abar shuru";
    }

    // Finished steps -> their files -> the code, read from the work branch
    private void review() {
        int done = prefs.getInt(Runner.doneKey(), 0);
        java.util.List<Integer> ready = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        for (int i = 0; i < Runner.STEPS.length; i++)
            if ((done & 1 << i) != 0) { ready.add(i); names.add(Runner.STEPS[i][0]); }
        if (ready.isEmpty()) { toast("Ekhono kono step shesh hoyni"); return; }
        dialog("Kon step dekhba?").setItems(names.toArray(new String[0]), (d, w) -> files(ready.get(w))).show();
    }

    private void files(int step) {
        java.util.List<String> paths = Runner.files(step);
        String[] names = new String[paths.size()];
        for (int i = 0; i < names.length; i++) names[i] = paths.get(i).substring(paths.get(i).lastIndexOf('/') + 1);
        dialog(Runner.STEPS[step][0]).setItems(names, (d, w) -> show(paths.get(w), names[w]))
                .setNeutralButton("Ei step abar banao", (d, w) -> {
                    if (Runner.running) { toast("Age Stop koro"); return; }
                    prefs.edit().putInt(Runner.doneKey(), prefs.getInt(Runner.doneKey(), 0) & ~(1 << step)).commit();
                    toast("Next chaple abar banabe, token khoroch hobe");
                }).setNegativeButton("Close", null).show();
    }

    private void show(String path, String name) {
        toast("Loading...");
        new Thread(() -> {
            try {
                String code = Runner.code(prefs, path);
                ui.post(() -> {
                    TextView t = text(11, 0xffffffff);
                    t.setTypeface(android.graphics.Typeface.MONOSPACE);
                    t.setTextIsSelectable(true);
                    t.setPadding(dp(12), dp(8), dp(12), dp(8));
                    // Long files would make one huge view; Save gives the whole file
                    t.setText(code.length() > 40000 ? code.substring(0, 40000) + "\n\n... baki ta Save kore dekho" : code);
                    ScrollView scroll = new ScrollView(this);
                    scroll.addView(t);
                    dialog(name).setView(scroll).setNegativeButton("Close", null)
                            .setNeutralButton("Copy", (d, w) -> {
                                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(name, code));
                                toast("Copy hoyeche");
                            })
                            .setPositiveButton("Save", (d, w) -> download(name, code)).show();
                });
            } catch (Exception e) {
                ui.post(() -> toast(e.getMessage()));
            }
        }).start();
    }

    private void download(String name, String code) {
        ContentValues v = new ContentValues();
        v.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name);
        v.put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
        v.put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/MEMOO");
        try (java.io.OutputStream o = getContentResolver().openOutputStream(
                getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v))) {
            o.write(code.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            toast("Save hoyeche: Download/MEMOO/" + name);
        } catch (Exception e) { toast("Save hoyni: " + e.getMessage()); }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private AlertDialog.Builder dialog(String title) {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(title);
    }

    private void press() {
        if (Runner.running) { Runner.stop(); return; }
        if (prefs.getString("key", "").isEmpty() || prefs.getString("token", "").isEmpty()) { settings(); return; }
        if (prefs.getInt(Runner.doneKey(), 0) == (1 << Runner.STEPS.length) - 1) {
            dialog("Sob step shesh. Abar shuru theke korbo? Abar token khoroch hobe.").setNegativeButton("Na", null)
                    .setPositiveButton("Ha", (d, w) -> { prefs.edit().putInt(Runner.doneKey(), 0).commit(); press(); }).show();
            return;
        }
        if (Budget.left(this) < 100000) {
            dialog("Are you sure?").setMessage("Ajker 4,000,000 token limit shesh. Force start korle aro 4,000,000 porjonto khoroch hote pare, bill barbe.")
                    .setNegativeButton("Cancel", null).setPositiveButton("OK", (d, w) -> { Budget.force(this); run(); }).show();
            return;
        }
        run();
    }

    private void run() { startForegroundService(new Intent(this, RunService.class)); }

    // Ask once for what a long background run needs
    private void permissions() {
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        if (prefs.getBoolean("battery", false) || getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) return;
        prefs.edit().putBoolean("battery", true).apply();
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException ignored) { }
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextColor(0xffffffff);
        e.setHintTextColor(0xff8b8b99);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    private void settings() {
        EditText key = field("OpenAI API key", prefs.getString("key", ""));
        EditText token = field("GitHub token (x-reply-apk + ROXSLRB)", prefs.getString("token", ""));
        Spinner model = new Spinner(this);
        model.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, MODELS));
        model.setSelection(MODELS[1].equals(prefs.getString("astra", "")) ? 1 : 0);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        form.addView(key);
        form.addView(token);
        form.addView(model);
        dialog("Ekbar boshalei hobe").setView(form).setNegativeButton("Close", null)
                .setPositiveButton("Save", (d, w) -> prefs.edit().putString("key", key.getText().toString().replaceAll("\\s", ""))
                        .putString("token", token.getText().toString().replaceAll("\\s", ""))
                        .putString("astra", MODELS[model.getSelectedItemPosition()]).apply()).show();
    }
}
