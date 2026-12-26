package dev.flexy.todayflow;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

final class WidgetStore {
    private static final String FILE = "todayflow_widgets";
    private static final String KEY_ITEMS = "items_v1";

    static final class Item {
        final int appWidgetId;
        int heightDp;
        String label;

        Item(int appWidgetId, int heightDp, String label) {
            this.appWidgetId = appWidgetId;
            this.heightDp = clampHeight(heightDp);
            this.label = label == null ? "" : label.replace("|", " ").replace(";", " ");
        }
    }

    static List<Item> load(Context ctx) {
        List<Item> out = new ArrayList<>();
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        String raw = p.getString(KEY_ITEMS, "");
        if (raw == null || raw.isEmpty()) return out;
        String[] entries = raw.split(";");
        for (String entry : entries) {
            if (entry == null || entry.isEmpty()) continue;
            String[] parts = entry.split("\\|", 3);
            if (parts.length < 2) continue;
            try {
                int id = Integer.parseInt(parts[0]);
                int h = Integer.parseInt(parts[1]);
                String lbl = parts.length >= 3 ? parts[2] : "";
                if (id > 0) out.add(new Item(id, h, lbl));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    static void save(Context ctx, List<Item> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (i > 0) sb.append(';');
            sb.append(it.appWidgetId).append('|').append(clampHeight(it.heightDp)).append('|').append(it.label);
        }
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ITEMS, sb.toString())
                .apply();
    }

    static int clampHeight(int dp) {
        return Math.max(96, Math.min(480, dp));
    }
}
