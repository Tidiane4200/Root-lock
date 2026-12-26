package dev.flexy.todayflow;

import android.app.Activity;
import android.content.Intent;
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

public final class SettingsActivity extends Activity {
    private Settings cfg;
    private int colorBg;
    private int colorCard;
    private int colorText;
    private int colorSub;
    private int colorStroke;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        colorBg = dark ? Color.parseColor("#0B0D12") : Color.parseColor("#F3F5FA");
        colorCard = dark ? Color.parseColor("#161A24") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F6F8FC") : Color.parseColor("#111520");
        colorSub = dark ? Color.parseColor("#9AA4B8") : Color.parseColor("#5B657A");
        colorStroke = dark ? Color.parseColor("#252C3D") : Color.parseColor("#E3E8F2");

        cfg = Settings.fromPrefs(getSharedPreferences(Settings.FILE, MODE_PRIVATE));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(36));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("TodayFlow");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Vue Aujourd'hui défilable façon iPhone à la place de Google Discover");
        sub.setTextSize(13);
        sub.setTextColor(colorSub);
        sub.setPadding(0, dp(3), 0, dp(16));
        root.addView(sub);

        // Open Today View CTA
        TextView openBtn = new TextView(this);
        openBtn.setText("🧩  Ouvrir & gérer mes widgets");
        openBtn.setTextSize(15);
        openBtn.setTypeface(Typeface.DEFAULT_BOLD);
        openBtn.setTextColor(Color.WHITE);
        openBtn.setGravity(Gravity.CENTER);
        openBtn.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(dp(18));
        btnBg.setColor(Color.parseColor("#2B7BFF"));
        openBtn.setBackground(btnBg);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(16);
        openBtn.setLayoutParams(blp);
        openBtn.setOnClickListener(v -> startActivity(new Intent(this, TodayActivity.class)));
        root.addView(openBtn);

        // Main card
        LinearLayout card = makeCard();
        card.addView(makeSwitchRow("Activer le geste sur la page 0",
                "Glisse vers la droite depuis la première page d'accueil",
                cfg.enabled, v -> { cfg.enabled = v; cfg.save(this); }));
        card.addView(makeSwitchRow("Afficher l'en-tête « Aujourd'hui »",
                "Date du jour + boutons rapides + et Modifier",
                cfg.showHeader, v -> { cfg.showHeader = v; cfg.save(this); }));
        card.addView(makeSwitchRow("Retour haptique",
                "Léger clic au déclenchement du swipe",
                cfg.haptic, v -> { cfg.haptic = v; cfg.save(this); }));
        root.addView(card);

        // Sliders card
        LinearLayout sliders = makeCard();
        sliders.addView(makeSliderRow("Sensibilité du swipe", cfg.swipeDp, 30, 100, " dp",
                val -> { cfg.swipeDp = val; cfg.save(this); }));
        sliders.addView(makeSliderRow("Intensité du flou d'arrière-plan", cfg.blurRadius, 0, 120, " px",
                val -> { cfg.blurRadius = val; cfg.save(this); }));
        sliders.addView(makeSliderRow("Assombrissement du fond", cfg.dimAlpha, 10, 80, " %",
                val -> { cfg.dimAlpha = val; cfg.save(this); }));
        root.addView(sliders);

        // Tip card
        LinearLayout tip = makeCard();
        TextView tipTitle = new TextView(this);
        tipTitle.setText("💡 Conseil pour remplacer Google Discover");
        tipTitle.setTextSize(14);
        tipTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tipTitle.setTextColor(colorText);
        tip.addView(tipTitle);

        TextView tipBody = new TextView(this);
        tipBody.setText("Pince ton écran d'accueil → glisse tout à gauche → désactive « Page multimédia (Google Discover) ». Ainsi seul TodayFlow s'ouvre quand tu glisses vers la droite !");
        tipBody.setTextSize(12);
        tipBody.setTextColor(colorSub);
        tipBody.setPadding(0, dp(6), 0, 0);
        tip.addView(tipBody);
        root.addView(tip);

        setContentView(scroll);
    }

    private LinearLayout makeCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(colorCard);
        bg.setStroke(dp(1), colorStroke);
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private interface BoolCb { void onChange(boolean v); }
    private interface IntCb { void onChange(int v); }

    private View makeSwitchRow(String title, String desc, boolean initial, BoolCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(colorText);
        col.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(11);
        d.setTextColor(colorSub);
        col.addView(d);

        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((b, c) -> cb.onChange(c));

        row.addView(col);
        row.addView(sw);
        return row;
    }

    private View makeSliderRow(String label, int initial, int min, int max, String unit, IntCb cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(6), 0, dp(8));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(colorText);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(t);

        final TextView valTv = new TextView(this);
        valTv.setText(initial + unit);
        valTv.setTextSize(12);
        valTv.setTextColor(Color.parseColor("#4DA3FF"));
        valTv.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(valTv);
        box.addView(top);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(initial - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                valTv.setText(v + unit);
                if (fromUser) cb.onChange(v);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        box.addView(sb);
        return box;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
