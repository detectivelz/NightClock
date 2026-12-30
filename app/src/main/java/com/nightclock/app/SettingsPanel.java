package com.nightclock.app;

import android.app.TimePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Spanned;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/**
 * Full-screen settings overlay, built programmatically so the app has no library dependencies.
 * The header (“时钟设置” + 完成) and the live preview clock are pinned at the top; only the list of
 * settings below them scrolls, so the effect of every option stays visible while scrolling.
 */
public class SettingsPanel extends FrameLayout {
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;

    private static final int[] PRESET_COLORS = {
            0xFFFFFFFF, // 纯白
            0xFFFFE7BA, // 暖白
            0xFFFFB300, // 琥珀
            0xFFFF7043, // 橙红
            0xFFFF3B30, // 红
            0xFFFF5C9A, // 粉
            0xFFB388FF, // 紫
            0xFF5B8DEF, // 蓝
            0xFF40C4FF, // 天蓝
            0xFF00E5C7, // 青
            0xFF69F0AE, // 绿
            0xFFC6FF6B  // 黄绿
    };

    private static String[] ORIENT_LABELS;
    private static String[] STYLE_LABELS;
    private static String[] STYLE_HINTS;
    private static String[] HOUR_LABELS;

    /** Rebuilds the label/hint tables in the active language (called for every new panel). */
    private static void localize() {
        ORIENT_LABELS = new String[]{Lang.t("自动旋转", "Auto rotate"), Lang.t("竖屏", "Portrait"), Lang.t("横屏", "Landscape")};
        STYLE_LABELS = new String[]{Lang.t("大数字", "Big Digits"), Lang.t("液晶", "LCD"), Lang.t("翻页卡", "Flip Cards"), Lang.t("点阵", "LED Dots"), Lang.t("点阵屏", "LED Panel"), Lang.t("涂鸦", "Marker"), Lang.t("胖圆", "Bubble"), Lang.t("叉点", "X-Dots"), Lang.t("衬线", "Serif")};
        STYLE_HINTS = new String[]{
                Lang.t("大数字：浅灰（#D8D8D8）圆角重黑体，方形冒号；不设翻页切线，干净的一行数字", "Big Digits: light grey (#D8D8D8) heavy rounded sans-serif with a square colon; no flip split line — one clean row of digits"),
                Lang.t("液晶：按参考图设计——浅灰白（#E8E8E8）七段液晶数字，段端尖角、中缝留斜缝，圆形冒号点", "LCD: seven-segment digits modeled on the reference — light grey-white (#E8E8E8), pointed segment ends, equal diagonal gaps at every joint, round colon dots"),
                Lang.t("翻页卡：按参考图设计——Rubik 粗体横向压窄的数字（上浅下深 #E8E8E8→#D8D8D8）、圆角深灰翻页卡；卡片中线一条细黑切线，切线上沿一道微亮翻页边、下沿一道柔和亮边，卡片两侧中线处有半圆铰链缺口；12 小时制时小时卡左下角显示 AM/PM。v1.9 起显示秒时秒数也是一张同样的翻页卡（时 · 分 · 秒三张等大的卡），每次数字变化都会播放翻页动画——上半张沿中线翻落、露出新数字的上半，下半张随即翻下盖住旧数字", "Flip Cards: condensed Rubik Bold digits (lighter top, darker bottom #E8E8E8→#D8D8D8) on dark rounded cards; a thin dark split line across the middle with a faint lit lip above and a soft lit bevel below, semicircular hinge notches on both sides; in 12-hour mode AM/PM sits in the hour card's lower-left corner. Seconds are shown as a third identical flip card (three equal cards: HH · MM · SS), and every digit change plays a split-flap flip — the upper leaf falls along the split line to reveal the new top half, then the lower leaf swings down over the old bottom half"),
                Lang.t("点阵：按参考图的 LED 点阵数字——7 行圆点矩阵，只点亮需要的 LED（柔光光晕 + 灯珠高光），其余保持纯黑；数字为 5×7 点阵字体（0 带斜杠），冒号为单列两个灯点；想还原参考图的黄灯效果可把颜色设为 #FCF30A", "LED Dots: the LED matrix from the reference — 7 rows of round LEDs, only the needed ones lit (soft halo + bright lamp core), everything else pure black. Digits use a 5×7 dot font (slashed 0), the colon is two LEDs in one column. Set the color to #FCF30A for the yellow LED look of the reference"),
                Lang.t("点阵屏：和「点阵」同样的发光 LED 数字，但未点亮的 LED 以很暗的同色圆点保留，整块 LED 点阵屏一直可见（参考图里的点阵屏效果）", "LED Panel: the same glowing LED digits as LED Dots, but unlit LEDs stay visible as very dim dots of the same color, so the whole LED panel is always visible (the panel look from the reference)"),
                Lang.t("涂鸦：数字取自 BUTANO #NUMEROGRAPHY 参考图——手绘马克笔质感的粗块数字，纯黑背景，圆点冒号，颜色可调", "Marker: digits taken from the BUTANO #NUMEROGRAPHY reference — chunky hand-drawn marker lettering, pure black background, round-dot colon, color adjustable"),
                Lang.t("胖圆：数字取自 Good Girl 2.0 参考图——粗胖圆体、笔画里带细缝的数字，纯黑背景，圆点冒号，颜色可调", "Bubble: digits from the Good Girl 2.0 reference — fat rounded letters with thin slits, pure black background, round-dot colon, color adjustable"),
                Lang.t("叉点：数字取自参考图的 × 叉号点阵——5×7 网格上用圆头 × 叉号拼出数字和冒号，纯黑背景，颜色可调", "X-Dots: the ×-mark dot digits from the reference — a 5×7 grid where each digit and the colon are built from round-ended × marks, pure black background, color adjustable"),
                Lang.t("衬线：数字取自参考图的窄高衬线体——粗细对比强烈、修长的衬线数字，纯黑背景，圆点冒号，颜色可调", "Serif: the tall narrow serif digits from the reference — high stroke contrast, pure black background, round-dot colon, color adjustable")
        };
        HOUR_LABELS = new String[]{Lang.t("12 小时制", "12-hour"), Lang.t("24 小时制", "24-hour")};
    }

    private final ClockActivity act;
    private final Prefs prefs;
    private final LinearLayout topBar;      // pinned header + preview clock
    private final ScrollView scroll;        // scrolls the settings below the pinned top bar
    private final LinearLayout content;
    private FrameLayout previewFrame;
    private ClockView previewClock;
    private boolean binding = false;
    private int insetL, insetT, insetR, insetB;

    // colour
    private final ArrayList<ColorSwatch> swatches = new ArrayList<ColorSwatch>();
    private ColorSwatch customSwatch;
    private EditText hexEdit;               // editable Hex colour (#RRGGBB)
    private boolean hexUpdating = false;    // guards programmatic edits of hexEdit
    private SeekPair spH;
    private SeekPair spS;
    private SeekPair spL;

    // brightness
    private M3Switch swAuto;
    private LinearLayout fixedGroup;
    private TextView tvLux;
    private SeekPair spMin;
    private SeekPair spMax;
    private SeekPair spDark;
    private SeekPair spBright;
    private SeekPair spFixed;
    private SeekPair spScale;       // 时钟大小（30%–100%）

    // schedule
    private M3Switch swSchedule;
    private LinearLayout scheduleGroup;
    private LinearLayout exactRow;
    private TextView tvStart;
    private TextView tvEnd;
    private TextView tvScheduleDesc;

    // clock face picker
    private final View[] styleTiles = new View[Prefs.STYLE_COUNT];
    private final ClockView[] stylePreviews = new ClockView[Prefs.STYLE_COUNT];
    private final TextView[] styleLabels = new TextView[Prefs.STYLE_COUNT];
    private TextView tvStyleHint;

