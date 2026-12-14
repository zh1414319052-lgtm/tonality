package net.currit.tonality;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;

import mn.tck.semitone.PianoEngine;

public class TonalityMainActivity extends BaseActivity {

    private TonalityPianoView piano;
    private TextView hudPrimary;
    private TextView hudSecondary;
    private MaterialButton playScaleButton;
    private MaterialButton sustainButton;
    private MaterialButton rootNoteButton;
    private MaterialButton scaleButton;

    private final TonalityDialogs dialogs = new TonalityDialogs();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_tonality_main);

        boolean darkMode = TonalityThemeManager.isDarkTheme(TonalityThemeManager.getSavedTheme(this));
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(!darkMode);
            insetsController.setAppearanceLightNavigationBars(!darkMode);
        }

        View rootContainer = findViewById(R.id.root_container);
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        PianoEngine.acquire(this);

        piano = findViewById(R.id.piano);
        hudPrimary = findViewById(R.id.hud_primary);
        hudSecondary = findViewById(R.id.hud_secondary);
        playScaleButton = findViewById(R.id.button_play_scale);
        sustainButton = findViewById(R.id.button_sustain);
        rootNoteButton = findViewById(R.id.button_root_note);
        scaleButton = findViewById(R.id.button_scale);

        ImageButton sizingButton = findViewById(R.id.button_sizing);
        ImageButton octaveDownButton = findViewById(R.id.keys_octave_down);
        ImageButton octaveUpButton = findViewById(R.id.keys_octave_up);
        ImageButton moreButton = findViewById(R.id.button_more);

        sizingButton.setOnClickListener(v -> dialogs.showAdjustKeyboardSheet(this, piano));
        octaveDownButton.setOnClickListener(v -> piano.octaveLeft(v));
        octaveUpButton.setOnClickListener(v -> piano.octaveRight(v));

        rootNoteButton.setOnClickListener(v ->
                dialogs.showRootNoteSheet(this, piano, this::syncControlsAndIdleHud));

        scaleButton.setOnClickListener(v ->
                dialogs.showScalePickerSheet(this, piano, this::syncControlsAndIdleHud));

        sustainButton.setOnClickListener(v -> {
            piano.toggleSustainPedal();
            syncSustainButton();
        });

        playScaleButton.setOnClickListener(v -> {
            if (piano.isScalePreviewRunning()) {
                piano.stopScalePreview();
                syncPlayScaleButton();
            } else {
                piano.startScalePreview(this::syncPlayScaleButton);
                syncPlayScaleButton();
            }
        });

        moreButton.setOnClickListener(v -> dialogs.showDisplaySettingsSheet(
                this,
                piano,
                this::recreate,
                () -> startActivity(new Intent(TonalityMainActivity.this, AboutTonalityActivity.class))
        ));

        piano.setOnKeyboardConfigChangedListener(this::syncControlsAndIdleHud);
        piano.setOnActiveNotesChangedListener(this::onActiveNotesChanged);

        // Pre-warm currently visible keys immediately on startup
        PianoEngine.prewarmRange(piano.getLowestVisibleMidi() - 1, piano.getHighestVisibleMidi() + 1);

        syncControlsAndIdleHud();
    }

    private void syncControlsAndIdleHud() {
        int root = piano.getRootNote();
        int scaleIdx = piano.getScale();
        MusicTheory.ScaleDef scaleDef = MusicTheory.getScale(scaleIdx);

        rootNoteButton.setText(MusicTheory.DUAL_NOTE_NAMES[root]);
        scaleButton.setText(scaleDef.nameResId);

        syncSustainButton();
        syncPlayScaleButton();
        renderIdleHud();
    }

    private void syncSustainButton() {
        boolean pedalOn = piano.isSustainPedal();
        sustainButton.setText(pedalOn ? R.string.action_sustain_on : R.string.action_sustain_off);
        if (pedalOn) {
            sustainButton.setBackgroundTintList(
                    ContextCompat.getColorStateList(this, R.color.colorPrimaryContainer));
            sustainButton.setTextColor(ContextCompat.getColor(this, R.color.colorOnPrimaryContainer));
        } else {
            sustainButton.setBackgroundTintList(
                    ContextCompat.getColorStateList(this, R.color.surfaceElevated));
            sustainButton.setTextColor(ContextCompat.getColor(this, R.color.textSecondary));
        }
    }

    private void syncPlayScaleButton() {
        boolean playing = piano.isScalePreviewRunning();
        playScaleButton.setText(playing ? R.string.action_stop_scale : R.string.action_play_scale);
        playScaleButton.setIconResource(playing ? R.drawable.ic_stop : R.drawable.ic_play_arrow);
    }

    private void renderIdleHud() {
        int root = piano.getRootNote();
        int scaleIdx = piano.getScale();
        MusicTheory.ScaleDef scaleDef = MusicTheory.getScale(scaleIdx);
        String rangeText = piano.getVisibleRangeText();

        hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.textPrimary));
        if (scaleIdx > 0 && scaleDef.semitones.length > 0) {
            boolean flats = MusicTheory.preferFlatsForRoot(root);
            String rootLabel = MusicTheory.pitchClassName(root, flats);
            String scaleName = getString(scaleDef.nameResId);
            String notes = MusicTheory.formatScaleNotes(scaleIdx, root);
            hudPrimary.setText(getString(R.string.hud_scale_notes_format, rootLabel, scaleName, notes));
            hudSecondary.setText(rangeText + " · " + getString(R.string.hud_tap_to_play));
        } else {
            hudPrimary.setText(R.string.hud_no_scale_hint);
            hudSecondary.setText(rangeText + " · " + getString(R.string.hud_tap_to_play));
        }
    }

    private void onActiveNotesChanged(int[] activeMidis, int lastPlayedMidi) {
        if (activeMidis == null || activeMidis.length == 0) {
            renderIdleHud();
            return;
        }

        boolean flats = MusicTheory.preferFlatsForRoot(piano.getRootNote());

        if (activeMidis.length == 1) {
            int midi = activeMidis[0];
            if (!PianoEngine.isPlayableSample(midi) && !piano.isContinuousTone()) {
                hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.colorAccent));
                hudPrimary.setText(R.string.hud_out_of_range);
                hudSecondary.setText(piano.getVisibleRangeText());
                return;
            }
            String note = MusicTheory.midiToNoteName(midi, flats);
            String interval = MusicTheory.intervalName(midi, piano.getRootNote());
            String freq = MusicTheory.formatFrequency(midi, piano.getConcertA());
            hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.colorPrimary));
            hudPrimary.setText(getString(R.string.hud_note_detail_format, note, interval, freq));
            hudSecondary.setText(piano.getVisibleRangeText());
            return;
        }

        StringBuilder noteList = new StringBuilder();
        for (int i = 0; i < activeMidis.length; i++) {
            if (i > 0) noteList.append(" · ");
            noteList.append(MusicTheory.midiToNoteName(activeMidis[i], flats));
        }

        MusicTheory.ChordMatch chord = MusicTheory.detectChord(activeMidis);
        if (chord != null) {
            String symbol = chord.formatSymbol(flats);
            String quality = chord.formatLocalizedQuality(this);
            hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.hudChordText));
            hudPrimary.setText(getString(R.string.hud_chord_format, symbol, quality));
            hudSecondary.setText(noteList.toString());
        } else {
            hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.colorPrimary));
            hudPrimary.setText(getString(R.string.hud_notes_format, noteList.toString()));
            hudSecondary.setText(piano.getVisibleRangeText());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        PianoEngine.onActivityResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (piano != null) {
            piano.stopScalePreview();
            piano.releaseAllKeys();
        }
        PianoEngine.onActivityPause();
    }

    @Override
    protected void onDestroy() {
        dialogs.dismissActive();
        if (piano != null) {
            piano.stopScalePreview();
            piano.releaseAllKeys();
        }
        PianoEngine.release();
        super.onDestroy();
    }
}
