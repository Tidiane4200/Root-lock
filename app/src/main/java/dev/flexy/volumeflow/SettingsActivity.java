package dev.flexy.volumeflow;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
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
    private VolumeOverlayView activePreview;

    private final List<View> styleCards = new ArrayList<>();
    private final List<TextView> styleChecks = new ArrayList<>();
    private final List<TextView> sideChips = new ArrayList<>();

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
        colorBg = dark ? Color.parseColor("#0B0E14") : Color.parseColor("#F3F6FA");
        colorCard = dark ? Color.parseColor("#161B26") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F5F7FA") : Color.parseColor("#12151C");
        colorSub = dark ? Color.parseColor("#9AA3B5") : Color.parseColor("#5B6475");
        colorAccent = Color.parseColor("#0EA5E9");
        colorSelected = dark ? Color.parseColor("#112C3D") : Color.parseColor("#E0F2FE");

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
        title.setText("VolumeFlow");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Panneau de volume 120 Hz sur mesure avec physique à ressort et glisser tactile");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // 1-tap live preview button
        TextView btnPreview = makeActionButton("🔊 Tester le panneau", "#0EA5E9");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(14);
        btnPreview.setLayoutParams(blp);
        btnPreview.setOnClickListener(v -> launchLivePreview());
        root.addView(btnPreview);

        // Master switch
        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow("Activer VolumeFlow",
                "Affiche le panneau personnalisé 120 Hz dès que le volume change",
                cfg.enabled, checked -> {
                    cfg.enabled = checked;
                    cfg.save(this);
                }));
        root.addView(mainCard);

        // Styles section
        root.addView(makeSectionTitle("Style du panneau de volume"));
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

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameTv = new TextView(this);
            nameTv.setText(Settings.STYLE_NAMES[i]);
            nameTv.setTextSize(15);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            nameTv.setTextColor(colorText);
            col.addView(nameTv);

            TextView descTv = new TextView(this);
            descTv.setText(Settings.STYLE_DESCS[i]);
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

        // Position & Settings
        root.addView(makeSectionTitle("Position et réglages"));
        LinearLayout tuningCard = makeCard();

        TextView sideTitle = new TextView(this);
        sideTitle.setText("Côté d'affichage");
        sideTitle.setTextSize(14);
        sideTitle.setTypeface(Typeface.DEFAULT_BOLD);
        sideTitle.setTextColor(colorText);
        sideTitle.setPadding(0, 0, 0, dp(8));
        tuningCard.addView(sideTitle);

        LinearLayout sideRow = new LinearLayout(this);
        sideRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.bottomMargin = dp(16);
        sideRow.setLayoutParams(srlp);

        for (int i = 0; i < Settings.SIDE_NAMES.length; i++) {
            final int sideIdx = i;
            TextView chip = new TextView(this);
            chip.setText(Settings.SIDE_NAMES[i]);
            chip.setTextSize(14);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(12), dp(11), dp(12), dp(11));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i == 0) clp.rightMargin = dp(6);
            else clp.leftMargin = dp(6);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                cfg.side = sideIdx;
                cfg.save(this);
                refreshSideSelection();
            });
            sideChips.add(chip);
            sideRow.addView(chip);
        }
        tuningCard.addView(sideRow);
        refreshSideSelection();

        // Timeout slider
        final TextView timeoutLabel = new TextView(this);
        timeoutLabel.setText("Durée d'affichage : " + cfg.timeoutMs + " ms");
        timeoutLabel.setTextSize(14);
        timeoutLabel.setTypeface(Typeface.DEFAULT_BOLD);
        timeoutLabel.setTextColor(colorText);
        timeoutLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(timeoutLabel);

        SeekBar sb = new SeekBar(this);
        sb.setMax(30); // 1500..4500 step 100
        sb.setProgress((cfg.timeoutMs - 1500) / 100);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int ms = 1500 + progress * 100;
                timeoutLabel.setText("Durée d'affichage : " + ms + " ms");
                if (fromUser) {
                    cfg.timeoutMs = ms;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sblp.bottomMargin = dp(12);
        sb.setLayoutParams(sblp);
        tuningCard.addView(sb);

        tuningCard.addView(makeSwitchRow("Afficher le pourcentage",
                "Affiche le niveau exact en % directement sur le panneau",
                cfg.showPercent, checked -> {
                    cfg.showPercent = checked;
                    cfg.save(this);
                }));
        root.addView(tuningCard);

        TextView tip = new TextView(this);
        tip.setText("Astuce : pendant l'aperçu ou en utilisation réelle, fais glisser ton doigt sur la pilule pour ajuster le volume en douceur.");
        tip.setTextSize(12);
        tip.setTextColor(colorSub);
        tip.setPadding(dp(4), dp(6), dp(4), 0);
        root.addView(tip);

        setContentView(rootFrame);
    }

    private void launchLivePreview() {
        removeActivePreview();
        int cur = 10;
        int max = 15;
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            }
        } catch (Throwable ignored) {
        }

        final VolumeOverlayView[] holder = new VolumeOverlayView[1];
        VolumeOverlayView preview = new VolumeOverlayView(this, cfg, AudioManager.STREAM_MUSIC, cur, max, true, () -> {
            if (holder[0] != null) {
                rootFrame.removeView(holder[0]);
                if (activePreview == holder[0]) activePreview = null;
            }
        });
        holder[0] = preview;

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                preview.getPreferredWidthPx(), preview.getPreferredHeightPx());
        if (preview.isHorizontal()) {
            flp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            flp.topMargin = dp(24);
        } else {
            flp.gravity = (cfg.side == Settings.SIDE_LEFT ? Gravity.START : Gravity.END)
                    | Gravity.CENTER_VERTICAL;
            flp.leftMargin = dp(10);
            flp.rightMargin = dp(10);
        }
        activePreview = preview;
        rootFrame.addView(preview, flp);
        preview.start();
    }

    private void removeActivePreview() {
        if (activePreview != null) {
            rootFrame.removeView(activePreview);
            activePreview = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        removeActivePreview();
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

    private void refreshSideSelection() {
        for (int i = 0; i < sideChips.size(); i++) {
            boolean sel = (i == cfg.side);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(sel ? colorSelected : Color.TRANSPARENT);
            bg.setStroke(dp(1), sel ? colorAccent : Color.parseColor("#338899AA"));
            sideChips.get(i).setBackground(bg);
            sideChips.get(i).setTextColor(sel ? colorAccent : colorSub);
        }
    }

    private TextView makeActionButton(String text, String hexColor) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextSize(15);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(Color.WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(Color.parseColor(hexColor));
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
