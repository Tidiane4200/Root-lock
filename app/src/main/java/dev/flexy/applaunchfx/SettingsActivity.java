package dev.flexy.applaunchfx;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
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

    private View previewAppIcon;
    private LinearLayout previewAppCard;
    private TextView previewAppTitle;
    private TextView previewAppMeta;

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

        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        colorBg = dark ? Color.parseColor("#0D1014") : Color.parseColor("#F4F6F9");
        colorCard = dark ? Color.parseColor("#181D24") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F4F7FA") : Color.parseColor("#13171D");
        colorSub = dark ? Color.parseColor("#98A4B3") : Color.parseColor("#5C6673");
        colorAccent = Color.parseColor("#3B82F6");
        colorSelected = dark ? Color.parseColor("#162844") : Color.parseColor("#E6F0FF");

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
        title.setText("AppLaunchFX");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Animations d'ouverture d'applications 120Hz & retour tactile pour One UI Home");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Interactive live preview card
        root.addView(buildPreviewCard(dark));

        // Master enable toggle
        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow(
                "Activer AppLaunchFX",
                "Personnalise les animations de lancement d'apps sur One UI Home",
                cfg.enabled,
                checked -> {
                    cfg.enabled = checked;
                    cfg.save(this);
                }));
        root.addView(mainCard);

        // Style selector cards
        root.addView(makeSectionTitle("Style d'animation"));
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
                runLivePreview();
            });
            stylesBox.addView(row);
        }
        root.addView(stylesBox);
        refreshStyleSelection();

        // Sliders: Speed, Bounce, Starting Scale
        root.addView(makeSectionTitle("Réglages fins"));
        LinearLayout tuningCard = makeCard();

        // Speed 40..160
        final TextView speedLabel = new TextView(this);
        speedLabel.setText(formatSpeedLabel(cfg.speedPercent));
        speedLabel.setTextSize(14);
        speedLabel.setTypeface(Typeface.DEFAULT_BOLD);
        speedLabel.setTextColor(colorText);
        speedLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(speedLabel);

        SeekBar speedSeek = new SeekBar(this);
        speedSeek.setMax(120); // 40..160
        speedSeek.setProgress(cfg.speedPercent - 40);
        speedSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = 40 + progress;
                speedLabel.setText(formatSpeedLabel(val));
                if (fromUser) {
                    cfg.speedPercent = val;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                runLivePreview();
            }
        });
        LinearLayout.LayoutParams slp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp1.bottomMargin = dp(16);
        speedSeek.setLayoutParams(slp1);
        tuningCard.addView(speedSeek);

        // Bounce 0..100
        final TextView bounceLabel = new TextView(this);
        bounceLabel.setText("Rebond élastique : " + cfg.bounce + "%");
        bounceLabel.setTextSize(14);
        bounceLabel.setTypeface(Typeface.DEFAULT_BOLD);
        bounceLabel.setTextColor(colorText);
        bounceLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(bounceLabel);

        SeekBar bounceSeek = new SeekBar(this);
        bounceSeek.setMax(100);
        bounceSeek.setProgress(cfg.bounce);
        bounceSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                bounceLabel.setText("Rebond élastique : " + progress + "%");
                if (fromUser) {
                    cfg.bounce = progress;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                runLivePreview();
            }
        });
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp2.bottomMargin = dp(16);
        bounceSeek.setLayoutParams(slp2);
        tuningCard.addView(bounceSeek);

        // Scale start 70..115
        final TextView scaleLabel = new TextView(this);
        scaleLabel.setText("Échelle de départ : " + cfg.scaleStart + "%");
        scaleLabel.setTextSize(14);
        scaleLabel.setTypeface(Typeface.DEFAULT_BOLD);
        scaleLabel.setTextColor(colorText);
        scaleLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(scaleLabel);

        SeekBar scaleSeek = new SeekBar(this);
        scaleSeek.setMax(45); // 70..115
        scaleSeek.setProgress(cfg.scaleStart - 70);
        scaleSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = 70 + progress;
                scaleLabel.setText("Échelle de départ : " + val + "%");
                if (fromUser) {
                    cfg.scaleStart = val;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                runLivePreview();
            }
        });
        tuningCard.addView(scaleSeek);
        root.addView(tuningCard);

        // Options toggles
        root.addView(makeSectionTitle("Effets actifs"));
        LinearLayout togglesCard = makeCard();
        togglesCard.addView(makeSwitchRow(
                "Retour tactile des icônes",
                "Effet ressort instantané 120Hz lors de l'appui sur une icône d'application",
                cfg.iconFeedback,
                checked -> {
                    cfg.iconFeedback = checked;
                    cfg.save(this);
                    runLivePreview();
                }));

        View divider = new View(this);
        divider.setBackgroundColor(dark ? Color.parseColor("#262D38") : Color.parseColor("#E8ECF2"));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dlp.topMargin = dp(6);
        dlp.bottomMargin = dp(6);
        divider.setLayoutParams(dlp);
        togglesCard.addView(divider);

        togglesCard.addView(makeSwitchRow(
                "Transition d'ouverture de fenêtre",
                "Applique la courbe, l'échelle et la vitesse choisies au lancement d'app",
                cfg.windowTransition,
                checked -> {
                    cfg.windowTransition = checked;
                    cfg.save(this);
                    runLivePreview();
                }));
        root.addView(togglesCard);

        // Tip
        TextView tip = new TextView(this);
        tip.setText("Active le module dans LSPosed (scope : One UI Home), puis redémarre One UI Home une fois. Les réglages s'appliquent ensuite en direct !");
        tip.setTextSize(12);
        tip.setTextColor(colorSub);
        tip.setPadding(dp(4), dp(8), dp(4), 0);
        root.addView(tip);

        setContentView(scroll);
    }

    private LinearLayout buildPreviewCard(boolean dark) {
        LinearLayout wrapper = makeCard();
        wrapper.setGravity(Gravity.CENTER_HORIZONTAL);
        wrapper.setPadding(dp(16), dp(16), dp(16), dp(16));

        // Miniature phone mockup
        FrameLayout phone = new FrameLayout(this);
        phone.setClipChildren(true);
        phone.setClipToPadding(true);
        GradientDrawable phoneBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                dark
                        ? new int[] { Color.parseColor("#141B29"), Color.parseColor("#0F172A") }
                        : new int[] { Color.parseColor("#DBEAFE"), Color.parseColor("#EFF6FF") });
        phoneBg.setCornerRadius(dp(26));
        phoneBg.setStroke(dp(2), dark ? Color.parseColor("#334155") : Color.parseColor("#94A3B8"));
        phone.setBackground(phoneBg);
        LinearLayout.LayoutParams phoneLp = new LinearLayout.LayoutParams(dp(186), dp(220));
        phoneLp.bottomMargin = dp(14);
        phone.setLayoutParams(phoneLp);

        // Home screen content inside phone
        LinearLayout homeCol = new LinearLayout(this);
        homeCol.setOrientation(LinearLayout.VERTICAL);
        homeCol.setGravity(Gravity.CENTER_HORIZONTAL);
        homeCol.setPadding(dp(14), dp(10), dp(14), dp(14));
        homeCol.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Camera punch-hole pill
        View punch = new View(this);
        GradientDrawable punchBg = new GradientDrawable();
        punchBg.setCornerRadius(dp(6));
        punchBg.setColor(dark ? Color.parseColor("#090C10") : Color.parseColor("#475569"));
        punch.setBackground(punchBg);
        LinearLayout.LayoutParams punchLp = new LinearLayout.LayoutParams(dp(36), dp(7));
        punchLp.bottomMargin = dp(16);
        punch.setLayoutParams(punchLp);
        homeCol.addView(punch);

        // Mini clock widget
        TextView clockTv = new TextView(this);
        clockTv.setText("12:45");
        clockTv.setTextSize(22);
        clockTv.setTypeface(Typeface.DEFAULT_BOLD);
        clockTv.setTextColor(dark ? Color.parseColor("#E2E8F0") : Color.parseColor("#1E293B"));
        clockTv.setGravity(Gravity.CENTER);
        homeCol.addView(clockTv);

        TextView dateTv = new TextView(this);
        dateTv.setText("One UI Home");
        dateTv.setTextSize(10);
        dateTv.setTextColor(dark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B"));
        dateTv.setGravity(Gravity.CENTER);
        dateTv.setPadding(0, 0, 0, dp(22));
        homeCol.addView(dateTv);

        // Tappable center icon row
        LinearLayout iconRow = new LinearLayout(this);
        iconRow.setOrientation(LinearLayout.HORIZONTAL);
        iconRow.setGravity(Gravity.CENTER);
        iconRow.setClipChildren(false);

        int[] dockColors = new int[] {
                Color.parseColor("#64748B"),
                Color.parseColor("#3B82F6"),
                Color.parseColor("#10B981")
        };
        String[] dockGlyphs = new String[] { "⚙", "▶", "★" };

        for (int i = 0; i < 3; i++) {
            TextView ic = new TextView(this);
            ic.setText(dockGlyphs[i]);
            ic.setTextColor(Color.WHITE);
            ic.setTextSize(i == 1 ? 16 : 13);
            ic.setGravity(Gravity.CENTER);
            GradientDrawable icBg = new GradientDrawable();
            icBg.setCornerRadius(dp(12));
            icBg.setColor(dockColors[i]);
            if (i == 1) {
                icBg.setStroke(dp(2), Color.WHITE);
            }
            ic.setBackground(icBg);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    i == 1 ? dp(44) : dp(36),
                    i == 1 ? dp(44) : dp(36));
            ilp.setMargins(dp(6), dp(4), dp(6), dp(4));
            ic.setLayoutParams(ilp);
            if (i == 1) {
                previewAppIcon = ic;
                ic.setOnClickListener(v -> runLivePreview());
            } else {
                ic.setAlpha(0.75f);
            }
            iconRow.addView(ic);
        }
        homeCol.addView(iconRow);

        TextView iconLabel = new TextView(this);
        iconLabel.setText("App Démo");
        iconLabel.setTextSize(10);
        iconLabel.setTextColor(dark ? Color.parseColor("#CBD5E1") : Color.parseColor("#334155"));
        iconLabel.setGravity(Gravity.CENTER);
        iconLabel.setPadding(0, dp(4), 0, 0);
        homeCol.addView(iconLabel);

        phone.addView(homeCol);

        // Mock launched app overlay card
        previewAppCard = new LinearLayout(this);
        previewAppCard.setOrientation(LinearLayout.VERTICAL);
        previewAppCard.setGravity(Gravity.CENTER);
        previewAppCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable appCardBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { Color.parseColor("#2563EB"), Color.parseColor("#4F46E5") });
        appCardBg.setCornerRadius(dp(22));
        previewAppCard.setBackground(appCardBg);
        FrameLayout.LayoutParams acLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        acLp.setMargins(dp(6), dp(6), dp(6), dp(6));
        previewAppCard.setLayoutParams(acLp);
        previewAppCard.setVisibility(View.INVISIBLE);

        previewAppTitle = new TextView(this);
        previewAppTitle.setText(Settings.STYLE_NAMES[cfg.style]);
        previewAppTitle.setTextSize(14);
        previewAppTitle.setTypeface(Typeface.DEFAULT_BOLD);
        previewAppTitle.setTextColor(Color.WHITE);
        previewAppTitle.setGravity(Gravity.CENTER);
        previewAppCard.addView(previewAppTitle);

        previewAppMeta = new TextView(this);
        previewAppMeta.setText(cfg.speedPercent + "% • Rebond " + cfg.bounce + "%");
        previewAppMeta.setTextSize(11);
        previewAppMeta.setTextColor(Color.parseColor("#DBEAFE"));
        previewAppMeta.setGravity(Gravity.CENTER);
        previewAppMeta.setPadding(0, dp(6), 0, 0);
        previewAppCard.addView(previewAppMeta);

        phone.addView(previewAppCard);
        wrapper.addView(phone);

        // Test launch button
        TextView testBtn = new TextView(this);
        testBtn.setText("▶ Tester l'ouverture");
        testBtn.setTextSize(14);
        testBtn.setTypeface(Typeface.DEFAULT_BOLD);
        testBtn.setTextColor(Color.WHITE);
        testBtn.setGravity(Gravity.CENTER);
        testBtn.setPadding(dp(22), dp(11), dp(22), dp(11));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(dp(99));
        btnBg.setColor(colorAccent);
        testBtn.setBackground(btnBg);
        testBtn.setOnClickListener(v -> runLivePreview());
        wrapper.addView(testBtn);

        TextView hint = new TextView(this);
        hint.setText("Appuie sur l'icône bleue ou le bouton pour simuler l'animation");
        hint.setTextSize(11);
        hint.setTextColor(colorSub);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(8), 0, 0);
        wrapper.addView(hint);

        return wrapper;
    }

    private void runLivePreview() {
        if (previewAppTitle != null) {
            previewAppTitle.setText(Settings.STYLE_NAMES[cfg.style]);
        }
        if (previewAppMeta != null) {
            previewAppMeta.setText(cfg.speedPercent + "% • Rebond " + cfg.bounce + "% • Échelle " + cfg.scaleStart + "%");
        }
        AppLaunchHook.animateMockAppLaunch(previewAppIcon, previewAppCard, cfg);
    }

    private String formatSpeedLabel(int percent) {
        String tag;
        if (percent < 75) tag = "ultra rapide";
        else if (percent < 95) tag = "rapide";
        else if (percent <= 105) tag = "standard";
        else tag = "cinéma";
        return "Vitesse d'animation : " + percent + "% (" + tag + ")";
    }

    private void refreshStyleSelection() {
        for (int i = 0; i < styleCards.size(); i++) {
            boolean sel = (i == cfg.style);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(sel ? colorSelected : Color.TRANSPARENT);
            if (sel) bg.setStroke(dp(1), colorAccent);
            styleCards.get(i).setBackground(bg);
            styleChecks.get(i).setText(sel ? "●" : "○");
            styleChecks.get(i).setTextColor(sel ? colorAccent : colorSub);
        }
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(colorCard);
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
        tv.setPadding(dp(6), dp(6), 0, dp(8));
        return tv;
    }

    private interface ToggleListener {
        void onToggle(boolean checked);
    }

    private View makeSwitchRow(String label, String desc, boolean initial, final ToggleListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15);
        t.setTextColor(colorText);
        col.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setTextColor(colorSub);
        d.setPadding(0, dp(2), dp(10), 0);
        col.addView(d);

        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> listener.onToggle(isChecked));

        row.addView(col);
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());
        return row;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
