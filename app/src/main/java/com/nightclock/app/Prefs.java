package com.nightclock.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * All user settings, persisted in SharedPreferences.
 */
public final class Prefs {
    private static final String NAME = "night_clock_prefs";

    public static final int FONT_THIN = 0;
    public static final int FONT_REGULAR = 1;
    public static final int FONT_BOLD = 2;

    public static final int ORIENT_AUTO = 0;
    public static final int ORIENT_PORTRAIT = 1;
    public static final int ORIENT_LANDSCAPE = 2;

    // clock faces (clock_style_v3)
    public static final int STYLE_FLIP = 0;   // light-grey rounded heavy digits, square colon, no split line
    public static final int STYLE_LCD = 1;    // angular seven-segment LCD digits per the LCD reference
    public static final int STYLE_CARD = 2;   // two dark flip cards with split line, condensed Rubik Bold digits (card reference)
    public static final int STYLE_DOTS = 3;   // LED dot-matrix digits on pure black (ref/ref_dots.png)
    public static final int STYLE_PANEL = 4;  // same LED digits with the unlit LEDs dimly visible (whole LED panel)
    public static final int STYLE_BUTANO = 5; // chunky marker digits taken from ref/ref_digits_butano.png
    public static final int STYLE_GOODGIRL = 6; // heavy rounded digits with thin slits from ref/ref_digits_goodgirl.png
    public static final int STYLE_XDOT = 7;   // 5×7 ×-mark digits from ref/ref_digits_xdot.png
    public static final int STYLE_SERIF = 8;  // tall condensed serif digits from ref/ref_digits_serif.png
    public static final int STYLE_COUNT = 9;
    /** Reference colour of each style; choosing a style also applies its colour. */
    public static final int[] STYLE_COLORS = {
            0xFFD8D8D8, // FLIP     light grey (flip reference)
            0xFFE8E8E8, // LCD      light grey-white (median of the LCD reference's lit segments)
            0xFFE0E0E0, // CARD     middle of the card reference's digit gradient (#E8E8E8 top → #D8D8D8 bottom)
            0xFFD8D8D8, // DOTS     light grey, same as FLIP
            0xFFD8D8D8, // PANEL    light grey, same as DOTS
            0xFFE6E6E6, // BUTANO   light grey-white on pure black
            0xFFE8E8E8, // GOODGIRL light grey-white on pure black
            0xFFE0E0E0, // XDOT     light grey on pure black
            0xFFECECEC  // SERIF    light grey-white on pure black
    };

    public static final int DEFAULT_COLOR = 0xFFD8D8D8;
    public static final int DEFAULT_MIN_BRIGHTNESS = 1;    // 1/255 = lowest non-zero backlight step
    public static final int DEFAULT_MAX_BRIGHTNESS = 160;  // ~63 %
    public static final int DEFAULT_FIXED_BRIGHTNESS = 64; // ~25 %
    public static final int DEFAULT_DARK_LUX = 3;
    public static final int DEFAULT_BRIGHT_LUX = 300;

    /** Clock size slider: percentage of the largest size that fits the screen (100 = full auto-fit). */
    public static final int CLOCK_SCALE_MIN = 30;
    public static final int CLOCK_SCALE_MAX = 100;
    public static final int DEFAULT_CLOCK_SCALE = 100;

    public static final int MIN_B_LOW = 1, MIN_B_HIGH = 32;
    public static final int MAX_B_LOW = 64, MAX_B_HIGH = 255;
    public static final int DARK_LUX_MAX = 50;
    public static final int BRIGHT_LUX_LOW = 50, BRIGHT_LUX_HIGH = 5000;

    private static final String K_COLOR = "color";
    private static final String K_AUTO = "auto_brightness";
    private static final String K_MIN_B = "min_brightness";
    private static final String K_MAX_B = "max_brightness";
    private static final String K_DARK_LUX = "dark_lux";
    private static final String K_BRIGHT_LUX = "bright_lux";
    private static final String K_FIXED_B = "fixed_brightness";
    private static final String K_SCHEDULE_ON = "schedule_enabled";
    private static final String K_START = "start_minute";
    private static final String K_END = "end_minute";
    private static final String K_SECONDS = "show_seconds";
    private static final String K_DATE = "show_date";
    private static final String K_BURN = "anti_burn_in";
    private static final String K_24H = "use_24_hour";
    private static final String K_FONT = "font_style";
    private static final String K_STYLE = "clock_style_v3";
    private static final String K_ORIENT = "orientation";
    private static final String K_TIME_ONLY = "time_only";
    private static final String K_SHOW_YEAR = "show_year";
    private static final String K_COLON_BLINK = "colon_blink";
    private static final String K_CHARGE_LIMIT = "charge_limit";
    private static final String K_CLOCK_SCALE = "clock_scale";
    private static final String K_LANGUAGE = "language";

