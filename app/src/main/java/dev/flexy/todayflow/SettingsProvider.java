package dev.flexy.todayflow;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import java.util.Map;

public final class SettingsProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!"get".equals(method)) return null;
        Context ctx = getContext();
        if (ctx == null) return null;
        SharedPreferences prefs = ctx.getSharedPreferences(Settings.FILE, Context.MODE_PRIVATE);
        Bundle out = new Bundle();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            Object v = e.getValue();
            if (v instanceof Boolean) out.putBoolean(e.getKey(), (Boolean) v);
            else if (v instanceof Integer) out.putInt(e.getKey(), (Integer) v);
            else if (v instanceof String) out.putString(e.getKey(), (String) v);
        }
        return out;
    }

    @Override
    public Cursor query(Uri u, String[] p, String s, String[] sa, String so) {
        return null;
    }

    @Override
    public String getType(Uri u) {
        return null;
    }

    @Override
    public Uri insert(Uri u, ContentValues cv) {
        return null;
    }

    @Override
    public int delete(Uri u, String s, String[] sa) {
        return 0;
    }

    @Override
    public int update(Uri u, ContentValues cv, String s, String[] sa) {
        return 0;
    }
}
