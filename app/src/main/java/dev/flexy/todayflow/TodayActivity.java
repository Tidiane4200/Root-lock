package dev.flexy.todayflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class TodayActivity extends Activity {
    private static final int HOST_ID = 0x544F4441;
    private static final int REQ_BIND_WIDGET = 101;
    private static final int REQ_CONFIGURE_WIDGET = 102;

    private AppWidgetManager widgetManager;
    private AppWidgetHost widgetHost;
    private Settings cfg;
    private final List<WidgetStore.Item> items = new ArrayList<>();

    private FrameLayout backdrop;
    private LinearLayout panel;
    private LinearLayout widgetList;
    private TextView editBtn;
    private boolean editMode = false;
    private boolean dark;
    private boolean closing = false;

    private AppWidgetProviderInfo pendingInfo;
    private int pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    // Swipe-left to dismiss tracking
    private float swipeDownX = 0f;
    private float swipeDownY = 0f;
    private boolean draggingDismiss = false;
    private boolean swipeLockedVertical = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);

        cfg = Settings.fromPrefs(getSharedPreferences(Settings.FILE, MODE_PRIVATE));
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 31 && cfg.blurRadius > 0) {
            try {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.setBackgroundBlurRadius(cfg.blurRadius);
            } catch (Throwable ignored) {
            }
        }

        widgetManager = AppWidgetManager.getInstance(this);
        widgetHost = new AppWidgetHost(this, HOST_ID);

        backdrop = new FrameLayout(this);
        int dimA = Math.round(255f * (cfg.dimAlpha / 100f));
        backdrop.setBackgroundColor(Color.argb(dimA, dark ? 6 : 12, dark ? 10 : 18, dark ? 18 : 30));
        backdrop.setFitsSystemWindows(true);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        backdrop.addView(panel);

        // Scrollable Today Feed
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(34));
        scroll.addView(content);

        // Header (iOS Today View style)
        if (cfg.showHeader) {
            LinearLayout headerRow = new LinearLayout(this);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.bottomMargin = dp(16);
            headerRow.setLayoutParams(hlp);

            LinearLayout dateCol = new LinearLayout(this);
            dateCol.setOrientation(LinearLayout.VERTICAL);
            dateCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            SimpleDateFormat dfDay = new SimpleDateFormat("EEEE d MMMM", Locale.FRENCH);
            String dateStr = dfDay.format(new Date());
            if (!dateStr.isEmpty()) {
                dateStr = Character.toUpperCase(dateStr.charAt(0)) + dateStr.substring(1);
            }
            TextView dateTv = new TextView(this);
            dateTv.setText(dateStr);
            dateTv.setTextSize(14);
            dateTv.setTypeface(Typeface.DEFAULT_BOLD);
            dateTv.setTextColor(Color.argb(215, 255, 255, 255));
            dateCol.addView(dateTv);

            TextView titleTv = new TextView(this);
            titleTv.setText("Aujourd'hui");
            titleTv.setTextSize(30);
            titleTv.setTypeface(Typeface.DEFAULT_BOLD);
            titleTv.setTextColor(Color.WHITE);
            dateCol.addView(titleTv);

            headerRow.addView(dateCol);

            TextView addBtn = makeGlassPill("＋", v -> openWidgetPicker());
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.rightMargin = dp(8);
            addBtn.setLayoutParams(alp);
            headerRow.addView(addBtn);

            editBtn = makeGlassPill("Modifier", v -> {
                editMode = !editMode;
                editBtn.setText(editMode ? "OK" : "Modifier");
                rebuildWidgetList();
            });
            headerRow.addView(editBtn);

            content.addView(headerRow);
        } else {
            LinearLayout miniBar = new LinearLayout(this);
            miniBar.setOrientation(LinearLayout.HORIZONTAL);
            miniBar.setGravity(Gravity.END);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.bottomMargin = dp(12);
            miniBar.setLayoutParams(mlp);

            TextView addBtn = makeGlassPill("＋ Widget", v -> openWidgetPicker());
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.rightMargin = dp(8);
            addBtn.setLayoutParams(alp);
            miniBar.addView(addBtn);

            editBtn = makeGlassPill("Modifier", v -> {
                editMode = !editMode;
                editBtn.setText(editMode ? "OK" : "Modifier");
                rebuildWidgetList();
            });
            miniBar.addView(editBtn);
            content.addView(miniBar);
        }

        // Widgets container
        widgetList = new LinearLayout(this);
        widgetList.setOrientation(LinearLayout.VERTICAL);
        content.addView(widgetList);

        // Footer hint + Add button
        TextView footerBtn = makeGlassPill("＋ Ajouter un widget", v -> openWidgetPicker());
        footerBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.gravity = Gravity.CENTER_HORIZONTAL;
        flp.topMargin = dp(14);
        footerBtn.setLayoutParams(flp);
        content.addView(footerBtn);

        TextView swipeHint = new TextView(this);
        swipeHint.setText("Glisse vers la gauche pour revenir à l'écran d'accueil");
        swipeHint.setTextSize(11);
        swipeHint.setTextColor(Color.argb(150, 255, 255, 255));
        swipeHint.setGravity(Gravity.CENTER);
        swipeHint.setPadding(0, dp(10), 0, 0);
        content.addView(swipeHint);

        setContentView(backdrop);

        items.clear();
        items.addAll(WidgetStore.load(this));
        rebuildWidgetList();

        // Smooth slide-in from left
        float screenW = getResources().getDisplayMetrics().widthPixels;
        panel.setTranslationX(-screenW * 0.85f);
        backdrop.setAlpha(0f);
        panel.animate()
                .translationX(0f)
                .setDuration(250)
                .setInterpolator(new DecelerateInterpolator(2.2f))
                .start();
        backdrop.animate().alpha(1f).setDuration(200).start();
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            widgetHost.startListening();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            widgetHost.stopListening();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (closing) return true;
        int action = ev.getActionMasked();
        float screenW = getResources().getDisplayMetrics().widthPixels;
        float slop = dp(14);

        if (action == MotionEvent.ACTION_DOWN) {
            swipeDownX = ev.getRawX();
            swipeDownY = ev.getRawY();
            draggingDismiss = false;
            swipeLockedVertical = false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            float dx = ev.getRawX() - swipeDownX;
            float dy = Math.abs(ev.getRawY() - swipeDownY);
            if (!draggingDismiss && !swipeLockedVertical) {
                if (dy > slop && dy > Math.abs(dx)) {
                    swipeLockedVertical = true;
                } else if (dx < -slop && Math.abs(dx) > dy * 1.4f) {
                    draggingDismiss = true;
                    MotionEvent cancel = MotionEvent.obtain(ev);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                }
            }
            if (draggingDismiss) {
                float tx = Math.min(0f, dx);
                panel.setTranslationX(tx);
                float progress = Math.min(1f, Math.abs(tx) / (screenW * 0.75f));
                backdrop.setAlpha(1f - progress * 0.65f);
                return true;
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (draggingDismiss) {
                draggingDismiss = false;
                float tx = panel.getTranslationX();
                if (Math.abs(tx) > screenW * 0.22f) {
                    dismissAnimated();
                } else {
                    panel.animate().translationX(0f).setDuration(180)
                            .setInterpolator(new DecelerateInterpolator(2f)).start();
                    backdrop.animate().alpha(1f).setDuration(180).start();
                }
                return true;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onBackPressed() {
        dismissAnimated();
    }

    private void dismissAnimated() {
        if (closing) return;
        closing = true;
        float screenW = getResources().getDisplayMetrics().widthPixels;
        panel.animate()
                .translationX(-screenW)
                .setDuration(200)
                .setInterpolator(new DecelerateInterpolator(1.8f))
                .withEndAction(() -> {
                    finish();
                    overridePendingTransition(0, 0);
                })
                .start();
        backdrop.animate().alpha(0f).setDuration(180).start();
    }

    private void rebuildWidgetList() {
        widgetList.removeAllViews();
        if (items.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(22), dp(32), dp(22), dp(32));
            empty.setBackground(makeCardBg());
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            elp.bottomMargin = dp(12);
            empty.setLayoutParams(elp);

            TextView icon = new TextView(this);
            icon.setText("🧩");
            icon.setTextSize(34);
            icon.setGravity(Gravity.CENTER);
            empty.addView(icon);

            TextView t = new TextView(this);
            t.setText("Ta Vue Aujourd'hui est prête");
            t.setTextSize(17);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextColor(Color.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(8), 0, dp(4));
            empty.addView(t);

            TextView s = new TextView(this);
            s.setText("Ajoute tes widgets préférés (Météo, Calendrier, Batterie, Musique…) dans cette liste défilable façon iPhone.");
            s.setTextSize(13);
            s.setTextColor(Color.argb(190, 255, 255, 255));
            s.setGravity(Gravity.CENTER);
            empty.addView(s);

            widgetList.addView(empty);
            return;
        }

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cardWdp = Math.round((screenW - dp(48)) / getResources().getDisplayMetrics().density);

        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            final WidgetStore.Item item = items.get(i);
            AppWidgetProviderInfo info = widgetManager.getAppWidgetInfo(item.appWidgetId);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(makeCardBg());
            card.setPadding(dp(8), dp(8), dp(8), dp(8));
            card.setClipToOutline(true);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(12);
            card.setLayoutParams(clp);

            if (editMode) {
                LinearLayout bar = new LinearLayout(this);
                bar.setOrientation(LinearLayout.HORIZONTAL);
                bar.setGravity(Gravity.CENTER_VERTICAL);
                bar.setPadding(dp(6), dp(2), dp(4), dp(8));

                TextView lbl = new TextView(this);
                lbl.setText(item.label.isEmpty() ? "Widget #" + item.appWidgetId : item.label);
                lbl.setTextSize(12);
                lbl.setTypeface(Typeface.DEFAULT_BOLD);
                lbl.setTextColor(Color.argb(230, 255, 255, 255));
                lbl.setSingleLine(true);
                lbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                bar.addView(lbl);

                bar.addView(makeSmallToolBtn("▲", v -> {
                    if (index > 0) {
                        Collections.swap(items, index, index - 1);
                        WidgetStore.save(this, items);
                        rebuildWidgetList();
                    }
                }));
                bar.addView(makeSmallToolBtn("▼", v -> {
                    if (index < items.size() - 1) {
                        Collections.swap(items, index, index + 1);
                        WidgetStore.save(this, items);
                        rebuildWidgetList();
                    }
                }));
                bar.addView(makeSmallToolBtn("−", v -> {
                    item.heightDp = WidgetStore.clampHeight(item.heightDp - 28);
                    WidgetStore.save(this, items);
                    rebuildWidgetList();
                }));
                bar.addView(makeSmallToolBtn("+", v -> {
                    item.heightDp = WidgetStore.clampHeight(item.heightDp + 28);
                    WidgetStore.save(this, items);
                    rebuildWidgetList();
                }));
                bar.addView(makeSmallToolBtn("✕", v -> {
                    try {
                        widgetHost.deleteAppWidgetId(item.appWidgetId);
                    } catch (Throwable ignored) {
                    }
                    items.remove(index);
                    WidgetStore.save(this, items);
                    rebuildWidgetList();
                }));
                card.addView(bar);
            }

            if (info != null) {
                try {
                    AppWidgetHostView hostView = widgetHost.createView(getApplicationContext(), item.appWidgetId, info);
                    hostView.setAppWidget(item.appWidgetId, info);
                    Bundle opts = new Bundle();
                    opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, cardWdp);
                    opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, cardWdp);
                    opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, item.heightDp);
                    opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, item.heightDp);
                    hostView.updateAppWidgetOptions(opts);
                    hostView.setLayoutParams(new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(item.heightDp)));
                    card.addView(hostView);
                } catch (Throwable t) {
                    TextView err = new TextView(this);
                    err.setText("Impossible de charger ce widget");
                    err.setTextColor(Color.argb(180, 255, 255, 255));
                    err.setPadding(dp(12), dp(16), dp(12), dp(16));
                    card.addView(err);
                }
            } else {
                TextView missing = new TextView(this);
                missing.setText("Widget indisponible (supprime-le via Modifier)");
                missing.setTextColor(Color.argb(180, 255, 255, 255));
                missing.setPadding(dp(12), dp(16), dp(12), dp(16));
                card.addView(missing);
            }

            widgetList.addView(card);
        }
    }

    private void openWidgetPicker() {
        final PackageManager pm = getPackageManager();
        final List<AppWidgetProviderInfo> all = new ArrayList<>(widgetManager.getInstalledProviders());
        Collections.sort(all, new Comparator<AppWidgetProviderInfo>() {
            @Override
            public int compare(AppWidgetProviderInfo a, AppWidgetProviderInfo b) {
                String la = getAppLabel(pm, a) + " " + a.loadLabel(pm);
                String lb = getAppLabel(pm, b) + " " + b.loadLabel(pm);
                return la.compareToIgnoreCase(lb);
            }
        });

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(12), dp(16), dp(8));

        EditText search = new EditText(this);
        search.setHint("Rechercher une appli ou un widget…");
        search.setSingleLine(true);
        container.addView(search);

        ScrollView sv = new ScrollView(this);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420));
        svlp.topMargin = dp(8);
        sv.setLayoutParams(svlp);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        container.addView(sv);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Ajouter un widget")
                .setView(container)
                .setNegativeButton("Fermer", null)
                .create();

        final Runnable populate = new Runnable() {
            @Override
            public void run() {
                list.removeAllViews();
                String q = search.getText() == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
                int shown = 0;
                for (final AppWidgetProviderInfo info : all) {
                    String appName = getAppLabel(pm, info);
                    String wName = info.loadLabel(pm);
                    if (wName == null) wName = "";
                    if (!q.isEmpty()
                            && !appName.toLowerCase(Locale.ROOT).contains(q)
                            && !wName.toLowerCase(Locale.ROOT).contains(q)) {
                        continue;
                    }
                    shown++;
                    LinearLayout row = new LinearLayout(TodayActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(6), dp(10), dp(6), dp(10));

                    ImageView iv = new ImageView(TodayActivity.this);
                    Drawable icon = null;
                    try {
                        icon = pm.getApplicationIcon(info.provider.getPackageName());
                    } catch (Throwable ignored) {
                    }
                    if (icon != null) iv.setImageDrawable(icon);
                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(36), dp(36));
                    ilp.rightMargin = dp(12);
                    iv.setLayoutParams(ilp);
                    row.addView(iv);

                    LinearLayout col = new LinearLayout(TodayActivity.this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView t1 = new TextView(TodayActivity.this);
                    t1.setText(wName.isEmpty() ? appName : wName);
                    t1.setTextSize(14);
                    t1.setTypeface(Typeface.DEFAULT_BOLD);
                    col.addView(t1);

                    int defH = estimateHeightDp(info);
                    TextView t2 = new TextView(TodayActivity.this);
                    t2.setText(appName + " • ~" + defH + " dp");
                    t2.setTextSize(11);
                    t2.setAlpha(0.7f);
                    col.addView(t2);

                    row.addView(col);
                    row.setOnClickListener(v -> {
                        dialog.dismiss();
                        beginBindWidget(info);
                    });
                    list.addView(row);
                    if (shown >= 80 && q.isEmpty()) {
                        TextView more = new TextView(TodayActivity.this);
                        more.setText("Tape dans la barre ci-dessus pour filtrer parmi les " + all.size() + " widgets…");
                        more.setTextSize(12);
                        more.setAlpha(0.7f);
                        more.setPadding(dp(8), dp(10), dp(8), dp(10));
                        list.addView(more);
                        break;
                    }
                }
            }
        };

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { populate.run(); }
        });

        populate.run();
        dialog.show();
    }

    private void beginBindWidget(AppWidgetProviderInfo info) {
        int id = widgetHost.allocateAppWidgetId();
        pendingInfo = info;
        pendingWidgetId = id;

        boolean allowed = widgetManager.bindAppWidgetIdIfAllowed(id, info.provider);
        if (allowed) {
            finishOrConfigureWidget(id, info);
        } else {
            Intent bindIntent = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
            bindIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            bindIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
            startActivityForResult(bindIntent, REQ_BIND_WIDGET);
        }
    }

    private void finishOrConfigureWidget(int id, AppWidgetProviderInfo info) {
        if (info.configure != null) {
            try {
                widgetHost.startAppWidgetConfigureActivityForResult(
                        this, id, 0, REQ_CONFIGURE_WIDGET, null);
                return;
            } catch (Throwable ignored) {
            }
        }
        commitWidget(id, info);
    }

    private void commitWidget(int id, AppWidgetProviderInfo info) {
        PackageManager pm = getPackageManager();
        String label = info.loadLabel(pm);
        if (label == null || label.isEmpty()) label = getAppLabel(pm, info);
        items.add(new WidgetStore.Item(id, estimateHeightDp(info), label));
        WidgetStore.save(this, items);
        pendingInfo = null;
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
        rebuildWidgetList();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BIND_WIDGET) {
            if (resultCode == RESULT_OK && pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && pendingInfo != null) {
                finishOrConfigureWidget(pendingWidgetId, pendingInfo);
            } else {
                cleanupPending();
                Toast.makeText(this, "Autorisation de widget annulée", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQ_CONFIGURE_WIDGET) {
            if (resultCode == RESULT_OK && pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && pendingInfo != null) {
                commitWidget(pendingWidgetId, pendingInfo);
            } else {
                cleanupPending();
            }
        }
    }

    private void cleanupPending() {
        if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            try {
                widgetHost.deleteAppWidgetId(pendingWidgetId);
            } catch (Throwable ignored) {
            }
        }
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
        pendingInfo = null;
    }

    private String getAppLabel(PackageManager pm, AppWidgetProviderInfo info) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(info.provider.getPackageName(), 0);
            CharSequence l = pm.getApplicationLabel(ai);
            return l == null ? info.provider.getPackageName() : l.toString();
        } catch (Throwable t) {
            return info.provider.getPackageName();
        }
    }

    private int estimateHeightDp(AppWidgetProviderInfo info) {
        int h = info.minHeight;
        if (h <= 0) return 168;
        int dpVal = Math.round(h / getResources().getDisplayMetrics().density);
        return WidgetStore.clampHeight(Math.max(132, Math.min(280, dpVal + 16)));
    }

    private GradientDrawable makeCardBg() {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(dark ? Color.argb(145, 22, 26, 38) : Color.argb(135, 255, 255, 255));
        bg.setStroke(dp(1), Color.argb(55, 255, 255, 255));
        return bg;
    }

    private TextView makeGlassPill(String text, View.OnClickListener listener) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(Color.WHITE);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(Color.argb(72, 255, 255, 255));
        bg.setStroke(dp(1), Color.argb(65, 255, 255, 255));
        tv.setBackground(bg);
        tv.setOnClickListener(listener);
        return tv;
    }

    private TextView makeSmallToolBtn(String text, View.OnClickListener listener) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(Color.argb(60, 255, 255, 255));
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(5);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(listener);
        return tv;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
