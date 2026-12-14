package net.currit.tonality;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.ActionBar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public class AboutTonalityActivity extends BaseActivity {

    private static final String URL_HAOKE = "https://haoke.org";
    private static final String URL_UPSTREAM = "https://github.com/sluedecke/tonality";
    private static final String URL_SEMITONE = "https://tck.mn/semitone/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about_tonality);

        boolean darkMode = TonalityThemeManager.isDarkTheme(TonalityThemeManager.getSavedTheme(this));
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(!darkMode);
            insetsController.setAppearanceLightNavigationBars(!darkMode);
        }

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setTitle(R.string.about_title);
        } else {
            setTitle(R.string.about_title);
        }

        View scrollView = findViewById(R.id.about_scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scrollView, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(insets.left, 0, insets.right, insets.bottom);
            return windowInsets;
        });

        TextView versionTv = findViewById(R.id.about_version);
        versionTv.setText(getString(R.string.about_version_format, BuildConfig.VERSION_NAME));

        findViewById(R.id.card_haoke_tools).setOnClickListener(v -> openExternalBrowser(URL_HAOKE));
        findViewById(R.id.button_open_upstream).setOnClickListener(v -> openExternalBrowser(URL_UPSTREAM));
        findViewById(R.id.button_open_semitone).setOnClickListener(v -> openExternalBrowser(URL_SEMITONE));
    }

    private void openExternalBrowser(String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.about_open_browser_error, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
