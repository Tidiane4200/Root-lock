package dev.flexy.clockflight;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import java.util.Map;

public final class SettingsProvider extends ContentProvider {
    static final String METHOD_GET = "get";
    static final String METHOD_SET_TARGET = "setTarget";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (METHOD_GET.equals(method)) {
            return handleGet();
        }
        if (METHOD_SET_TARGET.equals(method)) {
            return handleSetTarget(extras);
        }
        return null;
    }

    private Bundle handleGet() {
        try {
            Context ctx = getContext();
            if (ctx == null) return new Bundle();
            SharedPreferences prefs = ctx.getSharedPreferences(Settings.FILE, Context.MODE_PRIVATE);
            Bundle out = new Bundle();
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                String k = e.getKey();
                Object v = e.getValue();
                if (k == null || v == null) continue;
                if (v instanceof Integer) out.putInt(k, (Integer) v);
                else if (v instanceof Boolean) out.putBoolean(k, (Boolean) v);
                else if (v instanceof String) out.putString(k, (String) v);
                else if (v instanceof Long) out.putLong(k, (Long) v);
                else if (v instanceof Float) out.putFloat(k, (Float) v);
            }
            return out;
        } catch (Throwable t) {
            return new Bundle();
        }
    }

    private Bundle handleSetTarget(Bundle extras) {
        Bundle res = new Bundle();
        if (extras == null) return res;
        try {
            Context ctx = getContext();
            if (ctx == null) return res;
            int x = extras.getInt(Settings.KEY_TARGET_X, 0);
            int y = extras.getInt(Settings.KEY_TARGET_Y, 0);
            int w = extras.getInt(Settings.KEY_TARGET_W, 0);
            int h = extras.getInt(Settings.KEY_TARGET_H, 0);
            String pkg = extras.getString(Settings.KEY_TARGET_PKG, "");
            if (pkg == null) pkg = "";

            SharedPreferences prefs = ctx.getSharedPreferences(Settings.FILE, Context.MODE_PRIVATE);
            prefs.edit()
                    .putInt(Settings.KEY_TARGET_X, x)
                    .putInt(Settings.KEY_TARGET_Y, y)
                    .putInt(Settings.KEY_TARGET_W, w)
                    .putInt(Settings.KEY_TARGET_H, h)
                    .putString(Settings.KEY_TARGET_PKG, pkg)
                    .apply();

            try {
                ctx.getContentResolver().notifyChange(Settings.CONTENT_URI, null);
            } catch (Throwable ignored) {
            }
            res.putBoolean("ok", true);
        } catch (Throwable ignored) {
        }
        return res;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
