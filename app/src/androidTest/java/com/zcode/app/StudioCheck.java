package com.zcode.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.WebView;
import java.io.*;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

// Emulator check of the Studio screen: paste story -> import MP3 + SRT -> export MP4 and zip (no API key needed)
public class StudioCheck extends Instrumentation {
    private WebView web;

    @Override
    public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            Activity a = startActivitySync(new Intent(getTargetContext(), StudioActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Field f = StudioActivity.class.getDeclaredField("web");
            f.setAccessible(true);
            web = (WebView) f.get(a);
            waitFor("!!window.Voice && !!window.openStory", "true", 60);
            String mp3 = Base64.encodeToString(all(getContext().getAssets().open("voice.mp3")), Base64.NO_WRAP);
            String srt = "1\n00:00:00,200 --> 00:00:01,400\nprothom line ekhane\n\n2\n00:00:01,800 --> 00:00:03,600\nditiyo line ta ekhane\n";
            StringBuilder out = new StringBuilder();
            for (String kind : new String[]{"story2d.json", "story3d.json"}) {
                String story = new String(all(getContext().getAssets().open(kind)), "UTF-8");
                js("document.getElementById('json').value=" + JSONObject.quote(story) + ";document.getElementById('load').click()");
                waitFor("!document.getElementById('va').hidden", "true", 90);
                js("window.put=function(id,bytes,name,type){var d=new DataTransfer();d.items.add(new File([bytes],name,{type:type}));"
                        + "var i=document.getElementById(id);i.files=d.files;i.onchange()}");
                js("put('vaudio',Uint8Array.from(atob('" + mp3 + "'),function(c){return c.charCodeAt(0)}),'v.mp3','audio/mpeg')");
                waitFor("document.getElementById('vstatus').textContent.indexOf('Audio ache')>=0", "true", 60);
                js("put('vsrt'," + JSONObject.quote(srt) + ",'v.srt','text/plain')");
                waitFor("document.getElementById('vstatus').textContent.indexOf('sync hoyeche')>=0", "true", 60);
                out.append(kind).append(": ").append(js("document.getElementById('vstatus').textContent"));
                js("document.getElementById('export').click()");
                waitFor("/save holo|hoy nai/.test(document.getElementById('vstatus').textContent)", "true", 900);
                String status = js("document.getElementById('vstatus').textContent");
                out.append(" | ").append(status);
                if (!status.contains("save holo")) throw new Exception(out.toString());
                js("document.getElementById('pack').click()");
                waitFor("/studio-pack|Zip hoy nai/.test(document.getElementById('vstatus').textContent)", "true", 120);
                status = js("document.getElementById('vstatus').textContent");
                out.append(" | ").append(status).append('\n');
                if (!status.contains("save holo")) throw new Exception(out.toString());
            }
            // no voice at all: effects only
            String flat = new String(all(getContext().getAssets().open("story2d.json")), "UTF-8");
            js("document.getElementById('json').value=" + JSONObject.quote(flat) + ";document.getElementById('load').click();document.getElementById('vstatus').textContent=''");
            js("document.getElementById('export').click()");
            waitFor("/save holo|hoy nai/.test(document.getElementById('vstatus').textContent)", "true", 600);
            String silent = js("document.getElementById('vstatus').textContent");
            out.append("no voice: ").append(silent).append('\n');
            if (!silent.contains("save holo")) throw new Exception(out.toString());
            if (!js("Native.openVideo()").equals("true")) out.append("note: no app to open video\n");
            result.putString("stream", out + "RESULT OK\n");
        } catch (Throwable e) {
            result.putString("stream", "RESULT FAIL " + e + "\n");
        }
        finish(Activity.RESULT_OK, result);
    }

    private static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
        in.close();
        return o.toByteArray();
    }

    private String js(String code) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        String[] out = new String[1];
        runOnMainSync(() -> web.evaluateJavascript(code, v -> { out[0] = v; done.countDown(); }));
        if (!done.await(120, TimeUnit.SECONDS)) throw new Exception("page atke ase");
        return out[0];
    }

    private void waitFor(String code, String want, int seconds) throws Exception {
        for (int i = 0; i < seconds * 2; i++) {
            if (want.equals(js(code))) return;
            Thread.sleep(500);
        }
        throw new Exception("timeout: " + code + " / " + js("document.getElementById('vstatus').textContent + ' ' + document.getElementById('msg').textContent"));
    }
}
