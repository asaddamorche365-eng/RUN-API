package com.zcode.app;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

// Story idea + voice -> animated promo video. GPT writes the script here; GitHub Actions renders it.
// Uses the OpenAI key and GitHub token already saved for the coding agent.
public class VideoActivity extends Activity {
    private static final String REPO = "https://api.github.com/repos/asaddamorche365-eng/RUN-API";
    private static final String JOBS = "video-jobs";
    private static final String[] MODEL_IDS = {"gpt-6.1-terra", "gpt-6-luna", "gpt-6.2-sol"};
    private static final String[] MODEL_NAMES = {"Terra: recommended", "Luna: sobcheye sasta", "Sol: best lekha, dam beshi"};
    private static final String[] LENGTHS = {"20 sec", "30 sec", "45 sec"};
    private static final int[] WORDS = {48, 75, 112};
    private static final String[] VOICES = {"Nijer voice", "AI voice (ash)", "AI voice (coral)"};
    private static final int BG = 0xff0b0b0f, CARD = 0xff17171e, TXT = 0xfff2f2f7, DIM = 0xff8b8b99, ACC = 0xff7c5cff;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private EditText product, idea;
    private Spinner length, model, voice;
    private LinearLayout lines;
    private TextView shotButton, recordButton, voiceState, status, makeButton, saveButton, tweetButton;
    private final List<EditText> sayFields = new ArrayList<>();
    private JSONObject plan;
    private byte[] screenshot;
    private MediaRecorder recorder;
    private boolean busy, watching;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("chat", MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(16), dp(16), dp(24));

