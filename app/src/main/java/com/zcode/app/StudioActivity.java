package com.zcode.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.*;

// Motion Studio: the screen is assets/studio (offline WebView); only this class talks to the network
public class StudioActivity extends Activity {
    private static final int PICK = 7, IMAGE_CAP = 1500000;
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private volatile HttpURLConnection live;
    private final ExecutorService work = Executors.newSingleThreadExecutor(); // export runs here, one job at a time
    private Exporter exporter; // only touched on the work thread
    private volatile Uri saved; // the last exported video

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff07070a);
        getWindow().setNavigationBarColor(0xff07070a);
        web = new WebView(this);
        web.setBackgroundColor(0xff07070a);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setBlockNetworkLoads(true);
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> done, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = done;
                startActivityForResult(p.createIntent(), PICK);
                return true;
            }
        });
        // the bridge must never be reachable from a remote page
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
        });
        web.loadUrl("file:///android_asset/studio/player.html");
        setContentView(web);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != PICK || picker == null) return;
        picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
        picker = null;
    }

    private void js(String code) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(code, null); });
    }

    private void reply(int id, boolean ok, String text) {
        js("Studio.reply(" + id + "," + ok + "," + JSONObject.quote(text) + ")");
    }

    private File dir() {
        File d = new File(getFilesDir(), "studio");
        d.mkdirs();
        return d;
    }

    private File voice(String project) {
        File d = new File(getFilesDir(), "studio-voice");
        d.mkdirs();
        return new File(d, project.replaceAll("[^0-9]", "") + ".audio");
    }

    private void awake(boolean on) {
        runOnUiThread(() -> {
            if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    private interface Job { String run() throws Exception; }

    private void later(int id, Job job) {
        work.execute(() -> {
            try {
                reply(id, true, job.run());
            } catch (Throwable e) { // OutOfMemoryError too: the page must get an answer
                drop();
                reply(id, false, String.valueOf(e.getMessage()));
            }
        });
    }

    private void drop() {
        if (exporter != null) exporter.release();
        exporter = null;
        awake(false);
    }

    private static void zip(ZipOutputStream z, String name, InputStream in) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        byte[] b = new byte[65536];
        for (int n; (n = in.read(b)) > 0; ) z.write(b, 0, n);
        z.closeEntry();
        in.close();
    }

    private void zipAssets(ZipOutputStream z, String path) throws IOException {
        String[] inside = getAssets().list(path);
        if (inside == null || inside.length == 0) zip(z, "player" + path.substring("studio".length()), getAssets().open(path));
        else for (String n : inside) zipAssets(z, path + "/" + n);
    }

    private static byte[] read(InputStream in, int cap) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0; ) {
            out.write(b, 0, n);
            if (out.size() > cap) throw new IOException("onek boro");
        }
        return out.toByteArray();
    }

    class Bridge {
        private String keyName(String provider) { return provider.equals("openai") ? "key" : "key_" + provider; }

        @JavascriptInterface
        public boolean hasKey(String provider) { return !getSharedPreferences("chat", MODE_PRIVATE).getString(keyName(provider), "").isEmpty(); }

        @JavascriptInterface
        public void setKey(String provider, String key) {
            getSharedPreferences("chat", MODE_PRIVATE).edit().putString(keyName(provider), key.trim()).apply();
        }

        @JavascriptInterface
        public double budgetLeft() { return Budget.left(StudioActivity.this); }

        @JavascriptInterface
        public void spent(double tokens) { if (tokens > 0) Budget.add(StudioActivity.this, (long) tokens); }

        // streams one request (ai.js builds the body); the reply is the stream's "data:" payloads, one per line
        @JavascriptInterface
        public void call(int id, String provider, String model, String body) {
            awake(true);
            new Thread(() -> {
                try {
                    String key = getSharedPreferences("chat", MODE_PRIVATE).getString(keyName(provider), "");
                    String url = provider.equals("claude") ? "https://api.anthropic.com/v1/messages"
                            : provider.equals("gemini") ? "https://generativelanguage.googleapis.com/v1beta/models/"
                                    + model.replaceAll("[^a-z0-9.-]", "") + ":streamGenerateContent?alt=sse"
                            : "https://api.openai.com/v1/responses";
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    live = c;
                    c.setRequestMethod("POST");
                    c.setInstanceFollowRedirects(false); // the key must not follow a redirect
                    c.setConnectTimeout(30000);
                    c.setReadTimeout(600000);
                    c.setDoOutput(true);
                    if (provider.equals("claude")) {
                        c.setRequestProperty("x-api-key", key);
                        c.setRequestProperty("anthropic-version", "2023-06-01");
                    } else if (provider.equals("gemini")) c.setRequestProperty("x-goog-api-key", key);
                    else c.setRequestProperty("Authorization", "Bearer " + key);
                    c.setRequestProperty("Content-Type", "application/json");
                    try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
                    if (c.getResponseCode() >= 300) {
                        InputStream err = c.getErrorStream();
                        throw new IOException("API " + c.getResponseCode() + ": " + (err == null ? "" : new String(read(err, 100000), StandardCharsets.UTF_8)));
                    }
                    StringBuilder all = new StringBuilder();
                    int shown = 0;
                    try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                        for (String line; (line = in.readLine()) != null; ) {
                            if (!line.startsWith("data:")) continue;
                            all.append(line.substring(5).trim()).append('\n');
                            if (all.length() > 8000000) throw new IOException("uttor onek boro");
                            if (all.length() - shown > 2000) {
                                shown = all.length();
                                js("Studio.progress('AI kaj korche... " + shown / 1000 + " KB')");
                            }
                        }
                    }
                    reply(id, true, all.toString());
                } catch (Exception e) {
                    reply(id, false, String.valueOf(e.getMessage()));
                } finally {
                    live = null;
                    awake(false);
                }
            }).start();
        }

        // a logo the story points to, returned as a data: URL
        @JavascriptInterface
        public void image(int id, String url) {
            new Thread(() -> {
                try {
                    if (!url.startsWith("https://")) throw new IOException("https na");
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(20000);
                    String type = String.valueOf(c.getContentType()).split(";")[0].trim();
                    if (c.getResponseCode() != 200 || !type.startsWith("image/")) throw new IOException("image na");
                    try (InputStream in = c.getInputStream()) {
                        reply(id, true, "data:" + type + ";base64," + Base64.encodeToString(read(in, IMAGE_CAP), Base64.NO_WRAP));
                    }
                } catch (Exception e) {
                    reply(id, false, String.valueOf(e.getMessage()));
                }
            }).start();
        }

        @JavascriptInterface
        public void copy(String text) {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("voice", text));
        }

        @JavascriptInterface
        public boolean putVoice(String project, String base64) {
            try (OutputStream o = new FileOutputStream(voice(project))) {
                o.write(Base64.decode(base64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public String getVoice(String project) {
            try (InputStream in = new FileInputStream(voice(project))) {
                return Base64.encodeToString(read(in, 30000000), Base64.NO_WRAP);
            } catch (IOException e) {
                return "";
            }
        }

        @JavascriptInterface
        public void exportStart(int id, String project, String cues, String seconds) {
            awake(true);
            later(id, () -> {
                drop();
                awake(true);
                File v = voice(project);
                JSONArray list = new JSONArray(cues);
                double[] times = new double[list.length()];
                byte[][] sounds = new byte[list.length()][];
                for (int k = 0; k < times.length; k++) {
                    JSONObject cue = list.getJSONObject(k);
                    times[k] = cue.getDouble("t");
                    sounds[k] = read(getAssets().open("studio/sfx/" + cue.getString("name").replaceAll("[^a-z_]", "") + ".wav"), 2000000);
                }
                exporter = new Exporter(v.isFile() ? v : null, new File(getCacheDir(), "studio.mp4"), times, sounds, Double.parseDouble(seconds));
                return "";
            });
        }

        @JavascriptInterface
        public void exportFrame(int id, String base64) {
            later(id, () -> {
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (b == null || exporter == null) throw new IOException("frame nai");
                exporter.frame(b);
                b.recycle();
                return "";
            });
        }

        @JavascriptInterface
        public void exportEnd(int id) {
            later(id, () -> {
                if (exporter == null) throw new IOException("export nai");
                exporter.finish();
                String name = "studio-" + System.currentTimeMillis() + ".mp4";
                File f = new File(getCacheDir(), "studio.mp4");
                saved = Exporter.toDownloads(StudioActivity.this, f, name, "video/mp4");
                f.delete();
                drop();
                return name;
            });
        }

        @JavascriptInterface
        public boolean openVideo() {
            if (saved == null) return false;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(saved, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void exportCancel() { work.execute(StudioActivity.this::drop); }

        // files: {"story.json": text, ...}; the player, the skill and this video's voice are added here
        @JavascriptInterface
        public void pack(int id, String project, String files, String voiceName) {
            later(id, () -> {
                File f = new File(getCacheDir(), "pack.zip");
                JSONObject texts = new JSONObject(files);
                try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) {
                    for (java.util.Iterator<String> k = texts.keys(); k.hasNext(); ) {
                        String n = k.next();
                        zip(z, n, new ByteArrayInputStream(texts.getString(n).getBytes(StandardCharsets.UTF_8)));
                    }
                    File v = voice(project);
                    if (v.isFile()) zip(z, voiceName.replaceAll("[^A-Za-z0-9.]", ""), new FileInputStream(v));
                    zipAssets(z, "studio");
                }
                String name = "studio-pack-" + System.currentTimeMillis() + ".zip";
                Exporter.toDownloads(StudioActivity.this, f, name, "application/zip");
                f.delete();
                return name;
            });
        }

        @JavascriptInterface
        public void save(String name, String json) {
            try (OutputStream o = new FileOutputStream(new File(dir(), name.replaceAll("[^0-9]", "") + ".json"))) {
                o.write(json.getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                js("Studio.progress('Save hoy nai')");
            }
        }

        @JavascriptInterface
        public String list() {
            JSONArray out = new JSONArray();
            String[] names = dir().list();
            if (names != null) {
                java.util.Arrays.sort(names, java.util.Collections.reverseOrder());
                for (String n : names) out.put(n.replace(".json", ""));
            }
            return out.toString();
        }

        @JavascriptInterface
        public String open(String name) {
            try (InputStream in = new FileInputStream(new File(dir(), name.replaceAll("[^0-9]", "") + ".json"))) {
                return new String(read(in, 8000000), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return "";
            }
        }
    }

    @Override
    protected void onDestroy() {
        HttpURLConnection c = live;
        if (c != null) new Thread(c::disconnect).start();
        work.execute(() -> { if (exporter != null) exporter.release(); exporter = null; });
        work.shutdown();
        web.destroy();
        web = null;
        super.onDestroy();
    }
}
