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
import org.json.*;

// Motion Studio: the screen is assets/studio (offline WebView); only this class talks to the network
public class StudioActivity extends Activity {
    private static final int PICK = 7, IMAGE_CAP = 1500000;
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private volatile HttpURLConnection live;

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
        @JavascriptInterface
        public boolean hasKey() { return !getSharedPreferences("chat", MODE_PRIVATE).getString("key", "").isEmpty(); }

        @JavascriptInterface
        public double budgetLeft() { return Budget.left(StudioActivity.this); }

        // body is a Responses API request with stream:true; the reply is its final "response" object
        @JavascriptInterface
        public void call(int id, String body) {
            runOnUiThread(() -> getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            new Thread(() -> {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL("https://api.openai.com/v1/responses").openConnection();
                    live = c;
                    c.setRequestMethod("POST");
                    c.setConnectTimeout(30000);
                    c.setReadTimeout(600000);
                    c.setDoOutput(true);
                    c.setRequestProperty("Authorization", "Bearer " + getSharedPreferences("chat", MODE_PRIVATE).getString("key", ""));
                    c.setRequestProperty("Content-Type", "application/json");
                    try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
                    if (c.getResponseCode() >= 300) {
                        InputStream err = c.getErrorStream();
                        throw new IOException("API " + c.getResponseCode() + ": " + (err == null ? "" : new String(read(err, 100000), StandardCharsets.UTF_8)));
                    }
                    String end = null;
                    int chars = 0, shown = 0;
                    try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                        for (String line; end == null && (line = in.readLine()) != null; ) {
                            if (!line.startsWith("data:")) continue;
                            JSONObject e;
                            try { e = new JSONObject(line.substring(5).trim()); } catch (JSONException x) { continue; }
                            String type = e.optString("type");
                            if (type.equals("response.output_text.delta")) {
                                chars += e.optString("delta").length();
                                if (chars - shown > 200) { shown = chars; js("Studio.progress('Likhche... " + chars + " char')"); }
                            } else if (type.startsWith("response.web_search_call")) {
                                js("Studio.progress('Web e khujche...')");
                            } else if (type.equals("response.completed") || type.equals("response.incomplete") || type.equals("response.failed")) {
                                JSONObject r = e.getJSONObject("response");
                                JSONObject u = r.optJSONObject("usage");
                                if (u != null) Budget.add(StudioActivity.this, u.optLong("total_tokens"));
                                end = r.toString();
                            } else if (type.equals("error")) {
                                throw new IOException(e.optString("message", "API error"));
                            }
                        }
                    }
                    if (end == null) throw new IOException("uttor purota ashe nai");
                    reply(id, true, end);
                } catch (Exception e) {
                    reply(id, false, String.valueOf(e.getMessage()));
                } finally {
                    live = null;
                    runOnUiThread(() -> getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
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
        web.destroy();
        web = null;
        super.onDestroy();
    }
}
