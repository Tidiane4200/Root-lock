package dev.flexy.fontstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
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
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int REQ_PICK_FONT = 101;
    private static final String PREFS_NAME = "font_studio";
    private static final String KEY_ACTIVE_FONT = "active_font_name";
    private static final String STOCK_LABEL = "Police Samsung d'origine";

    private static final String[][] SAMPLE_CHIPS = {
            {"Pangramme", "Voix ambiguë d'un cœur qui, au zéphyr, préfère les jattes de kiwis."},
            {"Messages", "On se retrouve à 19h30 devant le café ? J'arrive dans 5 minutes."},
            {"Chiffres", "0123456789 · 14:35 · 24,90 € · +33 6 12 34 56 78"},
            {"Interface", "Paramètres · Écran de verrouillage · Wi-Fi connecté · Batterie 84%"}
    };

    private static final Map<String, String[]> KNOWN_BUNDLED = new HashMap<>();

    static {
        KNOWN_BUNDLED.put("PlusJakartaSans.ttf", new String[]{"Plus Jakarta Sans", "Géométrique moderne · Élégante"});
        KNOWN_BUNDLED.put("SpaceGrotesk.ttf", new String[]{"Space Grotesk", "Sportive & technique · Caractère"});
        KNOWN_BUNDLED.put("Outfit.ttf", new String[]{"Outfit", "Minimaliste · Épurée"});
        KNOWN_BUNDLED.put("Sora.ttf", new String[]{"Sora", "Futuriste · Ultra-nette"});
        KNOWN_BUNDLED.put("Inter.ttf", new String[]{"Inter", "Clarté maximale · Style iOS / macOS"});
        KNOWN_BUNDLED.put("Manrope.ttf", new String[]{"Manrope", "Arrondie & lisible · Douce"});
    }

    private static final List<String> PREFERRED_ORDER = Arrays.asList(
            "PlusJakartaSans.ttf",
            "Inter.ttf",
            "Manrope.ttf",
            "Outfit.ttf",
            "Sora.ttf",
            "SpaceGrotesk.ttf"
    );

    private static final class FontOption {
        final String id;
        final String name;
        final String tag;
        final String assetPath; // non-null for bundled fonts
        final File localFile;   // non-null for imported fonts
        final Typeface typeface;

        FontOption(String id, String name, String tag, String assetPath, File localFile, Typeface typeface) {
            this.id = id;
            this.name = name;
            this.tag = tag;
            this.assetPath = assetPath;
            this.localFile = localFile;
            this.typeface = typeface;
        }
    }

    // Fluid Lock One UI palette
    private boolean dark;
    private int colorBg;
    private int colorCard;
    private int colorInner;
    private int colorText;
    private int colorSub;
    private int colorStroke;
    private int colorAccent;
    private int colorAccentText;
    private int colorAccentSoft;
    private int colorGreen;
    private int colorGreenSoft;
    private int colorDanger;
    private int colorDangerSoft;

    private SharedPreferences prefs;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final List<FontOption> fonts = new ArrayList<>();
    private FontOption selectedFont;
    private String activeFontName;
    private boolean busy;
    private float textScale = 1.0f;
    private String previewText = SAMPLE_CHIPS[0][1];

    // Header & status views
    private TextView rootPill;
    private TextView activeStatusTv;
    private TextView diagStatusTv;

    // Live preview views
    private TextView previewFontBadge;
    private TextView previewClock;
    private TextView previewDate;
    private TextView previewNotifTitle;
    private TextView previewNotifBody;
    private TextView previewParagraph;
    private TextView sizeLabelTv;
    private EditText customInput;
    private final List<TextView> chipViews = new ArrayList<>();

    // Font list & actions
    private LinearLayout fontListContainer;
    private Button applyBtn;
    private Button exportZipBtn;
    private Button samsungFontsBtn;
    private Button restoreBtn;
    private boolean ksudAvailable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        super.onCreate(savedInstanceState);

        this.prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        this.activeFontName = this.prefs.getString(KEY_ACTIVE_FONT, STOCK_LABEL);

        initTheme();
        loadAvailableFonts();
        if (!this.fonts.isEmpty()) {
            this.selectedFont = this.fonts.get(0);
            for (FontOption opt : this.fonts) {
                if (opt.name.equalsIgnoreCase(this.activeFontName)) {
                    this.selectedFont = opt;
                    break;
                }
            }
        }

        buildUi();
        updatePreview();
        rebuildFontList();
        refreshActiveStatus();
        checkRootAndModuleAsync();
    }

    @Override
    protected void onDestroy() {
        this.io.shutdownNow();
        super.onDestroy();
    }

    private void initTheme() {
        this.dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        this.colorBg = dark ? Color.parseColor("#0B0D12") : Color.parseColor("#F3F5FA");
        this.colorCard = dark ? Color.parseColor("#161A24") : Color.parseColor("#FFFFFF");
        this.colorInner = dark ? Color.parseColor("#1E2433") : Color.parseColor("#F0F3FA");
        this.colorText = dark ? Color.parseColor("#F6F8FC") : Color.parseColor("#111520");
        this.colorSub = dark ? Color.parseColor("#9AA4B8") : Color.parseColor("#5B657A");
        this.colorStroke = dark ? Color.parseColor("#252C3D") : Color.parseColor("#E3E8F2");
        this.colorAccent = Color.parseColor("#2B7BFF");
        this.colorAccentText = dark ? Color.parseColor("#4DA3FF") : Color.parseColor("#1A66E5");
        this.colorAccentSoft = dark ? Color.parseColor("#182942") : Color.parseColor("#E4F0FF");
        this.colorGreen = dark ? Color.parseColor("#30D158") : Color.parseColor("#1F9D45");
        this.colorGreenSoft = dark ? Color.parseColor("#132B1D") : Color.parseColor("#E3F7E9");
        this.colorDanger = dark ? Color.parseColor("#FF453A") : Color.parseColor("#D93025");
        this.colorDangerSoft = dark ? Color.parseColor("#2E1618") : Color.parseColor("#FDECEC");

        try {
            getWindow().setStatusBarColor(this.colorBg);
            getWindow().setNavigationBarColor(this.colorCard);
        } catch (Throwable ignored) {
        }
    }

    private void loadAvailableFonts() {
        this.fonts.clear();
        try {
            String[] files = getAssets().list("fonts");
            if (files != null) {
                List<String> list = new ArrayList<>();
                for (String f : files) {
                    String lower = f.toLowerCase(Locale.ROOT);
                    if (lower.endsWith(".ttf") || lower.endsWith(".otf")) {
                        list.add(f);
                    }
                }
                Collections.sort(list, (a, b) -> {
                    int ia = PREFERRED_ORDER.indexOf(a);
                    int ib = PREFERRED_ORDER.indexOf(b);
                    if (ia >= 0 && ib >= 0) return Integer.compare(ia, ib);
                    if (ia >= 0) return -1;
                    if (ib >= 0) return 1;
                    return a.compareToIgnoreCase(b);
                });

                for (String fileName : list) {
                    String assetPath = "fonts/" + fileName;
                    Typeface tf = null;
                    try {
                        tf = Typeface.createFromAsset(getAssets(), assetPath);
                    } catch (Throwable ignored) {
                    }
                    String[] meta = KNOWN_BUNDLED.get(fileName);
                    String displayName = meta != null ? meta[0] : formatFileName(fileName);
                    String tag = meta != null ? meta[1] : "Police intégrée";
                    this.fonts.add(new FontOption("asset:" + fileName, displayName, tag, assetPath, null, tf));
                }
            }
        } catch (Throwable ignored) {
        }

        // Also load previously imported custom fonts
        File importDir = new File(getFilesDir(), "imported_fonts");
        File[] imported = importDir.listFiles();
        if (imported != null) {
            Arrays.sort(imported, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (File f : imported) {
                if (!f.isFile()) continue;
                try {
                    Typeface tf = Typeface.createFromFile(f);
                    String name = formatFileName(f.getName());
                    this.fonts.add(new FontOption("file:" + f.getName(), name, "Importée (.ttf / .otf)", null, f, tf));
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void buildUi() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(this.colorBg);
        outer.setFitsSystemWindows(true);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(20), dp(18), dp(24));

        // 1. Header
        content.addView(buildHeader());

        // 2. Interactive live preview card
        content.addView(buildPreviewCard());

        // 3. Section header + Import button + Font list
        LinearLayout listHeader = new LinearLayout(this);
        listHeader.setOrientation(LinearLayout.HORIZONTAL);
        listHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lhlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lhlp.topMargin = dp(20);
        lhlp.bottomMargin = dp(10);
        listHeader.setLayoutParams(lhlp);

        TextView sectionTv = makeText("Choisir une police", 14, this.colorSub, true);
        sectionTv.setPadding(dp(4), 0, 0, 0);
        listHeader.addView(sectionTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView countTv = makeText(this.fonts.size() + " disponibles", 12, this.colorSub, false);
        listHeader.addView(countTv);
        content.addView(listHeader);

        // Import custom font button
        Button importBtn = makeButton("+ Importer une police (.ttf / .otf)", this.colorAccentText, this.colorAccentSoft, this.colorStroke);
        importBtn.setOnClickListener(v -> pickCustomFont());
        LinearLayout.LayoutParams impLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        impLp.bottomMargin = dp(12);
        content.addView(importBtn, impLp);

        // Font list container
        this.fontListContainer = new LinearLayout(this);
        this.fontListContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(this.fontListContainer);

        scroll.addView(content);
        outer.addView(scroll, scrollLp);

        // 4. Sticky bottom 1-tap action bar
        outer.addView(buildBottomBar());

        setContentView(outer);
    }

    private View buildHeader() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(16);
        box.setLayoutParams(lp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = makeText("Font Studio", 28, this.colorText, true);
        titleCol.addView(title);

        TextView sub = makeText("Police système One UI en 1 tap", 13, this.colorSub, false);
        sub.setPadding(0, dp(2), 0, 0);
        titleCol.addView(sub);

        this.rootPill = makeText("Vérification…", 11, this.colorAccentText, true);
        this.rootPill.setPadding(dp(11), dp(6), dp(11), dp(6));
        this.rootPill.setBackground(roundRect(this.colorAccentSoft, dp(20), 0, 0));

        row.addView(titleCol);
        row.addView(this.rootPill);
        box.addView(row);

        this.activeStatusTv = makeText("", 12.5f, this.colorSub, false);
        this.activeStatusTv.setPadding(dp(2), dp(8), 0, 0);
        box.addView(this.activeStatusTv);

        this.diagStatusTv = makeText("Diagnostic Root & Montages : vérification…", 11.5f, this.colorSub, false);
        this.diagStatusTv.setPadding(dp(2), dp(3), 0, 0);
        box.addView(this.diagStatusTv);

        return box;
    }

    private View buildPreviewCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(roundRect(this.colorCard, dp(22), dp(1), this.colorStroke));

        // Top row: "Aperçu en direct" + selected font pill
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = makeText("Aperçu en direct", 12, this.colorSub, true);
        topRow.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        this.previewFontBadge = makeText("", 11.5f, this.colorAccentText, true);
        this.previewFontBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        this.previewFontBadge.setBackground(roundRect(this.colorAccentSoft, dp(14), 0, 0));
        topRow.addView(this.previewFontBadge);
        card.addView(topRow);

        // Mini Clock preview
        LinearLayout clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.CENTER_HORIZONTAL);
        clockBox.setPadding(0, dp(12), 0, dp(12));

        this.previewClock = makeText("09:41", 44, this.colorText, true);
        this.previewClock.setIncludeFontPadding(false);
        clockBox.addView(this.previewClock);

        this.previewDate = makeText("Jeudi 17 déc. · 84%", 13, this.colorSub, false);
        this.previewDate.setPadding(0, dp(3), 0, 0);
        clockBox.addView(this.previewDate);
        card.addView(clockBox);

        // Mini Notification preview
        LinearLayout notif = new LinearLayout(this);
        notif.setOrientation(LinearLayout.HORIZONTAL);
        notif.setGravity(Gravity.CENTER_VERTICAL);
        notif.setPadding(dp(12), dp(10), dp(12), dp(10));
        notif.setBackground(roundRect(this.colorInner, dp(16), 0, 0));

        TextView notifIcon = makeText("M", 13, Color.WHITE, true);
        notifIcon.setGravity(Gravity.CENTER);
        notifIcon.setBackground(roundRect(this.colorAccent, dp(16), 0, 0));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(32), dp(32));
        iconLp.rightMargin = dp(10);
        notif.addView(notifIcon, iconLp);

        LinearLayout notifTextCol = new LinearLayout(this);
        notifTextCol.setOrientation(LinearLayout.VERTICAL);
        notifTextCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        this.previewNotifTitle = makeText("Messages · À l'instant", 12, this.colorText, true);
        notifTextCol.addView(this.previewNotifTitle);

        this.previewNotifBody = makeText("Ta nouvelle police One UI est ultra fluide.", 13, this.colorSub, false);
        this.previewNotifBody.setPadding(0, dp(2), 0, 0);
        notifTextCol.addView(this.previewNotifBody);
        notif.addView(notifTextCol);

        LinearLayout.LayoutParams notifLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        notifLp.bottomMargin = dp(12);
        card.addView(notif, notifLp);

        // Paragraph preview
        this.previewParagraph = makeText(this.previewText, 14.5f, this.colorText, false);
        this.previewParagraph.setLineSpacing(0f, 1.25f);
        this.previewParagraph.setPadding(dp(4), dp(2), dp(4), dp(12));
        card.addView(this.previewParagraph);

        // Divider
        View divider = new View(this);
        divider.setBackgroundColor(this.colorStroke);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.bottomMargin = dp(12);
        card.addView(divider, divLp);

        // Text size slider
        LinearLayout sizeRow = new LinearLayout(this);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        sizeRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView sizeTitle = makeText("Taille du texte", 12, this.colorSub, true);
        sizeRow.addView(sizeTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        this.sizeLabelTv = makeText("100%", 12, this.colorAccentText, true);
        sizeRow.addView(this.sizeLabelTv);
        card.addView(sizeRow);

        SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(65); // 75% to 140%
        sizeSeek.setProgress(25); // 100%
        sizeSeek.setPadding(dp(4), dp(6), dp(4), dp(10));
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int pct = 75 + progress;
                textScale = pct / 100f;
                sizeLabelTv.setText(pct + "%");
                applyPreviewSizes();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        card.addView(sizeSeek);

        // Quick sample chips
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        this.chipViews.clear();

        for (int i = 0; i < SAMPLE_CHIPS.length; i++) {
            final int index = i;
            TextView chip = makeText(SAMPLE_CHIPS[i][0], 12, this.colorSub, true);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(roundRect(this.colorInner, dp(14), 0, 0));
            chip.setOnClickListener(v -> {
                this.previewText = SAMPLE_CHIPS[index][1];
                this.customInput.setText("");
                this.previewParagraph.setText(this.previewText);
                highlightChip(index);
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(8);
            chipRow.addView(chip, clp);
            this.chipViews.add(chip);
        }
        chipScroll.addView(chipRow);
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cslp.bottomMargin = dp(10);
        card.addView(chipScroll, cslp);
        highlightChip(0);

        // Custom text input
        this.customInput = new EditText(this);
        this.customInput.setHint("Écrire un texte personnalisé…");
        this.customInput.setHintTextColor(this.colorSub);
        this.customInput.setTextColor(this.colorText);
        this.customInput.setTextSize(13.5f);
        this.customInput.setSingleLine(true);
        this.customInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        this.customInput.setBackground(roundRect(this.colorInner, dp(12), dp(1), this.colorStroke));
        this.customInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String typed = s == null ? "" : s.toString().trim();
                if (!typed.isEmpty()) {
                    previewParagraph.setText(typed);
                    highlightChip(-1);
                } else {
                    previewParagraph.setText(previewText);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        card.addView(this.customInput);

        return card;
    }

    private View buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(this.colorCard);
        bar.setPadding(dp(18), dp(12), dp(18), dp(16));

        View topLine = new View(this);
        topLine.setBackgroundColor(this.colorStroke);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lineLp.bottomMargin = dp(12);
        bar.addView(topLine, lineLp);

        this.applyBtn = makeButton("Appliquer cette police", Color.WHITE, this.colorAccent, 0);
        this.applyBtn.setTextSize(15);
        this.applyBtn.setTypeface(Typeface.DEFAULT_BOLD);
        this.applyBtn.setOnClickListener(v -> applySelectedFont());
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        alp.bottomMargin = dp(8);
        bar.addView(this.applyBtn, alp);

        LinearLayout toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trlp.bottomMargin = dp(8);
        toolsRow.setLayoutParams(trlp);

        this.exportZipBtn = makeButton("📦 Exporter ZIP KernelSU / Magisk", this.colorAccentText, this.colorAccentSoft, this.colorStroke);
        this.exportZipBtn.setTextSize(12f);
        this.exportZipBtn.setSingleLine(false);
        this.exportZipBtn.setMaxLines(2);
        this.exportZipBtn.setOnClickListener(v -> exportSelectedFontZip());
        LinearLayout.LayoutParams zlp = new LinearLayout.LayoutParams(0, dp(46), 1.25f);
        zlp.rightMargin = dp(8);
        toolsRow.addView(this.exportZipBtn, zlp);

        this.samsungFontsBtn = makeButton("⚙️ Polices Samsung", this.colorText, this.colorInner, this.colorStroke);
        this.samsungFontsBtn.setTextSize(12.5f);
        this.samsungFontsBtn.setSingleLine(false);
        this.samsungFontsBtn.setMaxLines(2);
        this.samsungFontsBtn.setOnClickListener(v -> openSamsungFontSettings());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(46), 0.95f);
        toolsRow.addView(this.samsungFontsBtn, slp);

        bar.addView(toolsRow);

        this.restoreBtn = makeButton("Police Samsung d'origine", this.colorDanger, this.colorDangerSoft, 0);
        this.restoreBtn.setTextSize(13.5f);
        this.restoreBtn.setOnClickListener(v -> restoreStockFont());
        bar.addView(this.restoreBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        return bar;
    }

    private void highlightChip(int activeIndex) {
        for (int i = 0; i < this.chipViews.size(); i++) {
            TextView chip = this.chipViews.get(i);
            boolean selected = (i == activeIndex);
            chip.setTextColor(selected ? this.colorAccentText : this.colorSub);
            chip.setBackground(roundRect(selected ? this.colorAccentSoft : this.colorInner, dp(14), 0, 0));
        }
    }

    private void updatePreview() {
        Typeface tf = this.selectedFont != null ? this.selectedFont.typeface : null;
        String name = this.selectedFont != null ? this.selectedFont.name : STOCK_LABEL;
        this.previewFontBadge.setText(name);

        if (tf != null) {
            this.previewClock.setTypeface(tf, Typeface.BOLD);
            this.previewDate.setTypeface(tf, Typeface.NORMAL);
            this.previewNotifTitle.setTypeface(tf, Typeface.BOLD);
            this.previewNotifBody.setTypeface(tf, Typeface.NORMAL);
            this.previewParagraph.setTypeface(tf, Typeface.NORMAL);
        } else {
            this.previewClock.setTypeface(Typeface.DEFAULT_BOLD);
            this.previewDate.setTypeface(Typeface.DEFAULT);
            this.previewNotifTitle.setTypeface(Typeface.DEFAULT_BOLD);
            this.previewNotifBody.setTypeface(Typeface.DEFAULT);
            this.previewParagraph.setTypeface(Typeface.DEFAULT);
        }
        applyPreviewSizes();
    }

    private void applyPreviewSizes() {
        this.previewClock.setTextSize(44f * this.textScale);
        this.previewDate.setTextSize(13f * this.textScale);
        this.previewNotifTitle.setTextSize(12f * this.textScale);
        this.previewNotifBody.setTextSize(13f * this.textScale);
        this.previewParagraph.setTextSize(14.5f * this.textScale);
    }

    private void rebuildFontList() {
        this.fontListContainer.removeAllViews();
        for (FontOption opt : this.fonts) {
            this.fontListContainer.addView(buildFontItem(opt));
        }
    }

    private View buildFontItem(final FontOption opt) {
        boolean isSelected = this.selectedFont != null && this.selectedFont.id.equals(opt.id);
        boolean isActive = opt.name.equalsIgnoreCase(this.activeFontName);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(15), dp(13), dp(15), dp(13));
        row.setBackground(roundRect(
                this.colorCard,
                dp(18),
                isSelected ? dp(2) : dp(1),
                isSelected ? this.colorAccent : this.colorStroke
        ));

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(10);
        row.setLayoutParams(rlp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Title line + optional Active pill
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView nameTv = makeText(opt.name, 17, this.colorText, true);
        if (opt.typeface != null) {
            nameTv.setTypeface(opt.typeface, Typeface.BOLD);
        }
        nameRow.addView(nameTv);

        if (isActive) {
            TextView activeBadge = makeText("Active", 10.5f, this.colorGreen, true);
            activeBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
            activeBadge.setBackground(roundRect(this.colorGreenSoft, dp(10), 0, 0));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = dp(8);
            nameRow.addView(activeBadge, blp);
        }
        info.addView(nameRow);

        TextView tagTv = makeText(opt.tag, 12, this.colorSub, false);
        tagTv.setPadding(0, dp(2), 0, dp(5));
        info.addView(tagTv);

        TextView sampleTv = makeText("Aa Bb Cc · 09:41 · Élégance & clarté", 13.5f, this.colorText, false);
        if (opt.typeface != null) {
            sampleTv.setTypeface(opt.typeface, Typeface.NORMAL);
        }
        sampleTv.setAlpha(0.85f);
        info.addView(sampleTv);

        row.addView(info);

        // Selection indicator circle
        TextView check = makeText(isSelected ? "✓" : "", 13, Color.WHITE, true);
        check.setGravity(Gravity.CENTER);
        check.setBackground(roundRect(
                isSelected ? this.colorAccent : Color.TRANSPARENT,
                dp(13),
                isSelected ? 0 : dp(2),
                isSelected ? 0 : this.colorStroke
        ));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(26), dp(26));
        clp.leftMargin = dp(12);
        row.addView(check, clp);

        row.setOnClickListener(v -> {
            this.selectedFont = opt;
            updatePreview();
            rebuildFontList();
        });

        return row;
    }

    private void refreshActiveStatus() {
        this.activeStatusTv.setText("Police active : " + this.activeFontName);
    }

    private void checkRootAndModuleAsync() {
        this.io.execute(() -> {
            FontApplier.DiagnosticInfo diag = FontApplier.checkDiagnostic();
            this.mainHandler.post(() -> applyDiagnosticToUi(diag));
        });
    }

    private void applyDiagnosticToUi(FontApplier.DiagnosticInfo diag) {
        this.ksudAvailable = diag.ksudAvailable;
        if (diag.hasRoot) {
            boolean ready = diag.globalNsActive || diag.ksudAvailable;
            String pillLabel = diag.ksudAvailable
                    ? (diag.globalNsActive ? "KSU + Root global" : "KernelSU prêt")
                    : (diag.globalNsActive ? "Root global prêt" : "Root isolé");
            this.rootPill.setText(pillLabel);
            this.rootPill.setTextColor(ready ? this.colorGreen : this.colorDanger);
            this.rootPill.setBackground(roundRect(ready ? this.colorGreenSoft : this.colorDangerSoft, dp(20), 0, 0));

            String resolved = (diag.installedFontName != null && !diag.installedFontName.isEmpty())
                    ? diag.installedFontName
                    : STOCK_LABEL;
            this.activeFontName = resolved;
            this.prefs.edit().putString(KEY_ACTIVE_FONT, resolved).apply();
            refreshActiveStatus();
            rebuildFontList();

            String ksudTag = diag.ksudAvailable ? "ksud ✓ · " : "";
            if (diag.globalNsActive) {
                this.diagStatusTv.setText("Diagnostic Root & Montages : " + ksudTag + "Namespace global ("
                        + diag.nsMethod + ") · " + diag.mountedCount + " police(s) dans /proc/1/mounts");
                this.diagStatusTv.setTextColor((diag.mountedCount > 0 || diag.ksudAvailable) ? this.colorGreen : this.colorSub);
            } else {
                this.diagStatusTv.setText("Diagnostic Root & Montages : " + ksudTag + "Namespace isolé · "
                        + diag.mountedCount + " dans /proc/1/mounts");
                this.diagStatusTv.setTextColor(diag.ksudAvailable ? this.colorAccentText : this.colorDanger);
            }
        } else {
            this.rootPill.setText("Root requis");
            this.rootPill.setTextColor(this.colorDanger);
            this.rootPill.setBackground(roundRect(this.colorDangerSoft, dp(20), 0, 0));
            this.diagStatusTv.setText("Diagnostic Root & Montages : Accès root indisponible (Export ZIP disponible)");
            this.diagStatusTv.setTextColor(this.colorDanger);
        }
    }

    private void applySelectedFont() {
        if (this.busy) return;
        if (this.selectedFont == null) {
            Toast.makeText(this, "Sélectionnez d'abord une police.", Toast.LENGTH_SHORT).show();
            return;
        }

        final FontOption target = this.selectedFont;
        setBusy(true, "Application de " + target.name + "…");

        this.io.execute(() -> {
            File tmpCache = null;
            try {
                File sourceFile;
                if (target.localFile != null) {
                    sourceFile = target.localFile;
                } else {
                    try (InputStream in = getAssets().open(target.assetPath)) {
                        tmpCache = FontApplier.copyStreamToCache(this, in, "pending_font.ttf");
                    }
                    sourceFile = tmpCache;
                }

                FontApplier.ApplyResult res = FontApplier.applyFontFile(sourceFile, target.name);
                FontApplier.DiagnosticInfo diag = FontApplier.checkDiagnostic();
                if (tmpCache != null) {
                    //noinspection ResultOfMethodCallIgnored
                    tmpCache.delete();
                }

                this.mainHandler.post(() -> {
                    setBusy(false, null);
                    applyDiagnosticToUi(diag);
                    if (res.success) {
                        this.activeFontName = target.name;
                        this.prefs.edit().putString(KEY_ACTIVE_FONT, target.name).apply();
                        refreshActiveStatus();
                        rebuildFontList();

                        StringBuilder msg = new StringBuilder();
                        msg.append(target.name).append(" est prête !\n\n");
                        if (res.diagnostic != null && !res.diagnostic.isEmpty()) {
                            msg.append(res.diagnostic).append("\n\n");
                        }
                        if (res.mountedCount > 0) {
                            msg.append("Effectuez un rapide Soft Reboot (ou un redémarrage complet si KernelSU vient d'installer le module) pour l'afficher partout dans One UI.");
                        } else {
                            msg.append("Le module KernelSU Next a été installé nativement : redémarrez le téléphone pour appliquer la police partout dans One UI.");
                        }
                        showSoftRebootDialog("Police appliquée !", msg.toString());
                    } else {
                        showErrorDialog("Échec du montage global", res.error);
                    }
                });
            } catch (Throwable t) {
                if (tmpCache != null) {
                    //noinspection ResultOfMethodCallIgnored
                    tmpCache.delete();
                }
                this.mainHandler.post(() -> {
                    setBusy(false, null);
                    showErrorDialog("Erreur", "Impossible d'appliquer la police : " + t.getMessage());
                });
            }
        });
    }

    private void restoreStockFont() {
        if (this.busy) return;
        setBusy(true, "Restauration…");

        this.io.execute(() -> {
            FontApplier.ApplyResult res = FontApplier.restoreStockFont();
            FontApplier.DiagnosticInfo diag = FontApplier.checkDiagnostic();
            this.mainHandler.post(() -> {
                setBusy(false, null);
                applyDiagnosticToUi(diag);
                if (res.success) {
                    this.activeFontName = STOCK_LABEL;
                    this.prefs.edit().putString(KEY_ACTIVE_FONT, STOCK_LABEL).apply();
                    refreshActiveStatus();
                    rebuildFontList();
                    showSoftRebootDialog(
                            "Police d'origine restaurée",
                            "Le module de police Fluid Lock a été supprimé et les montages ont été retirés.\n\n"
                                    + "Effectuez un Soft Reboot pour retrouver la police Samsung d'origine partout."
                    );
                } else {
                    showErrorDialog("Échec de la restauration", res.error);
                }
            });
        });
    }

    private void exportSelectedFontZip() {
        if (this.busy) return;
        if (this.selectedFont == null) {
            Toast.makeText(this, "Sélectionnez d'abord une police.", Toast.LENGTH_SHORT).show();
            return;
        }

        final FontOption target = this.selectedFont;
        setBusy(true, "Création du ZIP…");

        this.io.execute(() -> {
            File tmpCache = null;
            try {
                File sourceFile;
                if (target.localFile != null) {
                    sourceFile = target.localFile;
                } else {
                    try (InputStream in = getAssets().open(target.assetPath)) {
                        tmpCache = FontApplier.copyStreamToCache(this, in, "pending_zip_font.ttf");
                    }
                    sourceFile = tmpCache;
                }

                FontApplier.ExportZipResult res = FontApplier.exportKsuModuleZip(this, sourceFile, target.name);
                if (tmpCache != null) {
                    //noinspection ResultOfMethodCallIgnored
                    tmpCache.delete();
                }

                this.mainHandler.post(() -> {
                    setBusy(false, null);
                    if (res.success) {
                        showZipExportedDialog(target.name, res);
                    } else {
                        showErrorDialog("Échec de l'export ZIP", res.error);
                    }
                });
            } catch (Throwable t) {
                if (tmpCache != null) {
                    //noinspection ResultOfMethodCallIgnored
                    tmpCache.delete();
                }
                this.mainHandler.post(() -> {
                    setBusy(false, null);
                    showErrorDialog("Erreur", "Impossible de créer le ZIP : " + t.getMessage());
                });
            }
        });
    }

    private void showZipExportedDialog(String fontName, FontApplier.ExportZipResult res) {
        String message = "Module KernelSU / Magisk créé pour " + fontName + " :\n\n"
                + res.savedPath + "\n\n"
                + "Ouvrez KernelSU Next ou Magisk → Modules → Installer depuis le stockage, sélectionnez ce ZIP, puis redémarrez.";

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("ZIP KernelSU / Magisk prêt !")
                .setMessage(message)
                .setNegativeButton("Fermer", null);

        if (this.ksudAvailable && res.zipFile != null) {
            builder.setPositiveButton("Flasher via ksud", (d, w) -> flashZipViaKsud(fontName, res.zipFile));
        } else {
            builder.setPositiveButton("OK", null);
        }
        builder.show();
    }

    private void flashZipViaKsud(String fontName, File zipFile) {
        if (this.busy) return;
        setBusy(true, "Installation ksud…");
        this.io.execute(() -> {
            FontApplier.ExecResult res = FontApplier.installKsuModuleZip(zipFile);
            FontApplier.DiagnosticInfo diag = FontApplier.checkDiagnostic();
            this.mainHandler.post(() -> {
                setBusy(false, null);
                applyDiagnosticToUi(diag);
                if (res.exitCode == 0) {
                    this.activeFontName = fontName;
                    this.prefs.edit().putString(KEY_ACTIVE_FONT, fontName).apply();
                    refreshActiveStatus();
                    rebuildFontList();
                    showSoftRebootDialog(
                            "Module flashé via ksud !",
                            fontName + " a été installé nativement via KernelSU Next (ksud).\n\n"
                                    + "Redémarrez le téléphone pour que KernelSU monte la police sur tout One UI."
                    );
                } else {
                    showErrorDialog("Échec ksud module install",
                            res.output != null && !res.output.isEmpty() ? res.output : "Code de sortie " + res.exitCode);
                }
            });
        });
    }

    private void openSamsungFontSettings() {
        Intent[] candidates = new Intent[]{
                new Intent("com.samsung.settings.FONT_STYLE"),
                new Intent().setClassName("com.android.settings", "com.samsung.android.settings.display.FontPreview"),
                new Intent().setClassName("com.android.settings", "com.android.settings.Settings$FontPreviewActivity"),
                new Intent(Settings.ACTION_DISPLAY_SETTINGS)
        };
        for (Intent intent : candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return;
            } catch (Throwable ignored) {
            }
        }
        Toast.makeText(this, "Impossible d'ouvrir les paramètres de police Samsung.", Toast.LENGTH_SHORT).show();
    }

    private void setBusy(boolean isBusy, String statusText) {
        this.busy = isBusy;
        this.applyBtn.setEnabled(!isBusy);
        this.exportZipBtn.setEnabled(!isBusy);
        this.restoreBtn.setEnabled(!isBusy);
        this.applyBtn.setAlpha(isBusy ? 0.65f : 1.0f);
        this.exportZipBtn.setAlpha(isBusy ? 0.65f : 1.0f);
        this.restoreBtn.setAlpha(isBusy ? 0.65f : 1.0f);
        this.applyBtn.setText(isBusy && statusText != null ? statusText : "Appliquer cette police");
    }

    private void showSoftRebootDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Soft Reboot (appliquer partout)", (d, w) -> {
                    Toast.makeText(this, "Soft Reboot en cours…", Toast.LENGTH_SHORT).show();
                    this.io.execute(FontApplier::softReboot);
                })
                .setNegativeButton("Plus tard", null)
                .show();
    }

    private void showErrorDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message != null ? message : "Erreur inconnue")
                .setPositiveButton("OK", null)
                .show();
    }

    private void pickCustomFont() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQ_PICK_FONT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_FONT || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        Toast.makeText(this, "Importation de la police…", Toast.LENGTH_SHORT).show();

        this.io.execute(() -> {
            try {
                String rawName = queryDisplayName(uri);
                if (rawName == null || rawName.trim().isEmpty()) {
                    rawName = "CustomFont.ttf";
                }
                String safeFileName = rawName.replaceAll("[^a-zA-Z0-9._-]", "_");
                String lower = safeFileName.toLowerCase(Locale.ROOT);
                if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) {
                    safeFileName = safeFileName + ".ttf";
                }

                File importDir = new File(getFilesDir(), "imported_fonts");
                if (!importDir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    importDir.mkdirs();
                }
                File outFile = new File(importDir, safeFileName);
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream fos = new FileOutputStream(outFile)) {
                    if (in == null) throw new IllegalStateException("Fichier illisible.");
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) >= 0) {
                        if (n > 0) fos.write(buf, 0, n);
                    }
                }

                if (!FontApplier.isLikelyFontFile(outFile)) {
                    //noinspection ResultOfMethodCallIgnored
                    outFile.delete();
                    throw new IllegalArgumentException("Ce fichier n'est pas une police .ttf ou .otf valide.");
                }

                Typeface tf = Typeface.createFromFile(outFile);
                String displayName = formatFileName(rawName);
                FontOption importedOpt = new FontOption(
                        "file:" + outFile.getName(),
                        displayName,
                        "Importée (.ttf / .otf)",
                        null,
                        outFile,
                        tf
                );

                this.mainHandler.post(() -> {
                    // Replace if same id already exists
                    for (int i = 0; i < this.fonts.size(); i++) {
                        if (this.fonts.get(i).id.equals(importedOpt.id)) {
                            this.fonts.remove(i);
                            break;
                        }
                    }
                    this.fonts.add(0, importedOpt);
                    this.selectedFont = importedOpt;
                    updatePreview();
                    rebuildFontList();
                    Toast.makeText(this, displayName + " importée — prête à appliquer !", Toast.LENGTH_SHORT).show();
                });
            } catch (Throwable t) {
                this.mainHandler.post(() -> showErrorDialog(
                        "Importation impossible",
                        "Impossible d'importer ce fichier : " + t.getMessage()
                ));
            }
        });
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Throwable ignored) {
        }
        String last = uri.getLastPathSegment();
        if (last != null) {
            int slash = last.lastIndexOf('/');
            return slash >= 0 ? last.substring(slash + 1) : last;
        }
        return null;
    }

    private static String formatFileName(String fileName) {
        String base = fileName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        base = base.replace('_', ' ').replace('-', ' ').trim();
        return base.isEmpty() ? "Police personnalisée" : base;
    }

    private Button makeButton(String label, int textColor, int bgColor, int strokeColor) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14);
        btn.setTextColor(textColor);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(roundRect(bgColor, dp(15), strokeColor != 0 ? dp(1) : 0, strokeColor));
        btn.setPadding(dp(14), dp(8), dp(14), dp(8));
        btn.setStateListAnimator(null);
        return btn;
    }

    private TextView makeText(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    private static GradientDrawable roundRect(int fillColor, float radius, int strokeWidth, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(radius);
        if (strokeWidth > 0 && strokeColor != 0) {
            d.setStroke(strokeWidth, strokeColor);
        }
        return d;
    }

    private int dp(float v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }
}
