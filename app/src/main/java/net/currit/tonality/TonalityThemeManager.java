package net.currit.tonality;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.preference.PreferenceManager;

/**
 * Unified theme manager coordinating Concert Hall Obsidian & Champagne Gold (Style A default)
 * alongside optional Studio Light, Classic Heritage, and High-Contrast Minimal palettes.
 */
public final class TonalityThemeManager {

    public static final String PREF_UI_THEME = "tonality_ui_theme_v2";

    public static final int THEME_OBSIDIAN_GOLD = 0;
    public static final int THEME_STUDIO_LIGHT = 1;
    public static final int THEME_CLASSIC = 2;
    public static final int THEME_MINIMAL = 3;

    // Backwards-compatible alias for any caller referencing Concert Dark
    public static final int THEME_CONCERT_DARK = THEME_OBSIDIAN_GOLD;

    private TonalityThemeManager() {
    }

    public static int getSavedTheme(@NonNull Context context) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        int saved = sp.getInt(PREF_UI_THEME, THEME_OBSIDIAN_GOLD);
        if (saved < THEME_OBSIDIAN_GOLD || saved > THEME_MINIMAL) {
            return THEME_OBSIDIAN_GOLD;
        }
        return saved;
    }

    public static void setSavedTheme(@NonNull Context context, int theme) {
        int clamped = (theme < THEME_OBSIDIAN_GOLD || theme > THEME_MINIMAL) ? THEME_OBSIDIAN_GOLD : theme;
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putInt(PREF_UI_THEME, clamped)
                .apply();
        applyNightMode(clamped);
    }

    public static void applySavedNightMode(@NonNull Context context) {
        applyNightMode(getSavedTheme(context));
    }

    public static void applyNightMode(int theme) {
        int mode = isDarkTheme(theme)
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO;
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode);
        }
    }

    public static boolean isDarkTheme(int theme) {
        return theme == THEME_OBSIDIAN_GOLD;
    }

    public static int getThemeNameResId(int theme) {
        switch (theme) {
            case THEME_STUDIO_LIGHT:
                return R.string.theme_studio_light;
            case THEME_CLASSIC:
                return R.string.theme_classic;
            case THEME_MINIMAL:
                return R.string.theme_minimal;
            case THEME_OBSIDIAN_GOLD:
            default:
                return R.string.theme_concert_dark;
        }
    }
}
