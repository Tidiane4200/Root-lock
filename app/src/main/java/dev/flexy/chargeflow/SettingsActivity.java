package dev.flexy.chargeflow;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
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
    private FrameLayout rootFrame;
    private ChargeAnimView activePreview;

    private final List<View> pairCards = new ArrayList<>();
    private final List<TextView> pairChecks = new ArrayList<>();
    private final List<TextView> colorChips = new ArrayList<>();
    private TextView wiredMixValue;
    private TextView wirelessMixValue;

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
        colorBg = dark ? Color.parseColor("#0B0D12") : Color.parseColor("#F3F5FA");
        colorCard = dark ? Color.parseColor("#161A24") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F5F7FA") : Color.parseColor("#12151C");
        colorSub = dark ? Color.parseColor("#9AA3B5") : Color.parseColor("#5B6475");
        colorAccent = Color.parseColor("#F59E0B");
        colorSelected = dark ? Color.parseColor("#332611") : Color.parseColor("#FFF4E0");

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(colorBg);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        rootFrame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(36));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("ChargeFlow");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("10 paires d'animations 120 Hz différentes en charge filaire (USB-C) et sans fil (bobine centrale)");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Instant live preview buttons
        LinearLayout previewRow = new LinearLayout(this);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.bottomMargin = dp(14);
        previewRow.setLayoutParams(prlp);

        TextView btnWired = makeActionButton("⚡ Tester Filaire", "#10B981");
        LinearLayout.LayoutParams b1lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1lp.rightMargin = dp(8);
        btnWired.setLayoutParams(b1lp);
        btnWired.setOnClickListener(v -> launchLivePreview(false));

        TextView btnWireless = makeActionButton("🌀 Tester Sans fil", "#06B6D4");
        LinearLayout.LayoutParams b2lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b2lp.leftMargin = dp(8);
        btnWireless.setLayoutParams(b2lp);
        btnWireless.setOnClickListener(v -> launchLivePreview(true));

        previewRow.addView(btnWired);
        previewRow.addView(btnWireless);
        root.addView(previewRow);

        // Master toggle
        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow("Activer ChargeFlow", "Affiche automatiquement l'animation au branchement filaire ou sur socle sans fil", cfg.enabled, checked -> {
            cfg.enabled = checked;
            cfg.save(this);
        }));
        root.addView(mainCard);

        // Section: Paires d'animations
        root.addView(makeSectionTitle("Paires d'animations (Filaire + Sans fil)"));
        LinearLayout pairsBox = makeCard();
        pairsBox.setPadding(dp(10), dp(10), dp(10), dp(10));
        for (int i = 0; i < Settings.PAIR_NAMES.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameTv = new TextView(this);
            nameTv.setText(Settings.PAIR_NAMES[i]);
            nameTv.setTextSize(15);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            nameTv.setTextColor(colorText);
            col.addView(nameTv);

            TextView descTv = new TextView(this);
            descTv.setText("⚡ " + Settings.WIRED_DESCS[i] + "\n🌀 " + Settings.WIRELESS_DESCS[i]);
            descTv.setTextSize(11.5f);
            descTv.setTextColor(colorSub);
            descTv.setPadding(0, dp(3), dp(8), 0);
            col.addView(descTv);

            TextView check = new TextView(this);
            check.setText("●");
            check.setTextSize(18);
            check.setGravity(Gravity.CENTER);

            row.addView(col);
            row.addView(check);

            pairCards.add(row);
            pairChecks.add(check);

            row.setOnClickListener(v -> {
                cfg.wiredStyle = idx;
                cfg.wirelessStyle = idx;
                cfg.save(this);
                refreshSelections();
            });
            pairsBox.addView(row);
        }
        root.addView(pairsBox);

        // Section: Mix & Match indépendant (Filaire ≠ Sans fil)
        root.addView(makeSectionTitle("Mixer Filaire & Sans fil séparément"));
        LinearLayout mixCard = makeCard();
        wiredMixValue = addCycleRow(mixCard, "⚡ Animation Filaire", () -> {
            cfg.wiredStyle = (cfg.wiredStyle + 1) % Settings.PAIR_NAMES.length;
            cfg.save(this);
            refreshSelections();
        });
        wirelessMixValue = addCycleRow(mixCard, "🌀 Animation Sans fil", () -> {
            cfg.wirelessStyle = (cfg.wirelessStyle + 1) % Settings.PAIR_NAMES.length;
            cfg.save(this);
            refreshSelections();
        });
        root.addView(mixCard);

        // Section: Couleur & Réglages fins
        root.addView(makeSectionTitle("Couleur & Réglages fins"));
        LinearLayout tuningCard = makeCard();

        TextView colorLabel = new TextView(this);
        colorLabel.setText("Palette de couleur");
        colorLabel.setTextSize(14);
        colorLabel.setTypeface(Typeface.DEFAULT_BOLD);
        colorLabel.setTextColor(colorText);
        colorLabel.setPadding(0, 0, 0, dp(8));
        tuningCard.addView(colorLabel);

        LinearLayout chipWrap1 = new LinearLayout(this);
        chipWrap1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout chipWrap2 = new LinearLayout(this);
        chipWrap2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams cwlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cwlp.bottomMargin = dp(8);
        chipWrap1.setLayoutParams(cwlp);
        chipWrap2.setLayoutParams(cwlp);

        for (int i = 0; i < Settings.COLOR_NAMES.length; i++) {
            final int ci = i;
            TextView chip = new TextView(this);
            chip.setText(Settings.COLOR_NAMES[i]);
            chip.setTextSize(11.5f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(10), dp(7), dp(10), dp(7));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = dp(6);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                cfg.colorMode = ci;
                cfg.save(this);
                refreshSelections();
            });
            colorChips.add(chip);
            if (i < 4) chipWrap1.addView(chip);
            else chipWrap2.addView(chip);
        }
        tuningCard.addView(chipWrap1);
        tuningCard.addView(chipWrap2);

        // Duration slider
        final TextView durTv = new TextView(this);
        durTv.setText(String.format("Durée d'affichage : %.1fs", cfg.durationMs / 1000f));
        durTv.setTextSize(14);
        durTv.setTypeface(Typeface.DEFAULT_BOLD);
        durTv.setTextColor(colorText);
        durTv.setPadding(0, dp(6), 0, dp(4));
        tuningCard.addView(durTv);

        SeekBar durSeek = new SeekBar(this);
        durSeek.setMax(47); // 1.8s .. 6.5s (step 0.1s)
        durSeek.setProgress((cfg.durationMs - 1800) / 100);
        durSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int ms = 1800 + progress * 100;
                durTv.setText(String.format("Durée d'affichage : %.1fs", ms / 1000f));
                if (fromUser) {
                    cfg.durationMs = ms;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(12);
        durSeek.setLayoutParams(slp);
        tuningCard.addView(durSeek);

        tuningCard.addView(makeSwitchRow("Afficher la puissance (W) & mode", "Affiche Charge ultra-rapide / Sans fil + puissance estimée", cfg.showWatts, checked -> {
            cfg.showWatts = checked;
            cfg.save(this);
        }));
        tuningCard.addView(makeSwitchRow("Assombrir l'arrière-plan", "Fait ressortir l'animation sur les fonds clairs", cfg.dimBg, checked -> {
            cfg.dimBg = checked;
            cfg.save(this);
        }));
        root.addView(tuningCard);

        setContentView(rootFrame);
        refreshSelections();
    }

    private void launchLivePreview(boolean wireless) {
        if (activePreview != null) {
            rootFrame.removeView(activePreview);
            activePreview = null;
        }
        int level = readCurrentBatteryPct();
        int style = wireless ? cfg.wirelessStyle : cfg.wiredStyle;
        String label = wireless ? "Sans fil • 15W (Aperçu)" : "Charge ultra-rapide • 25W (Aperçu)";
        ChargeAnimView view = new ChargeAnimView(this, wireless, style, level, label, cfg, () -> runOnUiThread(() -> {
            if (activePreview != null) {
                rootFrame.removeView(activePreview);
                activePreview = null;
            }
        }));
        activePreview = view;
        rootFrame.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        view.start();
    }

    private int readCurrentBatteryPct() {
        try {
            Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                int l = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 76);
                int s = Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                return Math.round((l * 100f) / s);
            }
        } catch (Throwable ignored) {
        }
        return 76;
    }

    private TextView addCycleRow(LinearLayout parent, String label, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        TextView left = new TextView(this);
        left.setText(label);
        left.setTextSize(14);
        left.setTextColor(colorText);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView right = new TextView(this);
        right.setTextSize(13);
        right.setTypeface(Typeface.DEFAULT_BOLD);
        right.setTextColor(colorAccent);

        row.addView(left);
        row.addView(right);
        row.setOnClickListener(v -> onClick.run());
        parent.addView(row);
        return right;
    }

    private void refreshSelections() {
        boolean matchedPair = (cfg.wiredStyle == cfg.wirelessStyle);
        for (int i = 0; i < pairCards.size(); i++) {
            boolean sel = matchedPair && (i == cfg.wiredStyle);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(sel ? colorSelected : Color.TRANSPARENT);
            if (sel) bg.setStroke(dp(1), colorAccent);
            pairCards.get(i).setBackground(bg);
            pairChecks.get(i).setText(sel ? "●" : "○");
            pairChecks.get(i).setTextColor(sel ? colorAccent : colorSub);
        }
        if (wiredMixValue != null) {
            wiredMixValue.setText(Settings.PAIR_NAMES[cfg.wiredStyle] + "  ›");
        }
        if (wirelessMixValue != null) {
            wirelessMixValue.setText(Settings.PAIR_NAMES[cfg.wirelessStyle] + "  ›");
        }
        for (int i = 0; i < colorChips.size(); i++) {
            boolean sel = (i == cfg.colorMode);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            bg.setColor(sel ? colorSelected : Color.TRANSPARENT);
            bg.setStroke(dp(1), sel ? colorAccent : colorSub);
            colorChips.get(i).setBackground(bg);
            colorChips.get(i).setTextColor(sel ? colorAccent : colorSub);
        }
    }

    private TextView makeActionButton(String label, String hex) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(12), dp(13), dp(12), dp(13));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(Color.parseColor(hex));
        btn.setBackground(bg);
        return btn;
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
