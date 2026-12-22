package com.zcode.app;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ChatActivity extends Activity {
    private static final String[] MODELS = {"gpt-6.3-astra", "gpt-6.2-astra", "gpt-6-astra"};
    private static final int BG = 0xff0b0b0f, CARD = 0xff17171e, LINE = 0xff272732, TXT = 0xfff2f2f7, DIM = 0xff8b8b99, ACC = 0xff7c5cff;
    private static final String SYS = "You are an expert coding assistant. Give complete files, not fragments. Start every file code block with the language and the file path, like ```js src/app.js";

    private static final String REDESIGN = "Redesign the UI of my Android app MEMOO (Kotlin, Jetpack Compose). The app does AI X (Twitter) replies, collects X links from Telegram, and has chat.\n"
            + "Design: modern dark theme, one consistent colour and shape system, smooth animations (screen transitions, press scale, list item enter, typing and loading states). Animate only transform and alpha where possible.\n"
            + "Rules: change only the UI. Keep every feature, button, function signature, state and data call working. Add no new libraries. Keep the name MEMOO. "
            + "Give each changed file complete, with its exact path. If a file you need is not attached, ask for it instead of guessing.\n\nThis step: ";
    // Button label, task, then the files under ui/ that the task needs
    private static final String[][] PARTS = {
            {"1. Theme, nav bar, icon", "new theme, animated bottom nav bar and matching icons for every section.", "theme/Theme.kt", "components/GlassNavBar.kt", "components/Ui.kt", "MemooApp.kt"},
            {"2. Chat box", "animated chat screen: message bubbles, typing indicator, input box and send button.", "theme/Theme.kt", "screens/DirectChatScreen.kt"},
            {"3. AI X Reply", "animated X reply screen, post preview and reply cards.", "theme/Theme.kt", "screens/ReplyScreen.kt", "screens/PostPreviewCard.kt", "screens/ReplyFileCard.kt"},
            {"4. TG link collect", "animated Telegram link collect screens with live progress and collected count.", "theme/Theme.kt", "screens/TgScreen.kt", "screens/TelegramScreen.kt"},
            {"5. Settings", "animated settings screen with an icon for each setting.", "theme/Theme.kt", "screens/SettingsScreen.kt"}};
    private static final String APP = "asaddamorche365-eng/x-reply-apk";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private JSONArray msgs = new JSONArray();
    private final LinkedHashMap<String, String> attached = new LinkedHashMap<>();
    private LinearLayout list;
    private ScrollView scroll;
    private EditText input;
    private TextView send, modelChip, files, usage;
    private volatile HttpURLConnection live;
    private volatile boolean stopped;
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("chat", MODE_PRIVATE);
        try {
            msgs = new JSONArray(prefs.getString("msgs", "[]"));
            // Carry over the OpenAI key saved by the previous version
            JSONObject old = new JSONObject(prefs.getString("keys", "{}")).optJSONObject("OpenAI");
            if (old != null && pref("key").isEmpty()) put("key", old.getString("key"));
        } catch (JSONException ignored) { }
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        LinearLayout root = box(true);
        root.setBackgroundColor(BG);
        LinearLayout top = box(false);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(10), dp(10), dp(10));
        LinearLayout brand = box(true);
        brand.addView(bold("Z Code", 20));
        modelChip = text("", 13, ACC);
        modelChip.setOnClickListener(v -> pickModel());
        modelChip.setPadding(0, dp(2), dp(12), dp(4));
        brand.addView(modelChip);
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(chip("☰", v -> history()));
        top.addView(chip("＋", v -> { if (!busy) { msgs = new JSONArray(); put("chat", ""); attached.clear(); persist(); render(); } }));
        top.addView(chip("GitHub", v -> github()));
        top.addView(chip("⚙", v -> settings()));
        root.addView(top);
        View line = new View(this);
        line.setBackgroundColor(LINE);
        root.addView(line, new LinearLayout.LayoutParams(-1, 1));

        usage = text("", 13, TXT);
        usage.setGravity(Gravity.CENTER);
        usage.setPadding(0, dp(4), 0, 0);
        usage.setOnClickListener(v -> dialog("Token hisab 0 korbo?").setNegativeButton("Na", null)
                .setPositiveButton("Ha", (d, w) -> { prefs.edit().remove("in").remove("out").apply(); showUsage(); }).show());
        root.addView(usage);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = box(true);
        list.setPadding(dp(16), dp(14), dp(16), dp(8));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        files = text("", 13, TXT);
        files.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable border = shape(CARD, 14);
        border.setStroke(dp(1), ACC);
        files.setBackground(border);
        files.setMaxLines(8);
        files.setOnClickListener(v -> dialog("Attach kora file baad dibo?").setMessage(String.join("\n", attached.keySet()))
                .setNegativeButton("Na", null).setPositiveButton("Baad dao", (d, w) -> { attached.clear(); showFiles(); }).show());
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.setMargins(dp(12), dp(4), dp(12), 0);
        root.addView(files, fp);

        LinearLayout bar = box(false);
        bar.setGravity(Gravity.BOTTOM);
        bar.setBackground(shape(CARD, 26));
        bar.setPadding(dp(6), dp(4), dp(6), dp(4));
        input = new EditText(this);
        input.setHint("Ki banabo, bolo...");
        input.setTextColor(TXT);
        input.setHintTextColor(DIM);
        input.setBackground(null);
        input.setMaxLines(6);
        input.setPadding(dp(14), dp(11), dp(8), dp(11));
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        send = text("↑", 22, TXT);
        send.setGravity(Gravity.CENTER);
        send.setBackground(shape(ACC, 22));
        send.setOnClickListener(v -> send());
        bar.addView(send, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(12), dp(6), dp(12), dp(10));
        root.addView(bar, p);
        setContentView(root);
        persist();
        render();
    }

    private String pref(String k) {
        // The X reply app is the repo connected out of the box
        return prefs.getString(k, k.equals("repo") ? "asaddamorche365-eng/x-reply-apk" : k.equals("branch") ? "main" : "");
    }
    private void put(String k, String v) { prefs.edit().putString(k, v).apply(); }
    // The open chat lives in prefs; every chat also has its own file for history
    private void persist() {
        put("msgs", msgs.toString());
        String id = pref("chat");
        if (msgs.length() == 0) {
            if (!id.isEmpty()) chatFile(id).delete();
            return;
        }
        if (id.isEmpty()) {
            id = String.valueOf(System.currentTimeMillis());
            put("chat", id);
        }
        try (OutputStream o = new FileOutputStream(chatFile(id))) {
            o.write(msgs.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) { toast("Chat save hoyni: " + e.getMessage()); }
    }

    private File chatFile(String id) { return new File(getDir("chats", MODE_PRIVATE), id + ".json"); }

    private static JSONArray load(File f) {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return new JSONArray(out.toString("UTF-8"));
        } catch (Exception e) { return new JSONArray(); }
    }

    private static String count(long n) { return String.format(Locale.US, "%,d", n); }

    private void showUsage() {
        long chat = 0;
        for (int i = 0; i < msgs.length(); i++) chat += msgs.optJSONObject(i).optLong("in") + msgs.optJSONObject(i).optLong("out");
        long in = prefs.getLong("in", 0), out = prefs.getLong("out", 0);
        usage.setText("Khoroch — ei chat: " + count(chat) + " · mot: " + count(in + out) + " token\nPorer message e jabe ≈" + count(estimate()) + " token");
    }

    private void history() {
        if (busy) return;
        File[] all = getDir("chats", MODE_PRIVATE).listFiles();
        if (all == null || all.length == 0) { toast("Kono purono chat nai"); return; }
        Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        String[] titles = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            JSONObject first = load(all[i]).optJSONObject(0);
            String t = first == null ? "Chat" : first.optString("show", first.optString("content")).replace('\n', ' ').trim();
            titles[i] = (t.length() > 45 ? t.substring(0, 45) + "…" : t) + "\n" + android.text.format.DateUtils.getRelativeTimeSpanString(all[i].lastModified());
        }
        ListView view = new ListView(this);
        view.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, titles));
        AlertDialog d = dialog("Purono chat (muchte chepe dhoro)").setView(view).setNegativeButton("Close", null).create();
        view.setOnItemClickListener((p, v, i, x) -> {
            put("chat", all[i].getName().replace(".json", ""));
            msgs = load(all[i]);
            put("msgs", msgs.toString());
            attached.clear();
            render();
            d.dismiss();
        });
        view.setOnItemLongClickListener((p, v, i, x) -> {
            dialog("Ei chat muche dibo?").setNegativeButton("Na", null).setPositiveButton("Ha", (q, w) -> {
                if (all[i].getName().equals(pref("chat") + ".json")) { msgs = new JSONArray(); put("msgs", "[]"); put("chat", ""); render(); }
                all[i].delete();
                d.dismiss();
                history();
            }).show();
            return true;
        });
        d.show();
    }
    private String model() { return prefs.getString("astra", MODELS[0]); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private LinearLayout box(boolean vertical) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        return l;
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private TextView bold(String s, int size) {
        TextView t = text(s, size, TXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView chip(String label, View.OnClickListener click) {
        TextView t = text(label, 14, TXT);
        t.setBackground(shape(CARD, 18));
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(40));
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        t.setOnClickListener(click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(6), 0, 0, 0);
        t.setLayoutParams(p);
        return t;
    }

    private EditText field(String hint, String value, boolean secret) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextColor(TXT);
        e.setHintTextColor(DIM);
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }

    private AlertDialog.Builder dialog(String title) {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(title);
    }

    private LinearLayout form(View... views) {
        LinearLayout l = box(true);
        l.setPadding(dp(20), dp(8), dp(20), 0);
        for (View v : views) l.addView(v);
        return l;
    }

    private void showFiles() {
        long chars = 0;
        StringBuilder names = new StringBuilder();
        for (Map.Entry<String, String> f : attached.entrySet()) {
            chars += f.getValue().length();
            names.append("\n• ").append(f.getKey().substring(f.getKey().lastIndexOf('/') + 1));
        }
        files.setText("✓ " + attached.size() + " ta file attach hoyeche (≈" + count(chars / 4) + " token)" + names);
        files.setVisibility(attached.isEmpty() ? View.GONE : View.VISIBLE);
        showUsage();
    }

    // Rough size of the next request: about 4 characters per token
    private long estimate() {
        long chars = SYS.length() + pref("rules").length();
        for (int i = 0; i < msgs.length(); i++) chars += msgs.optJSONObject(i).optString("content").length();
        for (String f : attached.values()) chars += f.length();
        return chars / 4;
    }

    private void render() {
        modelChip.setText(model() + " ▾");
        showFiles();
        list.removeAllViews();
        if (msgs.length() == 0) {
            TextView hello = bold("MEMOO new UI", 24);
            hello.setGravity(Gravity.CENTER);
            hello.setPadding(0, dp(40), 0, dp(16));
            list.addView(hello);
            for (String[] part : PARTS) {
                TextView c = chip(part[0], v -> preset(part));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
                p.setMargins(0, dp(8), 0, 0);
                list.addView(c, p);
            }
        }
        for (int i = 0; i < msgs.length(); i++) {
            JSONObject m = msgs.optJSONObject(i);
            boolean user = m.optString("role").equals("user");
            LinearLayout b = bubble(user);
            fill(b, m.optString(user ? "show" : "content", m.optString("content")), !user);
            if (!user) b.addView(text(m.has("in") ? "Token: " + count(m.optLong("in")) + " in + " + count(m.optLong("out")) + " out = " + count(m.optLong("in") + m.optLong("out")) : "Token hisab ashe ni", 12, ACC));
        }
        showUsage();
        bottom();
    }

    private void bottom() { scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN)); }

    private LinearLayout bubble(boolean user) {
        LinearLayout b = box(true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(user ? -2 : -1, -2);
        p.setMargins(user ? dp(48) : 0, 0, 0, dp(16));
        if (user) {
            p.gravity = Gravity.END;
            b.setBackground(shape(ACC, 18));
            b.setPadding(dp(14), dp(10), dp(14), dp(10));
        }
        list.addView(b, p);
        return b;
    }

    private void fill(LinearLayout b, String content, boolean reply) {
        b.removeAllViews();
        LinkedHashMap<String, String> named = new LinkedHashMap<>();
        String[] parts = content.split("```", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i % 2 == 0) {
                if (parts[i].trim().isEmpty()) continue;
                TextView t = text(parts[i].trim(), 15, TXT);
                t.setTextIsSelectable(true);
                b.addView(t);
                continue;
            }
            int nl = parts[i].indexOf('\n');
            if (nl < 0) continue;
            String head = parts[i].substring(0, nl).trim(), code = parts[i].substring(nl + 1);
            int space = head.indexOf(' ');
            String path = space < 0 ? "" : head.substring(space + 1).trim();
            // Only closed blocks with a safe relative path can be committed
            if (i < parts.length - 1 && !path.isEmpty() && !path.startsWith("/") && !path.contains("..") && !path.startsWith(".git/")) named.put(path, code);
            LinearLayout card = box(true);
            card.setBackground(shape(CARD, 12));
            LinearLayout bar = box(false);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(dp(12), dp(4), dp(4), dp(4));
            bar.addView(text(path.isEmpty() ? head : path, 12, DIM), new LinearLayout.LayoutParams(0, -2, 1));
            bar.addView(chip("Copy", v -> {
                ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("code", code));
                toast("Copy hoyeche");
            }));
            card.addView(bar);
            HorizontalScrollView wide = new HorizontalScrollView(this);
            TextView t = text(code, 12, TXT);
            t.setTypeface(Typeface.MONOSPACE);
            t.setTextIsSelectable(true);
            t.setPadding(dp(12), dp(4), dp(12), dp(12));
            wide.addView(t);
            card.addView(wide);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.setMargins(0, dp(8), 0, dp(8));
            b.addView(card, p);
        }
        if (reply && !named.isEmpty()) b.addView(chip("⬆ " + named.size() + " file GitHub e commit koro", v -> commit(named)));
    }

    private void pickModel() {
        dialog("Model").setItems(MODELS, (d, i) -> { put("astra", MODELS[i]); modelChip.setText(model() + " ▾"); }).show();
    }

    private void settings() {
        EditText key = field("OpenAI API key", pref("key"), true);
        EditText rules = field("Niyom (AI sobsomoy manbe)", pref("rules"), false);
        dialog("Settings").setView(form(key, rules)).setNegativeButton("Close", null)
                .setPositiveButton("Save", (d, w) -> {
                    put("key", key.getText().toString().replaceAll("\\s", ""));
                    put("rules", rules.getText().toString().trim());
                }).show();
    }

    private static BufferedReader reader(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        if (code < 300) return new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder s = new StringBuilder();
        InputStream err = c.getErrorStream();
        if (err != null) try (BufferedReader r = new BufferedReader(new InputStreamReader(err, StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null && s.length() < 600; ) s.append(line.trim());
        }
        throw new IOException(code + ": " + s);
    }

    private static String body(HttpURLConnection c) throws IOException {
        StringBuilder s = new StringBuilder();
        try (BufferedReader r = reader(c)) {
            for (String line; (line = r.readLine()) != null; ) s.append(line).append('\n');
        }
        return s.toString();
    }

    private static void write(HttpURLConnection c, String json) throws IOException {
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream o = c.getOutputStream()) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
    }

    private void send() {
        if (busy) {
            stopped = true;
            HttpURLConnection c = live;
            if (c != null) new Thread(c::disconnect).start();
            return;
        }
        String q = input.getText().toString().trim(), key = pref("key");
        if (q.isEmpty() && attached.isEmpty()) return;
        if (key.isEmpty()) { settings(); return; }
        String body;
        try {
            StringBuilder content = new StringBuilder();
            for (Map.Entry<String, String> f : attached.entrySet())
                content.append("File: ").append(f.getKey()).append("\n````\n").append(f.getValue()).append("\n````\n\n");
            String show = attached.isEmpty() ? q : q + "\n📎 " + String.join(", ", attached.keySet());
            msgs.put(new JSONObject().put("role", "user").put("content", content.append(q).toString()).put("show", show));
            JSONArray history = new JSONArray().put(new JSONObject().put("role", "system").put("content", SYS + "\n" + pref("rules")));
            for (int i = 0; i < msgs.length(); i++) {
                JSONObject m = msgs.getJSONObject(i);
                history.put(new JSONObject().put("role", m.getString("role")).put("content", m.getString("content")));
            }
            body = new JSONObject().put("model", model()).put("stream", true).put("stream_options", new JSONObject().put("include_usage", true)).put("messages", history).toString();
        } catch (JSONException e) { toast(e.getMessage()); return; }
        LinkedHashMap<String, String> sent = new LinkedHashMap<>(attached);
        attached.clear();
        input.setText("");
        persist();
        render();
        busy = true;
        stopped = false;
        send.setText("■");
        usage.setText("Pathano hocche ≈" + count(estimate()) + " token...");
        LinearLayout out = bubble(false);
        out.addView(text("Vabchi...", 15, DIM));
        new Thread(() -> {
            StringBuilder answer = new StringBuilder();
            long[] used = new long[2];
            String error = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://api.openai.com/v1/chat/completions").openConnection();
                c.setConnectTimeout(20000);
                c.setReadTimeout(600000);
                c.setRequestProperty("Authorization", "Bearer " + key);
                live = c;
                write(c, body);
                long last = 0;
                try (BufferedReader r = reader(c)) {
                    for (String line; !stopped && (line = r.readLine()) != null; ) {
                        if (!line.startsWith("data:")) continue;
                        String data = line.substring(5).trim();
                        if (data.equals("[DONE]")) break;
                        JSONObject chunk = new JSONObject(data);
                        JSONObject u = chunk.optJSONObject("usage");
                        if (u != null) { used[0] = u.optLong("prompt_tokens"); used[1] = u.optLong("completion_tokens"); }
                        JSONArray choices = chunk.optJSONArray("choices");
                        if (choices == null || choices.length() == 0) continue;
                        JSONObject delta = choices.getJSONObject(0).optJSONObject("delta");
                        if (delta == null || delta.isNull("content")) continue;
                        answer.append(delta.getString("content"));
                        if (System.currentTimeMillis() - last > 250) {
                            last = System.currentTimeMillis();
                            String now = answer.toString();
                            ui.post(() -> { fill(out, now, false); bottom(); });
                        }
                    }
                }
            } catch (Exception e) {
                if (!stopped) error = e.getMessage();
            }
            String problem = error;
            ui.post(() -> {
                busy = false;
                send.setText("↑");
                try {
                    prefs.edit().putLong("in", prefs.getLong("in", 0) + used[0]).putLong("out", prefs.getLong("out", 0) + used[1]).apply();
                    if (answer.length() > 0) {
                        JSONObject reply = new JSONObject().put("role", "assistant").put("content", answer.toString());
                        if (used[0] + used[1] > 0) reply.put("in", used[0]).put("out", used[1]);
                        msgs.put(reply);
                    } else {
                        msgs.remove(msgs.length() - 1);
                        input.setText(q);
                        attached.putAll(sent);
                    }
                } catch (JSONException e) { toast(e.getMessage()); }
                persist();
                render();
                if (problem != null) dialog("OpenAI error").setMessage((problem.startsWith("403")
                        ? "Key er permission nai. OpenAI → API keys e giye key ta \"All\" permission e dao.\n\n" : "") + problem)
                        .setPositiveButton("OK", null).show();
            });
        }).start();
    }

    // ---- GitHub ----

    private void preset(String[] part) {
        if (busy) return;
        if (pref("token").isEmpty()) { toast("Age GitHub token dao"); github(); return; }
        put("repo", APP);
        put("branch", "main");
        attached.clear();
        showFiles();
        LinkedHashMap<String, String> got = new LinkedHashMap<>();
        background(() -> {
            for (int i = 2; i < part.length; i++) {
                String path = "app/src/main/java/com/memoo/app/ui/" + part[i], url = "/repos/" + APP + "/contents/" + path;
                String content;
                // Earlier steps are committed to zcode-changes, so read from there first
                try { content = api(url + "?ref=zcode-changes", "GET", null); }
                catch (IOException e) {
                    if (!(e instanceof FileNotFoundException) && !String.valueOf(e.getMessage()).startsWith("404")) throw e;
                    content = api(url + "?ref=main", "GET", null);
                }
                got.put(path, content);
            }
            return "";
        }, done -> {
            attached.putAll(got);
            input.setText(REDESIGN + part[1]);
            showFiles();
            toast("✓ File attach hoyeche, ebar ↑ chapo");
        });
    }

    private interface Job { String run() throws Exception; }
    private interface Done { void ok(String result) throws Exception; }

    private void background(Job job, Done done) {
        toast("Loading...");
        new Thread(() -> {
            try {
                String result = job.run();
                ui.post(() -> { try { done.ok(result); } catch (Exception e) { toast(e.getMessage()); } });
            } catch (Exception e) {
                ui.post(() -> dialog("GitHub error").setMessage(e.getMessage()).setPositiveButton("OK", null).show());
            }
        }).start();
    }

    private String api(String path, String method, JSONObject send) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.github.com" + path).openConnection();
        c.setRequestProperty("Authorization", "Bearer " + pref("token"));
        c.setRequestProperty("Accept", path.contains("/git/blobs/") || path.contains("/contents/") ? "application/vnd.github.raw+json" : "application/vnd.github+json");
        c.setRequestMethod(method);
        if (send != null) write(c, send.toString());
        return body(c);
    }

    private void github() {
        EditText token = field("GitHub token", pref("token"), true);
        dialog("GitHub").setMessage(pref("repo").isEmpty() ? "Kono repo select nai" : pref("repo"))
                .setView(form(token)).setNegativeButton("Close", null)
                .setNeutralButton("Repo bodlao", (d, w) -> { put("token", token.getText().toString().replaceAll("\\s", "")); repos(); })
                .setPositiveButton("Connect", (d, w) -> {
                    put("token", token.getText().toString().replaceAll("\\s", ""));
                    if (pref("repo").isEmpty()) repos(); else tree();
                }).show();
    }

    private void repos() {
        background(() -> api("/user/repos?sort=pushed&per_page=100", "GET", null), json -> {
            JSONArray a = new JSONArray(json);
            String[] names = new String[a.length()];
            String[] branches = new String[a.length()];
            for (int i = 0; i < names.length; i++) {
                names[i] = a.getJSONObject(i).getString("full_name");
                branches[i] = a.getJSONObject(i).getString("default_branch");
            }
            dialog("Repo").setItems(names, (d, i) -> { put("repo", names[i]); put("branch", branches[i]); tree(); }).show();
        });
    }

    private void tree() { tree(true); }

    private void tree(boolean auto) {
        String repo = pref("repo"), branch = pref("branch");
        background(() -> api("/repos/" + repo + "/git/trees/" + Uri.encode(branch) + "?recursive=1", "GET", null), json -> {
            JSONArray a = new JSONObject(json).getJSONArray("tree");
            List<String> paths = new ArrayList<>(), shas = new ArrayList<>();
            List<Integer> sizes = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject f = a.getJSONObject(i);
                String path = f.getString("path");
                if (!f.getString("type").equals("blob") || f.optInt("size") > 300000
                        || path.matches("(?i).*\\.(png|jpe?g|gif|webp|ico|woff2?|ttf|zip|jar|apk|mp3|mp4|pdf)$")) continue;
                paths.add(path);
                shas.add(f.getString("sha"));
                sizes.add(f.optInt("size"));
            }
            boolean[] picked = new boolean[paths.size()];
            int count = 0, size = 0;
            for (int i = 0; i < picked.length; i++) {
                String path = paths.get(i);
                picked[i] = auto && path.matches("(.*/ui/.*\\.(kt|java))|(.*/res/(layout|values)[^/]*/.*\\.xml)");
                if (picked[i]) { count++; size += sizes.get(i); }
            }
            String title = count == 0 ? "File select" : count + " UI file selected (~" + size / 4000 + "k token)";
            dialog(title).setMultiChoiceItems(paths.toArray(new String[0]), picked, (d, i, on) -> picked[i] = on)
                    .setNegativeButton("Close", null)
                    .setNeutralButton("Sob uncheck", (d, w) -> tree(false))
                    .setPositiveButton("Attach", (d, w) -> {
                        LinkedHashMap<String, String> got = new LinkedHashMap<>();
                        background(() -> {
                            for (int i = 0; i < picked.length; i++)
                                if (picked[i]) got.put(paths.get(i), api("/repos/" + repo + "/git/blobs/" + shas.get(i), "GET", null));
                            return "";
                        }, done -> { attached.putAll(got); showFiles(); toast("✓ " + got.size() + " ta file attach hoyeche"); });
                    }).show();
        });
    }

    private void commit(LinkedHashMap<String, String> named) {
        String repo = pref("repo");
        if (repo.isEmpty() || pref("token").isEmpty()) { github(); return; }
        StringBuilder warn = new StringBuilder(repo + "\n\n");
        for (String path : named.keySet())
            warn.append(path).append(msgs.toString().contains("File: " + path.replace("/", "\\/") + "\\n") ? "" : "  ⚠️ attach kora chilo na").append('\n');
        EditText branch = field("Branch", "zcode-changes", false);
        dialog("Commit").setMessage(warn).setView(form(branch)).setNegativeButton("Cancel", null)
                .setPositiveButton("Commit", (d, w) -> {
                    String name = branch.getText().toString().trim(), base = "/repos/" + repo + "/git/";
                    if (name.isEmpty()) return;
                    background(() -> {
                        String head;
                        boolean exists = true;
                        try {
                            head = new JSONObject(api(base + "ref/heads/" + name, "GET", null)).getJSONObject("object").getString("sha");
                        } catch (IOException e) {
                            if (!(e instanceof FileNotFoundException) && !String.valueOf(e.getMessage()).startsWith("404")) throw e;
                            exists = false;
                            head = new JSONObject(api(base + "ref/heads/" + pref("branch"), "GET", null)).getJSONObject("object").getString("sha");
                        }
                        JSONArray items = new JSONArray();
                        for (Map.Entry<String, String> f : named.entrySet())
                            items.put(new JSONObject().put("path", f.getKey()).put("mode", "100644").put("type", "blob").put("content", f.getValue()));
                        String parent = new JSONObject(api(base + "commits/" + head, "GET", null)).getJSONObject("tree").getString("sha");
                        String tree = new JSONObject(api(base + "trees", "POST", new JSONObject().put("base_tree", parent).put("tree", items))).getString("sha");
                        String made = new JSONObject(api(base + "commits", "POST", new JSONObject().put("message", "Update via Z Code")
                                .put("tree", tree).put("parents", new JSONArray().put(head)))).getString("sha");
                        // Android's HttpURLConnection accepts PATCH
                        if (exists) api(base + "refs/heads/" + name, "PATCH", new JSONObject().put("sha", made));
                        else api(base + "refs", "POST", new JSONObject().put("ref", "refs/heads/" + name).put("sha", made));
                        return name;
                    }, done -> toast("✓ Commit hoyeche: " + done));
                }).show();
    }
}
