package dev.flexy.powermenu;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.widget.Toast;

public final class SettingsActivity extends Activity {
    private Settings cfg;
    private int colorBg;
    private int colorCard;
    private int colorText;
    private int colorSub;
    private int colorAccent;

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
        colorAccent = Color.parseColor("#EF4444");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(36));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Power Menu");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Ajoute un bouton Soft Reboot natif dans le menu Éteindre / Redémarrer de One UI");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        root.addView(subtitle);

        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow(
                "Activer Power Menu",
                "Injecte tes boutons personnalisés dans le menu Alimentation Samsung",
                cfg.enabled,
                checked -> {
                    cfg.enabled = checked;
                    cfg.save(this);
                }));
        root.addView(mainCard);

        LinearLayout optionsCard = makeCard();
        optionsCard.addView(makeSwitchRow(
                "Bouton Soft Reboot",
                "Redémarre l'interface Android (zygote) sans perdre le temp-root",
                cfg.showSoftReboot,
                checked -> {
                    cfg.showSoftReboot = checked;
                    cfg.save(this);
                }));
        optionsCard.addView(makeSwitchRow(
                "Confirmation en 2 clics",
                "Demande un 2e appui natif Samsung pour éviter les déclenchements accidentels",
                cfg.requireConfirm,
                checked -> {
                    cfg.requireConfirm = checked;
                    cfg.save(this);
                }));
        optionsCard.addView(makeSwitchRow(
                "Bouton One UI Home",
                "Ajoute aussi un bouton pour relancer uniquement l'écran d'accueil",
                cfg.showRestartLauncher,
                checked -> {
                    cfg.showRestartLauncher = checked;
                    cfg.save(this);
                }));
        root.addView(optionsCard);

        // Quick test / root grant button
        LinearLayout actionCard = makeCard();
        TextView testBtn = new TextView(this);
        testBtn.setText("↻  Lancer un Soft Reboot maintenant");
        testBtn.setTextSize(15);
        testBtn.setTypeface(Typeface.DEFAULT_BOLD);
        testBtn.setTextColor(Color.WHITE);
        testBtn.setGravity(Gravity.CENTER);
        testBtn.setPadding(dp(16), dp(13), dp(16), dp(13));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(dp(16));
        btnBg.setColor(colorAccent);
        testBtn.setBackground(btnBg);
        testBtn.setOnClickListener(v -> confirmAndSoftReboot());
        actionCard.addView(testBtn);

        TextView tip = new TextView(this);
        tip.setText("Important : accorde l'accès root (su) à Fluid Lock dans KernelSU Next pour que le bouton Soft Reboot du menu Alimentation fonctionne immédiatement. Un premier Soft Reboot est nécessaire pour activer le hook dans SystemUI.");
        tip.setTextSize(12);
        tip.setTextColor(colorSub);
        tip.setPadding(dp(2), dp(12), dp(2), 0);
        actionCard.addView(tip);
        root.addView(actionCard);

        setContentView(scroll);
    }

    private void confirmAndSoftReboot() {
        new AlertDialog.Builder(this)
                .setTitle("Soft Reboot")
                .setMessage("Redémarrer l'interface Android maintenant ? (Garde ton temp-root actif.)")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Soft Reboot", (d, w) -> new Thread(() -> {
                    try {
                        Process p = Runtime.getRuntime().exec(new String[]{
                                "su", "-c", "setprop ctl.restart zygote || killall zygote"
                        });
                        int code = p.waitFor();
                        if (code != 0) {
                            runOnUiThread(() -> Toast.makeText(this,
                                    "Accorde le root à Fluid Lock dans KernelSU Next", Toast.LENGTH_LONG).show());
                        }
                    } catch (Throwable t) {
                        runOnUiThread(() -> Toast.makeText(this,
                                "Root requis pour Soft Reboot", Toast.LENGTH_LONG).show());
                    }
                }).start())
                .show();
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