    /** Interface language values (Prefs.getLanguage / setLanguage). */
    public static final int LANG_SYSTEM = 0;
    public static final int LANG_ZH = 1;
    public static final int LANG_EN = 2;

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    private int readInt(String key, int def, int lo, int hi) {
        int v;
        try {
            v = sp.getInt(key, def);
        } catch (Exception e) {
            v = def;
        }
        return Ui.clamp(v, lo, hi);
    }

    private boolean readBool(String key, boolean def) {
        try {
            return sp.getBoolean(key, def);
        } catch (Exception e) {
            return def;
        }
    }

    // ---------- colour ----------
    public int getColor() {
        try {
            return sp.getInt(K_COLOR, DEFAULT_COLOR) | 0xFF000000;
        } catch (Exception e) {
            return DEFAULT_COLOR;
        }
    }

    public void setColor(int color) {
        sp.edit().putInt(K_COLOR, color | 0xFF000000).apply();
    }

    // ---------- brightness ----------
    public boolean isAutoBrightness() {
        return readBool(K_AUTO, true);
    }

    public void setAutoBrightness(boolean v) {
        sp.edit().putBoolean(K_AUTO, v).apply();
    }

    public int getMinBrightness() {
        return readInt(K_MIN_B, DEFAULT_MIN_BRIGHTNESS, MIN_B_LOW, MIN_B_HIGH);
    }

    public void setMinBrightness(int v) {
        sp.edit().putInt(K_MIN_B, Ui.clamp(v, MIN_B_LOW, MIN_B_HIGH)).apply();
    }

    public int getMaxBrightness() {
        return readInt(K_MAX_B, DEFAULT_MAX_BRIGHTNESS, MAX_B_LOW, MAX_B_HIGH);
    }

    public void setMaxBrightness(int v) {
        sp.edit().putInt(K_MAX_B, Ui.clamp(v, MAX_B_LOW, MAX_B_HIGH)).apply();
    }

    public int getDarkLux() {
        return readInt(K_DARK_LUX, DEFAULT_DARK_LUX, 0, DARK_LUX_MAX);
    }

    public void setDarkLux(int v) {
        sp.edit().putInt(K_DARK_LUX, Ui.clamp(v, 0, DARK_LUX_MAX)).apply();
    }

    public int getBrightLux() {
        return readInt(K_BRIGHT_LUX, DEFAULT_BRIGHT_LUX, BRIGHT_LUX_LOW, BRIGHT_LUX_HIGH);
    }

    public void setBrightLux(int v) {
        sp.edit().putInt(K_BRIGHT_LUX, Ui.clamp(v, BRIGHT_LUX_LOW, BRIGHT_LUX_HIGH)).apply();
    }

    public int getFixedBrightness() {
        return readInt(K_FIXED_B, DEFAULT_FIXED_BRIGHTNESS, 1, 255);
    }

    public void setFixedBrightness(int v) {
        sp.edit().putInt(K_FIXED_B, Ui.clamp(v, 1, 255)).apply();
    }

    // ---------- schedule ----------
    public boolean isScheduleEnabled() {
        return readBool(K_SCHEDULE_ON, false);
    }

    public void setScheduleEnabled(boolean v) {
        sp.edit().putBoolean(K_SCHEDULE_ON, v).apply();
    }

    public int getStartMinute() {
        return readInt(K_START, 22 * 60, 0, 1439);
    }

    public void setStartMinute(int m) {
        sp.edit().putInt(K_START, Ui.clamp(m, 0, 1439)).apply();
    }

    public int getEndMinute() {
        return readInt(K_END, 7 * 60, 0, 1439);
    }

    public void setEndMinute(int m) {
        sp.edit().putInt(K_END, Ui.clamp(m, 0, 1439)).apply();
    }

