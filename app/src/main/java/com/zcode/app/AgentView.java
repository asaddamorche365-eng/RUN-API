package com.zcode.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Random;

// Dot-matrix MEMOO over a halftone field, with agent nodes passing work to each other
public class AgentView extends View {
    private static final String[][] LETTERS = {
            {"10001", "11011", "10101", "10101", "10001", "10001", "10001"},
            {"11111", "10000", "10000", "11110", "10000", "10000", "11111"},
            {"10001", "11011", "10101", "10101", "10001", "10001", "10001"},
            {"01110", "10001", "10001", "10001", "10001", "10001", "01110"},
            {"01110", "10001", "10001", "10001", "10001", "10001", "01110"}};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] nodes = new float[7][2];
    private Bitmap field;

    AgentView(Context c) { super(c); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w <= 0 || h <= 0) return;
        field = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(field);
        canvas.drawColor(0xff07070a);
        float gap = w / 60f;
        paint.setColor(0x38ffffff);
        for (float y = gap; y < h; y += gap)
            for (float x = gap; x < w; x += gap)
                canvas.drawCircle(x, y, gap * 0.36f * (y / h) * (y / h), paint);
        Random r = new Random(7);
        for (int i = 0; i < nodes.length; i++) {
            nodes[i][0] = w * (0.08f + 0.84f * ((i % 3) / 2f) + (r.nextFloat() - 0.5f) * 0.1f);
            nodes[i][1] = h * (0.17f + 0.2f * i / nodes.length + r.nextFloat() * 0.04f);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (field == null) return;
        canvas.drawBitmap(field, 0, 0, null);
        float w = getWidth(), unit = w / 34f, time = System.currentTimeMillis() % 100000 / 1000f;
        float speed = Runner.running ? 0.8f : 0.25f;
        paint.setStrokeWidth(2);
        for (int i = 0; i < nodes.length; i++) {
            float[] a = nodes[i], b = nodes[(i + 1) % nodes.length];
            paint.setColor(0x33ffffff);
            canvas.drawLine(a[0], a[1], b[0], b[1], paint);
            float at = (time * speed + i * 0.31f) % 1;
            paint.setColor(0xff7c5cff);
            canvas.drawCircle(a[0] + (b[0] - a[0]) * at, a[1] + (b[1] - a[1]) * at, unit * 0.28f, paint);
            float pulse = (float) (0.5 + 0.5 * Math.sin(time * 2 + i));
            paint.setColor(Color.argb((int) (30 + 50 * pulse), 255, 255, 255));
            canvas.drawCircle(a[0], a[1], unit * (0.6f + 0.5f * pulse), paint);
            paint.setColor(0xffe8e8ee);
            canvas.drawCircle(a[0], a[1], unit * 0.35f, paint);
        }
        float dot = w / 36f, left = (w - dot * 29) / 2, top = getHeight() * 0.06f;
        for (int l = 0; l < LETTERS.length; l++)
            for (int y = 0; y < 7; y++)
                for (int x = 0; x < 5; x++) {
                    if (LETTERS[l][y].charAt(x) != '1') continue;
                    int column = l * 6 + x;
                    float wave = (float) Math.sin(time * 3 - column * 0.35f);
                    paint.setColor(Color.argb(200 + (int) (55 * wave), 255, 255, 255));
                    canvas.drawCircle(left + column * dot + dot / 2, top + y * dot, dot * (0.36f + 0.07f * wave), paint);
                }
        postInvalidateDelayed(33);
    }
}
