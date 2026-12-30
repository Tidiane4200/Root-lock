package dev.flexy.fluidlock;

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
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public final class BetaHubActivity extends Activity {
    private int colorBg;
    private int colorCard;
    private int colorText;
    private int colorSub;
    private int colorStroke;
    private boolean dark;

    private Switch swVerticalStack;
    private Switch swClockFlight;
    private Switch swSnapFlow;
    private Switch swHapticFlow;
    private Switch swTaskFlow;
    private Switch swChargeFlow;
    private Switch swAppLaunchFx;
    private Switch swSoundFx;
    private Switch swScreenFx;
    private Switch swBackFlow;

    private TextView subVerticalStack;
    private TextView subClockFlight;
    private TextView subSnapFlow;
    private TextView subHapticFlow;
    private TextView subTaskFlow;
    private TextView subChargeFlow;
    private TextView subAppLaunchFx;
    private TextView subSoundFx;
    private TextView subScreenFx;
    private TextView subBackFlow;

    private boolean bindingSwitches = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getActionBar() != null) getActionBar().hide();

        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        colorBg = dark ? Color.parseColor("#0B0D12") : Color.parseColor("#F3F5FA");
        colorCard = dark ? Color.parseColor("#161A24") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F6F8FC") : Color.parseColor("#111520");
        colorSub = dark ? Color.parseColor("#9AA4B8") : Color.parseColor("#5B657A");
        colorStroke = dark ? Color.parseColor("#252C3D") : Color.parseColor("#E3E8F2");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(44));
        scroll.addView(root);

        // Top Bar
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(16);
        topRow.setLayoutParams(tlp);

        TextView backBtn = new TextView(this);
        backBtn.setText("‹");
        backBtn.setTextSize(28);
        backBtn.setTypeface(Typeface.DEFAULT_BOLD);
        backBtn.setTextColor(colorText);
        backBtn.setPadding(dp(4), 0, dp(14), 0);
        backBtn.setOnClickListener(v -> finish());
        topRow.addView(backBtn);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("🧪 Labo Bêta");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        titleCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText("11 modules expérimentaux en cours de mise au point sur One UI 9");
        sub.setTextSize(12);
        sub.setTextColor(colorSub);
        titleCol.addView(sub);
        topRow.addView(titleCol);
        root.addView(topRow);

        // Disable all beta pill
        TextView offBeta = new TextView(this);
        offBeta.setText("✕  Tout désactiver dans Bêta");
        offBeta.setTextSize(13);
        offBeta.setTypeface(Typeface.DEFAULT_BOLD);
        offBeta.setTextColor(Color.parseColor("#F87171"));
        offBeta.setGravity(Gravity.CENTER);
        offBeta.setPadding(dp(14), dp(11), dp(14), dp(11));
        GradientDrawable obBg = new GradientDrawable();
        obBg.setCornerRadius(dp(16));
        obBg.setColor(dark ? Color.parseColor("#2B1920") : Color.parseColor("#FEE2E2"));
        offBeta.setBackground(obBg);
        LinearLayout.LayoutParams oblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oblp.bottomMargin = dp(16);
        offBeta.setLayoutParams(oblp);
        offBeta.setOnClickListener(v -> disableAllBeta());
        root.addView(offBeta);

        // 1. VerticalStack
        swVerticalStack = new Switch(this);
        swVerticalStack.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.verticalstack.Settings s = dev.flexy.verticalstack.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.verticalstack.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View vsCard = makeModuleCard("⇅", "#06B6D4", "VerticalStack",
                "Piles de widgets (Vertical ou Horizontal) + 8 animations",
                swVerticalStack, v -> startActivity(new Intent(this, dev.flexy.verticalstack.SettingsActivity.class)));
        subVerticalStack = (TextView) vsCard.getTag();
        root.addView(vsCard);

        // 2. ClockFlight
        swClockFlight = new Switch(this);
        swClockFlight.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.clockflight.Settings s = dev.flexy.clockflight.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.clockflight.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View clockCard = makeModuleCard("🕒", "#F59E0B", "ClockFlight",
                "Vol organique 120 Hz de l'horloge One UI vers le widget FluidClock",
                swClockFlight, v -> startActivity(new Intent(this, dev.flexy.clockflight.SettingsActivity.class)));
        subClockFlight = (TextView) clockCard.getTag();
        root.addView(clockCard);

        // 2. SnapFlow
        swSnapFlow = new Switch(this);
        swSnapFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.snapflow.Settings s = dev.flexy.snapflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.snapflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View snapCard = makeModuleCard("📸", "#14B8A6", "SnapFlow",
                "5 animations de capture sobres (iOS, Leica, One UI, Nothing)",
                swSnapFlow, v -> startActivity(new Intent(this, dev.flexy.snapflow.SettingsActivity.class)));
        subSnapFlow = (TextView) snapCard.getTag();
        root.addView(snapCard);

        // 3. HapticFlow
        swHapticFlow = new Switch(this);
        swHapticFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.hapticflow.Settings s = dev.flexy.hapticflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.hapticflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View hapticCard = makeModuleCard("📳", "#0EA5E9", "HapticFlow",
                "Vibrations Taptic calibrées (pages, volume, déverrouillage, charge)",
                swHapticFlow, v -> startActivity(new Intent(this, dev.flexy.hapticflow.SettingsActivity.class)));
        subHapticFlow = (TextView) hapticCard.getTag();
        root.addView(hapticCard);

        // 4. Font Studio
        root.addView(makeModuleCard("Aa", "#F97316", "Font Studio",
                "Police système (export ZIP KernelSU / montage global / Polices Samsung)",
                null, v -> startActivity(new Intent(this, dev.flexy.fontstudio.MainActivity.class))));

        // 5. TaskFlow
        swTaskFlow = new Switch(this);
        swTaskFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.taskflow.Settings s = dev.flexy.taskflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.taskflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View taskCard = makeModuleCard("❐", "#10B981", "TaskFlow",
                "10 animations 3D pour le Task Changer (zéro interférence quand OFF)",
                swTaskFlow, v -> startActivity(new Intent(this, dev.flexy.taskflow.SettingsActivity.class)));
        subTaskFlow = (TextView) taskCard.getTag();
        root.addView(taskCard);

        // 6. ChargeFlow
        swChargeFlow = new Switch(this);
        swChargeFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.chargeflow.Settings s = dev.flexy.chargeflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.chargeflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View chargeCard = makeModuleCard("🔋", "#EAB308", "ChargeFlow",
                "Animations de charge sobres inspirées iOS MagSafe, Nothing, HyperOS & One UI",
                swChargeFlow, v -> startActivity(new Intent(this, dev.flexy.chargeflow.SettingsActivity.class)));
        subChargeFlow = (TextView) chargeCard.getTag();
        root.addView(chargeCard);

        // 7. AppLaunchFX
        swAppLaunchFx = new Switch(this);
        swAppLaunchFx.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.applaunchfx.Settings s = dev.flexy.applaunchfx.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.applaunchfx.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View launchCard = makeModuleCard("🚀", "#7C3AED", "AppLaunchFX",
                "Effets visuels 120 Hz à l'ouverture des applis depuis l'icône",
                swAppLaunchFx, v -> startActivity(new Intent(this, dev.flexy.applaunchfx.SettingsActivity.class)));
        subAppLaunchFx = (TextView) launchCard.getTag();
        root.addView(launchCard);

        // 8. SoundFX
        swSoundFx = new Switch(this);
        swSoundFx.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.soundfx.Settings s = dev.flexy.soundfx.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.soundfx.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View soundCard = makeModuleCard("🎵", "#F43F5E", "SoundFX",
                "5 packs de sons système synthétisés (iOS, Nothing, Pixel, Sci-Fi, Zen)",
                swSoundFx, v -> startActivity(new Intent(this, dev.flexy.soundfx.SettingsActivity.class)));
        subSoundFx = (TextView) soundCard.getTag();
        root.addView(soundCard);

        // 9. ScreenFX
        swScreenFx = new Switch(this);
        swScreenFx.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.screenfx.Settings s = dev.flexy.screenfx.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.screenfx.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View screenCard = makeModuleCard("✨", "#A855F7", "ScreenFX",
                "Effets d'allumage / extinction d'écran (expérimental One UI 9)",
                swScreenFx, v -> startActivity(new Intent(this, dev.flexy.screenfx.SettingsActivity.class)));
        subScreenFx = (TextView) screenCard.getTag();
        root.addView(screenCard);

        // 10. BackFlow
        swBackFlow = new Switch(this);
        swBackFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.backflow.Settings s = dev.flexy.backflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.backflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View backCard = makeModuleCard("‹", "#EC4899", "BackFlow",
                "Flèche de geste Retour élastique (expérimental One UI 9)",
                swBackFlow, v -> startActivity(new Intent(this, dev.flexy.backflow.SettingsActivity.class)));
        subBackFlow = (TextView) backCard.getTag();
        root.addView(backCard);

        setContentView(scroll);
        refreshLiveStatuses();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLiveStatuses();
    }

    private void disableAllBeta() {
        dev.flexy.verticalstack.Settings vs = dev.flexy.verticalstack.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.verticalstack.Settings.FILE, MODE_PRIVATE));
        vs.enabled = false;
        vs.save(this);

        dev.flexy.clockflight.Settings clk = dev.flexy.clockflight.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.clockflight.Settings.FILE, MODE_PRIVATE));
        clk.enabled = false;
        clk.save(this);

        dev.flexy.snapflow.Settings sn = dev.flexy.snapflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.snapflow.Settings.FILE, MODE_PRIVATE));
        sn.enabled = false;
        sn.save(this);

        dev.flexy.hapticflow.Settings hf = dev.flexy.hapticflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.hapticflow.Settings.FILE, MODE_PRIVATE));
        hf.enabled = false;
        hf.save(this);

        dev.flexy.taskflow.Settings tf = dev.flexy.taskflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.taskflow.Settings.FILE, MODE_PRIVATE));
        tf.enabled = false;
        tf.save(this);

        dev.flexy.chargeflow.Settings cf = dev.flexy.chargeflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.chargeflow.Settings.FILE, MODE_PRIVATE));
        cf.enabled = false;
        cf.save(this);

        dev.flexy.applaunchfx.Settings al = dev.flexy.applaunchfx.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.applaunchfx.Settings.FILE, MODE_PRIVATE));
        al.enabled = false;
        al.save(this);

        dev.flexy.soundfx.Settings sf = dev.flexy.soundfx.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.soundfx.Settings.FILE, MODE_PRIVATE));
        sf.enabled = false;
        sf.save(this);

        dev.flexy.screenfx.Settings sx = dev.flexy.screenfx.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.screenfx.Settings.FILE, MODE_PRIVATE));
        sx.enabled = false;
        sx.save(this);

        dev.flexy.backflow.Settings bf = dev.flexy.backflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.backflow.Settings.FILE, MODE_PRIVATE));
        bf.enabled = false;
        bf.save(this);

        refreshLiveStatuses();
        Toast.makeText(this, "Tous les modules Bêta ont été désactivés", Toast.LENGTH_SHORT).show();
    }

    private void refreshLiveStatuses() {
        bindingSwitches = true;
        try {
            dev.flexy.verticalstack.Settings vs = dev.flexy.verticalstack.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.verticalstack.Settings.FILE, MODE_PRIVATE));
            if (swVerticalStack != null) swVerticalStack.setChecked(vs.enabled);
            if (subVerticalStack != null) {
                subVerticalStack.setText(vs.enabled
                        ? "Actif • " + (vs.verticalMode ? "Vertical" : "Horizontal") + " • " + dev.flexy.verticalstack.Settings.STYLE_NAMES[vs.style]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.clockflight.Settings clk = dev.flexy.clockflight.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.clockflight.Settings.FILE, MODE_PRIVATE));
            if (swClockFlight != null) swClockFlight.setChecked(clk.enabled);
            if (subClockFlight != null) {
                subClockFlight.setText(clk.enabled
                        ? "Actif • " + dev.flexy.clockflight.Settings.STYLE_NAMES[clk.style]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.snapflow.Settings sn = dev.flexy.snapflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.snapflow.Settings.FILE, MODE_PRIVATE));
            if (swSnapFlow != null) swSnapFlow.setChecked(sn.enabled);
            if (subSnapFlow != null) {
                subSnapFlow.setText(sn.enabled
                        ? "Actif • " + dev.flexy.snapflow.Settings.STYLE_NAMES[sn.style]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.hapticflow.Settings hf = dev.flexy.hapticflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.hapticflow.Settings.FILE, MODE_PRIVATE));
            if (swHapticFlow != null) swHapticFlow.setChecked(hf.enabled);
            if (subHapticFlow != null) {
                subHapticFlow.setText(hf.enabled
                        ? "Actif • " + dev.flexy.hapticflow.Settings.STRENGTH_NAMES[hf.strength]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.taskflow.Settings tf = dev.flexy.taskflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.taskflow.Settings.FILE, MODE_PRIVATE));
            if (swTaskFlow != null) swTaskFlow.setChecked(tf.enabled);
            if (subTaskFlow != null) {
                subTaskFlow.setText(tf.enabled
                        ? "Actif • " + dev.flexy.taskflow.Settings.STYLE_NAMES[tf.style]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.chargeflow.Settings cf = dev.flexy.chargeflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.chargeflow.Settings.FILE, MODE_PRIVATE));
            if (swChargeFlow != null) swChargeFlow.setChecked(cf.enabled);
            if (subChargeFlow != null) {
                subChargeFlow.setText(cf.enabled
                        ? "Actif • ⚡ " + dev.flexy.chargeflow.Settings.PAIR_NAMES[cf.wiredStyle]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.applaunchfx.Settings al = dev.flexy.applaunchfx.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.applaunchfx.Settings.FILE, MODE_PRIVATE));
            if (swAppLaunchFx != null) swAppLaunchFx.setChecked(al.enabled);
            if (subAppLaunchFx != null) {
                subAppLaunchFx.setText(al.enabled
                        ? "Actif • " + dev.flexy.applaunchfx.Settings.STYLE_NAMES[al.style]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.soundfx.Settings sf = dev.flexy.soundfx.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.soundfx.Settings.FILE, MODE_PRIVATE));
            if (swSoundFx != null) swSoundFx.setChecked(sf.enabled);
            if (subSoundFx != null) {
                subSoundFx.setText(sf.enabled
                        ? "Actif • " + dev.flexy.soundfx.Settings.PACK_NAMES[sf.pack]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.screenfx.Settings sx = dev.flexy.screenfx.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.screenfx.Settings.FILE, MODE_PRIVATE));
            if (swScreenFx != null) swScreenFx.setChecked(sx.enabled);
            if (subScreenFx != null) {
                subScreenFx.setText(sx.enabled
                        ? "Actif • " + dev.flexy.screenfx.Settings.STYLE_NAMES[sx.style]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.backflow.Settings bf = dev.flexy.backflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.backflow.Settings.FILE, MODE_PRIVATE));
            if (swBackFlow != null) swBackFlow.setChecked(bf.enabled);
            if (subBackFlow != null) {
                subBackFlow.setText(bf.enabled
                        ? "Actif • " + dev.flexy.backflow.Settings.STYLE_NAMES[bf.style]
                        : "Désactivé • Touche pour configurer");
            }
        } finally {
            bindingSwitches = false;
        }
    }

    private View makeModuleCard(String glyph, String accentHex, String name, String desc, Switch quickSwitch, View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(colorCard);
        bg.setStroke(dp(1), colorStroke);
        card.setBackground(bg);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(12);
        card.setLayoutParams(clp);

        TextView icon = new TextView(this);
        icon.setText(glyph);
        icon.setTextSize(20);
        icon.setTypeface(Typeface.DEFAULT_BOLD);
        icon.setTextColor(Color.WHITE);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setCornerRadius(dp(16));
        iconBg.setColor(Color.parseColor(accentHex));
        icon.setBackground(iconBg);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(46), dp(46));
        ilp.rightMargin = dp(14);
        icon.setLayoutParams(ilp);
        card.addView(icon);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleTv = new TextView(this);
        titleTv.setText(name);
        titleTv.setTextSize(16);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setTextColor(colorText);
        col.addView(titleTv);

        TextView descTv = new TextView(this);
        descTv.setText(desc);
        descTv.setTextSize(12);
        descTv.setTextColor(colorSub);
        descTv.setPadding(0, dp(3), dp(8), 0);
        col.addView(descTv);

        card.addView(col);
        card.setTag(descTv);
        if (quickSwitch != null) {
            card.addView(quickSwitch);
        } else {
            TextView chevron = new TextView(this);
            chevron.setText("›");
            chevron.setTextSize(24);
            chevron.setTextColor(colorSub);
            chevron.setPadding(dp(8), 0, dp(4), 0);
            card.addView(chevron);
        }
        card.setOnClickListener(onClick);
        return card;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
