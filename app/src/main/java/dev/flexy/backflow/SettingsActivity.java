package dev.flexy.backflow;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public final class SettingsActivity extends Activity {
    private Settings cfg;
    private final List<View> styleCards = new ArrayList<>();
    private final List<TextView> styleChecks = new ArrayList<>();
    private final List<View> colorChips = new ArrayList<>();
    private BackPreviewView previewView;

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
        colorBg = dark ? Color.parseColor("#0C0E14") : Color.parseColor("#F3F6FA");
        colorCard = dark ? Color.parseColor("#161924") : Color.parseColor("#FFFFFF");
        colorText = dark ? Color.parseColor("#F4F6FA") : Color.parseColor("#12151E");
        colorSub = dark ? Color.parseColor("#96A0B8") : Color.parseColor("#5B6478");
        colorAccent = Color.parseColor("#3B82F6");
        colorSelected = dark ? Color.parseColor("#1E2942") : Color.parseColor("#E6F0FF");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(36));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("BackFlow");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorText);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Style visuel du geste Retour sur les bords (Liquid Glass, Pixel, iOS, Néon)");
        subtitle.setTextSize(13);
        subtitle.setTextColor(colorSub);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Interactive live preview card
        LinearLayout previewCard = makeCard();
        previewCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        previewView = new BackPreviewView(this, dark);
        LinearLayout.LayoutParams pvp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(136));
        previewView.setLayoutParams(pvp);
        previewCard.addView(previewView);

        TextView previewHint = new TextView(this);
        previewHint.setText("Appuie ou glisse depuis un bord dans l'aperçu pour tester le geste");
        previewHint.setTextSize(11);
        previewHint.setTextColor(colorSub);
        previewHint.setGravity(Gravity.CENTER);
        previewHint.setPadding(0, dp(8), 0, 0);
        previewCard.addView(previewHint);
        root.addView(previewCard);

        // Master toggle
        LinearLayout mainCard = makeCard();
        mainCard.addView(makeSwitchRow("Activer BackFlow", "Remplace l'indicateur de geste Retour dans SystemUI", cfg.enabled, checked -> {
            cfg.enabled = checked;
            cfg.save(this);
            previewView.invalidate();
        }));
        root.addView(mainCard);

        // Styles
        root.addView(makeSectionTitle("Style du geste Retour"));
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

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameTv = new TextView(this);
            nameTv.setText(Settings.STYLE_NAMES[i]);
            nameTv.setTextSize(15);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            nameTv.setTextColor(colorText);
            textCol.addView(nameTv);

            TextView descTv = new TextView(this);
            descTv.setText(Settings.STYLE_DESCS[i]);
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

            styleCards.add(row);
            styleChecks.add(check);

            row.setOnClickListener(v -> {
                cfg.style = idx;
                cfg.save(this);
                refreshStyleSelection();
                previewView.playDemo();
            });
            stylesBox.addView(row);
        }
        root.addView(stylesBox);
        refreshStyleSelection();

        // Color chips
        root.addView(makeSectionTitle("Couleur d'accent"));
        LinearLayout colorCardBox = makeCard();
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER);
        for (int i = 0; i < Settings.COLOR_VALUES.length; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            item.setPadding(dp(2), dp(4), dp(2), dp(4));

            View dot = new View(this);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(34), dp(34));
            dot.setLayoutParams(dlp);
            colorChips.add(dot);
            item.addView(dot);

            TextView lbl = new TextView(this);
            lbl.setText(Settings.COLOR_NAMES[i].split(" ")[0]);
            lbl.setTextSize(10);
            lbl.setTextColor(colorSub);
            lbl.setGravity(Gravity.CENTER);
            lbl.setPadding(0, dp(6), 0, 0);
            item.addView(lbl);

            item.setOnClickListener(v -> {
                cfg.colorMode = idx;
                cfg.save(this);
                refreshColorChips();
                previewView.invalidate();
            });
            chipRow.addView(item);
        }
        colorCardBox.addView(chipRow);
        root.addView(colorCardBox);
        refreshColorChips();

        // Tuning
        root.addView(makeSectionTitle("Taille & Haptique"));
        LinearLayout tuningCard = makeCard();

        final TextView sizeLabel = new TextView(this);
        sizeLabel.setText("Échelle de l'indicateur : " + cfg.sizeScale + "%");
        sizeLabel.setTextSize(14);
        sizeLabel.setTypeface(Typeface.DEFAULT_BOLD);
        sizeLabel.setTextColor(colorText);
        sizeLabel.setPadding(0, 0, 0, dp(6));
        tuningCard.addView(sizeLabel);

        SeekBar sizeSeek = new SeekBar(this);
        sizeSeek.setMax(70); // 70..140
        sizeSeek.setProgress(cfg.sizeScale - 70);
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int val = 70 + progress;
                sizeLabel.setText("Échelle de l'indicateur : " + val + "%");
                if (fromUser) {
                    cfg.sizeScale = val;
                    cfg.save(SettingsActivity.this);
                    previewView.invalidate();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = dp(12);
        sizeSeek.setLayoutParams(slp);
        tuningCard.addView(sizeSeek);

        tuningCard.addView(makeSwitchRow("Retour haptique au déclenchement", "Micro-vibration nette quand le geste Retour est prêt", cfg.hapticOnTrigger, checked -> {
            cfg.hapticOnTrigger = checked;
            cfg.save(this);
        }));
        root.addView(tuningCard);

        TextView tip = new TextView(this);
        tip.setText("Active le module dans LSPosed (scope : Interface système / SystemUI). Les changements de style et de couleur s'appliquent en direct !");
        tip.setTextSize(12);
        tip.setTextColor(colorSub);
        tip.setPadding(dp(4), dp(8), dp(4), 0);
        root.addView(tip);

        setContentView(scroll);
        previewView.playDemo();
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

    private void refreshColorChips() {
        for (int i = 0; i < colorChips.size(); i++) {
            boolean sel = (i == cfg.colorMode);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Settings.COLOR_VALUES[i]);
            circle.setStroke(dp(sel ? 3 : 1), sel ? colorText : Color.parseColor("#44888888"));
            colorChips.get(i).setBackground(circle);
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

    private final class BackPreviewView extends View {
        private final boolean dark;
        private float progress = 0.85f;
        private boolean isLeft = true;
        private boolean triggered = true;
        private ValueAnimator demoAnim;
        private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        BackPreviewView(Context ctx, boolean dark) {
            super(ctx);
            this.dark = dark;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(dark ? Color.parseColor("#0B0D14") : Color.parseColor("#181D2B"));
            setBackground(bg);
            edgePaint.setColor(Color.parseColor("#22FFFFFF"));
            edgePaint.setStrokeWidth(dp(2));
        }

        void playDemo() {
            if (demoAnim != null) demoAnim.cancel();
            demoAnim = ValueAnimator.ofFloat(0.15f, 1.0f);
            demoAnim.setDuration(420);
            demoAnim.setInterpolator(new DecelerateInterpolator(2f));
            demoAnim.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                triggered = progress >= 0.72f;
                invalidate();
            });
            demoAnim.start();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int w = getWidth();
            if (w <= 0) return true;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    isLeft = event.getX() < w * 0.5f;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // fall through
                case MotionEvent.ACTION_MOVE: {
                    float dist = isLeft ? event.getX() : (w - event.getX());
                    float newP = Math.max(0.15f, Math.min(1f, dist / (w * 0.42f)));
                    boolean wasTrig = triggered;
                    progress = newP;
                    triggered = progress >= 0.72f;
                    if (triggered && !wasTrig && cfg.hapticOnTrigger) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    }
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    getParent().requestDisallowInterceptTouchEvent(false);
                    playDemo();
                    return true;
            }
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            // Subtle left/right edge guide bars
            canvas.drawLine(dp(2), h * 0.25f, dp(2), h * 0.75f, edgePaint);
            canvas.drawLine(w - dp(2), h * 0.25f, w - dp(2), h * 0.75f, edgePaint);

            float density = getResources().getDisplayMetrics().density;
            BackFlowHook.drawBackIndicator(canvas, w, h, isLeft, progress, triggered, cfg, density);
        }
    }
}
