package net.currit.tonality;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;

import androidx.annotation.NonNull;

public class TonalityApp extends Application {

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLocaleHelper.wrapContext(base));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        TonalityThemeManager.applySavedNightMode(this);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        AppLocaleHelper.resolveTargetLocale();
    }
}
