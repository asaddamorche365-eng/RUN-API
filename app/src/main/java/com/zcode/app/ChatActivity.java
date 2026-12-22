package com.zcode.app;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ChatActivity extends Activity {
    private static final String[] NAMES = {"OpenRouter", "OpenAI", "Anthropic", "Gemini", "Groq", "DeepSeek", "xAI", "Mistral", "Together"};
    private static final String[] URLS = {"https://openrouter.ai/api/v1", "https://api.openai.com/v1", "https://api.anthropic.com/v1",
            "https://generativelanguage.googleapis.com/v1beta/openai", "https://api.groq.com/openai/v1", "https://api.deepseek.com/v1",
            "https://api.x.ai/v1", "https://api.mistral.ai/v1", "https://api.together.xyz/v1"};
    private static final int BG = 0xff111114, CARD = 0xff1a1a1f, TXT = 0xffececf1, DIM = 0xff8e8e99, ACC = 0xff8b5cf6;
    private static final String SYS = "You are an expert coding assistant. Always give complete files, not fragments.";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private JSONObject keys;
    private JSONArray msgs;
    private String provider, model;
    private LinearLayout list;
    private ScrollView scroll;
    private EditText input;
    private Button send, modelBtn;
    private volatile HttpURLConnection live;
    private volatile boolean stopped;
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("chat", MODE_PRIVATE);
        try {
            keys = new JSONObject(prefs.getString("keys", "{}"));
            msgs = new JSONArray(prefs.getString("msgs", "[]"));
        } catch (JSONException e) {
            keys = new JSONObject();
            msgs = new JSONArray();
        }
        provider = prefs.getString("provider", "");
        model = prefs.getString("model", "");

        LinearLayout root = box(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        LinearLayout top = box(LinearLayout.HORIZONTAL);
        top.setPadding(dp(12), dp(8), dp(12), 0);
        TextView title = text("Z Code", 18, ACC);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(button("New", v -> { if (!busy) { msgs = new JSONArray(); save(); render(); } }));
        top.addView(button("API key", v -> keyDialog()));
        top.addView(button("Tools", v -> startActivity(new Intent(this, MainActivity.class))));
        root.addView(top);
        modelBtn = button("", v -> pickModel());
        root.addView(modelBtn, new LinearLayout.LayoutParams(-1, -2));

        scroll = new ScrollView(this);
        list = box(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(8), dp(12), dp(8));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bottom = box(LinearLayout.HORIZONTAL);
        bottom.setPadding(dp(10), dp(6), dp(10), dp(10));
        input = field("Ki banabo, bolo...");
        input.setMaxLines(5);
        bottom.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        send = button("Send", v -> send());
        bottom.addView(send);
        root.addView(bottom);
        setContentView(root);
        render();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private LinearLayout box(int orientation) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(orientation);
        return l;
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private GradientDrawable round(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(14));
        return d;
    }

    private Button button(String label, View.OnClickListener click) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(TXT);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(12), 0, dp(12), 0);
        b.setOnClickListener(click);
        return b;
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(TXT);
        e.setHintTextColor(DIM);
        e.setBackground(round(CARD));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        return e;
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void save() {
        prefs.edit().putString("keys", keys.toString()).putString("msgs", msgs.toString())
                .putString("provider", provider).putString("model", model).apply();
    }

    private void render() {
        modelBtn.setText(model.isEmpty() ? "Model select koro ▾" : provider + " · " + model + " ▾");
        list.removeAllViews();
        for (int i = 0; i < msgs.length(); i++) {
            JSONObject m = msgs.optJSONObject(i);
            bubble(m.optString("content"), m.optString("role").equals("user"));
        }
        bottom();
    }

    private void bottom() { scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN)); }

    // Text between ``` fences becomes a monospace card with a copy button
    private LinearLayout bubble(String content, boolean user) {
        LinearLayout b = box(LinearLayout.VERTICAL);
        if (user) {
            b.setBackground(round(CARD));
            b.setPadding(dp(12), dp(8), dp(12), dp(8));
        }
        fill(b, content);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(user ? dp(36) : 0, 0, 0, dp(12));
        list.addView(b, p);
        return b;
    }

    private void fill(LinearLayout b, String content) {
        b.removeAllViews();
        String[] parts = content.split("```", -1);
        for (int i = 0; i < parts.length; i++) {
            boolean code = i % 2 == 1;
            String s = code ? parts[i].substring(parts[i].indexOf('\n') + 1) : parts[i].trim();
            if (s.isEmpty()) continue;
            TextView t = text(s, code ? 12 : 15, TXT);
            t.setTextIsSelectable(true);
            if (code) {
                t.setTypeface(Typeface.MONOSPACE);
                t.setBackground(round(0xff08060f));
                t.setPadding(dp(10), dp(10), dp(10), dp(10));
                b.addView(button("Copy code", v -> {
                    ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("code", s));
                    toast("Copy hoyeche");
                }));
            }
            b.addView(t);
        }
    }

    private void keyDialog() {
        LinearLayout form = box(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(10), dp(20), 0);
        EditText key = field("API key paste koro");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        Spinner pick = new Spinner(this);
        pick.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, NAMES));
        key.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable e) {
                String k = e.toString().trim();
                String[] prefix = {"sk-or-", "sk-proj-", "sk-ant-", "AIza", "gsk_", "", "xai-"};
                for (int i = 0; i < prefix.length; i++)
                    if (!prefix[i].isEmpty() && k.startsWith(prefix[i])) pick.setSelection(i);
            }
        });
        form.addView(key);
        form.addView(pick);
        dialog().setTitle("API key").setView(form).setNegativeButton("Close", null)
                .setPositiveButton("Add", (d, w) -> addKey(pick.getSelectedItemPosition(), key.getText().toString().trim())).show();
    }

    private void addKey(int i, String key) {
        if (key.isEmpty()) return;
        String name = NAMES[i];
        toast("Model load hocche...");
        new Thread(() -> {
            JSONArray models = new JSONArray();
            String error = null;
            try {
                HttpURLConnection c = open(name, URLS[i] + "/models" + (name.equals("Anthropic") ? "?limit=1000" : ""), key);
                String body = read(c);
                JSONArray data = body.startsWith("[") ? new JSONArray(body) : new JSONObject(body).getJSONArray("data");
                List<String> ids = new ArrayList<>();
                for (int n = 0; n < data.length(); n++) {
                    String id = data.getJSONObject(n).getString("id").replaceFirst("^models/", "");
                    if (!id.matches("(?i).*(embed|whisper|tts|dall-e|moderation|image|audio|transcribe|realtime|sora).*")) ids.add(id);
                }
                Collections.sort(ids);
                models = new JSONArray(ids);
            } catch (Exception e) {
                error = e.getMessage();
            }
            JSONArray found = models;
            String problem = error;
            ui.post(() -> {
                try {
                    // 401 is a wrong key. Anything else: keep the key so a model name can be typed.
                    if (problem != null && problem.startsWith("401")) { show(name + ": key thik na", problem); return; }
                    keys.put(name, new JSONObject().put("key", key).put("base", URLS[i]).put("models", found));
                    provider = name;
                    model = "";
                    save();
                    render();
                    if (problem != null) show(name + ": model list ashe ni. Model er nam likhe dao.", problem);
                    else pickModel();
                } catch (JSONException e) { toast(e.getMessage()); }
            });
        }).start();
    }

    private void show(String title, String message) {
        dialog().setTitle(title).setMessage(message).setPositiveButton("OK", (d, w) -> { if (!message.startsWith("401")) pickModel(); }).show();
    }

    private void pickModel() {
        if (keys.length() == 0) { keyDialog(); return; }
        List<String> all = new ArrayList<>();
        for (Iterator<String> it = keys.keys(); it.hasNext(); ) {
            String name = it.next();
            JSONArray m = keys.optJSONObject(name).optJSONArray("models");
            for (int i = 0; i < m.length(); i++) all.add(name + " · " + m.optString(i));
        }
        LinearLayout form = box(LinearLayout.VERTICAL);
        EditText search = field("Search, ba model er nam likho");
        ListView view = new ListView(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>(all));
        view.setAdapter(adapter);
        form.addView(search);
        form.addView(view, new LinearLayout.LayoutParams(-1, dp(320)));
        AlertDialog d = dialog().setTitle("Model").setView(form).setNegativeButton("Close", null)
                .setPositiveButton("Lekha nam use koro", (x, w) -> {
                    String typed = search.getText().toString().trim();
                    if (typed.isEmpty() || !keys.has(provider)) return;
                    model = typed;
                    save();
                    render();
                }).create();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { adapter.getFilter().filter(s); }
            public void afterTextChanged(Editable e) { }
        });
        view.setOnItemClickListener((p, v, pos, id) -> {
            String[] s = adapter.getItem(pos).split(" · ", 2);
            provider = s[0];
            model = s[1];
            save();
            render();
            d.dismiss();
        });
        d.show();
    }

    private HttpURLConnection open(String name, String url, String key) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(180000);
        c.setRequestProperty("Content-Type", "application/json");
        if (name.equals("Anthropic")) {
            c.setRequestProperty("x-api-key", key);
            c.setRequestProperty("anthropic-version", "2023-06-01");
        } else c.setRequestProperty("Authorization", "Bearer " + key);
        return c;
    }

    private static BufferedReader reader(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        if (code < 300) return new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder s = new StringBuilder(code + ": ");
        InputStream err = c.getErrorStream();
        if (err != null) try (BufferedReader r = new BufferedReader(new InputStreamReader(err, StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null && s.length() < 500; ) s.append(line.trim());
        }
        throw new IOException(s.toString());
    }

    private static String read(HttpURLConnection c) throws IOException {
        StringBuilder s = new StringBuilder();
        try (BufferedReader r = reader(c)) {
            for (String line; (line = r.readLine()) != null; ) s.append(line);
        }
        return s.toString();
    }

    private void send() {
        if (busy) {
            stopped = true;
            HttpURLConnection c = live;
            if (c != null) new Thread(c::disconnect).start();
            return;
        }
        String q = input.getText().toString().trim();
        if (q.isEmpty()) return;
        if (model.isEmpty() || !keys.has(provider)) { pickModel(); return; }
        JSONObject p = keys.optJSONObject(provider);
        String name = provider, body;
        try {
            msgs.put(new JSONObject().put("role", "user").put("content", q));
            JSONObject b = new JSONObject().put("model", model).put("stream", true);
            JSONArray history = new JSONArray();
            if (name.equals("Anthropic")) b.put("system", SYS).put("max_tokens", 8192);
            else history.put(new JSONObject().put("role", "system").put("content", SYS));
            for (int i = 0; i < msgs.length(); i++) history.put(msgs.get(i));
            body = b.put("messages", history).toString();
        } catch (JSONException e) { toast(e.getMessage()); return; }
        input.setText("");
        save();
        render();
        busy = true;
        stopped = false;
        send.setText("Stop");
        LinearLayout out = bubble("⏳ Vabchi...", false);
        new Thread(() -> {
            StringBuilder answer = new StringBuilder();
            String error = null;
            try {
                HttpURLConnection c = open(name, p.getString("base") + (name.equals("Anthropic") ? "/messages" : "/chat/completions"), p.getString("key"));
                live = c;
                c.setDoOutput(true);
                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes(StandardCharsets.UTF_8)); }
                long last = 0;
                try (BufferedReader r = reader(c)) {
                    for (String line; !stopped && (line = r.readLine()) != null; ) {
                        if (!line.startsWith("data:")) continue;
                        String data = line.substring(5).trim();
                        if (data.equals("[DONE]")) break;
                        JSONObject j = new JSONObject(data);
                        if (j.has("error")) throw new IOException(j.get("error").toString());
                        JSONArray choices = j.optJSONArray("choices");
                        JSONObject delta = choices != null && choices.length() > 0 ? choices.getJSONObject(0).optJSONObject("delta") : j.optJSONObject("delta");
                        if (delta == null) continue;
                        String key = delta.has("content") ? "content" : "text";
                        if (!delta.isNull(key)) answer.append(delta.optString(key));
                        if (System.currentTimeMillis() - last > 200) {
                            last = System.currentTimeMillis();
                            String now = answer.toString();
                            ui.post(() -> { fill(out, now); bottom(); });
                        }
                    }
                }
            } catch (Exception e) {
                if (!stopped) error = e.getMessage();
            }
            String end = answer + (error == null ? "" : "\n❌ " + error);
            ui.post(() -> {
                busy = false;
                send.setText("Send");
                try {
                    if (answer.length() > 0) msgs.put(new JSONObject().put("role", "assistant").put("content", answer.toString()));
                    else {
                        // Nothing came back: return the question to the input
                        msgs.remove(msgs.length() - 1);
                        input.setText(q);
                    }
                } catch (JSONException e) { toast(e.getMessage()); }
                save();
                fill(out, end);
                bottom();
            });
        }).start();
    }
}
