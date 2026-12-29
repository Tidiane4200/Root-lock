package dev.flexy.folderflow;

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
    private final List<View> shapeCards = new ArrayList<>();
    private final List<TextView> shapeChecks = new ArrayList<>();
    private final List<View> styleCards = new ArrayList<>();
    private final List<TextView> styleChecks = new ArrayList<>();
    private LinearLayout folderPreviewBox;
    private TextView previewMetaLabel;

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
        colorBg = dark ? Color.parseColor("#0D1014") : Color.parseColor("#F4F6F9");
        colorCard = dark ? Color.parseColor("#181D24") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F4F7FA") : Color.parseColor("#13171D");
        colorSub = dark ? Color.parseColor("#98A4B3") : Color.parseColor("#5C6673");
        colorAccent = Color.parseColor("#10B981");
        colorSelected = dark ? Color.parseColor("#14332A") : Color.parseColor("#E3F9F1");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(36));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("FolderFlow");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Formes sur mesure Liquid Glass & animations 3D organiques pour One UI Home");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Interactive animated folder preview box (shows BOTH shape & animation)
        LinearLayout previewWrapper = makeCard();
        previewWrapper.setGravity(Gravity.CENTER_HORIZONTAL);
        previewWrapper.setPadding(dp(16), dp(18), dp(16), dp(14));

        FrameLayout stage = new FrameLayout(this);
        stage.setClipChildren(false);
        stage.setClipToPadding(false);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(184));
        stage.setLayoutParams(stLp);

        folderPreviewBox = buildFolderPreviewCard(dark);
        FrameLayout.LayoutParams fpLp = new FrameLayout.LayoutParams(dp(156), dp(156));
        fpLp.gravity = Gravity.CENTER;
        folderPreviewBox.setLayoutParams(fpLp);
        stage.addView(folderPreviewBox);
        previewWrapper.addView(stage);

        previewMetaLabel = new TextView(this);
        previewMetaLabel.setTextSize(12);
        previewMetaLabel.setTypeface(Typeface.DEFAULT_BOLD);
        previewMetaLabel.setTextColor(colorAccent);
        previewMetaLabel.setGravity(Gravity.CENTER);
        previewMetaLabel.setPadding(0, dp(4), 0, dp(2));
        previewWrapper.addView(previewMetaLabel);

        TextView hint = new TextView(this);
        hint.setText("Appuie sur le dossier pour tester la forme et l'animation d'ouverture");
        hint.setTextSize(11);
        hint.setTextColor(colorSub);
        hint.setGravity(Gravity.CENTER);
        previewWrapper.addView(hint);

        previewWrapper.setOnClickListener(v -> playPreview());
        root.addView(previewWrapper);

        // Master toggle
        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow(
                "Activer FolderFlow",
                "Applique la forme personnalisée et l'animation sur les dossiers ouverts",
                cfg.enabled,
                checked -> {
                    cfg.enabled = checked;
                    cfg.save(this);
                    applyPreviewShapeOnly();
                }));
        root.addView(mainCard);

        // Folder Shapes (0..5)
        root.addView(makeSectionTitle("Forme du dossier"));
        LinearLayout shapesBox = makeCard();
        shapesBox.setPadding(dp(10), dp(10), dp(10), dp(10));
        for (int i = 0; i < Settings.SHAPE_NAMES.length; i++) {
            final int idx = i;
            LinearLayout row = buildOptionRow(Settings.SHAPE_NAMES[i], Settings.SHAPE_DESCS[i], shapeCards, shapeChecks);
            row.setOnClickListener(v -> {
                cfg.shape = idx;
                cfg.save(this);
                refreshShapeSelection();
                playPreview();
            });
            shapesBox.addView(row);
        }
        root.addView(shapesBox);
        refreshShapeSelection();

        // Organic Animation Styles (0..5)
        root.addView(makeSectionTitle("Style d'ouverture de dossier"));
        LinearLayout stylesBox = makeCard();
        stylesBox.setPadding(dp(10), dp(10), dp(10), dp(10));
        for (int i = 0; i < Settings.STYLE_NAMES.length; i++) {
            final int idx = i;
            LinearLayout row = buildOptionRow(Settings.STYLE_NAMES[i], Settings.STYLE_DESCS[i], styleCards, styleChecks);
            row.setOnClickListener(v -> {
                cfg.style = idx;
                cfg.save(this);
                refreshStyleSelection();
                playPreview();
            });
            stylesBox.addView(row);
        }
        root.addView(stylesBox);
        refreshStyleSelection();

        // Tuning
        root.addView(makeSectionTitle("Durée & Rebond"));
        LinearLayout tuningCard = makeCard();

        final TextView durLabel = new TextView(this);
        durLabel.setText("Durée de l'animation : " + cfg.durationMs + " ms");
        durLabel.setTextSize(14);
        durLabel.setTypeface(Typeface.DEFAULT_BOLD);
        durLabel.setTextColor(colorText);
        durLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(durLabel);

        SeekBar durSeek = new SeekBar(this);
        durSeek.setMax(470); // 180..650
        durSeek.setProgress(cfg.durationMs - 180);
        durSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = 180 + progress;
                durLabel.setText("Durée de l'animation : " + val + " ms");
                if (fromUser) {
                    cfg.durationMs = val;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                playPreview();
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(16);
        durSeek.setLayoutParams(slp);
        tuningCard.addView(durSeek);

        final TextView bounceLabel = new TextView(this);
        bounceLabel.setText("Rebond élastique : " + cfg.bounce + "%");
        bounceLabel.setTextSize(14);
        bounceLabel.setTypeface(Typeface.DEFAULT_BOLD);
        bounceLabel.setTextColor(colorText);
        bounceLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(bounceLabel);

        SeekBar bounceSeek = new SeekBar(this);
        bounceSeek.setMax(100);
        bounceSeek.setProgress(cfg.bounce);
        bounceSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                bounceLabel.setText("Rebond élastique : " + progress + "%");
                if (fromUser) {
                    cfg.bounce = progress;
                    cfg.save(SettingsActivity.this);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                playPreview();
            }
        });
        tuningCard.addView(bounceSeek);
        root.addView(tuningCard);

        TextView tip = new TextView(this);
        tip.setText("Active le module dans LSPosed (scope : One UI Home), puis redémarre One UI Home une fois. Les formes et animations s'appliquent ensuite en direct !");
        tip.setTextSize(12);
        tip.setTextColor(colorSub);
        tip.setPadding(dp(4), dp(8), dp(4), 0);
        root.addView(tip);

        setContentView(scroll);

        // Apply initial shape once laid out
        folderPreviewBox.post(this::applyPreviewShapeOnly);
    }

    private void applyPreviewShapeOnly() {
        updatePreviewMeta();
        if (folderPreviewBox != null) {
            FolderFlowHook.applyFolderShape(folderPreviewBox, cfg);
        }
    }

    private void playPreview() {
        updatePreviewMeta();
        if (folderPreviewBox != null) {
            FolderFlowHook.applyFolderShape(folderPreviewBox, cfg);
            FolderFlowHook.animateFolderOpen(folderPreviewBox, cfg);
        }
    }

    private void updatePreviewMeta() {
        if (previewMetaLabel != null) {
            previewMetaLabel.setText(Settings.SHAPE_NAMES[cfg.shape] + "  •  " + Settings.STYLE_NAMES[cfg.style]);
        }
    }

    private LinearLayout buildOptionRow(String name, String desc, List<View> cards, List<TextView> checks) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(6);
        row.setLayoutParams(rlp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView nameTv = new TextView(this);
        nameTv.setText(name);
        nameTv.setTextSize(15);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setTextColor(colorText);
        textCol.addView(nameTv);

        TextView descTv = new TextView(this);
        descTv.setText(desc);
        descTv.setTextSize(12);
        descTv.setTextColor(colorSub);
        descTv.setPadding(0, dp(2), dp(8), 0);
        textCol.addView(descTv);

        TextView check = new TextView(this);
        check.setText("●");
        check.setTextSize(18);
        check.setGravity(Gravity.CENTER);

        row.addView(textCol);
        row.addView(check);

        cards.add(row);
        checks.add(check);
        return row;
    }

    private LinearLayout buildFolderPreviewCard(boolean dark) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(16), dp(16), dp(16), dp(16));

        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                dark
                        ? new int[] { Color.parseColor("#2A3544"), Color.parseColor("#1A222D") }
                        : new int[] { Color.parseColor("#E8EFF8"), Color.parseColor("#D5E1F0") });
        bg.setCornerRadius(dp(28));
        box.setBackground(bg);

        int[] iconColors = new int[] {
                Color.parseColor("#3B82F6"), Color.parseColor("#10B981"), Color.parseColor("#F59E0B"),
                Color.parseColor("#EC4899"), Color.parseColor("#8B5CF6"), Color.parseColor("#06B6D4"),
                Color.parseColor("#EF4444"), Color.parseColor("#14B8A6"), Color.parseColor("#6366F1")
        };

        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            for (int c = 0; c < 3; c++) {
                View icon = new View(this);
                GradientDrawable id = new GradientDrawable();
                id.setCornerRadius(dp(9));
                id.setColor(iconColors[r * 3 + c]);
                icon.setBackground(id);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(28), dp(28));
                ilp.setMargins(dp(4), dp(4), dp(4), dp(4));
                icon.setLayoutParams(ilp);
                row.addView(icon);
            }
            box.addView(row);
        }

        return box;
    }

    private void refreshShapeSelection() {
        refreshSelection(shapeCards, shapeChecks, cfg.shape);
    }

    private void refreshStyleSelection() {
        refreshSelection(styleCards, styleChecks, cfg.style);
    }

    private void refreshSelection(List<View> cards, List<TextView> checks, int selectedIdx) {
        for (int i = 0; i < cards.size(); i++) {
            boolean sel = (i == selectedIdx);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(sel ? colorSelected : Color.TRANSPARENT);
            if (sel) bg.setStroke(dp(1), colorAccent);
            cards.get(i).setBackground(bg);
            checks.get(i).setText(sel ? "●" : "○");
            checks.get(i).setTextColor(sel ? colorAccent : colorSub);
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
