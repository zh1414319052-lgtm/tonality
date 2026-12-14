package net.currit.tonality;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.preference.PreferenceManager;

/**
 * Unified theme manager coordinating light/dark app chrome and piano color palettes.
 */
public final class TonalityThemeManager {

    public static final String PREF_UI_THEME = "tonality_ui_theme";

    public static final int THEME_STUDIO_LIGHT = 0;
    public static final int THEME_CONCERT_DARK = 1;
    public static final int THEME_CLASSIC = 2;
    public static final int THEME_MINIMAL = 3;

    private TonalityThemeManager() {
    }

    public static int getSavedTheme(@NonNull Context context) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        int saved = sp.getInt(PREF_UI_THEME, THEME_STUDIO_LIGHT);
        if (saved < THEME_STUDIO_LIGHT || saved > THEME_MINIMAL) {
            return THEME_STUDIO_LIGHT;
        }
        return saved;
    }

    public static void setSavedTheme(@NonNull Context context, int theme) {
        int clamped = (theme < THEME_STUDIO_LIGHT || theme > THEME_MINIMAL) ? THEME_STUDIO_LIGHT : theme;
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
        int mode = (theme == THEME_CONCERT_DARK)
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO;
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode);
        }
    }

    public static boolean isDarkTheme(int theme) {
        return theme == THEME_CONCERT_DARK;
    }

    public static int getThemeNameResId(int theme) {
        switch (theme) {
            case THEME_CONCERT_DARK:
                return R.string.theme_concert_dark;
            case THEME_CLASSIC:
                return R.string.theme_classic;
            case THEME_MINIMAL:
                return R.string.theme_minimal;
            case THEME_STUDIO_LIGHT:
            default:
                return R.string.theme_studio_light;
        }
    }
}
