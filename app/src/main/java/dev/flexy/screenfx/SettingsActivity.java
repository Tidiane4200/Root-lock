package dev.flexy.screenfx;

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
    private FrameLayout rootFrame;
    private ScreenFxView activePreview;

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
        colorBg = dark ? Color.parseColor("#0D0B14") : Color.parseColor("#F5F3FA");
        colorCard = dark ? Color.parseColor("#181524") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F5F7FA") : Color.parseColor("#12151C");
        colorSub = dark ? Color.parseColor("#9AA3B5") : Color.parseColor("#5B6475");
        colorAccent = Color.parseColor("#6366F1");
        colorSelected = dark ? Color.parseColor("#1E1D3D") : Color.parseColor("#E8E9FF");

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
        title.setText("ScreenFX");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Animations 120 Hz à l'allumage et à l'extinction de l'écran");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // 1-tap live preview button
        TextView btnPreview = makeActionButton("✨ Tester l'animation", "#6366F1");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(14);
        btnPreview.setLayoutParams(blp);
        btnPreview.setOnClickListener(v -> launchLivePreview());
        root.addView(btnPreview);

        // Master switch
        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow("Activer ScreenFX",
                "Joue l'effet d'animation choisi à l'allumage et à l'extinction de l'écran",
                cfg.enabled, checked -> {
                    cfg.enabled = checked;
                    cfg.save(this);
                }));
        root.addView(mainCard);

        // Styles section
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

        // Tuning section
        root.addView(makeSectionTitle("Réglages"));
        LinearLayout tuningCard = makeCard();

        final TextView durLabel = new TextView(this);
        durLabel.setText("Durée de l'animation : " + cfg.durationMs + " ms");
        durLabel.setTextSize(14);
        durLabel.setTypeface(Typeface.DEFAULT_BOLD);
        durLabel.setTextColor(colorText);
        durLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(durLabel);

        SeekBar sb = new SeekBar(this);
        sb.setMax(32); // 260..900 step 20
        sb.setProgress((cfg.durationMs - 260) / 20);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int ms = 260 + progress * 20;
                durLabel.setText("Durée de l'animation : " + ms + " ms");
                if (fromUser) {
                    cfg.durationMs = ms;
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

        tuningCard.addView(makeSwitchRow("Animation à l'allumage",
                "Joue une révélation fluide dès que l'écran s'allume (Screen On)",
                cfg.onWake, checked -> {
                    cfg.onWake = checked;
                    cfg.save(this);
                }));
        root.addView(tuningCard);

        setContentView(rootFrame);
    }

    private void launchLivePreview() {
        removeActivePreview();
        final ScreenFxView[] holder = new ScreenFxView[1];
        ScreenFxView preview = new ScreenFxView(this, cfg.style, cfg.durationMs, true, () -> {
            if (holder[0] != null) {
                rootFrame.removeView(holder[0]);
                if (activePreview == holder[0]) activePreview = null;
            }
        });
        holder[0] = preview;
        activePreview = preview;
        rootFrame.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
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
