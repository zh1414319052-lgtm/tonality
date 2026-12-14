package net.currit.tonality;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Strict primary-system-language selector + safe app-level short-side DPI calibration:
 * - Primary language subtag == "zh" (any region/script: zh-CN, zh-TW, zh-HK, zh-SG, zh-Hans, zh-Hant) -> Simplified Chinese (zh-CN)
 * - Primary language subtag == "en" or any non-zh language (even if zh is a secondary fallback) -> English (en)
 * - Safe app-level logical-width calibration only when shortSideDp > 430dp and shortSidePx >= 720px,
 *   keeping Concert Hall UI chrome and piano proportions crisp on high-DPI / ultra-wide displays without mutating system settings.
 */
public final class AppLocaleHelper {

    private static final float MAX_COMFORTABLE_SHORT_SIDE_DP = 430f;
    private static final float TARGET_CALIBRATED_SHORT_SIDE_DP = 390f;
    private static final int MIN_SHORT_SIDE_PX = 720;
    private static final float MIN_FONT_SCALE = 0.85f;
    private static final float MAX_FONT_SCALE = 1.18f;

    private AppLocaleHelper() {
    }

    @NonNull
    public static Locale resolveTargetLocale() {
        Configuration sysConfig = Resources.getSystem().getConfiguration();
        Locale primary = extractPrimaryLocale(sysConfig);
        return resolveTargetLocale(primary);
    }

    @NonNull
    public static Locale resolveTargetLocale(@Nullable Locale primaryLocale) {
        if (primaryLocale == null) {
            return Locale.ENGLISH;
        }
        return resolveTargetLocaleFromTag(primaryLocale.toLanguageTag());
    }

    @NonNull
    public static Locale resolveTargetLocaleFromTag(@Nullable String languageTag) {
        if (languageTag == null || languageTag.trim().isEmpty()) {
            return Locale.ENGLISH;
        }
        String normalized = languageTag.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        int dash = normalized.indexOf('-');
        String primarySubtag = (dash >= 0) ? normalized.substring(0, dash) : normalized;
        if ("zh".equals(primarySubtag)) {
            return Locale.SIMPLIFIED_CHINESE;
        }
        return Locale.ENGLISH;
    }

    public static boolean isChinesePrimary() {
        return "zh".equals(resolveTargetLocale().getLanguage());
    }

    @Nullable
    public static Locale extractPrimaryLocale(@Nullable Configuration config) {
        if (config == null) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList list = config.getLocales();
            if (list != null && !list.isEmpty()) {
                return list.get(0);
            }
        }
        //noinspection deprecation
        return config.locale;
    }

    @NonNull
    public static Context wrapContext(@NonNull Context base) {
        Locale target = resolveTargetLocale();
        Locale.setDefault(target);
        Resources baseRes = base.getResources();
        Configuration config = new Configuration(baseRes.getConfiguration());
        applyLocaleToConfiguration(config, target);
        applySafeDisplayCalibration(config, baseRes.getDisplayMetrics());
        return base.createConfigurationContext(config);
    }

    public static void applyLocaleToConfiguration(@NonNull Configuration config, @NonNull Locale target) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(new LocaleList(target));
        } else {
            config.setLocale(target);
        }
        config.setLayoutDirection(target);
    }

    private static void applySafeDisplayCalibration(@NonNull Configuration config, @Nullable DisplayMetrics dm) {
        if (dm == null || dm.density <= 0f) {
            return;
        }
        int shortSidePx = Math.min(dm.widthPixels, dm.heightPixels);
        if (shortSidePx >= MIN_SHORT_SIDE_PX) {
            float shortSideDp = shortSidePx / dm.density;
            if (shortSideDp > MAX_COMFORTABLE_SHORT_SIDE_DP && shortSideDp < 600f) {
                int calibratedDpi = Math.round(shortSidePx * 160f / TARGET_CALIBRATED_SHORT_SIDE_DP);
                if (calibratedDpi >= 160 && calibratedDpi <= 720) {
                    config.densityDpi = calibratedDpi;
                }
            }
        }
        if (config.fontScale > MAX_FONT_SCALE) {
            config.fontScale = MAX_FONT_SCALE;
        } else if (config.fontScale > 0f && config.fontScale < MIN_FONT_SCALE) {
            config.fontScale = MIN_FONT_SCALE;
        }
    }
}
