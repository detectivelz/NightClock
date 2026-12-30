package com.nightclock.app;

import java.util.Locale;

/**
 * Tiny two-language helper (简体中文 / English) for the whole app. Every user-visible string is written as
 * {@code Lang.t("中文", "English")}; the active language is chosen once from {@link Prefs#getLanguage()}
 * (follow system / 简体中文 / English) and applied in {@link ClockActivity#onCreate()}.
 */
public final class Lang {
    private static boolean english = false;

    private Lang() {
    }

    /** Resolves the language preference (0 = follow system, 1 = 简体中文, 2 = English) into the active language. */
    public static void apply(int pref) {
        if (pref == Prefs.LANG_ZH) {
            english = false;
        } else if (pref == Prefs.LANG_EN) {
            english = true;
        } else {
            english = !Locale.getDefault().getLanguage().toLowerCase(Locale.US).startsWith("zh");
        }
    }

    /** True while the interface is shown in English. */
    public static boolean isEnglish() {
        return english;
    }

    /** Returns the Chinese text in Chinese mode and the English text in English mode. */
    public static String t(String zh, String en) {
        return english ? en : zh;
    }
}