    // display
    private M3Switch swTimeOnly;
    private M3Switch swSeconds;
    private M3Switch swColon;
    private M3Switch swDate;
    private M3Switch swYear;
    private M3Switch swBurn;
    private View rowSeconds;
    private View rowDate;
    private View rowYear;
    private View row24;
    private final M3Chip[] hourChips = new M3Chip[2];
    private final M3Chip[] orientChips = new M3Chip[3];
    private final M3Chip[] langChips = new M3Chip[3];

    // charging limiter (root)
    private M3Switch swCharge;
    private TextView tvChargeStatus;
    private TextView btnChargeRetry;

    // system
    private TextView tvHomeStatus;
    private TextView tvBatteryStatus;
    private TextView btnBattery;

    private static class SeekPair {
        SeekBar bar;
        TextView value;
    }

    public SettingsPanel(ClockActivity act, Prefs prefs) {
        super(act);
        this.act = act;
        this.prefs = prefs;
        localize();
        setBackgroundColor(M3.SURFACE);
        setClickable(true);
        setFocusable(true);

        // column = pinned top bar (header + preview clock) over the scrolling settings list
        LinearLayout column = new LinearLayout(act);
        column.setOrientation(LinearLayout.VERTICAL);
        addView(column, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        topBar = new LinearLayout(act);
        topBar.setOrientation(LinearLayout.VERTICAL);
        topBar.setBackgroundColor(M3.SURFACE);
        column.addView(topBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        scroll = new ScrollView(act);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(M3.SURFACE);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        column.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        content = new LinearLayout(act);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(36));
        scroll.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        // Material 3 edge-to-edge: keep the settings clear of system bars, IME and display cutouts.
        if (Build.VERSION.SDK_INT >= 20) {
            setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    int l, t, r, b;
                    if (Build.VERSION.SDK_INT >= 30) {
                        android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                                | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                        l = i.left;
                        t = i.top;
                        r = i.right;
                        b = i.bottom;
                    } else {
                        l = insets.getSystemWindowInsetLeft();
                        t = insets.getSystemWindowInsetTop();
                        r = insets.getSystemWindowInsetRight();
                        b = insets.getSystemWindowInsetBottom();
                        if (Build.VERSION.SDK_INT >= 28) {
                            android.view.DisplayCutout dc = insets.getDisplayCutout();
                            if (dc != null) {
                                l = Math.max(l, dc.getSafeInsetLeft());
                                t = Math.max(t, dc.getSafeInsetTop());
                                r = Math.max(r, dc.getSafeInsetRight());
                                b = Math.max(b, dc.getSafeInsetBottom());
                            }
                        }
                    }
                    if (l != insetL || t != insetT || r != insetR || b != insetB) {
                        insetL = l;
                        insetT = t;
                        insetR = r;
                        insetB = b;
                        requestLayout();
                    }
                    return insets;
                }
            });
        } else {
            setFitsSystemWindows(true);
        }

        buildHeader();
        buildPreview();
        buildLanguageSection();
        buildStyleSection();
        buildColorSection();
        buildBrightnessSection();
        buildScheduleSection();
        buildDisplaySection();
        buildChargingSection();
        buildSystemSection();
        buildFooter();
    }

    public ClockView getPreviewClock() {
        return previewClock;
    }

    /** Scrolls the settings list (the pinned header and preview clock stay in place). */
    public void scrollSettingsTo(int y) {
        if (scroll != null) scroll.scrollTo(0, y);
    }







    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // On wide screens (landscape / tablets) keep the settings in a centred column instead of stretching
        // edge to edge. Adjust the padding before measuring so children get the correct width.
        if (content != null && topBar != null) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            int hgt = MeasureSpec.getSize(heightMeasureSpec);
            // Centred column on wide screens; always keep clear of system bars and display cutouts.
            int side = Math.max(dp(16) + Math.max(insetL, insetR), (w - dp(620)) / 2);
            int top = dp(8) + insetT;
            int bottom = dp(36) + insetB;
            if (topBar.getPaddingLeft() != side || topBar.getPaddingRight() != side
                    || topBar.getPaddingTop() != top) {
                topBar.setPadding(side, top, side, 0);
            }
            if (content.getPaddingLeft() != side || content.getPaddingRight() != side
                    || content.getPaddingBottom() != bottom) {
                content.setPadding(side, dp(12), side, bottom);
            }
            // On short screens (landscape phones) the pinned preview is made a little shorter so the
            // scrolling settings list below it keeps enough room.
            if (previewFrame != null && hgt > 0) {
                int pvH = hgt < dp(560) ? dp(96) : dp(136);
                if (previewFrame.getLayoutParams().height != pvH) {
                    previewFrame.getLayoutParams().height = pvH;
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    // ======================================================================
    // Layout helpers
    // ======================================================================
    private int dp(float v) {
        return Ui.dp(act, v);
    }

    private LinearLayout.LayoutParams lpMW(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(topDp);
        return lp;
    }

    private LinearLayout.LayoutParams lpWW(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.topMargin = dp(topDp);
        return lp;
    }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(act);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Ui.medium());
        t.setLineSpacing(0f, 1.22f);
        return t;
    }

    /** Material 3 settings group: a section label above a tonal (surface container) rounded card. */
    private LinearLayout card(String title) {
        if (title != null) {
            TextView t = tv(title, 14f, M3.PRIMARY, true);
            t.setPadding(dp(8), 0, dp(8), 0);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(MATCH, WRAP);
            hlp.topMargin = dp(content.getChildCount() == 0 ? 4 : 20);
            hlp.bottomMargin = dp(8);
            content.addView(t, hlp);
        }
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(6), dp(16), dp(12));
        card.setBackground(Ui.roundRect(act, M3.SURFACE_CONTAINER, 24f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(4);
        content.addView(card, lp);
        return card;
    }

    private void tintSeekBar(SeekBar bar) {
        // M3SeekBar paints itself with the Material 3 palette; nothing to tint.
    }

    private M3Switch addSwitchRow(LinearLayout parent, String label, String sub, boolean checked, int topDp,
                                  M3Switch.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(8), 0, dp(8));
        row.setBackground(Ui.ripple(act, 0x00000000, 16f, Ui.withAlpha(M3.ON_SURFACE, 0x1F)));

        LinearLayout texts = new LinearLayout(act);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(tv(label, 16f, M3.ON_SURFACE, false), new LinearLayout.LayoutParams(MATCH, WRAP));
        if (sub != null) {
            TextView s = tv(sub, 13f, M3.ON_SURFACE_VARIANT, false);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
            slp.topMargin = dp(2);
            texts.addView(s, slp);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, WRAP, 1f));

        final M3Switch sw = new M3Switch(act);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener(listener);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        swLp.leftMargin = dp(12);
        row.addView(sw, swLp);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggle();
            }
        });
        parent.addView(row, lpMW(topDp));
        return sw;
    }

    private SeekPair addSlider(LinearLayout parent, String label, int max, int progress, int topDp) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(tv(label, 15f, M3.ON_SURFACE, false), new LinearLayout.LayoutParams(0, WRAP, 1f));
        final SeekPair pair = new SeekPair();
        pair.value = tv("", 13f, M3.PRIMARY, true);
        pair.value.setGravity(Gravity.END);
        head.addView(pair.value, new LinearLayout.LayoutParams(WRAP, WRAP));
        box.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        pair.bar = new M3SeekBar(act);
        pair.bar.setMax(max);
        pair.bar.setProgress(progress);
        box.addView(pair.bar, new LinearLayout.LayoutParams(MATCH, dp(48)));
        box.setPadding(0, dp(10), 0, dp(2));

        parent.addView(box, lpMW(topDp));
        return pair;
    }

    private SeekPair addCompactSlider(LinearLayout parent, String label, int max, int progress) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView l = tv(label, 14f, M3.ON_SURFACE_VARIANT, false);
        row.addView(l, new LinearLayout.LayoutParams(dp(42), WRAP));

        final SeekPair pair = new SeekPair();
        pair.bar = new M3SeekBar(act);
        pair.bar.setMax(max);
        pair.bar.setProgress(progress);
        row.addView(pair.bar, new LinearLayout.LayoutParams(0, dp(48), 1f));

        pair.value = tv("", 13f, M3.ON_SURFACE_VARIANT, true);
        pair.value.setGravity(Gravity.END);
        row.addView(pair.value, new LinearLayout.LayoutParams(dp(52), WRAP));

        parent.addView(row, lpMW(0));
        return pair;
    }

    /** Material 3 button: filled (primary container = primary) or filled tonal, 40 dp tall, pill shape. */
    private TextView pillButton(String text, boolean primary) {
        int fill = primary ? M3.PRIMARY : M3.SECONDARY_CONTAINER;
        int fg = primary ? M3.ON_PRIMARY : M3.ON_SECONDARY_CONTAINER;
        TextView t = tv(text, 14f, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(24), dp(10), dp(24), dp(10));
        t.setMinHeight(dp(40));
        t.setBackground(Ui.ripple(act, fill, 20f, Ui.withAlpha(fg, 0x33)));
        return t;
    }

    private M3Chip makeChip(String text) {
        M3Chip chip = new M3Chip(act);
        chip.setLabel(text);
        return chip;
    }

    // ======================================================================
    // Header + preview
    // ======================================================================
    // ======================================================================
    // Language (follow system / 简体中文 / English)
    // ======================================================================
    private void buildLanguageSection() {
        LinearLayout card = card("语言 · Language");
        String[] labels = {Lang.t("跟随系统", "System"), "中文", "English"};
        addChipRow(card, "", labels, langChips, 4);
        for (int i = 0; i < langChips.length; i++) {
            final int idx = i;
            langChips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (binding) return;
                    if (prefs.getLanguage() == idx) {
                        refreshChips();
                        return;
                    }
                    prefs.setLanguage(idx);
                    act.onLanguageChanged();
                }
            });
        }
    }

    private void buildHeader() {
        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = tv(Lang.t("时钟设置", "Clock Settings"), 28f, M3.ON_SURFACE, true);
        header.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView done = pillButton(Lang.t("完成", "Done"), true);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.closeSettings();
            }
        });
        header.addView(done, new LinearLayout.LayoutParams(WRAP, WRAP));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(12);
        topBar.addView(header, lp);
    }

    private void buildPreview() {
        FrameLayout frame = new FrameLayout(act);
        frame.setBackground(Ui.roundRect(act, 0xFF000000, 24f, M3.OUTLINE_VARIANT, 1f));
        if (Build.VERSION.SDK_INT >= 21) frame.setClipToOutline(true);
        previewClock = new ClockView(act);
        previewClock.setPreviewMode(true);
        previewClock.setAntiBurnIn(false);
        frame.addView(previewClock, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(136));
        lp.bottomMargin = dp(10);
        topBar.addView(frame, lp);
        previewFrame = frame;
        // hairline between the pinned preview and the scrolling list
        View divider = new View(act);
        divider.setBackgroundColor(Ui.withAlpha(M3.OUTLINE_VARIANT, 0x99));
        topBar.addView(divider, new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(1))));
    }

    // ======================================================================
    // Clock face picker (each tile shows a live mini clock drawn by ClockView itself)
    // ======================================================================
    private void buildStyleSection() {
        LinearLayout card = card(Lang.t("时钟样式", "Clock style"));

        HorizontalScrollView hs = new HorizontalScrollView(act);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);

        Calendar sample = Calendar.getInstance();
        sample.set(2026, Calendar.JANUARY, 1, 12, 45, 0);
        sample.set(Calendar.MILLISECOND, 0);

        for (int i = 0; i < Prefs.STYLE_COUNT; i++) {
            final int idx = i;
            LinearLayout tile = new LinearLayout(act);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(6), dp(6), dp(6), dp(8));

            ClockView pv = new ClockView(act);
            pv.setPreviewMode(true);
            pv.setAntiBurnIn(false);
            pv.setShowSeconds(false);
            pv.setShowDate(false);
            pv.setTimeOnly(true);
            pv.setClockStyle(i);
            // each tile previews its own reference colour, regardless of the current colour pref
            pv.setColor(Prefs.STYLE_COLORS[i] | 0xFF000000);
            pv.setBackground(Ui.roundRect(act, 0xFF000000, 12f));
            pv.setTime(sample);
            tile.addView(pv, new LinearLayout.LayoutParams(dp(100), dp(60)));

            TextView label = tv(STYLE_LABELS[i], 14f, Ui.TEXT_SECONDARY, true);
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(WRAP, WRAP);
            llp.topMargin = dp(6);
            tile.addView(label, llp);

            tile.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (binding) return;
                    // choosing a face also applies its reference colour
                    prefs.setClockStyle(idx);
                    binding = true;
                    setHlsSliders(prefs.getColor());
                    binding = false;
                    refreshColorWidgets();
                    refreshChips();
                    act.onPrefsChanged();
                }
            });
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(WRAP, WRAP);
            tlp.rightMargin = dp(12);
            row.addView(tile, tlp);

            styleTiles[i] = tile;
            stylePreviews[i] = pv;
            styleLabels[i] = label;
        }
        hs.addView(row, new LinearLayout.LayoutParams(WRAP, WRAP));
        card.addView(hs, lpMW(8));

        tvStyleHint = tv("", 13f, M3.ON_SURFACE_VARIANT, false);
        tvStyleHint.setPadding(dp(2), dp(4), dp(2), 0);
        card.addView(tvStyleHint, lpMW(6));
    }

    // ======================================================================
    // Colour
    // ======================================================================
    private void buildColorSection() {
        LinearLayout card = card(Lang.t("数字颜色", "Digit color"));

        LinearLayout row = null;
        for (int i = 0; i < PRESET_COLORS.length; i++) {
            if (i % 5 == 0) {
                row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                card.addView(row, lpMW(i == 0 ? 0 : 6));
            }
            final int preset = PRESET_COLORS[i];
            ColorSwatch sw = new ColorSwatch(act, preset);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.rightMargin = dp(8);
            sw.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (binding) return;
                    selectPresetColor(preset);
                }
            });
            row.addView(sw, lp);
            swatches.add(sw);
        }

        // custom colour indicator + editable Hex field
        LinearLayout customRow = new LinearLayout(act);
        customRow.setOrientation(LinearLayout.HORIZONTAL);
        customRow.setGravity(Gravity.CENTER_VERTICAL);
        customSwatch = new ColorSwatch(act, prefs.getColor());
        customSwatch.setShowSelection(false);
        customSwatch.setClickable(false);
        customRow.addView(customSwatch, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView customLabel = tv(Lang.t("自定义颜色（HLS 滑块 / Hex 输入）", "Custom color (HLS sliders / Hex input)"), 14f, M3.ON_SURFACE_VARIANT, false);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        clp.leftMargin = dp(10);
        clp.rightMargin = dp(8);
        customRow.addView(customLabel, clp);

        hexEdit = new EditText(act);
        hexEdit.setSingleLine(true);
        hexEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hexEdit.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        hexEdit.setFilters(new InputFilter[]{new HexInputFilter(), new InputFilter.LengthFilter(7)});
        hexEdit.setTextSize(16f);
        hexEdit.setTypeface(Ui.medium());
        hexEdit.setTextColor(M3.PRIMARY);
        hexEdit.setHintTextColor(M3.OUTLINE);
        hexEdit.setHint("#FFFFFF");
        hexEdit.setGravity(Gravity.CENTER);
        hexEdit.setPadding(dp(12), 0, dp(12), 0);
        hexEdit.setMinWidth(dp(118));
        hexEdit.setMinHeight(dp(44));
        hexEdit.setSelectAllOnFocus(true);
        hexEdit.setContentDescription(Lang.t("Hex 颜色码", "Hex color code"));
        StateListDrawable fieldBg = new StateListDrawable();
        GradientDrawable bgFocused = new GradientDrawable();
        bgFocused.setColor(M3.SURFACE_HIGHEST);
        bgFocused.setCornerRadius(dp(12));
        bgFocused.setStroke(dp(2), M3.PRIMARY);
        GradientDrawable bgNormal = new GradientDrawable();
        bgNormal.setColor(M3.SURFACE_HIGH);
        bgNormal.setCornerRadius(dp(12));
        bgNormal.setStroke(dp(1), M3.OUTLINE_VARIANT);
        fieldBg.addState(new int[]{android.R.attr.state_focused}, bgFocused);
        fieldBg.addState(new int[]{}, bgNormal);
        hexEdit.setBackground(fieldBg);
        hexEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (hexUpdating) return;
                String raw = s.toString();
                if (raw.startsWith("#")) raw = raw.substring(1);
                if (raw.length() != 6) return;
                int c;
                try {
                    c = 0xFF000000 | Integer.parseInt(raw, 16);
                } catch (NumberFormatException e) {
                    return;
                }
                if (c != prefs.getColor()) {
                    binding = true;
                    setHlsSliders(c);
                    binding = false;
                    prefs.setColor(c);
                    refreshColorWidgets(true);   // keep the text exactly as the user typed it
                    act.onColorChanged();
                }
            }
        });
        hexEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    normalizeHex();
                    hexEdit.clearFocus();
                    return true;
                }
                return false;
            }
        });
        hexEdit.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) normalizeHex();
            }
        });
        customRow.addView(hexEdit, new LinearLayout.LayoutParams(WRAP, WRAP));
        card.addView(customRow, lpMW(12));

        spH = addCompactSlider(card, Lang.t("色相", "Hue"), 3600, 0);
        spS = addCompactSlider(card, Lang.t("饱和", "Sat."), 1000, 0);
        spL = addCompactSlider(card, Lang.t("亮度", "Light"), 1000, 0);

        card.addView(tv(Lang.t("H 色相 0–360° · S 饱和度 0–100% · L 亮度 0–100%。白色（S=0 或 L=100）或黑色（L=0）时直接拖动「色相」会自动切到鲜艳颜色，也可以分别拖动饱和度和亮度微调。也可以直接点右上方的 Hex 码输入 6 位十六进制数（如 #FFB300），大小写均可、# 可省略，输入完整后立即生效。", "H = hue 0–360° · S = saturation 0–100% · L = lightness 0–100%. With white (S=0 or L=100) or black (L=0), dragging Hue alone jumps to a vivid color; you can also adjust S and L separately. Or tap the Hex field at the upper right and type 6 hex digits (e.g. #FFB300) — upper or lower case, # optional — it applies as soon as the 6th digit is entered."),
                12f, M3.OUTLINE, false), lpMW(10));

        SeekBar.OnSeekBarChangeListener hlsListener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!binding && fromUser && sb == spH.bar) {
                    // Dragging the hue on pure white / grey / black would otherwise change nothing:
                    // nudge saturation and lightness to a vivid, visible colour.
                    if (spS.bar.getProgress() == 0) spS.bar.setProgress(1000);
                    if (spL.bar.getProgress() == 0 || spL.bar.getProgress() == 1000) spL.bar.setProgress(500);
                }
                refreshHlsLabels();
                if (binding || !fromUser) return;
                prefs.setColor(currentHlsColor());
                refreshColorWidgets();
                act.onColorChanged();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        };
        spH.bar.setOnSeekBarChangeListener(hlsListener);
        spS.bar.setOnSeekBarChangeListener(hlsListener);
        spL.bar.setOnSeekBarChangeListener(hlsListener);
    }

    /** H is stored in 0.1 degree steps (0..3600), S and L in 0.1 % steps (0..1000). */
    private void setHlsSliders(int color) {
        float[] hls = Hls.fromColor(color);
        int h = Math.round(hls[0] * 10f) % 3600;
        int s = Ui.clamp(Math.round(hls[1] * 10f), 0, 1000);
        int l = Ui.clamp(Math.round(hls[2] * 10f), 0, 1000);
        spH.bar.setProgress(h);
        spS.bar.setProgress(s);
        spL.bar.setProgress(l);
        refreshHlsLabels();
    }

    private int currentHlsColor() {
        return Hls.toColor(spH.bar.getProgress() / 10f, spS.bar.getProgress() / 10f, spL.bar.getProgress() / 10f);
    }

    private void refreshHlsLabels() {
        if (spH == null) return;
        spH.value.setText(formatTenths(spH.bar.getProgress(), "°"));
        spS.value.setText(formatTenths(spS.bar.getProgress(), "%"));
        spL.value.setText(formatTenths(spL.bar.getProgress(), "%"));
    }

    private static String formatTenths(int tenths, String suffix) {
        if (tenths % 10 == 0) return (tenths / 10) + suffix;
        return String.format(Locale.US, "%.1f%s", tenths / 10f, suffix);
    }

    private void selectPresetColor(int color) {
        binding = true;
        setHlsSliders(color);
        binding = false;
        prefs.setColor(color);
        refreshColorWidgets();
        act.onColorChanged();
    }

    private void refreshColorWidgets() {
        refreshColorWidgets(false);
    }

    /**
     * @param fromHexInput true while the user is typing in the Hex field: the field keeps the text
     *                      exactly as typed (it is normalised to #RRGGBB when editing ends).
     */
    private void refreshColorWidgets(boolean fromHexInput) {
        int c = prefs.getColor();
        for (int i = 0; i < swatches.size(); i++) {
            swatches.get(i).setSwatchSelected(PRESET_COLORS[i] == c);
        }
        if (customSwatch != null) customSwatch.setSwatchColor(c);
        if (hexEdit != null && !fromHexInput) {
            String want = String.format(Locale.US, "#%06X", c & 0xFFFFFF);
            if (!want.equalsIgnoreCase(hexEdit.getText().toString().trim())) {
                hexUpdating = true;
                hexEdit.setText(want);
                hexEdit.setSelection(hexEdit.getText().length());
                hexUpdating = false;
            }
        }
        if (previewClock != null) previewClock.setColor(c);
    }

    /** Applies a complete 6-digit Hex value typed by the user and rewrites the field as #RRGGBB. */
    private void normalizeHex() {
        if (hexEdit == null) return;
        String raw = hexEdit.getText().toString().trim();
        if (raw.startsWith("#")) raw = raw.substring(1);
        if (raw.length() == 6) {
            try {
                int c = 0xFF000000 | Integer.parseInt(raw, 16);
                if (c != prefs.getColor()) {
                    binding = true;
                    setHlsSliders(c);
                    binding = false;
                    prefs.setColor(c);
                    act.onColorChanged();
                }
            } catch (NumberFormatException ignored) {
            }
        }
        String want = String.format(Locale.US, "#%06X", prefs.getColor() & 0xFFFFFF);
        hexUpdating = true;
        hexEdit.setText(want);
        hexEdit.setSelection(want.length());
        hexUpdating = false;
        refreshColorWidgets(true);
    }

    /** Input filter for the Hex field: keeps hex digits (upper-cased) and at most one leading '#'. */
    private static class HexInputFilter implements InputFilter {
        @Override
        public CharSequence filter(CharSequence source, int start, int end, Spanned dest, int dstart, int dend) {
            StringBuilder kept = new StringBuilder();
            boolean changed = false;
            for (int i = start; i < end; i++) {
                char ch = source.charAt(i);
                char up = ch;
                if (ch >= 'a' && ch <= 'f') up = (char) (ch - 'a' + 'A');
                if ((up >= '0' && up <= '9') || (up >= 'A' && up <= 'F') || up == '#') {
                    kept.append(up);
                    if (up != ch) changed = true;
                } else {
                    changed = true;
                }
            }
            if (kept.indexOf("#") >= 0) {
                String pre = dest.subSequence(0, Math.min(dstart, dest.length())).toString();
                String suf = dest.subSequence(Math.min(dend, dest.length()), dest.length()).toString();
                String result = pre + kept + suf;
                if (result.charAt(0) != '#' || result.indexOf('#', 1) >= 0) {
                    String noHash = kept.toString().replace("#", "");
                    if (noHash.length() != kept.length()) changed = true;
                    kept.setLength(0);
                    kept.append(noHash);
                }
            }
            if (!changed) return null;
            return kept.toString();
        }
    }

    // ======================================================================
    // Brightness
    // ======================================================================
    private void buildBrightnessSection() {
        LinearLayout card = card(Lang.t("屏幕亮度", "Screen brightness"));

        swAuto = addSwitchRow(card, Lang.t("自动亮度", "Auto brightness"), Lang.t("跟随环境光：越暗越暗，最暗可到手机最低背光", "Follows ambient light: darker when it is dark, down to the phone's lowest backlight step"),
                prefs.isAutoBrightness(), 0, new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setAutoBrightness(checked);
                        fixedGroup.setVisibility(checked ? View.GONE : View.VISIBLE);
                        act.onPrefsChanged();
                    }
                });

        tvLux = tv("", 13f, M3.ON_SURFACE_VARIANT, false);
        card.addView(tvLux, lpMW(8));

        spMin = addSlider(card, Lang.t("最低亮度（暗处）", "Minimum brightness (dark)"), 31, prefs.getMinBrightness() - 1, 12);
        spMax = addSlider(card, Lang.t("最高亮度（亮处）", "Maximum brightness (bright)"), 191, prefs.getMaxBrightness() - 64, 6);
        spDark = addSlider(card, Lang.t("暗处阈值（低于此值用最低亮度）", "Dark threshold (below → minimum)"), 50, prefs.getDarkLux(), 6);
        spBright = addSlider(card, Lang.t("亮处阈值（高于此值用最高亮度）", "Bright threshold (above → maximum)"), 100, luxToProgress(prefs.getBrightLux()), 6);

        fixedGroup = new LinearLayout(act);
        fixedGroup.setOrientation(LinearLayout.VERTICAL);
        card.addView(fixedGroup, new LinearLayout.LayoutParams(MATCH, WRAP));
        spFixed = addSlider(fixedGroup, Lang.t("固定亮度（关闭自动亮度时使用）", "Fixed brightness (used when auto is off)"), 254, prefs.getFixedBrightness() - 1, 6);

        card.addView(tv(Lang.t("低于「暗处阈值」时使用最低亮度，高于「亮处阈值」时使用最高亮度，两者之间按对数平滑过渡。", "Below the dark threshold the minimum brightness is used; above the bright threshold the maximum; in between it follows a smooth logarithmic curve."),
                12f, M3.OUTLINE, false), lpMW(10));

        spMin.bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int v = progress + 1;
                spMin.value.setText(formatBrightness(v));
                if (binding) return;
                prefs.setMinBrightness(v);
                act.onPrefsChanged();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        spMax.bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int v = progress + 64;
                spMax.value.setText(formatBrightness(v));
                if (binding) return;
                prefs.setMaxBrightness(v);
                act.onPrefsChanged();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        spDark.bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                spDark.value.setText("≤ " + progress + " lux");
                if (binding) return;
                prefs.setDarkLux(progress);
                // Keep at least a 5 lux gap between the two thresholds.
                int minBright = progress + 5;
                if (prefs.getBrightLux() < minBright) {
                    prefs.setBrightLux(minBright);
                    binding = true;
                    spBright.bar.setProgress(luxToProgress(minBright));
                    binding = false;
                    spBright.value.setText("≥ " + prefs.getBrightLux() + " lux");
                }
                act.onPrefsChanged();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        spBright.bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int lux = progressToLux(progress);
                int minAllowed = prefs.getDarkLux() + 5;
                if (lux < minAllowed) lux = minAllowed;
                spBright.value.setText("≥ " + lux + " lux");
                if (binding) return;
                if (prefs.getBrightLux() != lux) {
                    prefs.setBrightLux(lux);
                    int corrected = luxToProgress(lux);
                    if (corrected != progress) {
                        binding = true;
                        spBright.bar.setProgress(corrected);
                        binding = false;
                    }
                }
                act.onPrefsChanged();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        spFixed.bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int v = progress + 1;
                spFixed.value.setText(formatBrightness(v));
                if (binding) return;
                prefs.setFixedBrightness(v);
                act.onPrefsChanged();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
    }

    private static int luxToProgress(int lux) {
        double ratio = Math.log(Math.max(50, lux) / 50.0) / Math.log(100.0);
        return Ui.clamp((int) Math.round(ratio * 100.0), 0, 100);
    }

    private static int progressToLux(int progress) {
        long v = Math.round(50.0 * Math.pow(100.0, progress / 100.0));
        return (int) Ui.clamp(v, 50L, 5000L);
    }

    private static String formatBrightness(int v) {
        if (v <= 1) return Lang.t("1/255 · 最低", "1/255 · min");
        return String.format(Locale.US, "%d/255 · %.0f%%", v, v * 100f / 255f);
    }

    private void refreshBrightnessLabels() {
        spMin.value.setText(formatBrightness(prefs.getMinBrightness()));
        spMax.value.setText(formatBrightness(prefs.getMaxBrightness()));
        spDark.value.setText("≤ " + prefs.getDarkLux() + " lux");
        spBright.value.setText("≥ " + prefs.getBrightLux() + " lux");
        spFixed.value.setText(formatBrightness(prefs.getFixedBrightness()));
    }

    public void updateBrightnessInfo(float lux, int auto255, boolean hasSensor) {
        if (tvLux == null) return;
        String s;
        if (!hasSensor) {
            s = Lang.t("未检测到光线传感器：自动亮度将固定使用「固定亮度」", "No light sensor detected: auto brightness will stay at the Fixed brightness");
        } else if (Float.isNaN(lux)) {
            s = Lang.t("正在读取环境光传感器…", "Reading the ambient light sensor…");
        } else {
            s = String.format(Locale.US, Lang.t("环境光 %.0f lux  →  自动亮度 %s", "Ambient %.0f lux  →  auto brightness %s"), lux, formatBrightness(auto255));
            if (!prefs.isAutoBrightness()) s += Lang.t("（自动亮度已关闭）", " (auto brightness is off)");
        }
        tvLux.setText(s);
    }

    // ======================================================================
    // Schedule
    // ======================================================================
    private void buildScheduleSection() {
        LinearLayout card = card(Lang.t("显示时段", "Display schedule"));

        swSchedule = addSwitchRow(card, Lang.t("启用显示时段", "Enable display schedule"), Lang.t("只在设定时间段内显示时钟，其余时间黑屏待机并保持屏幕常亮", "Show the clock only within the set time window; outside it the screen stays on (black, dimmest backlight)"),
                prefs.isScheduleEnabled(), 0, new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setScheduleEnabled(checked);
                        refreshScheduleWidgets();
                        act.onPrefsChanged();
                    }
                });

        scheduleGroup = new LinearLayout(act);
        scheduleGroup.setOrientation(LinearLayout.VERTICAL);
        card.addView(scheduleGroup, new LinearLayout.LayoutParams(MATCH, WRAP));

        scheduleGroup.addView(buildTimeRow(Lang.t("开始时间", "Start time"), true), lpMW(14));
        scheduleGroup.addView(buildTimeRow(Lang.t("结束时间", "End time"), false), lpMW(8));

        tvScheduleDesc = tv("", 13f, M3.ON_SURFACE_VARIANT, false);
        scheduleGroup.addView(tvScheduleDesc, lpMW(10));

        exactRow = new LinearLayout(act);
        exactRow.setOrientation(LinearLayout.HORIZONTAL);
        exactRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView warn = tv(Lang.t("未允许「闹钟和提醒」权限：屏幕若被手动关闭，到点可能无法自动点亮", "Alarms & reminders permission not granted: if the screen is turned off by hand, it may not wake at the start time"), 13f, M3.ERROR, false);
        exactRow.addView(warn, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView allow = pillButton(Lang.t("去允许", "Allow"), false);
        allow.setPadding(dp(18), dp(8), dp(18), dp(8));
        allow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.openExactAlarmSettings();
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(WRAP, WRAP);
        alp.leftMargin = dp(8);
        exactRow.addView(allow, alp);
        scheduleGroup.addView(exactRow, lpMW(10));
    }

    private LinearLayout buildTimeRow(String label, final boolean isStart) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(tv(label, 16f, M3.ON_SURFACE, false), new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView btn = tv("00:00", 15f, M3.ON_SECONDARY_CONTAINER, true);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(20), dp(10), dp(20), dp(10));
        btn.setMinHeight(dp(40));
        btn.setBackground(Ui.ripple(act, M3.SECONDARY_CONTAINER, 20f, Ui.withAlpha(M3.ON_SECONDARY_CONTAINER, 0x33)));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTime(isStart);
            }
        });
        row.addView(btn, new LinearLayout.LayoutParams(dp(104), WRAP));

        if (isStart) tvStart = btn;
        else tvEnd = btn;
        return row;
    }

    private void pickTime(final boolean isStart) {
        int cur = isStart ? prefs.getStartMinute() : prefs.getEndMinute();
        TimePickerDialog dialog = new TimePickerDialog(act, new TimePickerDialog.OnTimeSetListener() {
            @Override
            public void onTimeSet(TimePicker view, int hourOfDay, int minute) {
                int m = hourOfDay * 60 + minute;
                if (isStart) prefs.setStartMinute(m);
                else prefs.setEndMinute(m);
                refreshScheduleWidgets();
                act.onPrefsChanged();
            }
        }, cur / 60, cur % 60, true);
        dialog.show();
    }

    private static String formatTime(int minuteOfDay) {
        int h = minuteOfDay / 60;
        int m = minuteOfDay % 60;
        return (h < 10 ? "0" + h : String.valueOf(h)) + ":" + (m < 10 ? "0" + m : String.valueOf(m));
    }

    private void refreshScheduleWidgets() {
        boolean enabled = prefs.isScheduleEnabled();
        scheduleGroup.setVisibility(enabled ? View.VISIBLE : View.GONE);
        int s = prefs.getStartMinute();
        int e = prefs.getEndMinute();
        tvStart.setText(formatTime(s));
        tvEnd.setText(formatTime(e));
        String desc;
        if (s == e) {
            desc = Lang.t("开始与结束时间相同，视为全天显示。", "Start and end are the same, so the clock is shown all day.");
        } else if (s < e) {
            desc = Lang.t("每天 ", "Every day ") + formatTime(s) + " – " + formatTime(e) + Lang.t(" 显示时钟；其余时间黑屏待机（最低亮度），屏幕保持常亮、不会让系统自动息屏。", " shows the clock; outside that window the screen stays on at the dimmest backlight (black) and is never turned off by the system timeout.");
        } else {
            desc = Lang.t("每天 ", "Every day ") + formatTime(s) + Lang.t(" – 次日 ", " – next day ") + formatTime(e) + Lang.t(" 显示时钟；其余时间黑屏待机（最低亮度），屏幕保持常亮、不会让系统自动息屏。", " shows the clock; outside that window the screen stays on at the dimmest backlight (black) and is never turned off by the system timeout.");
        }
        tvScheduleDesc.setText(desc + Lang.t("\n到开始时间自动恢复显示时钟，无需重新点亮屏幕；如手动按电源键关了屏，会尝试用闹钟和提醒权限到点点亮。", "\nAt the start time the clock reappears on its own — no need to relight the screen. If the screen was switched off with the power key, the app tries to wake it at the start time using the Alarms & reminders permission."));
        updateExactAlarmRow();
    }

    public void updateExactAlarmRow() {
        if (exactRow == null) return;
        boolean need = prefs.isScheduleEnabled() && Build.VERSION.SDK_INT >= 31 && !ScheduleManager.canScheduleExact(act);
        exactRow.setVisibility(need ? View.VISIBLE : View.GONE);
    }

    // ======================================================================
    // Display options
    // ======================================================================
    private void buildDisplaySection() {
        LinearLayout card = card(Lang.t("显示样式", "Display options"));

        spScale = addSlider(card, Lang.t("时钟大小", "Clock size"), Prefs.CLOCK_SCALE_MAX - Prefs.CLOCK_SCALE_MIN,
                prefs.getClockScalePercent() - Prefs.CLOCK_SCALE_MIN, 0);
        spScale.bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int v = progress + Prefs.CLOCK_SCALE_MIN;
                spScale.value.setText(v + "%");
                if (binding) return;
                prefs.setClockScalePercent(v);
                act.onPrefsChanged();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        swTimeOnly = addSwitchRow(card, Lang.t("只显示时间", "Time only"), Lang.t("隐藏秒、日期和上午/下午，只保留大数字时钟", "Hide seconds, date and AM/PM — keep just the big digits"),
                prefs.isTimeOnly(), 0, new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setTimeOnly(checked);
                        updateDisplayRows();
                        act.onPrefsChanged();
                    }
                });

        swSeconds = addSwitchRow(card, Lang.t("显示秒", "Show seconds"), Lang.t("关闭时只显示时:分；开启后在分钟后面接上同字号的秒（时:分:秒）", "Off: only HH:MM. On: seconds in the same size and style right after the minutes (HH:MM:SS)"), prefs.isShowSeconds(), 6,
                new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setShowSeconds(checked);
                        act.onPrefsChanged();
                    }
                });

        swColon = addSwitchRow(card, Lang.t("冒号跳动", "Blinking colon"), Lang.t("仅在不显示秒时生效：时:分中间的两个点每秒跳动一次（偶数秒亮、奇数秒灭）；显示秒时冒号保持常亮", "Only when seconds are hidden: the two dots between hours and minutes blink once a second (lit on even seconds, off on odd). With seconds shown the colon stays lit"), prefs.isColonBlink(), 6,
                new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setColonBlink(checked);
                        act.onPrefsChanged();
                    }
                });

        swDate = addSwitchRow(card, Lang.t("显示日期和星期", "Show date and weekday"), null, prefs.isShowDate(), 6,
                new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setShowDate(checked);
                        updateDisplayRows();
                        act.onPrefsChanged();
                    }
                });

        swYear = addSwitchRow(card, Lang.t("日期显示年份", "Show year in date"), Lang.t("例如：2026年12月29日 星期二", "e.g. Tue, Dec 29, 2026"), prefs.isShowYear(), 6,
                new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setShowYear(checked);
                        act.onPrefsChanged();
                    }
                });

        swBurn = addSwitchRow(card, Lang.t("防烧屏微移", "Anti burn-in shift"), Lang.t("每分钟把时钟轻轻挪动几像素，减轻 OLED 烧屏", "Nudge the whole clock by a few pixels every minute to reduce OLED burn-in"),
                prefs.isAntiBurnIn(), 6, new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setAntiBurnIn(checked);
                        act.onPrefsChanged();
                    }
                });

        rowSeconds = (View) swSeconds.getParent();
        rowDate = (View) swDate.getParent();
        rowYear = (View) swYear.getParent();
        row24 = addChipRow(card, Lang.t("小时制", "Hour format"), HOUR_LABELS, hourChips, 10);
        for (int i = 0; i < hourChips.length; i++) {
            final int idx = i;
            hourChips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (binding) return;
                    prefs.setUse24Hour(idx == 1);
                    refreshChips();
                    act.onPrefsChanged();
                }
            });
        }

        addChipRow(card, Lang.t("屏幕方向", "Screen orientation"), ORIENT_LABELS, orientChips, 12);
        for (int i = 0; i < orientChips.length; i++) {
            final int idx = i;
            orientChips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (binding) return;
                    prefs.setOrientation(idx);
                    refreshChips();
                    act.onPrefsChanged();
                }
            });
        }
    }

    /** "只显示时间" hides the seconds / date / year / 24h rows; the year row is only relevant when a date is shown. */
    private void updateDisplayRows() {
        if (rowSeconds == null) return;
        boolean timeOnly = prefs.isTimeOnly();
        int vis = timeOnly ? View.GONE : View.VISIBLE;
        rowSeconds.setVisibility(vis);
        rowDate.setVisibility(vis);
        row24.setVisibility(vis);
        rowYear.setVisibility((!timeOnly && prefs.isShowDate()) ? View.VISIBLE : View.GONE);
    }

    private LinearLayout addChipRow(LinearLayout parent, String label, String[] labels, M3Chip[] out, int topDp) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(2));
        row.addView(tv(label, 16f, M3.ON_SURFACE, false), new LinearLayout.LayoutParams(0, WRAP, 1f));
        for (int i = 0; i < labels.length && i < out.length; i++) {
            M3Chip chip = makeChip(labels[i]);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(WRAP, WRAP);
            clp.leftMargin = dp(8);
            row.addView(chip, clp);
            out[i] = chip;
        }
        parent.addView(row, lpMW(topDp));
        return row;
    }

    private void refreshChips() {
        int style = prefs.getClockStyle();
        for (int i = 0; i < styleTiles.length; i++) {
            boolean sel = i == style;
            if (styleTiles[i] != null) {
                styleTiles[i].setBackground(sel
                        ? Ui.ripple(act, M3.SECONDARY_CONTAINER, 18f, Ui.withAlpha(M3.ON_SECONDARY_CONTAINER, 0x33))
                        : Ui.rippleStroke(act, M3.SURFACE_HIGH, 18f, M3.OUTLINE_VARIANT, 1f, Ui.withAlpha(M3.ON_SURFACE, 0x1F)));
            }
            if (styleLabels[i] != null) {
                styleLabels[i].setTextColor(sel ? M3.ON_SECONDARY_CONTAINER : M3.ON_SURFACE_VARIANT);
            }
        }
        if (tvStyleHint != null) tvStyleHint.setText(STYLE_HINTS[style] + Lang.t("\n选择样式会同时套用它的参考配色，可在下方「数字颜色」里继续用 HLS 微调。", "\nPicking a style also applies its reference color; fine-tune it below under “Digit color” with the HLS sliders."));
        boolean h24 = prefs.isUse24Hour();
        for (int i = 0; i < hourChips.length; i++) {
            if (hourChips[i] != null) hourChips[i].setChecked((i == 1) == h24);
        }
        int orient = prefs.getOrientation();
        for (int i = 0; i < orientChips.length; i++) {
            if (orientChips[i] != null) orientChips[i].setChecked(i == orient);
        }
        int lang = prefs.getLanguage();
        for (int i = 0; i < langChips.length; i++) {
            if (langChips[i] != null) langChips[i].setChecked(i == lang);
        }
    }

    // ======================================================================
    // Charging limiter (root): stop at 80 %, resume at 20 %
    // ======================================================================
    private void buildChargingSection() {
        LinearLayout card = card(Lang.t("充电管理（需要 root）", "Charging control (root required)"));

        swCharge = addSwitchRow(card, Lang.t("80% 停止充电，20% 恢复充电", "Stop charging at 80%, resume at 20%"),
                Lang.t("需要手机已 root 且内核开放充电控制节点；未 root 的手机无法由应用直接控制充电", "Requires a rooted phone whose kernel exposes a charging control node; without root an app cannot control charging"),
                prefs.isChargeLimitEnabled(), 0, new M3Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(M3Switch b, boolean checked) {
                        if (binding) return;
                        prefs.setChargeLimitEnabled(checked);
                        updateChargingRowVisibility();
                        act.onChargingSwitchChanged(checked);
                    }
                });

        tvChargeStatus = tv("", 13f, M3.ON_SURFACE_VARIANT, false);
        card.addView(tvChargeStatus, lpMW(8));

        btnChargeRetry = pillButton(Lang.t("重新检测", "Recheck"), false);
        btnChargeRetry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.onChargingRecheck();
            }
        });
        card.addView(btnChargeRetry, lpWW(8));

        // Non-root alternatives: plain explanation + a shortcut to the system battery page. Nothing here touches charging.
        card.addView(tv(Lang.t("不 root 的替代方案", "Alternatives without root"), 14f, M3.ON_SURFACE_VARIANT, false), lpMW(18));
        card.addView(tv(Lang.t("未 root 的 Android 不允许第三方应用停止或恢复充电。专卖店的展示机是厂商在零售固件（演示模式）里由系统电源管理直接控制的，普通应用拿不到这个权限。", "On an unrooted Android no third-party app may stop or resume charging. Store demo units are controlled directly by the vendor's power management in retail firmware (demo mode); ordinary apps get no such permission."), 12f, Ui.TEXT_TERTIARY, false), lpMW(6));
        card.addView(tv(Lang.t("① 小米 / 红米自带「智能充电保护」：手机管家 → 电池与省电 → 右上角齿轮「设置」→ 智能充电保护（夜间智能充电模式）。系统会学习充电习惯，长时间充电时先停在约 80%，临近起床再充满；检测到经常饱充时也会自动开启。它由系统自动判断，不能自定义 80% / 20% 阈值。", "① Xiaomi / Redmi phones have “Smart charging protection”: Security app → Battery & performance → gear icon “Settings” → Smart charging protection (Night charging mode). It learns your charging habits, pauses at about 80% during long charging sessions and tops up before you wake; it also turns itself on when it notices frequent full charges. The system decides — the 80% / 20% thresholds cannot be customized."), 12f, Ui.TEXT_TERTIARY, false), lpMW(6));
        card.addView(tv(Lang.t("② 外部硬件：把充电器插在定时插座 / 智能插座上，用插座断电、来电代替 root 开关（适合长期展示，不建议每天频繁通断）。", "② External hardware: plug the charger into a timer socket / smart plug and cut and restore power from the socket instead of the root switch (fine for long-term display; not recommended for frequent daily cycling)."), 12f, Ui.TEXT_TERTIARY, false), lpMW(6));
        card.addView(tv(Lang.t("③ 想要严格的 80% 停、20% 启，只能 root 后使用上面的开关。", "③ For a strict stop at 80% and resume at 20% you need root and the switch above."), 12f, Ui.TEXT_TERTIARY, false), lpMW(6));
        TextView btnSysBattery = pillButton(Lang.t("打开系统电池设置", "Open system battery settings"), false);
        btnSysBattery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.openSystemBatterySettings();
            }
        });
        card.addView(btnSysBattery, lpWW(8));

        card.addView(tv(Lang.t("原理：root 后通过内核节点关闭/开启充电，不用拔线。充电暂停后手机由电池供电，电量降到 20% 会自动恢复，到 80% 再次停止。请保持本应用运行（设为默认桌面最稳）；若要关闭此功能或卸载应用，请先关闭此开关或重启手机，让充电恢复正常。", "How it works: after root the app switches charging off and on through a kernel node — no cable unplugging. While charging is paused the phone runs on battery; at 20% charging resumes, at 80% it stops again. Keep this app running (setting it as the default home is safest). To turn the feature off or uninstall the app, switch this off first or reboot the phone so charging returns to normal."),
                12f, Ui.TEXT_TERTIARY, false), lpMW(10));

        updateChargingRowVisibility();
    }

    private void updateChargingRowVisibility() {
        if (btnChargeRetry != null) {
            btnChargeRetry.setVisibility(prefs.isChargeLimitEnabled() ? View.VISIBLE : View.GONE);
        }
    }

    public void updateChargingStatus(int level, String text) {
        if (tvChargeStatus != null) tvChargeStatus.setText(text);
    }

    // ======================================================================
    // System section (default home / battery / tips)
    // ======================================================================
    private void buildSystemSection() {
        LinearLayout card = card(Lang.t("常亮 · 默认桌面 · 后台", "Always on · Home app · Background"));

        tvHomeStatus = tv("", 14f, M3.ON_SURFACE_VARIANT, false);
        card.addView(tvHomeStatus, lpMW(0));

        TextView btnHome = pillButton(Lang.t("设为默认桌面", "Set as Home app"), true);
        btnHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.openHomeSettings();
            }
        });
        card.addView(btnHome, lpWW(10));
        card.addView(tv(Lang.t("设为默认桌面后，开机、按 Home 键或返回桌面都会直接进入时钟；轻触屏幕后点右下角齿轮可打开本设置页。", "As the default home app, powering on, pressing Home or going back to the home screen lands straight on the clock. Tap the screen, then the gear at the lower right, to open these settings."),
                12f, Ui.TEXT_TERTIARY, false), lpMW(8));

        if (Build.VERSION.SDK_INT >= 23) {
            tvBatteryStatus = tv("", 14f, M3.ON_SURFACE_VARIANT, false);
            card.addView(tvBatteryStatus, lpMW(14));
            btnBattery = pillButton(Lang.t("忽略电池优化", "Ignore battery optimization"), false);
            btnBattery.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    act.requestIgnoreBatteryOptimizations();
                }
            });
            card.addView(btnBattery, lpWW(8));
        }

        card.addView(tv(Lang.t("小提示：建议插上电源使用。启用显示时段后，时段外本应用会让屏幕保持黑屏待机（最低亮度）而不是交给系统息屏——息屏后很难保证到点能自动点亮，所以请保持插电。", "Tip: keep the phone plugged in. With the display schedule on, outside the window the app keeps the screen on as black standby (dimmest backlight) instead of letting the system turn it off — a screen that is off cannot reliably be lit again at the start time, so please stay plugged in."),
                12f, Ui.TEXT_TERTIARY, false), lpMW(14));
    }

    private void buildFooter() {
        TextView footer = tv(Lang.t("暗夜时钟 v1.9 · 轻触屏幕显示右下角的齿轮按钮，点齿轮打开设置", "NightClock v1.9 · Tap the screen to show the gear button at the lower right; tap the gear to open settings"), 12f, M3.OUTLINE, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(18);
        content.addView(footer, lp);
    }

    public void refreshSystemStatus() {
        boolean home = act.isDefaultHome();
        if (tvHomeStatus != null) {
            tvHomeStatus.setText(home
                    ? Lang.t("默认桌面：已设置（开机自动进入时钟）", "Default home: set (opens the clock on boot)")
                    : Lang.t("默认桌面：未设置，建议设置以防止被系统打断", "Default home: not set — recommended, so the system won't interrupt the clock"));
        }
        if (tvBatteryStatus != null) {
            boolean ignoring = act.isIgnoringBatteryOptimizations();
            tvBatteryStatus.setText(ignoring
                    ? Lang.t("电池优化：已忽略（后台更稳定）", "Battery optimization: ignored (more stable in the background)")
                    : Lang.t("电池优化：未忽略，系统省电模式可能延迟唤醒", "Battery optimization: not ignored — system power saving may delay wake-ups"));
            if (btnBattery != null) btnBattery.setVisibility(ignoring ? View.GONE : View.VISIBLE);
        }
        updateExactAlarmRow();
    }

    // ======================================================================
    // Synchronisation
    // ======================================================================
    public void refreshAll() {
        binding = true;

        setHlsSliders(prefs.getColor());
        refreshColorWidgets();

        swAuto.setChecked(prefs.isAutoBrightness());
        spMin.bar.setProgress(prefs.getMinBrightness() - 1);
        spMax.bar.setProgress(prefs.getMaxBrightness() - 64);
        spDark.bar.setProgress(prefs.getDarkLux());
        spBright.bar.setProgress(luxToProgress(prefs.getBrightLux()));
        spFixed.bar.setProgress(prefs.getFixedBrightness() - 1);
        refreshBrightnessLabels();
        fixedGroup.setVisibility(prefs.isAutoBrightness() ? View.GONE : View.VISIBLE);

        swSchedule.setChecked(prefs.isScheduleEnabled());
        swTimeOnly.setChecked(prefs.isTimeOnly());
        swSeconds.setChecked(prefs.isShowSeconds());
        swColon.setChecked(prefs.isColonBlink());
        swDate.setChecked(prefs.isShowDate());
        swYear.setChecked(prefs.isShowYear());
        swBurn.setChecked(prefs.isAntiBurnIn());
        spScale.bar.setProgress(prefs.getClockScalePercent() - Prefs.CLOCK_SCALE_MIN);
        spScale.value.setText(prefs.getClockScalePercent() + "%");
        swCharge.setChecked(prefs.isChargeLimitEnabled());
        refreshChips();
        refreshScheduleWidgets();

        binding = false;

        updateDisplayRows();
        updateChargingRowVisibility();
        refreshSystemStatus();
        previewClock.setTime(Calendar.getInstance());
    }

    public void onTick(Calendar now, float lux, int auto255, boolean hasSensor) {
        if (getVisibility() != View.VISIBLE) return;
        previewClock.setTime(now);
        updateBrightnessInfo(lux, auto255, hasSensor);
    }

    // ======================================================================
    // Round colour swatch view
    // ======================================================================
    private static class ColorSwatch extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color;
        private boolean selected = false;
        private boolean showSelection = true;

        ColorSwatch(Context c, int color) {
            super(c);
            this.color = color | 0xFF000000;
            fill.setStyle(Paint.Style.FILL);
            ring.setStyle(Paint.Style.STROKE);
            edge.setStyle(Paint.Style.STROKE);
            setClickable(true);
        }

        void setSwatchColor(int c) {
            c |= 0xFF000000;
            if (color != c) {
                color = c;
                invalidate();
            }
        }

        void setSwatchSelected(boolean s) {
            if (selected != s) {
                selected = s;
                invalidate();
            }
        }

        void setShowSelection(boolean v) {
            showSelection = v;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w / 2f;
            float cy = h / 2f;
            float d = getResources().getDisplayMetrics().density;
            float rOuter = Math.min(w, h) / 2f;

            if (!showSelection) {
                fill.setColor(color);
                canvas.drawCircle(cx, cy, rOuter, fill);
                return;
            }
            if (selected) {
                ring.setColor(M3.PRIMARY);
                ring.setStrokeWidth(d * 2.4f);
                canvas.drawCircle(cx, cy, rOuter - d * 2.2f, ring);
                fill.setColor(color);
                canvas.drawCircle(cx, cy, rOuter - d * 6.4f, fill);
            } else {
                fill.setColor(color);
                canvas.drawCircle(cx, cy, rOuter - d * 3f, fill);
                edge.setColor(M3.OUTLINE_VARIANT);
                edge.setStrokeWidth(d * 1.2f);
                canvas.drawCircle(cx, cy, rOuter - d * 2.8f, edge);
            }
        }
    }
}
