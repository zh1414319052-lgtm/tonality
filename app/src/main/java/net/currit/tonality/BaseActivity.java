package net.currit.tonality;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

public abstract class BaseActivity extends AppCompatActivity {

    private String appliedLocaleTag;

    @Override
    protected void attachBaseContext(Context newBase) {
        Locale target = AppLocaleHelper.resolveTargetLocale();
        appliedLocaleTag = target.toLanguageTag();
        super.attachBaseContext(AppLocaleHelper.wrapContext(newBase));
    }

    @Override
    public void applyOverrideConfiguration(Configuration overrideConfiguration) {
        if (overrideConfiguration != null) {
            Locale target = AppLocaleHelper.resolveTargetLocale();
            AppLocaleHelper.applyLocaleToConfiguration(overrideConfiguration, target);
        }
        super.applyOverrideConfiguration(overrideConfiguration);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String currentTag = AppLocaleHelper.resolveTargetLocale().toLanguageTag();
        if (appliedLocaleTag != null && !appliedLocaleTag.equals(currentTag)) {
            appliedLocaleTag = currentTag;
            recreate();
        }
    }
}