    // ---------- display ----------
    public boolean isShowSeconds() {
        return readBool(K_SECONDS, true);
    }

    public void setShowSeconds(boolean v) {
        sp.edit().putBoolean(K_SECONDS, v).apply();
    }

    public boolean isShowDate() {
        return readBool(K_DATE, true);
    }

    public void setShowDate(boolean v) {
        sp.edit().putBoolean(K_DATE, v).apply();
    }

    /** When on, only the big hour/minute digits are shown (no seconds, no date, no AM/PM). */
    public boolean isTimeOnly() {
        return readBool(K_TIME_ONLY, false);
    }

    public void setTimeOnly(boolean v) {
        sp.edit().putBoolean(K_TIME_ONLY, v).apply();
    }

    /** When on, the colon dots between the digit pairs blink once per second (off = always visible). */
    public boolean isColonBlink() {
        return readBool(K_COLON_BLINK, false);
    }

    public void setColonBlink(boolean v) {
        sp.edit().putBoolean(K_COLON_BLINK, v).apply();
    }

    /** Include the year in the date line, e.g. 2026年12月29日 星期二. */
    public boolean isShowYear() {
        return readBool(K_SHOW_YEAR, false);
    }

    public void setShowYear(boolean v) {
        sp.edit().putBoolean(K_SHOW_YEAR, v).apply();
    }

    /** Interface language: 0 = follow system, 1 = 简体中文, 2 = English. */
    public int getLanguage() {
        return readInt(K_LANGUAGE, LANG_SYSTEM, LANG_SYSTEM, LANG_EN);
    }

    public void setLanguage(int v) {
        sp.edit().putInt(K_LANGUAGE, Ui.clamp(v, LANG_SYSTEM, LANG_EN)).apply();
    }

    // ---------- charging control (root) ----------
    public boolean isChargeLimitEnabled() {
        return readBool(K_CHARGE_LIMIT, false);
    }

    public void setChargeLimitEnabled(boolean v) {
        sp.edit().putBoolean(K_CHARGE_LIMIT, v).apply();
    }

    public boolean isAntiBurnIn() {
        return readBool(K_BURN, true);
    }

    public void setAntiBurnIn(boolean v) {
        sp.edit().putBoolean(K_BURN, v).apply();
    }

    public boolean isUse24Hour() {
        return readBool(K_24H, true);
    }

    public void setUse24Hour(boolean v) {
        sp.edit().putBoolean(K_24H, v).apply();
    }

    public int getFontStyle() {
        return readInt(K_FONT, FONT_THIN, FONT_THIN, FONT_BOLD);
    }

    public void setFontStyle(int v) {
        sp.edit().putInt(K_FONT, Ui.clamp(v, FONT_THIN, FONT_BOLD)).apply();
    }

    /** Clock face: one of the STYLE_* constants. */
    public int getClockStyle() {
        return readInt(K_STYLE, STYLE_FLIP, STYLE_FLIP, STYLE_COUNT - 1);
    }

    /** Selecting a style also applies that style's reference colour (still adjustable via HLS). */
    public void setClockStyle(int v) {
        int s = Ui.clamp(v, STYLE_FLIP, STYLE_COUNT - 1);
        sp.edit().putInt(K_STYLE, s).putInt(K_COLOR, STYLE_COLORS[s] | 0xFF000000).apply();
    }

    /** Overall clock size as a percentage of the auto-fit maximum (CLOCK_SCALE_MIN..CLOCK_SCALE_MAX). */
    public int getClockScalePercent() {
        return readInt(K_CLOCK_SCALE, DEFAULT_CLOCK_SCALE, CLOCK_SCALE_MIN, CLOCK_SCALE_MAX);
    }

    public void setClockScalePercent(int v) {
        sp.edit().putInt(K_CLOCK_SCALE, Ui.clamp(v, CLOCK_SCALE_MIN, CLOCK_SCALE_MAX)).apply();
    }

    public int getOrientation() {
        return readInt(K_ORIENT, ORIENT_AUTO, ORIENT_AUTO, ORIENT_LANDSCAPE);
    }

    public void setOrientation(int v) {
        sp.edit().putInt(K_ORIENT, Ui.clamp(v, ORIENT_AUTO, ORIENT_LANDSCAPE)).apply();
    }
}
