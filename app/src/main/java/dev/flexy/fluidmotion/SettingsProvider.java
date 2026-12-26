package dev.flexy.fluidmotion;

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

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!METHOD_GET.equals(method)) {
            return null;
        }
        try {
            Context ctx = getContext();
            if (ctx == null) {
                return new Bundle();
            }
            SharedPreferences prefs = ctx.getSharedPreferences(Settings.FILE, Context.MODE_PRIVATE);
            Bundle out = new Bundle();
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                String k = e.getKey();
                if (k == null || k.startsWith(Settings.CUSTOM_PRESET_PREFIX)
                        || Settings.CUSTOM_PRESET_NAMES.equals(k)) {
                    continue;
                }
                Object v = e.getValue();
                if (v instanceof Integer) {
                    out.putInt(k, (Integer) v);
                } else if (v instanceof Boolean) {
                    out.putBoolean(k, (Boolean) v);
                } else if (v instanceof String) {
                    out.putString(k, (String) v);
                }
            }
            return out;
        } catch (Throwable t) {
            XLog.e("settings provider call failed", t);
            return new Bundle();
        }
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