        page.addView(label("🎬 Animation video", 22, TXT));
        product = field("Apnar product ki? (ekbar likhlei mone thakbe)", prefs.getString("v_product", ""), 2);
        idea = field("Ajker story idea (Bangla ba English)", prefs.getString("v_idea", ""), 3);
        page.addView(product);
        page.addView(idea);
        length = spinner(LENGTHS, prefs.getInt("v_length", 1));
        model = spinner(MODEL_NAMES, prefs.getInt("v_model", 0));
        voice = spinner(VOICES, prefs.getInt("v_voice", 0));
        page.addView(length);
        page.addView(model);
        shotButton = button("🖼 App screenshot dao (optional)", CARD, v -> pick("image/*", 2));
        page.addView(shotButton);
        page.addView(button("1. Script banao", ACC, v -> writeScript()));
        lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        page.addView(lines);
        page.addView(label("2. Voice (video-r lekha English e)", 14, DIM));
        page.addView(voice);
        recordButton = button("🎙 Record shuru", CARD, v -> record());
        page.addView(recordButton);
        page.addView(button("📁 Voice file dao", CARD, v -> pick("audio/*", 1)));
        voiceState = label("", 13, DIM);
        page.addView(voiceState);
        makeButton = button("3. Video banao", ACC, v -> send());
        page.addView(makeButton);
        status = label("", 14, TXT);
        page.addView(status);
        saveButton = button("⬇ Video save + share", CARD, v -> download());
        tweetButton = button("📋 Post er lekha copy", CARD, v -> copyTweet());
        page.addView(saveButton);
        page.addView(tweetButton);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(page);
        setContentView(scroll);
        try {
            String saved = prefs.getString("v_plan", "");
            if (!saved.isEmpty()) showPlan(new JSONObject(saved));
        } catch (JSONException ignored) { }
        refresh();
    }

    @Override protected void onResume() { super.onResume(); watch(); }

    @Override protected void onPause() {
        super.onPause();
        if (recorder != null) record();
        keep();
    }

    // ---------- step 1: script ----------

    private void writeScript() {
        if (busy || !ready()) return;
        String about = product.getText().toString().trim(), story = idea.getText().toString().trim();
        if (about.isEmpty() || story.isEmpty()) { toast("Product ar idea duitai likho"); return; }
        keep();
        String ask = "PRODUCT: " + about + "\nSTORY IDEA: " + story + "\nTARGET WORDS: " + WORDS[length.getSelectedItemPosition()]
                + "\nSCREENSHOT EXISTS: " + (screenshot != null ? "yes" : "no");
        String id = MODEL_IDS[model.getSelectedItemPosition()];
        work("Script likhche...", () -> {
            // The writing rules live in the repo, so they can improve without a new APK
            String rules = new String(github("GET", "/contents/studio/promo/prompt.txt?ref=main", null, true), StandardCharsets.UTF_8);
            JSONObject body = new JSONObject().put("model", id)
                    .put("response_format", new JSONObject().put("type", "json_object"))
                    .put("messages", new JSONArray()
                            .put(new JSONObject().put("role", "system").put("content", rules))
                            .put(new JSONObject().put("role", "user").put("content", ask)));
            JSONObject made = new JSONObject(openai(body).getString("content"));
            if (made.optJSONArray("scenes") == null || made.getJSONArray("scenes").length() == 0)
                throw new IOException("Script ashe ni, abar try koro");
            ui.post(() -> {
                showPlan(made);
                prefs.edit().putString("v_plan", made.toString()).apply();
                new File(getFilesDir(), "voice.m4a").delete();
                new File(getFilesDir(), "voice.wav").delete();
                prefs.edit().remove("v_audio").apply();
                refresh();
                status.setText("Script ready. Chaile bodlao, tarpor voice dao.");
            });
        });
    }

    private void showPlan(JSONObject made) {
        plan = made;
        lines.removeAllViews();
        sayFields.clear();
        lines.addView(label("Script (bodlate paro):", 14, DIM));
        JSONArray scenes = made.optJSONArray("scenes");
        for (int i = 0; scenes != null && i < scenes.length(); i++) {
            EditText e = field("", scenes.optJSONObject(i).optString("say"), 1);
            sayFields.add(e);
            lines.addView(e);
        }
    }

    // Edited lines back into the plan
    private void keep() {
        SharedPreferences.Editor e = prefs.edit().putString("v_product", product.getText().toString())
                .putString("v_idea", idea.getText().toString()).putInt("v_length", length.getSelectedItemPosition())
                .putInt("v_model", model.getSelectedItemPosition()).putInt("v_voice", voice.getSelectedItemPosition());
        if (plan != null) {
            try {
                for (int i = 0; i < sayFields.size(); i++)
                    plan.getJSONArray("scenes").getJSONObject(i).put("say", sayFields.get(i).getText().toString().trim());
                e.putString("v_plan", plan.toString());
            } catch (JSONException ignored) { }
        }
        e.apply();
    }

    private String script() {
        StringBuilder s = new StringBuilder();
        for (EditText e : sayFields) s.append(e.getText().toString().trim()).append(' ');
        return s.toString().trim();
    }

    // ---------- step 2: voice ----------

    private void record() {
        if (recorder != null) {
            boolean ok = true;
            try { recorder.stop(); } catch (RuntimeException e) { ok = false; }
            recorder.release();
            recorder = null;
            recordButton.setText("🎙 Record shuru");
            if (ok) prefs.edit().putString("v_audio", "voice.m4a").apply();
            else toast("Record hoyni, abar koro");
            refresh();
            return;
        }
        if (plan == null) { toast("Age script banao"); return; }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 3);
            return;
        }
        recorder = new MediaRecorder();
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(48000);
            recorder.setAudioEncodingBitRate(128000);
            recorder.setOutputFile(new File(getFilesDir(), "voice.m4a").getPath());
            recorder.prepare();
            recorder.start();
            voice.setSelection(0);
            recordButton.setText("■ Record shesh");
            voiceState.setText("Script ta pore shonao:\n\n" + script());
        } catch (Exception e) {
            recorder.release();
            recorder = null;
            toast("Mic cholche na: " + e.getMessage());
        }
    }

    private void pick(String type, int code) {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type), code);
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            Uri uri = data.getData();
            if (code == 1) {
                String name = name(uri), ext = name.contains(".") ? name.substring(name.lastIndexOf('.')).toLowerCase(Locale.US) : ".m4a";
                if (!ext.matches("\\.[a-z0-9]{2,4}")) ext = ".m4a";
                byte[] bytes = read(getContentResolver().openInputStream(uri));
                if (bytes.length > 8_000_000) { toast("Voice file 8 MB er kom rakho"); return; }
                try (OutputStream o = new FileOutputStream(new File(getFilesDir(), "voice" + ext))) { o.write(bytes); }
                prefs.edit().putString("v_audio", "voice" + ext).apply();
                voice.setSelection(0);
                refresh();
            } else {
                Bitmap b = BitmapFactory.decodeStream(getContentResolver().openInputStream(uri));
                float k = Math.min(1f, 1400f / Math.max(b.getWidth(), b.getHeight()));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true)
                        .compress(Bitmap.CompressFormat.JPEG, 90, out);
                screenshot = out.toByteArray();
                shotButton.setText("🖼 Screenshot ready ✓ (script er age dile bhalo)");
            }
        } catch (Exception e) {
            toast("File porte parini: " + e.getMessage());
        }
    }

    private String name(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        }
        return "voice.m4a";
    }

    // ---------- step 3: send to GitHub ----------

    private void send() {
        if (busy || !ready()) return;
        if (plan == null) { toast("Age script banao"); return; }
        if (recorder != null) record();
        keep();
        int who = voice.getSelectedItemPosition();
        String recorded = prefs.getString("v_audio", "");
        if (who == 0 && recorded.isEmpty()) { toast("Voice record koro ba file dao"); return; }
        String text = script();
        byte[] picture = screenshot;
        String id = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        JSONObject job;
        try { job = new JSONObject(plan.toString()); } catch (JSONException e) { return; }
        work("Pathacche...", () -> {
            String file;
            byte[] audio;
            if (who == 0) {
                file = recorded;
                audio = read(new FileInputStream(new File(getFilesDir(), recorded)));
            } else {
                say("AI voice banacche...");
                file = "voice.wav";
                audio = speak(text, who == 1 ? "ash" : "coral");
            }
            branch();
            String dir = "/contents/jobs/" + id + "/";
            job.put("voice", file);
            if (picture != null) {
                job.put("screenshot", "screen.jpg");
                upload(dir + "screen.jpg", picture);
            }
            upload(dir + file, audio);
            upload(dir + "job.json", job.toString().getBytes(StandardCharsets.UTF_8));
            github("POST", "/actions/workflows/video.yml/dispatches",
                    new JSONObject().put("ref", "main").put("inputs", new JSONObject().put("id", id)), false);
            prefs.edit().putString("v_job", id).remove("v_done").putString("v_tweet", job.optString("tweet")).apply();
            ui.post(() -> {
                refresh();
                watch();
            });
        });
    }

    private byte[] speak(String text, String name) throws Exception {
        JSONObject body = new JSONObject().put("model", "gpt-audio-1.5")
                .put("modalities", new JSONArray().put("text").put("audio"))
                .put("audio", new JSONObject().put("voice", name).put("format", "wav"))
                .put("messages", new JSONArray()
                        .put(new JSONObject().put("role", "system").put("content",
                                "You are a voice actor. Speak exactly the text the user gives, word for word, fast and lively like telling a friend a story. Add nothing."))
                        .put(new JSONObject().put("role", "user").put("content", text)));
        return Base64.decode(openai(body).getJSONObject("audio").getString("data"), Base64.DEFAULT);
    }

    private void branch() throws Exception {
        try {
            github("GET", "/git/ref/heads/" + JOBS, null, false);
        } catch (IOException e) {
            if (!String.valueOf(e.getMessage()).startsWith("404")) throw e;
            String sha = new JSONObject(new String(github("GET", "/git/ref/heads/main", null, false), StandardCharsets.UTF_8))
                    .getJSONObject("object").getString("sha");
            github("POST", "/git/refs", new JSONObject().put("ref", "refs/heads/" + JOBS).put("sha", sha), false);
        }
    }

    private void upload(String path, byte[] bytes) throws Exception {
        // [skip ci] keeps the job commit from starting a build
        github("PUT", path, new JSONObject().put("message", "video job [skip ci]").put("branch", JOBS)
                .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP)), false);
    }

    // ---------- waiting and download ----------

    private void watch() {
        String id = prefs.getString("v_job", "");
        if (watching || id.isEmpty() || prefs.getBoolean("v_done", false)) return;
        watching = true;
        status.setText("Video banacche... (approx 5-15 minute). App bondho korleo cholbe.");
        new Thread(() -> {
            String message = null;
            try {
                if (asset(id) != null) {
                    prefs.edit().putBoolean("v_done", true).apply();
                    message = "✓ Video ready";
                } else {
                    JSONArray runs = new JSONObject(new String(github("GET", "/actions/workflows/video.yml/runs?per_page=20", null, false),
                            StandardCharsets.UTF_8)).getJSONArray("workflow_runs");
                    for (int i = 0; i < runs.length(); i++) {
                        JSONObject run = runs.getJSONObject(i);
                        if (run.optString("display_title").equals("video " + id) && run.optString("status").equals("completed")
                                && !run.optString("conclusion").equals("success")) {
                            prefs.edit().remove("v_job").apply();
                            message = "❌ Video hoyni. GitHub > Actions > video " + id + " e karon lekha ache.";
                        }
                    }
                }
            } catch (Exception e) {
                message = "Check korte parchi na: " + e.getMessage();
            }
            String shown = message;
            ui.post(() -> {
                watching = false;
                if (isDestroyed()) return;
                if (shown != null) status.setText(shown);
                refresh();
                ui.removeCallbacks(again);
                ui.postDelayed(again, 20000);
            });
        }).start();
    }

    private final Runnable again = this::watch;

    @Override protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacks(again);
    }

    private JSONObject asset(String id) throws Exception {
        try {
            JSONArray assets = new JSONObject(new String(github("GET", "/releases/tags/video-" + id, null, false), StandardCharsets.UTF_8))
                    .getJSONArray("assets");
            return assets.length() == 0 ? null : assets.getJSONObject(0);
        } catch (IOException e) {
            if (String.valueOf(e.getMessage()).startsWith("404")) return null;
            throw e;
        }
    }

    private void download() {
        String id = prefs.getString("v_job", "");
        work("Download hocche...", () -> {
            JSONObject found = asset(id);
            if (found == null) throw new IOException("Video ekhono ready na");
            HttpURLConnection c = connection("/releases/assets/" + found.getLong("id"));
            c.setRequestProperty("Accept", "application/octet-stream");
            c.setInstanceFollowRedirects(false);
            // The file sits on another host; the token must not go there
            if (c.getResponseCode() == 302) {
                c = (HttpURLConnection) new URL(c.getHeaderField("Location")).openConnection();
                c.setReadTimeout(120000);
            }
            ContentValues v = new ContentValues();
            v.put(MediaStore.Video.Media.DISPLAY_NAME, "promo-" + id + ".mp4");
            v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            v.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/MEMOO");
            Uri uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
            try (InputStream in = open(c); OutputStream o = getContentResolver().openOutputStream(uri)) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
            }
            ui.post(() -> {
                status.setText("✓ Save hoyeche: Movies/MEMOO");
                copyTweet();
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("video/mp4")
                        .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, prefs.getString("v_tweet", ""))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share"));
            });
        });
    }

    private void copyTweet() {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                .setPrimaryClip(ClipData.newPlainText("post", prefs.getString("v_tweet", "")));
        toast("Post er lekha copy hoyeche");
    }

    // ---------- network ----------

    private boolean ready() {
        if (!prefs.getString("key", "").isEmpty() && !prefs.getString("token", "").isEmpty()) return true;
        toast("Age home screen er 'Key / token' e duita boshao");
        return false;
    }

    private JSONObject openai(JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.openai.com/v1/chat/completions").openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(180000);
        c.setRequestProperty("Authorization", "Bearer " + prefs.getString("key", ""));
        send(c, body);
        return new JSONObject(new String(read(open(c)), StandardCharsets.UTF_8))
                .getJSONArray("choices").getJSONObject(0).getJSONObject("message");
    }

    private HttpURLConnection connection(String path) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(REPO + path).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        c.setRequestProperty("Authorization", "Bearer " + prefs.getString("token", ""));
        c.setRequestProperty("Accept", "application/vnd.github+json");
        return c;
    }

    private byte[] github(String method, String path, JSONObject body, boolean raw) throws IOException {
        HttpURLConnection c = connection(path);
        if (raw) c.setRequestProperty("Accept", "application/vnd.github.raw+json");
        c.setRequestMethod(method);
        if (body != null) send(c, body);
        return read(open(c));
    }

    private static void send(HttpURLConnection c, JSONObject body) throws IOException {
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream o = c.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
    }

    private static InputStream open(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        if (code < 300) return c.getInputStream();
        InputStream err = c.getErrorStream();
        String why = err == null ? "" : new String(read(err), StandardCharsets.UTF_8);
        String hint = code == 403 && c.getURL().getHost().contains("github") ? " (token e RUN-API er Contents + Actions write lagbe)" : "";
        throw new IOException(code + ": " + c.getURL().getHost() + hint + " " + why.substring(0, Math.min(300, why.length())));
    }

    private static byte[] read(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = i.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    // ---------- UI ----------

    private interface Job { void run() throws Exception; }

    private void work(String message, Job job) {
        busy = true;
        status.setText(message);
        new Thread(() -> {
            try { job.run(); }
            catch (Exception e) { ui.post(() -> status.setText("❌ " + e.getMessage())); }
            finally { ui.post(() -> busy = false); }
        }).start();
    }

    private void say(String s) { ui.post(() -> status.setText(s)); }

    private void refresh() {
        String audio = prefs.getString("v_audio", "");
        if (recorder == null) voiceState.setText(audio.isEmpty() ? "" : "Voice ready ✓");
        int done = prefs.getBoolean("v_done", false) ? View.VISIBLE : View.GONE;
        saveButton.setVisibility(done);
        tweetButton.setVisibility(done);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView label(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(8), 0, dp(4));
        return t;
    }

    private GradientDrawable shape(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(14));
        return d;
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8);
        return p;
    }

    private TextView button(String s, int color, View.OnClickListener click) {
        TextView t = label(s, 16, TXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(14), dp(12), dp(14));
        t.setBackground(shape(color));
        t.setOnClickListener(click);
        t.setLayoutParams(gap());
        return t;
    }

    private EditText field(String hint, String value, int minLines) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setMinLines(minLines);
        e.setTextSize(15);
        e.setTextColor(TXT);
        e.setHintTextColor(DIM);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        e.setBackground(shape(CARD));
        e.setLayoutParams(gap());
        return e;
    }

    private Spinner spinner(String[] items, int selected) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, items) {
            @Override public View getView(int i, View v, ViewGroup parent) {
                TextView t = (TextView) super.getView(i, v, parent);
                t.setTextColor(TXT);
                return t;
            }
            @Override public View getDropDownView(int i, View v, ViewGroup parent) {
                TextView t = (TextView) super.getDropDownView(i, v, parent);
                t.setTextColor(TXT);
                return t;
            }
        };
        s.setAdapter(a);
        s.setSelection(selected);
        s.setPopupBackgroundDrawable(shape(CARD));
        s.setBackground(shape(CARD));
        s.setLayoutParams(gap());
        return s;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
