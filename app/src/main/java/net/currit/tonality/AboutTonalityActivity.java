package net.currit.tonality;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;

import net.currit.tonality.updates.HaokeUpdateModels;
import net.currit.tonality.updates.HaokeUpdateRuntime;
import net.currit.tonality.updates.UpdateAvailableDialog;

public class AboutTonalityActivity extends BaseActivity {

    private static final String URL_HAOKE = "https://haoke.org";
    private static final String URL_UPSTREAM = "https://github.com/sluedecke/tonality";
    private static final String URL_SEMITONE = "https://tck.mn/semitone/";

    private HaokeUpdateRuntime updateRuntime;
    private MaterialButton checkUpdatesButton;
    private TextView updateStatusText;
    private AlertDialog activeUpdateDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_about_tonality);

        boolean darkMode = TonalityThemeManager.isDarkTheme(TonalityThemeManager.getSavedTheme(this));
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(!darkMode);
            insetsController.setAppearanceLightNavigationBars(!darkMode);
        }

        View rootView = findViewById(R.id.about_root);
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        View backBtn = findViewById(R.id.button_about_back);
        if (backBtn != null) {
            backBtn.setOnClickListener(v -> finish());
        }

        TextView versionTv = findViewById(R.id.about_version);
        versionTv.setText(getString(R.string.about_version_format, BuildConfig.VERSION_NAME));

        checkUpdatesButton = findViewById(R.id.button_check_updates);
        updateStatusText = findViewById(R.id.text_update_status);

        updateRuntime = new HaokeUpdateRuntime(this, new HaokeUpdateRuntime.UiCallbacks() {
            @Override
            public boolean canPresentOfferNow() {
                return !isFinishing() && !isDestroyed();
            }

            @Override
            public void showUpdateOffer(HaokeUpdateModels.Release release, HaokeUpdateRuntime runtime) {
                setCheckingState(false, null);
                if (!canPresentOfferNow()) return;
                dismissUpdateDialog();
                activeUpdateDialog = UpdateAvailableDialog.show(AboutTonalityActivity.this, release, runtime);
            }

            @Override
            public void showManualStatus(HaokeUpdateModels.ResultKind kind, String errorCode) {
                String msg;
                if (kind == HaokeUpdateModels.ResultKind.CURRENT
                        || kind == HaokeUpdateModels.ResultKind.NONE
                        || kind == HaokeUpdateModels.ResultKind.WITHDRAWN) {
                    msg = getString(R.string.update_up_to_date);
                } else if (kind == HaokeUpdateModels.ResultKind.INCOMPATIBLE) {
                    msg = getString(R.string.update_incompatible);
                } else {
                    msg = getString(R.string.update_check_failed);
                }
                setCheckingState(false, msg);
                Toast.makeText(AboutTonalityActivity.this, msg, Toast.LENGTH_SHORT).show();
            }

            @Override
            public void openExternalUrl(String url) {
                openExternalBrowser(url);
            }
        });

        findViewById(R.id.card_haoke_tools).setOnClickListener(v -> openExternalBrowser(URL_HAOKE));
        if (checkUpdatesButton != null) {
            checkUpdatesButton.setOnClickListener(v -> {
                setCheckingState(true, getString(R.string.update_checking));
                updateRuntime.checkManual();
            });
        }
        findViewById(R.id.button_open_upstream).setOnClickListener(v -> openExternalBrowser(URL_UPSTREAM));
        findViewById(R.id.button_open_semitone).setOnClickListener(v -> openExternalBrowser(URL_SEMITONE));
    }

    private void setCheckingState(boolean checking, String statusMessage) {
        if (checkUpdatesButton != null) {
            checkUpdatesButton.setEnabled(!checking);
            checkUpdatesButton.setText(checking ? R.string.update_checking : R.string.update_check_action);
        }
        if (updateStatusText != null) {
            if (statusMessage != null && !statusMessage.isEmpty()) {
                updateStatusText.setText(statusMessage);
                updateStatusText.setVisibility(View.VISIBLE);
            } else {
                updateStatusText.setVisibility(View.GONE);
            }
        }
    }

    private void dismissUpdateDialog() {
        if (activeUpdateDialog != null) {
            try {
                if (activeUpdateDialog.isShowing()) {
                    activeUpdateDialog.dismiss();
                }
            } catch (Exception ignored) {
            }
            activeUpdateDialog = null;
        }
    }

    private void openExternalBrowser(String url) {
        if (url == null || url.trim().isEmpty()) return;
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.about_open_browser_error, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (updateRuntime != null) {
            updateRuntime.updateLifecycle(false, false);
        }
        dismissUpdateDialog();
    }

    @Override
    protected void onDestroy() {
        dismissUpdateDialog();
        if (updateRuntime != null) {
            updateRuntime.dispose();
            updateRuntime = null;
        }
        super.onDestroy();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
