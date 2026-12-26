package dev.flexy.soundfx;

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

    private final List<View> packCards = new ArrayList<>();
    private final List<TextView> packChecks = new ArrayList<>();

    private int colorBg;
    private int colorCard;
    private int colorText;
    private int colorSub;
    private int colorAccent;
    private int colorSelected;
    private int colorAuditionBg;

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
        colorAccent = Color.parseColor("#8B5CF6");
        colorSelected = dark ? Color.parseColor("#211A38") : Color.parseColor("#EDE9FE");
        colorAuditionBg = dark ? Color.parseColor("#1F2636") : Color.parseColor("#EEF2F8");

        FrameLayout rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(colorBg);
        rootFrame.setFitsSystemWindows(true);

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
        title.setText("SoundFX");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Effets sonores système synthétisés en temps réel à 44,1 kHz, sans aucun fichier audio");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Master switch card
        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow("Activer SoundFX",
                "Joue les sons personnalisés lors des événements système",
                cfg.enabled, checked -> {
                    cfg.enabled = checked;
                    cfg.save(this);
                }));
        root.addView(mainCard);

        // Live audition bar
        root.addView(makeSectionTitle("Écoute en direct"));
        LinearLayout auditionCard = makeCard();
        TextView auditionHint = new TextView(this);
        auditionHint.setText("Appuie sur un bouton pour écouter immédiatement le pack sélectionné");
        auditionHint.setTextSize(12);
        auditionHint.setTextColor(colorSub);
        auditionHint.setPadding(0, 0, 0, dp(10));
        auditionCard.addView(auditionHint);

        LinearLayout auditionRow1 = new LinearLayout(this);
        auditionRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1lp.bottomMargin = dp(8);
        auditionRow1.setLayoutParams(r1lp);

        auditionRow1.addView(makeAuditionButton("🔒 Verrou", SoundSynth.EVENT_LOCK, true));
        auditionRow1.addView(makeAuditionButton("🔓 Déverrou", SoundSynth.EVENT_UNLOCK, false));
        auditionCard.addView(auditionRow1);

        LinearLayout auditionRow2 = new LinearLayout(this);
        auditionRow2.setOrientation(LinearLayout.HORIZONTAL);
        auditionRow2.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        auditionRow2.addView(makeAuditionButton("⚡ Charge", SoundSynth.EVENT_CHARGE, true));
        auditionRow2.addView(makeAuditionButton("📸 Capture", SoundSynth.EVENT_SCREENSHOT, false));
        auditionCard.addView(auditionRow2);
        root.addView(auditionCard);

        // Pack selector cards
        root.addView(makeSectionTitle("Pack sonore"));
        LinearLayout packsBox = makeCard();
        packsBox.setPadding(dp(10), dp(10), dp(10), dp(10));
        for (int i = 0; i < Settings.PACK_NAMES.length; i++) {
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
            nameTv.setText(Settings.PACK_NAMES[i]);
            nameTv.setTextSize(15);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            nameTv.setTextColor(colorText);
            col.addView(nameTv);

            TextView descTv = new TextView(this);
            descTv.setText(Settings.PACK_DESCS[i]);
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

            packCards.add(row);
            packChecks.add(check);

            row.setOnClickListener(v -> {
                cfg.pack = idx;
                cfg.save(this);
                refreshPackSelection();
                SoundSynth.play(this, cfg.pack, SoundSynth.EVENT_UNLOCK, cfg.volume, false);
            });
            packsBox.addView(row);
        }
        root.addView(packsBox);
        refreshPackSelection();

        // Volume & Behavior
        root.addView(makeSectionTitle("Volume et comportement"));
        LinearLayout audioCard = makeCard();

        final TextView volLabel = new TextView(this);
        volLabel.setText("Volume des effets : " + cfg.volume + " %");
        volLabel.setTextSize(14);
        volLabel.setTypeface(Typeface.DEFAULT_BOLD);
        volLabel.setTextColor(colorText);
        volLabel.setPadding(0, 0, 0, dp(6));
        audioCard.addView(volLabel);

        SeekBar sb = new SeekBar(this);
        sb.setMax(90); // 10..100
        sb.setProgress(cfg.volume - 10);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = 10 + progress;
                volLabel.setText("Volume des effets : " + v + " %");
                if (fromUser) {
                    cfg.volume = v;
                    cfg.save(SettingsActivity.this);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                SoundSynth.play(SettingsActivity.this, cfg.pack, SoundSynth.EVENT_LOCK, cfg.volume, false);
            }
        });
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sblp.bottomMargin = dp(12);
        sb.setLayoutParams(sblp);
        audioCard.addView(sb);

        audioCard.addView(makeSwitchRow("Respecter le mode silencieux",
                "Coupe les effets sonores quand le téléphone est en mode vibreur ou silencieux",
                cfg.respectSilent, checked -> {
                    cfg.respectSilent = checked;
                    cfg.save(this);
                }));
        root.addView(audioCard);

        // Triggers card
        root.addView(makeSectionTitle("Déclencheurs"));
        LinearLayout triggersCard = makeCard();
        triggersCard.addView(makeSwitchRow("Verrouillage de l'écran",
                "Joue le son de verrouillage lorsque l'écran s'éteint",
                cfg.onLock, checked -> {
                    cfg.onLock = checked;
                    cfg.save(this);
                }));
        triggersCard.addView(makeDivider());
        triggersCard.addView(makeSwitchRow("Déverrouillage",
                "Joue le son de déverrouillage dès l'accès à l'écran d'accueil",
                cfg.onUnlock, checked -> {
                    cfg.onUnlock = checked;
                    cfg.save(this);
                }));
        triggersCard.addView(makeDivider());
        triggersCard.addView(makeSwitchRow("Mise en charge",
                "Joue le carillon de charge lors du branchement du câble ou chargeur",
                cfg.onCharge, checked -> {
                    cfg.onCharge = checked;
                    cfg.save(this);
                }));
        triggersCard.addView(makeDivider());
        triggersCard.addView(makeSwitchRow("Capture d'écran",
                "Joue le son d'obturateur lors d'une nouvelle capture d'écran",
                cfg.onScreenshot, checked -> {
                    cfg.onScreenshot = checked;
                    cfg.save(this);
                }));
        root.addView(triggersCard);

        TextView tip = new TextView(this);
        tip.setText("Astuce : désactive les sons système natifs dans Paramètres > Sons et vibration pour éviter les doublons.");
        tip.setTextSize(12);
        tip.setTextColor(colorSub);
        tip.setPadding(dp(4), dp(4), dp(4), 0);
        root.addView(tip);

        setContentView(rootFrame);
    }

    private TextView makeAuditionButton(String label, final int event, boolean leftInRow) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(colorText);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(12), dp(12), dp(12), dp(12));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(colorAuditionBg);
        bg.setStroke(dp(1), Color.parseColor("#338B5CF6"));
        btn.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (leftInRow) lp.rightMargin = dp(4);
        else lp.leftMargin = dp(4);
        btn.setLayoutParams(lp);

        btn.setOnClickListener(v ->
                SoundSynth.play(SettingsActivity.this, cfg.pack, event, cfg.volume, false));
        return btn;
    }

    private void refreshPackSelection() {
        for (int i = 0; i < packCards.size(); i++) {
            boolean sel = (i == cfg.pack);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(sel ? colorSelected : Color.TRANSPARENT);
            if (sel) bg.setStroke(dp(1), colorAccent);
            packCards.get(i).setBackground(bg);
            packChecks.get(i).setText(sel ? "●" : "○");
            packChecks.get(i).setTextColor(sel ? colorAccent : colorSub);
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

    private View makeDivider() {
        View v = new View(this);
        v.setBackgroundColor(Color.parseColor("#1A8899AA"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        v.setLayoutParams(lp);
        return v;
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
