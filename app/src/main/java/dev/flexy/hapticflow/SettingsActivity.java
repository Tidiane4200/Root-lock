package dev.flexy.hapticflow;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public final class SettingsActivity extends Activity {
    private Settings cfg;
    private final List<View> strengthCards = new ArrayList<>();
    private final List<TextView> strengthChecks = new ArrayList<>();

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
        colorBg = dark ? Color.parseColor("#110D14") : Color.parseColor("#FAF5F8");
        colorCard = dark ? Color.parseColor("#1E1724") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#FAF4F8") : Color.parseColor("#1A121C");
        colorSub = dark ? Color.parseColor("#B09AB8") : Color.parseColor("#6E5B75");
        colorAccent = Color.parseColor("#EC4899");
        colorSelected = dark ? Color.parseColor("#3B1B34") : Color.parseColor("#FCE7F3");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(36));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("HapticFlow");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Micro-vibrations nettes façon Pixel / iOS Taptic sur One UI");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // 1-tap vibration test button
        TextView testBtn = new TextView(this);
        testBtn.setText("📳 Tester la vibration");
        testBtn.setTextSize(16);
        testBtn.setTypeface(Typeface.DEFAULT_BOLD);
        testBtn.setTextColor(Color.WHITE);
        testBtn.setGravity(Gravity.CENTER);
        testBtn.setPadding(dp(18), dp(15), dp(18), dp(15));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(dp(18));
        btnBg.setColor(colorAccent);
        testBtn.setBackground(btnBg);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(16);
        testBtn.setLayoutParams(blp);
        testBtn.setOnClickListener(v -> HapticUtil.pulse(SettingsActivity.this, cfg.strength));
        root.addView(testBtn);

        // Master toggle
        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow("Activer HapticFlow", "Active les micro-haptiques sur les événements sélectionnés", cfg.enabled, checked -> {
            cfg.enabled = checked;
            cfg.save(this);
        }));
        root.addView(mainCard);

        // Strength selector
        root.addView(makeSectionTitle("Intensité haptique"));
        LinearLayout strengthBox = makeCard();
        strengthBox.setPadding(dp(10), dp(10), dp(10), dp(10));
        for (int i = 0; i < Settings.STRENGTH_NAMES.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameTv = new TextView(this);
            nameTv.setText(Settings.STRENGTH_NAMES[i]);
            nameTv.setTextSize(15);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            nameTv.setTextColor(colorText);
            col.addView(nameTv);

            TextView descTv = new TextView(this);
            descTv.setText(Settings.STRENGTH_DESCS[i]);
            descTv.setTextSize(12);
            descTv.setTextColor(colorSub);
            descTv.setPadding(0, dp(2), dp(8), 0);
            col.addView(descTv);

            TextView check = new TextView(this);
            check.setText("●");
            check.setTextSize(18);
            check.setGravity(Gravity.CENTER);

            row.addView(col);
            row.addView(check);

            strengthCards.add(row);
            strengthChecks.add(check);

            row.setOnClickListener(v -> {
                cfg.strength = idx;
                cfg.save(this);
                refreshStrengthSelection();
                HapticUtil.pulse(SettingsActivity.this, cfg.strength);
            });
            strengthBox.addView(row);
        }
        root.addView(strengthBox);
        refreshStrengthSelection();

        // Triggers
        root.addView(makeSectionTitle("Déclencheurs (6 événements)"));
        LinearLayout triggersCard = makeCard();
        triggersCard.addView(makeSwitchRow("Changement de page (Accueil)", "Micro-clic au passage d'une page à l'autre sur One UI Home", cfg.onPageChange, checked -> {
            cfg.onPageChange = checked;
            cfg.save(this);
        }));
        triggersCard.addView(makeSwitchRow("Tiroir d'applications", "Micro-clic lors du défilement des pages du tiroir d'applis", cfg.onAppDrawer, checked -> {
            cfg.onAppDrawer = checked;
            cfg.save(this);
        }));
        triggersCard.addView(makeSwitchRow("Ouverture de dossier", "Retour tactile net à l'ouverture d'un dossier", cfg.onFolderOpen, checked -> {
            cfg.onFolderOpen = checked;
            cfg.save(this);
        }));
        triggersCard.addView(makeSwitchRow("Paliers de volume", "Tic précis à chaque cran des boutons de volume", cfg.onVolumeStep, checked -> {
            cfg.onVolumeStep = checked;
            cfg.save(this);
        }));
        triggersCard.addView(makeSwitchRow("Déverrouillage", "Confirmation haptique discrète au déverrouillage", cfg.onUnlock, checked -> {
            cfg.onUnlock = checked;
            cfg.save(this);
        }));
        triggersCard.addView(makeSwitchRow("Branchement chargeur", "Impulsion nette dès la connexion d'un câble ou chargeur sans fil", cfg.onCharge, checked -> {
            cfg.onCharge = checked;
            cfg.save(this);
        }));
        root.addView(triggersCard);

        TextView tip = new TextView(this);
        tip.setText("Active le module dans LSPosed (scopes : One UI Home + Interface système / SystemUI). Tous les réglages prennent effet instantanément !");
        tip.setTextSize(12);
        tip.setTextColor(colorSub);
        tip.setPadding(dp(4), dp(8), dp(4), 0);
        root.addView(tip);

        setContentView(scroll);
    }

    private void refreshStrengthSelection() {
        for (int i = 0; i < strengthCards.size(); i++) {
            boolean sel = (i == cfg.strength);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(sel ? colorSelected : Color.TRANSPARENT);
            if (sel) bg.setStroke(dp(1), colorAccent);
            strengthCards.get(i).setBackground(bg);
            strengthChecks.get(i).setText(sel ? "●" : "○");
            strengthChecks.get(i).setTextColor(sel ? colorAccent : colorSub);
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
