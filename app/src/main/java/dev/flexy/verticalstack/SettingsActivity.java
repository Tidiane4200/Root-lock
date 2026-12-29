package dev.flexy.verticalstack;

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
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public final class SettingsActivity extends Activity {
    private Settings cfg;
    private final List<View> styleCards = new ArrayList<>();
    private final List<TextView> styleChecks = new ArrayList<>();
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
        colorBg = dark ? Color.parseColor("#0D0F14") : Color.parseColor("#F4F6FA");
        colorCard = dark ? Color.parseColor("#181B24") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F5F7FA") : Color.parseColor("#12151C");
        colorSub = dark ? Color.parseColor("#9AA3B5") : Color.parseColor("#5B6475");
        colorAccent = Color.parseColor("#2B7BFF");
        colorSelected = dark ? Color.parseColor("#1D2E4D") : Color.parseColor("#E6F0FF");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(36));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("VerticalStack");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Piles de widgets verticales façon iOS Smart Stack pour One UI Home (application en direct)");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        root.addView(subtitle);

        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow("Activer le défilement vertical", "Transforme toutes les piles de widgets en piles verticales", cfg.enabled, checked -> {
            cfg.enabled = checked;
            cfg.save(this);
        }));
        mainCard.addView(makeSwitchRow("Mode vertical (décoché = animations en mode horizontal)", "Active le défilement vertical ; décoché = garde le swipe horizontal avec les 8 animations", cfg.verticalMode, checked -> {
            cfg.verticalMode = checked;
            cfg.save(this);
        }));
        root.addView(mainCard);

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
            });
            stylesBox.addView(row);
        }
        root.addView(stylesBox);
        refreshStyleSelection();

        root.addView(makeSectionTitle("Réglages fins"));
        LinearLayout tuningCard = makeCard();

        final TextView intensityLabel = new TextView(this);
        intensityLabel.setText("Intensité de l'effet : " + cfg.intensity + "%");
        intensityLabel.setTextSize(14);
        intensityLabel.setTypeface(Typeface.DEFAULT_BOLD);
        intensityLabel.setTextColor(colorText);
        intensityLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(intensityLabel);

        SeekBar seek = new SeekBar(this);
        seek.setMax(150);
        seek.setProgress(cfg.intensity - 30);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = 30 + progress;
                intensityLabel.setText("Intensité de l'effet : " + val + "%");
                if (fromUser) {
                    cfg.intensity = val;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(14);
        seek.setLayoutParams(slp);
        tuningCard.addView(seek);

        tuningCard.addView(makeSwitchRow("Fondu au passage", "Adoucit la transparence pendant la transition", cfg.fade, checked -> {
            cfg.fade = checked;
            cfg.save(this);
        }));
        tuningCard.addView(makeSwitchRow("Indicateur vertical (style iOS)", "Place les points de la pile à la verticale sur le bord droit", cfg.verticalIndicator, checked -> {
            cfg.verticalIndicator = checked;
            cfg.save(this);
        }));
        tuningCard.addView(makeSwitchRow("Swipe horizontal = page d'accueil", "Permet de changer de page même en glissant depuis un widget", cfg.horizPage, checked -> {
            cfg.horizPage = checked;
            cfg.save(this);
        }));
        tuningCard.addView(makeSwitchRow("Inverser le sens haut / bas", "Inverse la direction du défilement vertical", cfg.invert, checked -> {
            cfg.invert = checked;
            cfg.save(this);
        }));
        root.addView(tuningCard);

        TextView tip = new TextView(this);
        tip.setText("Tous les réglages s'appliquent instantanément dans One UI Home.");
        tip.setTextSize(12);
        tip.setTextColor(colorSub);
        tip.setPadding(dp(4), dp(14), dp(4), 0);
        root.addView(tip);

        setContentView(scroll);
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
