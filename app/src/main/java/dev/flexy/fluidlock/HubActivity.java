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

public final class HubActivity extends Activity {
    private int colorBg;
    private int colorCard;
    private int colorText;
    private int colorSub;
    private int colorStroke;

    private Switch swPageFlow;
    private Switch swVerticalStack;
    private Switch swTaskFlow;
    private Switch swPowerMenu;
    private Switch swChargeFlow;
    private TextView subPageFlow;
    private TextView subVerticalStack;
    private TextView subTaskFlow;
    private TextView subPowerMenu;
    private TextView subChargeFlow;
    private boolean bindingSwitches = false;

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

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(26), dp(18), dp(36));
        scroll.addView(root);

        // Hero Header (Good Lock style)
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("Fluid Lock");
        title.setTextSize(32);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Ta suite de personnalisation One UI tout-en-un");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(3), 0, 0);
        titleCol.addView(subtitle);

        TextView pill = new TextView(this);
        pill.setText("Suite v2.2");
        pill.setTextSize(11);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setTextColor(Color.parseColor("#4DA3FF"));
        pill.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(20));
        pillBg.setColor(dark ? Color.parseColor("#182942") : Color.parseColor("#E4F0FF"));
        pill.setBackground(pillBg);

        headerRow.addView(titleCol);
        headerRow.addView(pill);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(20);
        headerRow.setLayoutParams(hlp);
        root.addView(headerRow);

        // Section 1: Make Up (Animations)
        root.addView(makeSectionHeader("Make Up  •  Animations & Gestes"));

        // Card 1: Fluid Motion
        root.addView(makeModuleCard(
                "⚡",
                "#2B7BFF",
                "Fluid Motion 2.1",
                "Déverrouillage, retour appli & volet rapide (18 presets)",
                null,
                v -> startActivity(new Intent(this, dev.flexy.fluidmotion.SettingsActivity.class))
        ));

        // Card 2: PageFlow
        swPageFlow = new Switch(this);
        swPageFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.pageflow.Settings s = dev.flexy.pageflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.pageflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View pageFlowCard = makeModuleCard(
                "▤",
                "#8B5CF6",
                "PageFlow",
                "10 transitions 3D au changement de page",
                swPageFlow,
                v -> startActivity(new Intent(this, dev.flexy.pageflow.SettingsActivity.class))
        );
        subPageFlow = (TextView) pageFlowCard.getTag();
        root.addView(pageFlowCard);

        // Card 3: VerticalStack
        swVerticalStack = new Switch(this);
        swVerticalStack.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.verticalstack.Settings s = dev.flexy.verticalstack.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.verticalstack.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View verticalStackCard = makeModuleCard(
                "⇅",
                "#06B6D4",
                "VerticalStack",
                "Piles de widgets verticales façon iOS Smart Stack",
                swVerticalStack,
                v -> startActivity(new Intent(this, dev.flexy.verticalstack.SettingsActivity.class))
        );
        subVerticalStack = (TextView) verticalStackCard.getTag();
        root.addView(verticalStackCard);

        // Card 4: TaskFlow (Task Changer)
        swTaskFlow = new Switch(this);
        swTaskFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.taskflow.Settings s = dev.flexy.taskflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.taskflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View taskFlowCard = makeModuleCard(
                "❐",
                "#10B981",
                "TaskFlow",
                "10 animations 3D pour le Task Changer (Applis récentes)",
                swTaskFlow,
                v -> startActivity(new Intent(this, dev.flexy.taskflow.SettingsActivity.class))
        );
        subTaskFlow = (TextView) taskFlowCard.getTag();
        root.addView(taskFlowCard);

        // Card 5: ChargeFlow (Animations de charge Filaire / Sans fil)
        swChargeFlow = new Switch(this);
        swChargeFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.chargeflow.Settings s = dev.flexy.chargeflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.chargeflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View chargeFlowCard = makeModuleCard(
                "🔋",
                "#F59E0B",
                "ChargeFlow",
                "10 paires d'animations 120 Hz (Filaire USB-C & Sans fil)",
                swChargeFlow,
                v -> startActivity(new Intent(this, dev.flexy.chargeflow.SettingsActivity.class))
        );
        subChargeFlow = (TextView) chargeFlowCard.getTag();
        root.addView(chargeFlowCard);

        // Section 2: Life Up (Système & Style)
        root.addView(makeSectionHeader("Life Up  •  Système & Typographie"));

        // Card 5: Font Studio (1-tap sans patchs ZIP)
        root.addView(makeModuleCard(
                "Aa",
                "#F97316",
                "Font Studio",
                "Changement de police système en 1 clic (sans patchs ZIP)",
                null,
                v -> startActivity(new Intent(this, dev.flexy.fontstudio.MainActivity.class))
        ));

        // Card 6: Power Menu (Soft Reboot natif)
        swPowerMenu = new Switch(this);
        swPowerMenu.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.powermenu.Settings s = dev.flexy.powermenu.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.powermenu.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View powerMenuCard = makeModuleCard(
                "⏻",
                "#EF4444",
                "Power Menu",
                "Bouton Soft Reboot natif dans le menu Éteindre / Redémarrer",
                swPowerMenu,
                v -> startActivity(new Intent(this, dev.flexy.powermenu.SettingsActivity.class))
        );
        subPowerMenu = (TextView) powerMenuCard.getTag();
        root.addView(powerMenuCard);

        // Quick Actions Card
        root.addView(makeSectionHeader("Actions rapides"));
        LinearLayout actionsCard = new LinearLayout(this);
        actionsCard.setOrientation(LinearLayout.VERTICAL);
        actionsCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable acBg = new GradientDrawable();
        acBg.setCornerRadius(dp(22));
        acBg.setColor(colorCard);
        acBg.setStroke(dp(1), colorStroke);
        actionsCard.setBackground(acBg);

        TextView restartBtn = new TextView(this);
        restartBtn.setText("↻  Redémarrer One UI Home");
        restartBtn.setTextSize(15);
        restartBtn.setTypeface(Typeface.DEFAULT_BOLD);
        restartBtn.setTextColor(Color.WHITE);
        restartBtn.setGravity(Gravity.CENTER);
        restartBtn.setPadding(dp(16), dp(13), dp(16), dp(13));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(dp(16));
        btnBg.setColor(Color.parseColor("#2B7BFF"));
        restartBtn.setBackground(btnBg);
        restartBtn.setOnClickListener(v -> restartLauncher());
        actionsCard.addView(restartBtn);

        TextView info = new TextView(this);
        info.setText("Dans Vector / LSPosed, coche uniquement Fluid Lock (scope : One UI Home + Interface système). Tu peux désactiver les anciennes applis individuelles pour éviter les doublons.");
        info.setTextSize(12);
        info.setTextColor(colorSub);
        info.setPadding(dp(2), dp(12), dp(2), 0);
        actionsCard.addView(info);

        root.addView(actionsCard);

        setContentView(scroll);
        refreshLiveStatuses();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLiveStatuses();
    }

    private void refreshLiveStatuses() {
        bindingSwitches = true;
        try {
            dev.flexy.pageflow.Settings pf = dev.flexy.pageflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.pageflow.Settings.FILE, MODE_PRIVATE));
            if (swPageFlow != null) swPageFlow.setChecked(pf.enabled);
            if (subPageFlow != null) {
                subPageFlow.setText(pf.enabled
                        ? "Actif • " + dev.flexy.pageflow.Settings.STYLE_NAMES[pf.style]
                        : "Désactivé • Touche pour configurer");
            }

            dev.flexy.verticalstack.Settings vs = dev.flexy.verticalstack.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.verticalstack.Settings.FILE, MODE_PRIVATE));
            if (swVerticalStack != null) swVerticalStack.setChecked(vs.enabled);
            if (subVerticalStack != null) {
                subVerticalStack.setText(vs.enabled
                        ? "Actif • " + dev.flexy.verticalstack.Settings.STYLE_NAMES[vs.style]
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

            dev.flexy.powermenu.Settings pm = dev.flexy.powermenu.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.powermenu.Settings.FILE, MODE_PRIVATE));
            if (swPowerMenu != null) swPowerMenu.setChecked(pm.enabled);
            if (subPowerMenu != null) {
                subPowerMenu.setText(pm.enabled
                        ? "Actif • Soft Reboot dans le menu Alimentation"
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
        } finally {
            bindingSwitches = false;
        }
    }

    private void restartLauncher() {
        new Thread(() -> {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "am force-stop com.sec.android.app.launcher"});
                int code = p.waitFor();
                runOnUiThread(() -> Toast.makeText(this,
                        code == 0 ? "One UI Home redémarré !" : "Permission root refusée",
                        Toast.LENGTH_SHORT).show());
            } catch (Throwable t) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Impossible de redémarrer (root requis)",
                        Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private TextView makeSectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(colorSub);
        tv.setPadding(dp(6), dp(8), 0, dp(10));
        return tv;
    }

    private View makeModuleCard(String glyph, String accentHex, String name, String desc, Switch quickSwitch, View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(colorCard);
        bg.setStroke(dp(1), colorStroke);
        card.setBackground(bg);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(12);
        card.setLayoutParams(clp);

        // Colored icon tile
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
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(48), dp(48));
        ilp.rightMargin = dp(14);
        icon.setLayoutParams(ilp);
        card.addView(icon);

        // Title + subtitle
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
