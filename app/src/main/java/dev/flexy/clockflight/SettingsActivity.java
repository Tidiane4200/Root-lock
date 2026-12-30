package dev.flexy.clockflight;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public final class SettingsActivity extends Activity {
    private Settings cfg;
    private final List<View> styleCards = new ArrayList<>();
    private final List<TextView> styleChecks = new ArrayList<>();
    private final List<View> colorChips = new ArrayList<>();
    private TextView colorNameLabel;

    private TextView statusTitleView;
    private TextView statusSubView;
    private View statusCardView;
    private ClockFlightOverlayView demoOverlay;

    private boolean isDark;
    private int colorBg;
    private int colorCard;
    private int colorText;
    private int colorSub;
    private int colorAccent;
    private int colorSelected;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cfg = Settings.fromPrefs(getSharedPreferences(Settings.FILE, MODE_PRIVATE));

        isDark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        colorBg = isDark ? Color.parseColor("#0D1014") : Color.parseColor("#F4F6F9");
        colorCard = isDark ? Color.parseColor("#181D24") : Color.parseColor("#FFFFFF");
        colorText = isDark ? Color.parseColor("#F4F7FA") : Color.parseColor("#13171D");
        colorSub = isDark ? Color.parseColor("#98A4B3") : Color.parseColor("#5C6673");
        colorAccent = Color.parseColor("#3B82F6");
        colorSelected = isDark ? Color.parseColor("#162844") : Color.parseColor("#E6F0FF");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(36));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("ClockFlight");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Vol fluide 120Hz de l'horloge One UI 9 vers le widget de l'écran d'accueil");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Live target detection status card
        root.addView(buildStatusCard());

        // 1-tap full-screen demo button
        TextView demoBtn = new TextView(this);
        demoBtn.setText("▶ Tester le vol de l'horloge");
        demoBtn.setTextSize(15);
        demoBtn.setTypeface(Typeface.DEFAULT_BOLD);
        demoBtn.setTextColor(Color.WHITE);
        demoBtn.setGravity(Gravity.CENTER);
        demoBtn.setPadding(dp(18), dp(14), dp(18), dp(14));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(colorAccent);
        btnBg.setCornerRadius(dp(16));
        demoBtn.setBackground(btnBg);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.bottomMargin = dp(16);
        demoBtn.setLayoutParams(btnLp);
        demoBtn.setOnClickListener(v -> runFullScreenDemo());
        root.addView(demoBtn);

        // Master enable switch
        LinearLayout masterCard = makeCard();
        masterCard.addView(makeSwitchRow(
                "Activer ClockFlight",
                "Fait voler l'horloge native de verrouillage vers votre widget Horloge au déverrouillage",
                cfg.enabled,
                checked -> {
                    cfg.enabled = checked;
                    cfg.save(this);
                }));
        root.addView(masterCard);

        // Style selector cards
        root.addView(makeSectionTitle("Style de trajectoire 120Hz"));
        LinearLayout stylesBox = makeCard();
        stylesBox.setPadding(dp(10), dp(10), dp(10), dp(10));
        for (int i = 0; i < Settings.STYLE_NAMES.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameTv = new TextView(this);
            nameTv.setText(Settings.STYLE_NAMES[i]);
            nameTv.setTextSize(15);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            nameTv.setTextColor(colorText);
            textCol.addView(nameTv);

            TextView descTv = new TextView(this);
            descTv.setText(Settings.STYLE_DESCS[i]);
            descTv.setTextSize(12);
            descTv.setTextColor(colorSub);
            descTv.setPadding(0, dp(2), dp(8), 0);
            textCol.addView(descTv);

            TextView check = new TextView(this);
            check.setText("●");
            check.setTextSize(18);
            check.setGravity(Gravity.CENTER);

            row.addView(textCol);
            row.addView(check);

            styleCards.add(row);
            styleChecks.add(check);

            row.setOnClickListener(v -> {
                cfg.style = idx;
                cfg.save(this);
                refreshStyleSelection();
            });
            stylesBox.addView(row);
        }
        root.addView(stylesBox);
        refreshStyleSelection();

        // Sliders
        root.addView(makeSectionTitle("Physique du vol"));
        LinearLayout tuningCard = makeCard();

        // Duration 260..850 ms
        final TextView durLabel = new TextView(this);
        durLabel.setText("Durée du vol : " + cfg.durationMs + " ms");
        durLabel.setTextSize(14);
        durLabel.setTypeface(Typeface.DEFAULT_BOLD);
        durLabel.setTextColor(colorText);
        durLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(durLabel);

        SeekBar durSeek = new SeekBar(this);
        durSeek.setMax(590); // 260..850
        durSeek.setProgress(cfg.durationMs - 260);
        durSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = 260 + progress;
                durLabel.setText("Durée du vol : " + val + " ms");
                if (fromUser) {
                    cfg.durationMs = val;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        LinearLayout.LayoutParams slp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp1.bottomMargin = dp(16);
        durSeek.setLayoutParams(slp1);
        tuningCard.addView(durSeek);

        // Arc height 0..100 %
        final TextView arcLabel = new TextView(this);
        arcLabel.setText("Hauteur de l'arc : " + cfg.arcHeight + "%");
        arcLabel.setTextSize(14);
        arcLabel.setTypeface(Typeface.DEFAULT_BOLD);
        arcLabel.setTextColor(colorText);
        arcLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(arcLabel);

        SeekBar arcSeek = new SeekBar(this);
        arcSeek.setMax(100);
        arcSeek.setProgress(cfg.arcHeight);
        arcSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                arcLabel.setText("Hauteur de l'arc : " + progress + "%");
                if (fromUser) {
                    cfg.arcHeight = progress;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        tuningCard.addView(arcSeek);
        root.addView(tuningCard);

        // Visibility options
        root.addView(makeSectionTitle("Transition sans doublon"));
        LinearLayout togglesCard = makeCard();
        togglesCard.addView(makeSwitchRow(
                "Masquer l'horloge de verrouillage",
                "Cache brièvement l'horloge du Lockscreen pendant l'envol",
                cfg.hideLockClock,
                checked -> {
                    cfg.hideLockClock = checked;
                    cfg.save(this);
                }));
        togglesCard.addView(makeDivider());
        togglesCard.addView(makeSwitchRow(
                "Masquer le widget d'accueil",
                "Fait apparaître le widget Horloge en fondu croisé à l'atterrissage",
                cfg.hideHomeWidget,
                checked -> {
                    cfg.hideHomeWidget = checked;
                    cfg.save(this);
                }));
        root.addView(togglesCard);

        // FluidClock Home Widget appearance section
        root.addView(makeSectionTitle("Apparence du widget FluidClock"));
        LinearLayout widgetCard = makeCard();

        TextView widgetTip = new TextView(this);
        widgetTip.setText("Ajoute le widget « FluidClock » depuis le sélecteur de widgets Samsung sur ton écran d'accueil");
        widgetTip.setTextSize(12);
        widgetTip.setTextColor(colorSub);
        widgetTip.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable tipBg = new GradientDrawable();
        tipBg.setColor(isDark ? Color.parseColor("#132033") : Color.parseColor("#EEF5FF"));
        tipBg.setCornerRadius(dp(12));
        widgetTip.setBackground(tipBg);
        LinearLayout.LayoutParams tipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tipLp.bottomMargin = dp(14);
        widgetTip.setLayoutParams(tipLp);
        widgetCard.addView(widgetTip);

        colorNameLabel = new TextView(this);
        colorNameLabel.setTextSize(14);
        colorNameLabel.setTypeface(Typeface.DEFAULT_BOLD);
        colorNameLabel.setTextColor(colorText);
        colorNameLabel.setPadding(0, 0, 0, dp(10));
        widgetCard.addView(colorNameLabel);

        LinearLayout chipsRow = new LinearLayout(this);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        chipsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams chipsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipsLp.bottomMargin = dp(16);
        chipsRow.setLayoutParams(chipsLp);

        int chipSize = dp(38);
        for (int i = 0; i < Settings.WIDGET_COLORS.length; i++) {
            final int idx = i;
            View chip = new View(this);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(chipSize, chipSize);
            if (i > 0) clp.leftMargin = dp(10);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                cfg.widgetColorIndex = idx;
                cfg.save(SettingsActivity.this);
                refreshColorChips();
                FluidClockWidgetProvider.refreshAll(SettingsActivity.this);
            });
            colorChips.add(chip);
            chipsRow.addView(chip);
        }
        widgetCard.addView(chipsRow);
        refreshColorChips();

        widgetCard.addView(makeSwitchRow(
                "Afficher la date",
                "Affiche le jour et la date au-dessus de l'heure sur le widget FluidClock",
                cfg.showDate,
                checked -> {
                    cfg.showDate = checked;
                    cfg.save(SettingsActivity.this);
                    FluidClockWidgetProvider.refreshAll(SettingsActivity.this);
                }));

        widgetCard.addView(makeDivider());

        final TextView sizeLabel = new TextView(this);
        sizeLabel.setText("Taille de l'heure : " + cfg.widgetSizeSp + " sp");
        sizeLabel.setTextSize(14);
        sizeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        sizeLabel.setTextColor(colorText);
        sizeLabel.setPadding(0, 0, 0, dp(6));
        widgetCard.addView(sizeLabel);

        SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(30); // 42..72 sp
        sizeSeek.setProgress(cfg.widgetSizeSp - 42);
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = 42 + progress;
                sizeLabel.setText("Taille de l'heure : " + val + " sp");
                if (fromUser) {
                    cfg.widgetSizeSp = val;
                    cfg.save(SettingsActivity.this);
                    FluidClockWidgetProvider.refreshAll(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        widgetCard.addView(sizeSeek);

        root.addView(widgetCard);

        setContentView(scroll);
        refreshTargetStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Settings fresh = Settings.fromPrefs(getSharedPreferences(Settings.FILE, MODE_PRIVATE));
        cfg.targetX = fresh.targetX;
        cfg.targetY = fresh.targetY;
        cfg.targetW = fresh.targetW;
        cfg.targetH = fresh.targetH;
        cfg.targetPkg = fresh.targetPkg;
        refreshTargetStatus();
    }

    @Override
    protected void onDestroy() {
        removeDemoOverlay();
        super.onDestroy();
    }

    private View buildStatusCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        statusCardView = card;

        statusTitleView = new TextView(this);
        statusTitleView.setTextSize(14);
        statusTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(statusTitleView);

        statusSubView = new TextView(this);
        statusSubView.setTextSize(12);
        statusSubView.setPadding(0, dp(3), 0, 0);
        card.addView(statusSubView);

        return card;
    }

    private void refreshTargetStatus() {
        if (statusCardView == null || statusTitleView == null || statusSubView == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        if (cfg.hasValidTarget()) {
            bg.setColor(isDark ? Color.parseColor("#11291D") : Color.parseColor("#E8F8EE"));
            bg.setStroke(dp(1), Color.parseColor("#22C55E"));
            statusCardView.setBackground(bg);
            String label = (cfg.targetPkg != null && !cfg.targetPkg.isEmpty())
                    ? cfg.targetPkg : "Widget Horloge";
            statusTitleView.setText("✓ Widget Horloge détecté : " + label);
            statusTitleView.setTextColor(isDark ? Color.parseColor("#86EFAC") : Color.parseColor("#15803D"));
            statusSubView.setText("Position : (" + cfg.targetX + ", " + cfg.targetY + ") • Taille : "
                    + cfg.targetW + "×" + cfg.targetH + " px");
            statusSubView.setTextColor(colorSub);
        } else {
            bg.setColor(isDark ? Color.parseColor("#271F12") : Color.parseColor("#FFF7E6"));
            bg.setStroke(dp(1), Color.parseColor("#F59E0B"));
            statusCardView.setBackground(bg);
            statusTitleView.setText("Passe sur ton écran d'accueil pour détecter ton widget Horloge");
            statusTitleView.setTextColor(isDark ? Color.parseColor("#FCD34D") : Color.parseColor("#B45309"));
            statusSubView.setText("Une fois affiché sur One UI Home, ses coordonnées seront mémorisées automatiquement.");
            statusSubView.setTextColor(colorSub);
        }
    }

    private void runFullScreenDemo() {
        removeDemoOverlay();
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        if (decor == null) return;

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int sw = dm.widthPixels;
        int sh = dm.heightPixels;

        float startW = sw * 0.62f;
        float startH = startW * 0.50f;
        float startX = (sw - startW) * 0.5f;
        float startY = sh * 0.14f;
        RectF startRect = new RectF(startX, startY, startX + startW, startY + startH);

        RectF endRect;
        if (cfg.hasValidTarget()) {
            endRect = new RectF(
                    cfg.targetX,
                    cfg.targetY,
                    cfg.targetX + cfg.targetW,
                    cfg.targetY + cfg.targetH);
        } else {
            float endW = sw * 0.44f;
            float endH = endW * 0.50f;
            float endX = sw * 0.08f;
            float endY = sh * 0.64f;
            endRect = new RectF(endX, endY, endX + endW, endY + endH);
        }

        Bitmap demoBmp = createSyntheticOneUiClockBitmap(
                Math.max(240, Math.round(startW)),
                Math.max(120, Math.round(startH)));

        final ClockFlightOverlayView[] holder = new ClockFlightOverlayView[1];
        ClockFlightOverlayView overlay = new ClockFlightOverlayView(
                this, demoBmp, startRect, endRect, cfg, () -> {
                    ClockFlightOverlayView cur = holder[0];
                    if (cur != null) {
                        if (demoOverlay == cur) demoOverlay = null;
                        try {
                            decor.removeView(cur);
                        } catch (Throwable ignored) {
                        }
                    }
                });
        holder[0] = overlay;
        demoOverlay = overlay;

        decor.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.start();
    }

    private void removeDemoOverlay() {
        ClockFlightOverlayView cur = demoOverlay;
        demoOverlay = null;
        if (cur != null) {
            try {
                ViewGroup parent = (ViewGroup) cur.getParent();
                if (parent != null) parent.removeView(cur);
            } catch (Throwable ignored) {
            }
        }
    }

    private Bitmap createSyntheticOneUiClockBitmap(int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        // Subtle glass pill backdrop so clock reads crisply over both light & dark themes
        Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillPaint.setShader(new LinearGradient(
                0f, 0f, w, h,
                isDark ? Color.argb(190, 26, 36, 54) : Color.argb(215, 22, 32, 48),
                isDark ? Color.argb(165, 16, 22, 36) : Color.argb(195, 36, 52, 78),
                Shader.TileMode.CLAMP));
        float rad = h * 0.24f;
        RectF bounds = new RectF(dp(2), dp(2), w - dp(2), h - dp(2));
        c.drawRoundRect(bounds, rad, rad, pillPaint);

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(2f, dp(1)));
        strokePaint.setColor(Color.argb(95, 180, 215, 255));
        c.drawRoundRect(bounds, rad, rad, strokePaint);

        // Bold One UI adaptive "13:06" time text
        Paint timePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        timePaint.setColor(Color.WHITE);
        timePaint.setTextAlign(Paint.Align.CENTER);
        timePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        timePaint.setTextSize(h * 0.56f);
        timePaint.setLetterSpacing(-0.03f);

        Paint.FontMetrics fm = timePaint.getFontMetrics();
        float timeBaseline = h * 0.44f - (fm.ascent + fm.descent) * 0.5f;
        c.drawText("13:06", w * 0.5f, timeBaseline, timePaint);

        // Crisp French date sub-label
        Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        datePaint.setColor(Color.argb(220, 214, 228, 248));
        datePaint.setTextAlign(Paint.Align.CENTER);
        datePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        datePaint.setTextSize(h * 0.145f);
        c.drawText("Mer. 30 déc.", w * 0.5f, h * 0.83f, datePaint);

        return bmp;
    }

    private void refreshStyleSelection() {
        for (int i = 0; i < styleCards.size(); i++) {
            boolean sel = (i == cfg.style);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(sel ? colorSelected : Color.TRANSPARENT);
            if (sel) {
                bg.setStroke(dp(1), colorAccent);
            }
            styleCards.get(i).setBackground(bg);
            styleChecks.get(i).setTextColor(sel ? colorAccent : Color.TRANSPARENT);
        }
    }

    private void refreshColorChips() {
        int selected = Math.max(0, Math.min(Settings.WIDGET_COLORS.length - 1, cfg.widgetColorIndex));
        if (colorNameLabel != null) {
            colorNameLabel.setText("Couleur du widget : " + Settings.WIDGET_COLOR_NAMES[selected]);
        }
        for (int i = 0; i < colorChips.size(); i++) {
            boolean sel = (i == selected);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Settings.WIDGET_COLORS[i]);
            if (sel) {
                circle.setStroke(dp(3), colorAccent);
            } else {
                circle.setStroke(dp(1), isDark ? Color.parseColor("#3B4554") : Color.parseColor("#CBD5E1"));
            }
            colorChips.get(i).setBackground(circle);
        }
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(colorCard);
        bg.setCornerRadius(dp(18));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView makeSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(colorAccent);
        tv.setPadding(dp(4), dp(6), dp(4), dp(8));
        return tv;
    }

    private View makeDivider() {
        View v = new View(this);
        v.setBackgroundColor(isDark ? Color.parseColor("#252C36") : Color.parseColor("#E5E9F0"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        v.setLayoutParams(lp);
        return v;
    }

    private interface OnChecked {
        void onChange(boolean checked);
    }

    private LinearLayout makeSwitchRow(String title, String sub, boolean initial, OnChecked listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(colorText);
        textCol.addView(t);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextSize(12);
        s.setTextColor(colorSub);
        s.setPadding(0, dp(2), dp(12), 0);
        textCol.addView(s);

        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((btn, checked) -> listener.onChange(checked));

        row.addView(textCol);
        row.addView(sw);
        return row;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
