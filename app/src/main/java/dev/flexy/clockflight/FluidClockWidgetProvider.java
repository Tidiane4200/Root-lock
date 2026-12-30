package dev.flexy.clockflight;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

public final class FluidClockWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (context == null || appWidgetManager == null || appWidgetIds == null || appWidgetIds.length == 0) {
            return;
        }
        updateWidgets(context, appWidgetManager, appWidgetIds);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        if (context == null || appWidgetManager == null) return;
        updateWidgets(context, appWidgetManager, new int[] { appWidgetId });
    }

    public static void refreshAll(Context ctx) {
        if (ctx == null) return;
        try {
            Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            AppWidgetManager mgr = AppWidgetManager.getInstance(app);
            if (mgr == null) return;
            ComponentName cn = new ComponentName(app, FluidClockWidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids != null && ids.length > 0) {
                updateWidgets(app, mgr, ids);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void updateWidgets(Context ctx, AppWidgetManager mgr, int[] appWidgetIds) {
        try {
            String pkg = ctx.getPackageName();
            Resources res = ctx.getResources();
            int layoutId = res.getIdentifier("widget_fluid_clock", "layout", pkg);
            int timeId = res.getIdentifier("fluid_clock_time", "id", pkg);
            int dateId = res.getIdentifier("fluid_clock_date", "id", pkg);
            if (layoutId == 0) return;

            Settings cfg = Settings.fromPrefs(ctx.getSharedPreferences(Settings.FILE, Context.MODE_PRIVATE));
            int timeColor = cfg.getWidgetColor();
            int dateColor = Color.argb(
                    225,
                    Color.red(timeColor),
                    Color.green(timeColor),
                    Color.blue(timeColor));
            float timeSp = cfg.widgetSizeSp;
            float dateSp = Math.max(12f, Math.min(18f, 12f + (timeSp - 42f) * (4f / 30f)));

            for (int appWidgetId : appWidgetIds) {
                RemoteViews views = new RemoteViews(pkg, layoutId);
                if (timeId != 0) {
                    views.setTextColor(timeId, timeColor);
                    views.setTextViewTextSize(timeId, TypedValue.COMPLEX_UNIT_SP, timeSp);
                }
                if (dateId != 0) {
                    views.setViewVisibility(dateId, cfg.showDate ? View.VISIBLE : View.GONE);
                    views.setTextColor(dateId, dateColor);
                    views.setTextViewTextSize(dateId, TypedValue.COMPLEX_UNIT_SP, dateSp);
                }
                mgr.updateAppWidget(appWidgetId, views);
            }
        } catch (Throwable ignored) {
        }
    }
}
