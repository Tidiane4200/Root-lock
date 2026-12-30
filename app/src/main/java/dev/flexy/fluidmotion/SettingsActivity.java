package dev.flexy.fluidmotion;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SettingsActivity extends Activity {
    private static final int ACCENT = 0xFF0A84FF;
    private static final int ACCENT_SOFT_DARK = 0x330A84FF;
    private static final int ACCENT_SOFT_LIGHT = 0x220A84FF;
    private static final int DANGER = 0xFFFF453A;

    private int bg;
    private int card;
    private int chipBg;
    private int text;
    private int secondary;
    private int accentSoft;

    private SharedPreferences prefs;
    private boolean refreshing;
    private int activeTab = 0;

    private final List<Runnable> refreshers = new ArrayList<>();
    private final List<TextView> tabButtons = new ArrayList<>();
    private final List<View> tabPanels = new ArrayList<>();
    private LinearLayout customPresetsContainer;
    private TextView activePresetBadge;

    private final SharedPreferences.OnSharedPreferenceChangeListener notifier =
            (sharedPreferences, key) -> {
                try {
                    getContentResolver().notifyChange(Settings.URI, null);
                } catch (Throwable ignored) {
                }
            };

    private interface Format {
        String of(int value);
    }

    @Override
    protected void onCreate(Bundle state) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        super.onCreate(state);
        this.prefs = getSharedPreferences(Settings.FILE, Context.MODE_PRIVATE);
        this.prefs.registerOnSharedPreferenceChangeListener(this.notifier);

        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        this.bg = night ? 0xFF000000 : 0xFFF2F2F7;
        this.card = night ? 0xFF1C1C1E : 0xFFFFFFFF;
        this.chipBg = night ? 0xFF2C2C2E : 0xFFE5E5EA;
        this.text = night ? 0xFFFFFFFF : 0xFF111114;
        this.secondary = night ? 0x99FFFFFF : 0x99111114;
        this.accentSoft = night ? ACCENT_SOFT_DARK : ACCENT_SOFT_LIGHT;

        try {
            getWindow().setStatusBarColor(this.bg);
            getWindow().setNavigationBarColor(this.bg);
        } catch (Throwable ignored) {
        }

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(this.bg);
        outer.setFitsSystemWindows(true);

        // Header with Master Switch
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(18), dp(20), dp(8));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = label("Fluid Motion 2.1", 28, this.text, true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        titleRow.addView(title);

        Switch masterSwitch = new Switch(this);
        masterSwitch.setOnCheckedChangeListener((btn, checked) -> {
            if (this.refreshing) return;
            Presets.setAllEnabled(this, checked);
            refresh();
            Toast.makeText(this,
                    checked ? "Toutes les animations Fluid Motion activées" : "Fluid Motion désactivé",
                    Toast.LENGTH_SHORT).show();
        });
        this.refreshers.add(() -> masterSwitch.setChecked(Presets.isAnyEnabled(this)));
        titleRow.addView(masterSwitch);
        header.addView(titleRow);

        TextView sub = label("One UI 9 · 18 presets · Interrupteur global en haut à droite", 13, this.secondary, false);
        sub.setPadding(0, dp(2), 0, dp(10));
        header.addView(sub);

        // Tab bar
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabs.setBackground(round(this.card, dp(18)));
        String[] tabNames = {"Presets", "Accueil", "Appli", "Volet"};
        for (int i = 0; i < tabNames.length; i++) {
            final int idx = i;
            TextView tv = label(tabNames[i], 13, this.text, true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(8), dp(9), dp(8), dp(9));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            tv.setOnClickListener(v -> selectTab(idx));
            this.tabButtons.add(tv);
            tabs.addView(tv, lp);
        }
        header.addView(tabs);
        outer.addView(header);

        // Scrollable body holding the 4 panels
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(this.bg);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(32));

        LinearLayout presetsPanel = buildPresetsPanel();
        LinearLayout unlockPanel = buildUnlockPanel();
        LinearLayout appPanel = buildAppPanel();
        LinearLayout shadePanel = buildShadePanel();

        this.tabPanels.add(presetsPanel);
        this.tabPanels.add(unlockPanel);
        this.tabPanels.add(appPanel);
        this.tabPanels.add(shadePanel);

        content.addView(presetsPanel);
        content.addView(unlockPanel);
        content.addView(appPanel);
        content.addView(shadePanel);

        scroll.addView(content);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));

        setContentView(outer);
        selectTab(0);
        refresh();
    }

    @Override
    protected void onDestroy() {
        try {
            this.prefs.unregisterOnSharedPreferenceChangeListener(this.notifier);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    private void selectTab(int index) {
        this.activeTab = index;
        for (int i = 0; i < this.tabButtons.size(); i++) {
            boolean sel = (i == index);
            TextView tv = this.tabButtons.get(i);
            tv.setBackground(sel ? round(ACCENT, dp(14)) : null);
            tv.setTextColor(sel ? 0xFFFFFFFF : this.secondary);
            this.tabPanels.get(i).setVisibility(sel ? View.VISIBLE : View.GONE);
        }
        if (index == 0) {
            refresh();
        }
    }

    // ==================== TAB 0: PRESETS ====================

    private LinearLayout buildPresetsPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        // Active preset badge
        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        statusCard.setBackground(round(this.accentSoft, dp(18)));
        this.activePresetBadge = label("", 14, ACCENT, true);
        statusCard.addView(this.activePresetBadge);
        TextView hint = label("Sélectionnez un preset pour configurer Accueil, Appli et Volet d'un coup, puis affinez chaque onglet.", 12, this.secondary, false);
        hint.setPadding(0, dp(3), 0, 0);
        statusCard.addView(hint);
        panel.addView(statusCard);
        spacer(panel, 14);

        // OS Presets
        LinearLayout osGroup = group(panel, "Presets inspirés d'OS (5)");
        for (Presets.Preset p : Presets.BUILT_IN) {
            if (p.category == Presets.CAT_OS) {
                addPresetRow(osGroup, p);
            }
        }
        spacer(panel, 16);

        // Original Presets
        LinearLayout origGroup = group(panel, "Presets originaux (5)");
        for (Presets.Preset p : Presets.BUILT_IN) {
            if (p.category == Presets.CAT_ORIGINAL) {
                addPresetRow(origGroup, p);
            }
        }
        spacer(panel, 16);

        // Spectacular Presets
        LinearLayout specGroup = group(panel, "Presets spectaculaires & stylés (8)");
        for (Presets.Preset p : Presets.BUILT_IN) {
            if (p.category == Presets.CAT_SPECTACULAR) {
                addPresetRow(specGroup, p);
            }
        }
        spacer(panel, 16);

        // Custom Presets
        LinearLayout customGroup = group(panel, "Mes presets personnalisés");
        this.customPresetsContainer = new LinearLayout(this);
        this.customPresetsContainer.setOrientation(LinearLayout.VERTICAL);
        customGroup.addView(this.customPresetsContainer);

        Button saveBtn = actionButton("Sauvegarder la configuration actuelle", ACCENT, this.chipBg);
        saveBtn.setOnClickListener(v -> showSaveCustomDialog());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        slp.topMargin = dp(10);
        customGroup.addView(saveBtn, slp);

        LinearLayout shareRow = new LinearLayout(this);
        shareRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = dp(8);
        Button exportBtn = actionButton("Copier profil", ACCENT, this.chipBg);
        exportBtn.setOnClickListener(v -> {
            String code = Presets.serializeCurrent(this.prefs);
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("FluidMotion2.1", code));
                Toast.makeText(this, "Profil copié ! Envoyez-le à votre ami.", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams blp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        blp1.rightMargin = dp(4);
        shareRow.addView(exportBtn, blp1);

        Button importBtn = actionButton("Importer profil", this.text, this.chipBg);
        importBtn.setOnClickListener(v -> showImportDialog());
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        blp2.leftMargin = dp(4);
        shareRow.addView(importBtn, blp2);
        customGroup.addView(shareRow, srlp);

        Button clearCustomBtn = actionButton("Effacer les presets personnalisés", DANGER, this.chipBg);
        clearCustomBtn.setOnClickListener(v -> {
            Presets.resetAllCustomPresets(this.prefs);
            refresh();
            Toast.makeText(this, "Presets personnalisés supprimés", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(8);
        customGroup.addView(clearCustomBtn, clp);

        // Global reset
        Button resetAll = actionButton("Tout réinitialiser (ColorOS par défaut)", DANGER, this.card);
        resetAll.setOnClickListener(v -> {
            Presets.Preset def = Presets.findById("coloros");
            if (def != null) {
                Presets.apply(this.prefs, def);
            } else {
                this.prefs.edit().clear().apply();
            }
            refresh();
            Toast.makeText(this, "Paramètres réinitialisés", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        rlp.topMargin = dp(16);
        panel.addView(resetAll, rlp);

        this.refreshers.add(this::refreshActivePresetAndCustomList);
        return panel;
    }

    private void addPresetRow(LinearLayout parent, final Presets.Preset preset) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);

        final TextView title = label(preset.name, 15, this.text, true);
        TextView desc = label(preset.subtitle, 12, this.secondary, false);
        desc.setPadding(0, dp(2), 0, 0);
        row.addView(title);
        row.addView(desc);

        row.setOnClickListener(v -> {
            Presets.apply(this.prefs, preset);
            refresh();
            Toast.makeText(this, "Preset appliqué : " + preset.name, Toast.LENGTH_SHORT).show();
        });

        this.refreshers.add(() -> {
            String active = this.prefs.getString(Settings.ACTIVE_PRESET, "coloros");
            boolean selected = preset.id.equals(active);
            row.setBackground(round(selected ? this.accentSoft : this.chipBg, dp(14)));
            title.setTextColor(selected ? ACCENT : this.text);
        });
        parent.addView(row, lp);
    }

    private void refreshActivePresetAndCustomList() {
        String active = this.prefs.getString(Settings.ACTIVE_PRESET, "coloros");
        String displayName;
        if (active != null && active.startsWith("custom:")) {
            displayName = active.substring(7) + " (Personnalisé)";
        } else if ("custom_edited".equals(active)) {
            displayName = "Personnalisé (modifié)";
        } else {
            Presets.Preset p = Presets.findById(active);
            displayName = p != null ? p.name : "ColorOS / OxygenOS";
        }
        if (this.activePresetBadge != null) {
            this.activePresetBadge.setText("Style actif : " + displayName);
        }

        if (this.customPresetsContainer == null) return;
        this.customPresetsContainer.removeAllViews();
        List<String> names = Presets.getCustomNames(this.prefs);
        if (names.isEmpty()) {
            TextView empty = label("Aucun preset personnalisé sauvegardé.", 13, this.secondary, false);
            empty.setPadding(dp(4), dp(4), dp(4), dp(4));
            this.customPresetsContainer.addView(empty);
            return;
        }
        for (final String name : names) {
            boolean selected = ("custom:" + name).equals(active);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(10), dp(10), dp(10));
            row.setBackground(round(selected ? this.accentSoft : this.chipBg, dp(14)));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(6);

            TextView nameView = label(name, 15, selected ? ACCENT : this.text, true);
            nameView.setOnClickListener(v -> {
                Presets.applyCustomPreset(this.prefs, name);
                refresh();
                Toast.makeText(this, "Preset appliqué : " + name, Toast.LENGTH_SHORT).show();
            });
            row.addView(nameView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

            TextView del = label("Supprimer", 12, DANGER, true);
            del.setPadding(dp(10), dp(6), dp(10), dp(6));
            del.setOnClickListener(v -> {
                Presets.deleteCustomPreset(this.prefs, name);
                refresh();
            });
            row.addView(del);

            this.customPresetsContainer.addView(row, rlp);
        }
    }

    private void showSaveCustomDialog() {
        final EditText input = new EditText(this);
        input.setHint("Nom du preset (ex: Mon Style Ultra)");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        int pad = dp(18);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, dp(10), pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Sauvegarder le preset")
                .setView(box)
                .setPositiveButton("Sauvegarder", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) {
                        Presets.saveCustomPreset(this.prefs, name);
                        refresh();
                        Toast.makeText(this, "Preset sauvegardé : " + name, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void showImportDialog() {
        final EditText input = new EditText(this);
        input.setHint("Collez le code FM21;...");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        int pad = dp(18);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, dp(10), pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Importer un profil")
                .setView(box)
                .setPositiveButton("Appliquer", (dialog, which) -> {
                    if (Presets.importSerialized(this.prefs, input.getText().toString(), "custom_edited")) {
                        refresh();
                        Toast.makeText(this, "Profil importé et appliqué !", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Code de profil invalide", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    // ==================== TAB 1: UNLOCK (Home Screen) ====================

    private LinearLayout buildUnlockPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout phys = group(panel, "Accueil — Physique & Courbe");
        toggle(phys, "Activer l'animation écran d'accueil", Settings.UNLOCK_ENABLED, Settings.DEF_UNLOCK_ENABLED);
        selector(phys, "Modèle d'animation", Settings.UNLOCK_MODEL, Settings.MODEL_NAMES, Settings.DEF_UNLOCK_MODEL);
        durationBounceSliders(phys,
                Settings.UNLOCK_DURATION, Settings.DEF_UNLOCK_DURATION,
                Settings.UNLOCK_BOUNCE, Settings.DEF_UNLOCK_BOUNCE,
                Settings.UNLOCK_STIFFNESS, Settings.DEF_UNLOCK_STIFFNESS,
                Settings.UNLOCK_DAMPING, Settings.DEF_UNLOCK_DAMPING);

        spacer(panel, 14);
        LinearLayout geom = group(panel, "Accueil — Direction & Ordre");
        selector(geom, "Origine / Direction", Settings.UNLOCK_ORIGIN, Settings.ORIGIN_NAMES, Settings.DEF_UNLOCK_ORIGIN);
        selector(geom, "Ordre d'apparition", Settings.UNLOCK_ORDER, Settings.ORDER_NAMES, Settings.DEF_UNLOCK_ORDER);
        slider(geom, "Décalage (Stagger)", "Délai progressif entre les éléments", Settings.UNLOCK_STAGGER,
                0, 120, 2, Settings.DEF_UNLOCK_STAGGER, v -> v + " ms");

        spacer(panel, 14);
        LinearLayout xform = group(panel, "Accueil — Transformation & Fondu");
        slider(xform, "Échelle de départ", "Taille initiale (1.00× = pas de zoom)", Settings.UNLOCK_SCALE,
                40, 280, 5, Settings.DEF_UNLOCK_SCALE, v -> String.format(Locale.US, "%.2f×", v / 100.0f));
        slider(xform, "Point de zoom (Anchor Y)", "Hauteur du point d'ancrage (0% = haut, 88% = empreinte)", Settings.UNLOCK_ANCHOR,
                0, 100, 1, Settings.DEF_UNLOCK_ANCHOR, v -> v + "%");
        slider(xform, "Profondeur (Depth Warp)", "Accentue la différence d'échelle entre centre et bords", Settings.UNLOCK_DEPTH,
                0, 100, 5, Settings.DEF_UNLOCK_DEPTH, v -> v + "%");
        slider(xform, "Translation X", "Décalage horizontal initial", Settings.UNLOCK_TX,
                -150, 150, 2, Settings.DEF_UNLOCK_TX, v -> v + " dp");
        slider(xform, "Translation Y", "Décalage vertical initial", Settings.UNLOCK_TY,
                -150, 150, 2, Settings.DEF_UNLOCK_TY, v -> v + " dp");
        slider(xform, "Rotation initiale", "Légère inclinaison au départ", Settings.UNLOCK_ROTATION,
                0, 15, 1, Settings.DEF_UNLOCK_ROTATION, v -> v + "°");
        slider(xform, "Opacité initiale", "Transparence au début de l'animation", Settings.UNLOCK_START_ALPHA,
                0, 100, 5, Settings.DEF_UNLOCK_START_ALPHA, v -> v + "%");
        slider(xform, "Vitesse de fondu", "Rapidité d'apparition en opacité", Settings.UNLOCK_FADE,
                50, 400, 10, Settings.DEF_UNLOCK_FADE, v -> v + "%");

        spacer(panel, 14);
        LinearLayout fx = group(panel, "Accueil — Effets spectaculaires");
        slider(fx, "Spirale / Vortex", "Rotation orbitale des icônes autour du centre", Settings.UNLOCK_SPIRAL,
                0, 100, 5, Settings.DEF_UNLOCK_SPIRAL, v -> v + "%");
        slider(fx, "Vague (Wave Ribbon)", "Ondulation latérale sinusoïdale en cascade", Settings.UNLOCK_WAVE,
                0, 100, 5, Settings.DEF_UNLOCK_WAVE, v -> v + "%");
        slider(fx, "Perspective 3D", "Basculement 3D (Camera X) à l'apparition", Settings.UNLOCK_TILT3D,
                0, 60, 2, Settings.DEF_UNLOCK_TILT3D, v -> v + "°");

        Button resetSec = actionButton("Réinitialiser la section Accueil", DANGER, this.card);
        resetSec.setOnClickListener(v -> {
            Presets.resetUnlockSection(this.prefs);
            refresh();
            Toast.makeText(this, "Section Accueil réinitialisée", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        rlp.topMargin = dp(14);
        panel.addView(resetSec, rlp);

        return panel;
    }

    // ==================== TAB 2: APP UNLOCK ====================

    private LinearLayout buildAppPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout phys = group(panel, "Appli — Physique & Courbe");
        toggle(phys, "Activer le zoom lors du déverrouillage vers appli", Settings.APP_ENABLED, Settings.DEF_APP_ENABLED);
        selector(phys, "Modèle d'animation", Settings.APP_MODEL, Settings.MODEL_NAMES, Settings.DEF_APP_MODEL);
        durationBounceSliders(phys,
                Settings.APP_ZOOM_DURATION, Settings.DEF_APP_ZOOM_DURATION,
                Settings.APP_BOUNCE, Settings.DEF_APP_BOUNCE,
                Settings.APP_STIFFNESS, Settings.DEF_APP_STIFFNESS,
                Settings.APP_DAMPING, Settings.DEF_APP_DAMPING);

        spacer(panel, 14);
        LinearLayout xform = group(panel, "Appli — Origine, Transformation & Fondu");
        selector(xform, "Origine / Direction", Settings.APP_ORIGIN, Settings.ORIGIN_NAMES, Settings.DEF_APP_ORIGIN);
        slider(xform, "Échelle de départ", "Zoom initial de la fenêtre d'application", Settings.APP_ZOOM_SCALE,
                60, 170, 1, Settings.DEF_APP_ZOOM_SCALE, v -> v + "%");
        slider(xform, "Translation X", "Décalage horizontal initial", Settings.APP_TX,
                -150, 150, 2, Settings.DEF_APP_TX, v -> v + " dp");
        slider(xform, "Translation Y", "Décalage vertical initial", Settings.APP_TY,
                -150, 150, 2, Settings.DEF_APP_TY, v -> v + " dp");
        slider(xform, "Rotation initiale", "Légère inclinaison au départ", Settings.APP_ROTATION,
                0, 15, 1, Settings.DEF_APP_ROTATION, v -> v + "°");
        slider(xform, "Opacité initiale", "Transparence au départ", Settings.APP_START_ALPHA,
                0, 100, 5, Settings.DEF_APP_START_ALPHA, v -> v + "%");
        slider(xform, "Vitesse de fondu", "Rapidité d'apparition en opacité", Settings.APP_FADE,
                50, 400, 10, Settings.DEF_APP_FADE, v -> v + "%");

        Button resetSec = actionButton("Réinitialiser la section Appli", DANGER, this.card);
        resetSec.setOnClickListener(v -> {
            Presets.resetAppSection(this.prefs);
            refresh();
            Toast.makeText(this, "Section Appli réinitialisée", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        rlp.topMargin = dp(14);
        panel.addView(resetSec, rlp);

        return panel;
    }

    // ==================== TAB 3: SHADE (QS & NOTIFICATIONS) ====================

    private LinearLayout buildShadePanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout phys = group(panel, "Volet — Physique & Courbe");
        toggle(phys, "Animation des raccourcis rapides (Quick Settings)", Settings.SHADE_QS, Settings.DEF_SHADE_QS);
        toggle(phys, "Animation des notifications", Settings.SHADE_NOTIF, Settings.DEF_SHADE_NOTIF);
        selector(phys, "Modèle d'animation", Settings.SHADE_MODEL, Settings.MODEL_NAMES, Settings.DEF_SHADE_MODEL);
        durationBounceSliders(phys,
                Settings.SHADE_DURATION, Settings.DEF_SHADE_DURATION,
                Settings.SHADE_BOUNCE, Settings.DEF_SHADE_BOUNCE,
                Settings.SHADE_STIFFNESS, Settings.DEF_SHADE_STIFFNESS,
                Settings.SHADE_DAMPING, Settings.DEF_SHADE_DAMPING);

        spacer(panel, 14);
        LinearLayout geom = group(panel, "Volet — Direction & Ordre");
        selector(geom, "Origine / Direction", Settings.SHADE_ORIGIN, Settings.ORIGIN_NAMES, Settings.DEF_SHADE_ORIGIN);
        selector(geom, "Ordre d'apparition", Settings.SHADE_ORDER, Settings.ORDER_NAMES, Settings.DEF_SHADE_ORDER);
        slider(geom, "Décalage (Stagger)", "Délai progressif entre tuiles / cartes", Settings.SHADE_STAGGER,
                0, 120, 2, Settings.DEF_SHADE_STAGGER, v -> v + " ms");

        spacer(panel, 14);
        LinearLayout xform = group(panel, "Volet — Transformation & Fondu");
        slider(xform, "Échelle de départ", "Taille initiale des tuiles et notifications", Settings.SHADE_SCALE,
                50, 160, 1, Settings.DEF_SHADE_SCALE, v -> v + "%");
        slider(xform, "Translation X", "Décalage horizontal initial", Settings.SHADE_TX,
                -150, 150, 2, Settings.DEF_SHADE_TX, v -> v + " dp");
        slider(xform, "Translation Y", "Décalage vertical initial (négatif = depuis le haut)", Settings.SHADE_TY,
                -150, 150, 2, Settings.DEF_SHADE_TY, v -> v + " dp");
        slider(xform, "Rotation initiale", "Légère inclinaison au départ", Settings.SHADE_ROTATION,
                0, 15, 1, Settings.DEF_SHADE_ROTATION, v -> v + "°");
        slider(xform, "Opacité initiale", "Transparence au départ", Settings.SHADE_START_ALPHA,
                0, 100, 5, Settings.DEF_SHADE_START_ALPHA, v -> v + "%");
        slider(xform, "Vitesse de fondu", "Rapidité d'apparition en opacité", Settings.SHADE_FADE,
                50, 400, 10, Settings.DEF_SHADE_FADE, v -> v + "%");

        spacer(panel, 14);
        LinearLayout fx = group(panel, "Volet — Effets spectaculaires");
        slider(fx, "Spirale / Vortex", "Rotation spirale des tuiles et cartes", Settings.SHADE_SPIRAL,
                0, 100, 5, Settings.DEF_SHADE_SPIRAL, v -> v + "%");
        slider(fx, "Vague (Wave Ribbon)", "Ondulation sinusoïdale pendant l'ouverture", Settings.SHADE_WAVE,
                0, 100, 5, Settings.DEF_SHADE_WAVE, v -> v + "%");
        slider(fx, "Perspective 3D", "Basculement 3D (RotationX) des tuiles et notifications", Settings.SHADE_TILT3D,
                0, 45, 2, Settings.DEF_SHADE_TILT3D, v -> v + "°");

        Button resetSec = actionButton("Réinitialiser la section Volet", DANGER, this.card);
        resetSec.setOnClickListener(v -> {
            Presets.resetShadeSection(this.prefs);
            refresh();
            Toast.makeText(this, "Section Volet réinitialisée", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        rlp.topMargin = dp(14);
        panel.addView(resetSec, rlp);

        return panel;
    }

    // ==================== SHARED UI BUILDERS ====================

    private void durationBounceSliders(
            LinearLayout group,
            final String durKey, final int defDur,
            final String bounceKey, final int defBounce,
            final String stiffKey, final int defStiff,
            final String dampKey, final int defDamp
    ) {
        sliderWithHook(group, "Durée", "Durée cible (met à jour la raideur automatiquement)",
                durKey, 80, 1200, 10, defDur, v -> v + " ms",
                v -> {
                    int b = this.prefs.getInt(bounceKey, defBounce);
                    int k = Settings.stiffnessFromDurationAndBounce(v, b);
                    this.prefs.edit()
                            .putInt(durKey, v)
                            .putInt(stiffKey, k)
                            .putString(Settings.ACTIVE_PRESET, "custom_edited")
                            .apply();
                    refresh();
                });

        sliderWithHook(group, "Rebond (Bounce)", "Overshoot (met à jour amortissement & raideur)",
                bounceKey, 0, 100, 1, defBounce, v -> v + "%",
                v -> {
                    int d = this.prefs.getInt(durKey, defDur);
                    int damp = Settings.dampingIntFromBounce(v);
                    int k = Settings.stiffnessFromDurationAndBounce(d, v);
                    this.prefs.edit()
                            .putInt(bounceKey, v)
                            .putInt(dampKey, damp)
                            .putInt(stiffKey, k)
                            .putString(Settings.ACTIVE_PRESET, "custom_edited")
                            .apply();
                    refresh();
                });

        slider(group, "Raideur (Stiffness)", "Tension directe du ressort (Spring)",
                stiffKey, 50, 1200, 10, defStiff, v -> String.valueOf(v));

        slider(group, "Amortissement (Damping ratio)", "Freinage du ressort (< 1.0 = rebond, 1.0 = critique)",
                dampKey, 25, 130, 1, defDamp, v -> String.format(Locale.US, "%.2f", v / 100.0f));
    }

    private void selector(LinearLayout group, String title, final String key, final String[] options, final int def) {
        TextView label = label(title, 15, this.text, true);
        label.setPadding(0, dp(14), 0, dp(6));
        group.addView(label);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        final List<TextView> chips = new ArrayList<>();
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            TextView chip = label(options[i], 13, this.text, true);
            chip.setPadding(dp(12), dp(8), dp(12), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(6);
            chip.setOnClickListener(v -> {
                this.prefs.edit()
                        .putInt(key, idx)
                        .putString(Settings.ACTIVE_PRESET, "custom_edited")
                        .apply();
                refresh();
            });
            chips.add(chip);
            row.addView(chip, lp);
        }
        hsv.addView(row);
        group.addView(hsv);

        this.refreshers.add(() -> {
            int cur = this.prefs.getInt(key, def);
            for (int i = 0; i < chips.size(); i++) {
                boolean sel = (i == cur);
                TextView c = chips.get(i);
                c.setBackground(round(sel ? ACCENT : this.chipBg, dp(14)));
                c.setTextColor(sel ? 0xFFFFFFFF : this.text);
            }
        });
    }

    private void slider(LinearLayout group, String name, String hint, final String key,
                        final int min, final int max, final int step, final int def, final Format format) {
        sliderWithHook(group, name, hint, key, min, max, step, def, format, v ->
                this.prefs.edit()
                        .putInt(key, v)
                        .putString(Settings.ACTIVE_PRESET, "custom_edited")
                        .apply()
        );
    }

    private interface IntConsumer {
        void accept(int v);
    }

    private void sliderWithHook(LinearLayout group, String name, String hint, final String key,
                                final int min, final int max, final int step, final int def,
                                final Format format, final IntConsumer onUserChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, 0);

        TextView label = label(name, 15, this.text, false);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        final TextView value = label("", 15, ACCENT, true);
        row.addView(value);
        group.addView(row);

        TextView h = label(hint, 12, this.secondary, false);
        h.setPadding(0, dp(2), 0, 0);
        group.addView(h);

        final SeekBar bar = new SeekBar(this);
        bar.setMax((max - min) / step);
        bar.setPadding(dp(4), dp(8), dp(4), dp(2));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                int v = min + (step * progress);
                value.setText(format.of(v));
                if (fromUser && !refreshing) {
                    onUserChange.accept(v);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });

        value.setOnLongClickListener(v -> {
            this.prefs.edit().remove(key).apply();
            refresh();
            Toast.makeText(this, name + " réinitialisé", Toast.LENGTH_SHORT).show();
            return true;
        });

        this.refreshers.add(() -> {
            int v = this.prefs.getInt(key, def);
            int clamped = Math.max(min, Math.min(max, v));
            bar.setProgress((clamped - min) / step);
            value.setText(format.of(v));
        });
        group.addView(bar);
    }

    private void toggle(LinearLayout group, String name, final String key, final boolean def) {
        final Switch s = new Switch(this);
        s.setText(name);
        s.setTextColor(this.text);
        s.setTextSize(15.0f);
        s.setPadding(0, dp(8), 0, dp(8));
        s.setOnCheckedChangeListener((b, on) -> {
            if (!refreshing) {
                this.prefs.edit().putBoolean(key, on).apply();
            }
        });
        this.refreshers.add(() -> s.setChecked(this.prefs.getBoolean(key, def)));
        group.addView(s);
    }

    private void refresh() {
        this.refreshing = true;
        try {
            for (Runnable r : this.refreshers) {
                r.run();
            }
        } finally {
            this.refreshing = false;
        }
    }

    private LinearLayout group(LinearLayout root, String name) {
        TextView header = label(name, 13, this.secondary, true);
        header.setPadding(dp(10), dp(4), 0, dp(8));
        root.addView(header);
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setPadding(dp(16), dp(10), dp(16), dp(14));
        g.setBackground(round(this.card, dp(22)));
        root.addView(g);
        return g;
    }

    private Button actionButton(String textStr, int textColor, int bgColor) {
        Button btn = new Button(this);
        btn.setText(textStr);
        btn.setAllCaps(false);
        btn.setTextSize(14.0f);
        btn.setTextColor(textColor);
        btn.setBackground(round(bgColor, dp(16)));
        btn.setMinHeight(dp(46));
        btn.setPadding(dp(12), dp(10), dp(12), dp(10));
        return btn;
    }

    private void spacer(LinearLayout parent, int dpHeight) {
        parent.addView(new View(this), new LinearLayout.LayoutParams(1, dp(dpHeight)));
    }

    private TextView label(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }
        return t;
    }

    private static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private int dp(float v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }
}
