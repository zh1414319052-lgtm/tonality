package net.currit.tonality;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Strict primary-system-language selector:
 * - Primary language subtag == "zh" (any region/script: zh-CN, zh-TW, zh-HK, zh-SG, zh-Hans, zh-Hant) -> Simplified Chinese (zh-CN)
 * - Primary language subtag == "en" or any non-zh language (even if zh is a secondary fallback) -> English (en)
 */
public final class AppLocaleHelper {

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
        Configuration config = new Configuration(base.getResources().getConfiguration());
        applyLocaleToConfiguration(config, target);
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
}
