package dev.flexy.fluidlock;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public final class HubActivity extends Activity {
    private static final String HUB_PREFS = "fluidlock_hub_prefs";
    private static final String KEY_ACTIVE_SUITE_PRESET = "active_suite_preset";

    private int colorBg;
    private int colorCard;
    private int colorText;
    private int colorSub;
    private int colorStroke;
    private boolean dark;

    private Switch swPageFlow;
    private Switch swVerticalStack;
    private Switch swClockFlight;
    private Switch swSnapFlow;
    private Switch swHapticFlow;
    private Switch swPowerMenu;

    private TextView subPageFlow;
    private TextView subVerticalStack;
    private TextView subClockFlight;
    private TextView subSnapFlow;
    private TextView subHapticFlow;
    private TextView subPowerMenu;
    private TextView subBetaLab;

    private TextView[] presetChips;
    private String activeSuitePreset = "";
    private boolean bindingSwitches = false;

    private static final class SuitePreset {
        final String id;
        final String label;
        final String accentHex;
        final String fluidMotionId;
        final int pageFlowStyle;
        final int verticalStackStyle;
        final int taskFlowStyle;
        final int chargeWiredStyle;
        final int chargeWirelessStyle;
        final int screenFxStyle;
        final int backFlowStyle;
        final int backFlowColor;
        final int snapFlowStyle;
        final int hapticStrength;

        SuitePreset(String id, String label, String accentHex,
                    String fluidMotionId, int pageFlowStyle, int verticalStackStyle,
                    int taskFlowStyle, int chargeWiredStyle, int chargeWirelessStyle,
                    int screenFxStyle, int backFlowStyle, int backFlowColor,
                    int snapFlowStyle, int hapticStrength) {
            this.id = id;
            this.label = label;
            this.accentHex = accentHex;
            this.fluidMotionId = fluidMotionId;
            this.pageFlowStyle = pageFlowStyle;
            this.verticalStackStyle = verticalStackStyle;
            this.taskFlowStyle = taskFlowStyle;
            this.chargeWiredStyle = chargeWiredStyle;
            this.chargeWirelessStyle = chargeWirelessStyle;
            this.screenFxStyle = screenFxStyle;
            this.backFlowStyle = backFlowStyle;
            this.backFlowColor = backFlowColor;
            this.snapFlowStyle = snapFlowStyle;
            this.hapticStrength = hapticStrength;
        }
    }

    private static final SuitePreset[] SUITE_PRESETS = new SuitePreset[] {
            new SuitePreset(
                    "ios26", "🍎 iOS 26 Glass", "#3B82F6",
                    "ios",
                    dev.flexy.pageflow.Settings.STYLE_DEPTH_STACK,
                    dev.flexy.verticalstack.Settings.STYLE_IOS_STACK,
                    dev.flexy.taskflow.Settings.STYLE_ZOOM_FOCUS,
                    dev.flexy.chargeflow.Settings.PAIR_LIQUID_GLASS,
                    dev.flexy.chargeflow.Settings.PAIR_MAGSAFE,
                    dev.flexy.screenfx.Settings.STYLE_RADIAL_HALO,
                    dev.flexy.backflow.Settings.STYLE_IOS_CHEVRON, 5,
                    dev.flexy.snapflow.Settings.STYLE_APPLE_GLOW,
                    dev.flexy.hapticflow.Settings.STRENGTH_MEDIUM
            ),
            new SuitePreset(
                    "hyperos", "⚡ HyperOS Pro", "#F97316",
                    "hyperos",
                    dev.flexy.pageflow.Settings.STYLE_CUBE_OUT,
                    dev.flexy.verticalstack.Settings.STYLE_BARREL_3D,
                    dev.flexy.taskflow.Settings.STYLE_COVERFLOW,
                    dev.flexy.chargeflow.Settings.PAIR_HYPEROS,
                    dev.flexy.chargeflow.Settings.PAIR_HYPEROS,
                    dev.flexy.screenfx.Settings.STYLE_AURORA_FLASH,
                    dev.flexy.backflow.Settings.STYLE_LIQUID_GLASS, 1,
                    dev.flexy.snapflow.Settings.STYLE_LIQUID_RIPPLE,
                    dev.flexy.hapticflow.Settings.STRENGTH_HEAVY
            ),
            new SuitePreset(
                    "pixel", "🎨 Pixel Expressive", "#10B981",
                    "pixel",
                    dev.flexy.pageflow.Settings.STYLE_ZOOM_OUT,
                    dev.flexy.verticalstack.Settings.STYLE_DEPTH_DECK,
                    dev.flexy.taskflow.Settings.STYLE_DEPTH_FAN,
                    dev.flexy.chargeflow.Settings.PAIR_PIXEL,
                    dev.flexy.chargeflow.Settings.PAIR_PIXEL,
                    dev.flexy.screenfx.Settings.STYLE_PIXEL_WAVE,
                    dev.flexy.backflow.Settings.STYLE_PIXEL_EXPRESSIVE, 3,
                    dev.flexy.snapflow.Settings.STYLE_POLAROID_FLASH,
                    dev.flexy.hapticflow.Settings.STRENGTH_MEDIUM
            ),
            new SuitePreset(
                    "coloros", "💧 ColorOS / Oxygen", "#06B6D4",
                    "coloros",
                    dev.flexy.pageflow.Settings.STYLE_WAVE,
                    dev.flexy.verticalstack.Settings.STYLE_PARALLAX_ZOOM,
                    dev.flexy.taskflow.Settings.STYLE_WAVE,
                    dev.flexy.chargeflow.Settings.PAIR_COLOROS,
                    dev.flexy.chargeflow.Settings.PAIR_COLOROS,
                    dev.flexy.screenfx.Settings.STYLE_CIRCULAR_IRIS,
                    dev.flexy.backflow.Settings.STYLE_ARC_AURORE, 1,
                    dev.flexy.snapflow.Settings.STYLE_LIQUID_RIPPLE,
                    dev.flexy.hapticflow.Settings.STRENGTH_MEDIUM
            ),
            new SuitePreset(
                    "cyber", "🚀 Cyber 3D", "#EC4899",
                    "vortex_spiral",
                    dev.flexy.pageflow.Settings.STYLE_FLIP_3D,
                    dev.flexy.verticalstack.Settings.STYLE_CUBE_3D,
                    dev.flexy.taskflow.Settings.STYLE_CUBE_3D,
                    dev.flexy.chargeflow.Settings.PAIR_NEON_CYBER,
                    dev.flexy.chargeflow.Settings.PAIR_WARP,
                    dev.flexy.screenfx.Settings.STYLE_CRT_TV,
                    dev.flexy.backflow.Settings.STYLE_NEON_GLOW, 4,
                    dev.flexy.snapflow.Settings.STYLE_NEON_PULSE,
                    dev.flexy.hapticflow.Settings.STRENGTH_HEAVY
            ),
            new SuitePreset(
                    "minimal", "🥷 Ultra Minimal", "#8B5CF6",
                    "stealth_snap",
                    dev.flexy.pageflow.Settings.STYLE_ACCORDION,
                    dev.flexy.verticalstack.Settings.STYLE_CLEAN_SLIDE,
                    dev.flexy.taskflow.Settings.STYLE_ZOOM_FOCUS,
                    dev.flexy.chargeflow.Settings.PAIR_SONAR,
                    dev.flexy.chargeflow.Settings.PAIR_SONAR,
                    dev.flexy.screenfx.Settings.STYLE_CINEMA_CURTAIN,
                    dev.flexy.backflow.Settings.STYLE_POINT_MINIMAL, 2,
                    dev.flexy.snapflow.Settings.STYLE_CINEMA_SHUTTER,
                    dev.flexy.hapticflow.Settings.STRENGTH_LIGHT
            )
    };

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

        activeSuitePreset = getSharedPreferences(HUB_PREFS, MODE_PRIVATE)
                .getString(KEY_ACTIVE_SUITE_PRESET, "");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(44));
        scroll.addView(root);

        // Hero Header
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
        subtitle.setText("Suite One UI épurée • Modules stables + Labo Bêta");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(3), 0, 0);
        titleCol.addView(subtitle);

        TextView pill = new TextView(this);
        pill.setText("Suite v4.2");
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
        hlp.bottomMargin = dp(16);
        headerRow.setLayoutParams(hlp);
        root.addView(headerRow);

        // ==================== GLOBAL SUITE PRESETS HEADER ====================
        LinearLayout presetBanner = new LinearLayout(this);
        presetBanner.setOrientation(LinearLayout.VERTICAL);
        presetBanner.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable bannerBg = new GradientDrawable();
        bannerBg.setCornerRadius(dp(22));
        bannerBg.setColor(colorCard);
        bannerBg.setStroke(dp(1), colorStroke);
        presetBanner.setBackground(bannerBg);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(18);
        presetBanner.setLayoutParams(blp);

        LinearLayout presetHeaderRow = new LinearLayout(this);
        presetHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        presetHeaderRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView presetTitle = new TextView(this);
        presetTitle.setText("✨ Presets Globaux");
        presetTitle.setTextSize(14);
        presetTitle.setTypeface(Typeface.DEFAULT_BOLD);
        presetTitle.setTextColor(colorText);
        presetTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        presetHeaderRow.addView(presetTitle);

        TextView disableAllPill = new TextView(this);
        disableAllPill.setText("✕ Tout désactiver");
        disableAllPill.setTextSize(11);
        disableAllPill.setTypeface(Typeface.DEFAULT_BOLD);
        disableAllPill.setTextColor(Color.parseColor("#F87171"));
        disableAllPill.setPadding(dp(10), dp(5), dp(10), dp(5));
        GradientDrawable offPillBg = new GradientDrawable();
        offPillBg.setCornerRadius(dp(14));
        offPillBg.setColor(dark ? Color.parseColor("#2B1920") : Color.parseColor("#FEE2E2"));
        disableAllPill.setBackground(offPillBg);
        disableAllPill.setOnClickListener(v -> disableAllModules());
        presetHeaderRow.addView(disableAllPill);
        presetBanner.addView(presetHeaderRow);

        TextView presetSub = new TextView(this);
        presetSub.setText("S'applique uniquement aux modules déjà cochés (ne réactive rien)");
        presetSub.setTextSize(11);
        presetSub.setTextColor(colorSub);
        presetSub.setPadding(0, dp(2), 0, dp(10));
        presetBanner.addView(presetSub);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(chipRow);

        presetChips = new TextView[SUITE_PRESETS.length];
        for (int i = 0; i < SUITE_PRESETS.length; i++) {
            final SuitePreset sp = SUITE_PRESETS[i];
            TextView chip = new TextView(this);
            chip.setText(sp.label);
            chip.setTextSize(13);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setPadding(dp(14), dp(9), dp(14), dp(9));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < SUITE_PRESETS.length - 1) clp.rightMargin = dp(8);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> applySuitePreset(sp));
            presetChips[i] = chip;
            chipRow.addView(chip);
        }
        presetBanner.addView(hsv);
        root.addView(presetBanner);

        // ==================== SECTION 1: MAKE UP ====================
        root.addView(makeSectionHeader("Make Up  •  Accueil & Animations"));

        root.addView(makeModuleCard(
                "⚡", "#2B7BFF", "Fluid Motion 2.1",
                "Déverrouillage, retour appli & volet rapide (18 presets)",
                null,
                v -> startActivity(new Intent(this, dev.flexy.fluidmotion.SettingsActivity.class))
        ));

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
                "▤", "#8B5CF6", "PageFlow",
                "10 transitions 3D au changement de page",
                swPageFlow,
                v -> startActivity(new Intent(this, dev.flexy.pageflow.SettingsActivity.class))
        );
        subPageFlow = (TextView) pageFlowCard.getTag();
        root.addView(pageFlowCard);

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
                "⇅", "#06B6D4", "VerticalStack",
                "Piles de widgets (Vertical ou Horizontal) + 8 animations",
                swVerticalStack,
                v -> startActivity(new Intent(this, dev.flexy.verticalstack.SettingsActivity.class))
        );
        subVerticalStack = (TextView) verticalStackCard.getTag();
        root.addView(verticalStackCard);

        swClockFlight = new Switch(this);
        swClockFlight.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.clockflight.Settings s = dev.flexy.clockflight.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.clockflight.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View clockFlightCard = makeModuleCard(
                "🕒", "#F59E0B", "ClockFlight",
                "Vol 120 Hz de l'horloge One UI (Lockscreen → Accueil)",
                swClockFlight,
                v -> startActivity(new Intent(this, dev.flexy.clockflight.SettingsActivity.class))
        );
        subClockFlight = (TextView) clockFlightCard.getTag();
        root.addView(clockFlightCard);

        // ==================== SECTION 2: SYSTEM FX ====================
        root.addView(makeSectionHeader("System FX  •  Captures & Haptique"));

        swSnapFlow = new Switch(this);
        swSnapFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.snapflow.Settings s = dev.flexy.snapflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.snapflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View snapFlowCard = makeModuleCard(
                "📸", "#14B8A6", "SnapFlow",
                "5 animations de capture sobres et tactiles (iOS, Leica, One UI, Nothing)",
                swSnapFlow,
                v -> startActivity(new Intent(this, dev.flexy.snapflow.SettingsActivity.class))
        );
        subSnapFlow = (TextView) snapFlowCard.getTag();
        root.addView(snapFlowCard);

        swHapticFlow = new Switch(this);
        swHapticFlow.setOnCheckedChangeListener((b, checked) -> {
            if (bindingSwitches) return;
            dev.flexy.hapticflow.Settings s = dev.flexy.hapticflow.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.hapticflow.Settings.FILE, MODE_PRIVATE));
            s.enabled = checked;
            s.save(this);
            refreshLiveStatuses();
        });
        View hapticFlowCard = makeModuleCard(
                "📳", "#0EA5E9", "HapticFlow",
                "Vibrations Taptic calibrées (pages, volume, déverrouillage, charge)",
                swHapticFlow,
                v -> startActivity(new Intent(this, dev.flexy.hapticflow.SettingsActivity.class))
        );
        subHapticFlow = (TextView) hapticFlowCard.getTag();
        root.addView(hapticFlowCard);

        // ==================== SECTION 3: LIFE UP ====================
        root.addView(makeSectionHeader("Life Up  •  Système & Typographie"));

        root.addView(makeModuleCard(
                "Aa", "#F97316", "Font Studio",
                "Police système (module KernelSU / montage global / FlipFont)",
                null,
                v -> startActivity(new Intent(this, dev.flexy.fontstudio.MainActivity.class))
        ));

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
                "🔄", "#EF4444", "Power Menu",
                "Bouton Soft Reboot natif dans le menu Éteindre / Redémarrer",
                swPowerMenu,
                v -> startActivity(new Intent(this, dev.flexy.powermenu.SettingsActivity.class))
        );
        subPowerMenu = (TextView) powerMenuCard.getTag();
        root.addView(powerMenuCard);

        // ==================== SECTION 4: LABO BÊTA (COLLAPSED MENU) ====================
        root.addView(makeSectionHeader("Expérimental"));

        View betaCard = makeModuleCard(
                "🧪", "#6366F1", "Labo Bêta",
                "TaskFlow, ChargeFlow, AppLaunchFX, SoundFX, ScreenFX, BackFlow",
                null,
                v -> startActivity(new Intent(this, BetaHubActivity.class))
        );
        subBetaLab = (TextView) betaCard.getTag();
        root.addView(betaCard);

        // ==================== QUICK ACTIONS ====================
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

        TextView disableAllBtn = new TextView(this);
        disableAllBtn.setText("✕  Tout désactiver");
        disableAllBtn.setTextSize(14);
        disableAllBtn.setTypeface(Typeface.DEFAULT_BOLD);
        disableAllBtn.setTextColor(Color.parseColor("#F87171"));
        disableAllBtn.setGravity(Gravity.CENTER);
        disableAllBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable offBtnBg = new GradientDrawable();
        offBtnBg.setCornerRadius(dp(16));
        offBtnBg.setColor(dark ? Color.parseColor("#2B1920") : Color.parseColor("#FEE2E2"));
        disableAllBtn.setBackground(offBtnBg);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(10);
        disableAllBtn.setLayoutParams(dlp);
        disableAllBtn.setOnClickListener(v -> disableAllModules());
        actionsCard.addView(disableAllBtn);

        TextView info = new TextView(this);
        info.setText("Dans Vector / LSPosed, coche uniquement Fluid Lock (scope : One UI Home + Interface système).");
        info.setTextSize(12);
        info.setTextColor(colorSub);
        info.setPadding(dp(2), dp(12), dp(2), 0);
        actionsCard.addView(info);

        root.addView(actionsCard);

        setContentView(scroll);
        refreshPresetChips();
        refreshLiveStatuses();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPresetChips();
        refreshLiveStatuses();
    }

    private void applySuitePreset(SuitePreset sp) {
        int appliedCount = 0;

        if (dev.flexy.fluidmotion.Presets.applyPresetToEnabledOnly(this, sp.fluidMotionId)) {
            appliedCount++;
        }

        dev.flexy.pageflow.Settings pf = dev.flexy.pageflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.pageflow.Settings.FILE, MODE_PRIVATE));
        if (pf.enabled) {
            pf.style = sp.pageFlowStyle;
            pf.save(this);
            appliedCount++;
        }

        dev.flexy.verticalstack.Settings vs = dev.flexy.verticalstack.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.verticalstack.Settings.FILE, MODE_PRIVATE));
        if (vs.enabled) {
            vs.style = sp.verticalStackStyle;
            vs.save(this);
            appliedCount++;
        }

        dev.flexy.taskflow.Settings tf = dev.flexy.taskflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.taskflow.Settings.FILE, MODE_PRIVATE));
        if (tf.enabled) {
            tf.style = sp.taskFlowStyle;
            tf.save(this);
            appliedCount++;
        }

        dev.flexy.chargeflow.Settings cf = dev.flexy.chargeflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.chargeflow.Settings.FILE, MODE_PRIVATE));
        if (cf.enabled) {
            cf.wiredStyle = sp.chargeWiredStyle;
            cf.wirelessStyle = sp.chargeWirelessStyle;
            cf.save(this);
            appliedCount++;
        }

        dev.flexy.screenfx.Settings sx = dev.flexy.screenfx.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.screenfx.Settings.FILE, MODE_PRIVATE));
        if (sx.enabled) {
            sx.style = sp.screenFxStyle;
            sx.save(this);
            appliedCount++;
        }

        dev.flexy.backflow.Settings bf = dev.flexy.backflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.backflow.Settings.FILE, MODE_PRIVATE));
        if (bf.enabled) {
            bf.style = sp.backFlowStyle;
            bf.colorMode = sp.backFlowColor;
            bf.save(this);
            appliedCount++;
        }

        dev.flexy.snapflow.Settings sn = dev.flexy.snapflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.snapflow.Settings.FILE, MODE_PRIVATE));
        if (sn.enabled) {
            sn.style = sp.snapFlowStyle;
            sn.save(this);
            appliedCount++;
        }

        dev.flexy.hapticflow.Settings hf = dev.flexy.hapticflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.hapticflow.Settings.FILE, MODE_PRIVATE));
        if (hf.enabled) {
            hf.strength = sp.hapticStrength;
            hf.save(this);
            appliedCount++;
        }

        activeSuitePreset = sp.id;
        SharedPreferences hp = getSharedPreferences(HUB_PREFS, MODE_PRIVATE);
        hp.edit().putString(KEY_ACTIVE_SUITE_PRESET, sp.id).apply();

        refreshPresetChips();
        refreshLiveStatuses();
        String msg = appliedCount > 0
                ? "Preset « " + sp.label + " » appliqué aux " + appliedCount + " modules cochés"
                : "Aucun module coché — active d'abord les modules souhaités";
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void disableAllModules() {
        dev.flexy.fluidmotion.Presets.disableAll(this);

        dev.flexy.pageflow.Settings pf = dev.flexy.pageflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.pageflow.Settings.FILE, MODE_PRIVATE));
        pf.enabled = false;
        pf.save(this);

        dev.flexy.verticalstack.Settings vs = dev.flexy.verticalstack.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.verticalstack.Settings.FILE, MODE_PRIVATE));
        vs.enabled = false;
        vs.save(this);

        dev.flexy.clockflight.Settings clk = dev.flexy.clockflight.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.clockflight.Settings.FILE, MODE_PRIVATE));
        clk.enabled = false;
        clk.save(this);

        dev.flexy.applaunchfx.Settings al = dev.flexy.applaunchfx.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.applaunchfx.Settings.FILE, MODE_PRIVATE));
        al.enabled = false;
        al.save(this);

        dev.flexy.taskflow.Settings tf = dev.flexy.taskflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.taskflow.Settings.FILE, MODE_PRIVATE));
        tf.enabled = false;
        tf.save(this);

        dev.flexy.chargeflow.Settings cf = dev.flexy.chargeflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.chargeflow.Settings.FILE, MODE_PRIVATE));
        cf.enabled = false;
        cf.save(this);

        dev.flexy.screenfx.Settings sx = dev.flexy.screenfx.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.screenfx.Settings.FILE, MODE_PRIVATE));
        sx.enabled = false;
        sx.save(this);

        dev.flexy.backflow.Settings bf = dev.flexy.backflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.backflow.Settings.FILE, MODE_PRIVATE));
        bf.enabled = false;
        bf.save(this);

        dev.flexy.snapflow.Settings sn = dev.flexy.snapflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.snapflow.Settings.FILE, MODE_PRIVATE));
        sn.enabled = false;
        sn.save(this);

        dev.flexy.hapticflow.Settings hf = dev.flexy.hapticflow.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.hapticflow.Settings.FILE, MODE_PRIVATE));
        hf.enabled = false;
        hf.save(this);

        dev.flexy.soundfx.Settings sf = dev.flexy.soundfx.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.soundfx.Settings.FILE, MODE_PRIVATE));
        sf.enabled = false;
        sf.save(this);

        dev.flexy.powermenu.Settings pm = dev.flexy.powermenu.Settings.fromPrefs(
                getSharedPreferences(dev.flexy.powermenu.Settings.FILE, MODE_PRIVATE));
        pm.enabled = false;
        pm.save(this);

        activeSuitePreset = "";
        getSharedPreferences(HUB_PREFS, MODE_PRIVATE).edit().remove(KEY_ACTIVE_SUITE_PRESET).apply();

        refreshPresetChips();
        refreshLiveStatuses();
        Toast.makeText(this, "Tous les modules ont été désactivés", Toast.LENGTH_SHORT).show();
    }

    private void refreshPresetChips() {
        if (presetChips == null) return;
        for (int i = 0; i < SUITE_PRESETS.length; i++) {
            SuitePreset sp = SUITE_PRESETS[i];
            TextView chip = presetChips[i];
            boolean selected = sp.id.equals(activeSuitePreset);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(18));
            if (selected) {
                bg.setColor(Color.parseColor(sp.accentHex));
                chip.setTextColor(Color.WHITE);
            } else {
                bg.setColor(dark ? Color.parseColor("#202636") : Color.parseColor("#EEF2FA"));
                bg.setStroke(dp(1), colorStroke);
                chip.setTextColor(colorText);
            }
            chip.setBackground(bg);
        }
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

            dev.flexy.powermenu.Settings pm = dev.flexy.powermenu.Settings.fromPrefs(
                    getSharedPreferences(dev.flexy.powermenu.Settings.FILE, MODE_PRIVATE));
            if (swPowerMenu != null) swPowerMenu.setChecked(pm.enabled);
            if (subPowerMenu != null) {
                subPowerMenu.setText(pm.enabled
                        ? "Actif • Soft Reboot dans le menu Alimentation"
                        : "Désactivé • Touche pour configurer");
            }

            int betaActive = 0;
            if (dev.flexy.taskflow.Settings.fromPrefs(getSharedPreferences(dev.flexy.taskflow.Settings.FILE, MODE_PRIVATE)).enabled) betaActive++;
            if (dev.flexy.chargeflow.Settings.fromPrefs(getSharedPreferences(dev.flexy.chargeflow.Settings.FILE, MODE_PRIVATE)).enabled) betaActive++;
            if (dev.flexy.applaunchfx.Settings.fromPrefs(getSharedPreferences(dev.flexy.applaunchfx.Settings.FILE, MODE_PRIVATE)).enabled) betaActive++;
            if (dev.flexy.soundfx.Settings.fromPrefs(getSharedPreferences(dev.flexy.soundfx.Settings.FILE, MODE_PRIVATE)).enabled) betaActive++;
            if (dev.flexy.screenfx.Settings.fromPrefs(getSharedPreferences(dev.flexy.screenfx.Settings.FILE, MODE_PRIVATE)).enabled) betaActive++;
            if (dev.flexy.backflow.Settings.fromPrefs(getSharedPreferences(dev.flexy.backflow.Settings.FILE, MODE_PRIVATE)).enabled) betaActive++;
            if (subBetaLab != null) {
                subBetaLab.setText(betaActive > 0
                        ? betaActive + " module(s) bêta actif(s) • Touche pour ouvrir"
                        : "6 modules expérimentaux • Touche pour ouvrir");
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
