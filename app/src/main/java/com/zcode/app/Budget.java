package com.zcode.app;

import android.content.*;
import java.text.SimpleDateFormat;
import java.util.*;

// Daily cap on input + output tokens. A new day starts at 6 AM Bangladesh time.
final class Budget {
    static final long LIMIT = 4000000;

    private static SharedPreferences prefs(Context c) {
        SharedPreferences p = c.getSharedPreferences("chat", Context.MODE_PRIVATE);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("Asia/Dhaka"));
        String day = f.format(new Date(System.currentTimeMillis() - 6 * 3600000L));
        if (!day.equals(p.getString("bud_day", "")))
            p.edit().putString("bud_day", day).putLong("bud_used", 0).putLong("bud_extra", 0).commit();
        return p;
    }

    static long used(Context c) { return prefs(c).getLong("bud_used", 0); }
    static long cap(Context c) { return LIMIT + prefs(c).getLong("bud_extra", 0); }
    static long left(Context c) { return Math.max(0, cap(c) - used(c)); }

    static synchronized void add(Context c, long n) {
        SharedPreferences p = prefs(c);
        p.edit().putLong("bud_used", p.getLong("bud_used", 0) + n).commit();
    }

    static void force(Context c) {
        SharedPreferences p = prefs(c);
        p.edit().putLong("bud_extra", p.getLong("bud_extra", 0) + LIMIT).commit();
    }
}
