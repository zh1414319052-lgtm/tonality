package net.currit.tonality;

import android.animation.ValueAnimator;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;

import net.currit.tonality.updates.HaokeUpdateModels;
import net.currit.tonality.updates.HaokeUpdateRuntime;
import net.currit.tonality.updates.UpdateAvailableDialog;

import java.util.List;

import mn.tck.semitone.PianoEngine;
import mn.tck.semitone.PianoView;

public class TonalityMainActivity extends BaseActivity {

    private TonalityPianoView piano;
    private TextView hudPrimary;
    private TextView hudSecondary;
    private TextView playScaleButton;
    private TextView sustainButton;
    private TextView rootNoteButton;
    private TextView scaleButton;
    private View practiceStripScroll;
    private LinearLayout practiceStripContainer;

    // Quiz bar views
    private View quizBar;
    private TextView quizPromptText;
    private TextView quizScoreText;
    private TextView quizReplayBtn;
    private TextView quizExitBtn;
    private GridLayout quizOptionsGrid;

    private final TonalityDialogs dialogs = new TonalityDialogs();
    private final QuizManager quizManager = new QuizManager();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private MidiInputManager midiInputManager;
    private MelodyRecorder melodyRecorder;
    private HaokeUpdateRuntime updateRuntime;
    private AlertDialog activeUpdateDialog;

    private String activeChordGuideTitle;
    private int selectedDiatonicIndex = -1;
    private boolean quizAwaitingNext = false;

    private final Runnable quizNextRunnable = () -> {
        quizAwaitingNext = false;
        if (quizManager.isActive()) {
            advanceQuizQuestion();
        }
    };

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
        PianoEngine.setOnMetronomeBeatListener((beatIndex, beatsPerBar) -> {
            dialogs.notifyMetronomeBeat(beatIndex, beatsPerBar);
        });

        piano = findViewById(R.id.piano);
        hudPrimary = findViewById(R.id.hud_primary);
        hudSecondary = findViewById(R.id.hud_secondary);
        playScaleButton = findViewById(R.id.button_play_scale);
        sustainButton = findViewById(R.id.button_sustain);
        rootNoteButton = findViewById(R.id.button_root_note);
        scaleButton = findViewById(R.id.button_scale);
        practiceStripScroll = findViewById(R.id.practice_strip_scroll);
        practiceStripContainer = findViewById(R.id.practice_strip_container);

        quizBar = findViewById(R.id.quiz_bar);
        quizPromptText = findViewById(R.id.quiz_prompt_text);
        quizScoreText = findViewById(R.id.quiz_score_text);
        quizReplayBtn = findViewById(R.id.quiz_replay_btn);
        quizExitBtn = findViewById(R.id.quiz_exit_btn);
        quizOptionsGrid = findViewById(R.id.quiz_options_grid);

        ImageButton sizingButton = findViewById(R.id.button_sizing);
        ImageButton octaveDownButton = findViewById(R.id.keys_octave_down);
        ImageButton octaveUpButton = findViewById(R.id.keys_octave_up);
        ImageButton moreButton = findViewById(R.id.button_more);

        // Attach restrained tactile spring micro-feedback to primary chrome buttons
        attachPressSpring(sustainButton);
        attachPressSpring(playScaleButton);
        attachPressSpring(sizingButton);
        attachPressSpring(octaveDownButton);
        attachPressSpring(octaveUpButton);
        attachPressSpring(rootNoteButton);
        attachPressSpring(scaleButton);
        attachPressSpring(moreButton);

        setupMelodyRecorder();
        setupMidiInput();
        setupUpdateRuntime();

        sizingButton.setOnClickListener(v -> dialogs.showAdjustKeyboardSheet(this, piano));
        octaveDownButton.setOnClickListener(v -> piano.octaveLeft(v));
        octaveUpButton.setOnClickListener(v -> piano.octaveRight(v));

        rootNoteButton.setOnClickListener(v ->
                dialogs.showRootNoteSheet(this, piano, () -> {
                    activeChordGuideTitle = null;
                    selectedDiatonicIndex = -1;
                    syncAllUi();
                }));

        scaleButton.setOnClickListener(v ->
                dialogs.showScalePickerSheet(this, piano, () -> {
                    activeChordGuideTitle = null;
                    selectedDiatonicIndex = -1;
                    syncAllUi();
                }));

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

        quizReplayBtn.setOnClickListener(v -> replayCurrentQuizQuestion());
        quizExitBtn.setOnClickListener(v -> stopQuizMode());

        moreButton.setOnClickListener(v -> dialogs.showDisplaySettingsSheet(
                this,
                piano,
                midiInputManager,
                this::recreate,
                this::syncPracticeStripVisibility,
                () -> startActivity(new Intent(TonalityMainActivity.this, AboutTonalityActivity.class))
        ));

        piano.setOnKeyboardConfigChangedListener(this::syncAllUi);
        piano.setOnActiveNotesChangedListener(this::onActiveNotesChanged);
        piano.setOnNoteEventListener(new PianoView.OnNoteEventListener() {
            @Override
            public void onNotePlayed(int midi, float velocity) {
                if (melodyRecorder != null && melodyRecorder.isRecording()) {
                    melodyRecorder.recordNoteOn(midi, velocity);
                }
                if (quizManager.isActive() && !quizAwaitingNext
                        && quizManager.getMode() == QuizManager.MODE_FIND_KEY) {
                    handleQuizKeyAnswer(midi);
                }
            }

            @Override
            public void onNoteReleased(int midi) {
                if (melodyRecorder != null && melodyRecorder.isRecording()) {
                    melodyRecorder.recordNoteOff(midi);
                }
            }
        });

        PianoEngine.prewarmRange(piano.getLowestVisibleMidi() - 1, piano.getHighestVisibleMidi() + 1);
        syncAllUi();
    }

    private void attachPressSpring(@NonNull View target) {
        target.setOnTouchListener((v, event) -> {
            boolean animEnabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
            if (!animEnabled) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().cancel();
                v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(85L)
                        .setInterpolator(new DecelerateInterpolator()).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().cancel();
                v.animate().scaleX(1f).scaleY(1f).setDuration(135L)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
            return false;
        });
    }

    private void setupMelodyRecorder() {
        melodyRecorder = new MelodyRecorder(this, new MelodyRecorder.PlaybackCallback() {
            @Override
            public void onPlaybackNoteOn(int midi, float velocity) {
                piano.setPlaybackLight(midi, true);
                PianoEngine.playNote(midi, piano.getConcertA(), piano.isSustainPedal(),
                        piano.isContinuousTone(), piano.getTimbre(), velocity);
            }

            @Override
            public void onPlaybackNoteOff(int midi) {
                piano.setPlaybackLight(midi, false);
                PianoEngine.stopNote(midi, !piano.isSustainPedal() || piano.isContinuousTone());
            }

            @Override
            public void onPlaybackStateChanged(boolean playing) {
                if (!playing) {
                    piano.clearAllPlaybackLights();
                }
                rebuildPracticeStrip();
            }

            @Override
            public void onRecordingStateChanged(boolean recording, int noteCount) {
                rebuildPracticeStrip();
            }
        });
    }

    private void setupMidiInput() {
        midiInputManager = new MidiInputManager(this, new MidiInputManager.Listener() {
            @Override
            public void onMidiNoteOn(int midi, float velocity) {
                if (piano != null) {
                    piano.onExternalMidiNoteOn(midi, velocity);
                }
            }

            @Override
            public void onMidiNoteOff(int midi) {
                if (piano != null) {
                    piano.onExternalMidiNoteOff(midi);
                }
            }

            @Override
            public void onMidiSustainChanged(boolean sustainDown) {
                if (piano != null) {
                    piano.setSustainPedal(sustainDown);
                    syncSustainButton();
                }
            }

            @Override
            public void onMidiDevicesChanged(@NonNull List<String> connectedDeviceNames) {
                if (!connectedDeviceNames.isEmpty()) {
                    Toast.makeText(
                            TonalityMainActivity.this,
                            getString(R.string.midi_status_connected, connectedDeviceNames.get(0)),
                            Toast.LENGTH_SHORT
                    ).show();
                }
            }
        });
        midiInputManager.start();
    }

    private void setupUpdateRuntime() {
        updateRuntime = new HaokeUpdateRuntime(this, new HaokeUpdateRuntime.UiCallbacks() {
            @Override
            public boolean canPresentOfferNow() {
                return !isFinishing()
                        && !isDestroyed()
                        && !quizManager.isActive()
                        && !dialogs.hasActiveDialog()
                        && (piano == null || !piano.isScalePreviewRunning())
                        && (melodyRecorder == null || (!melodyRecorder.isRecording() && !melodyRecorder.isPlaying()))
                        && (activeUpdateDialog == null || !activeUpdateDialog.isShowing());
            }

            @Override
            public void showUpdateOffer(HaokeUpdateModels.Release release, HaokeUpdateRuntime runtime) {
                if (!canPresentOfferNow()) return;
                activeUpdateDialog = UpdateAvailableDialog.show(TonalityMainActivity.this, release, runtime);
            }

            @Override
            public void showManualStatus(HaokeUpdateModels.ResultKind kind, String errorCode) {
                // Automatic foreground checks remain silent on no-update / transient errors.
            }

            @Override
            public void openExternalUrl(String url) {
                if (url == null || url.trim().isEmpty()) return;
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                try {
                    startActivity(intent);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(TonalityMainActivity.this, R.string.about_open_browser_error, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void dismissUpdateDialogSafely() {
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

    private void syncAllUi() {
        int root = piano.getRootNote();
        int scaleIdx = piano.getScale();
        MusicTheory.ScaleDef scaleDef = MusicTheory.getScale(scaleIdx);

        rootNoteButton.setText(MusicTheory.DUAL_NOTE_NAMES[root]);
        scaleButton.setText(scaleDef.nameResId);

        syncSustainButton();
        syncPlayScaleButton();
        syncPracticeStripVisibility();
        rebuildPracticeStrip();
        renderIdleHud();
    }

    private void syncPracticeStripVisibility() {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        boolean show = sp.getBoolean(TonalityPianoView.PREF_SHOW_PRACTICE_STRIP, true);
        practiceStripScroll.setVisibility((show && !quizManager.isActive()) ? View.VISIBLE : View.GONE);
    }

    private void rebuildPracticeStrip() {
        if (practiceStripContainer == null) return;
        practiceStripContainer.removeAllViews();

        float density = getResources().getDisplayMetrics().density;
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        boolean arpeggio = sp.getBoolean(TonalityDialogs.PREF_CHORD_ARPEGGIO, false);

        // 1. If a chord guide is currently lit, offer a 1-tap Clear keycap
        if (piano.hasChordGuide()) {
            TextView clearChip = createToolKeycap(
                    getString(R.string.chip_clear_chord),
                    true,
                    ContextCompat.getColor(this, R.color.recordActive),
                    ContextCompat.getColor(this, R.color.white)
            );
            clearChip.setOnClickListener(v -> {
                piano.clearChordGuide();
                activeChordGuideTitle = null;
                selectedDiatonicIndex = -1;
                rebuildPracticeStrip();
                renderIdleHud();
            });
            practiceStripContainer.addView(clearChip);
        }

        // 2. Two-line hardware-keycap Diatonic Chords (Style A: I/C, ii/Dm, ..., vii°/Bdim)
        List<MusicTheory.DiatonicChord> diatonics =
                MusicTheory.getDiatonicChords(piano.getScale(), piano.getRootNote());
        for (int i = 0; i < diatonics.size(); i++) {
            final int idx = i;
            final MusicTheory.DiatonicChord dc = diatonics.get(i);
            boolean isGuideActive = (idx == selectedDiatonicIndex && piano.hasChordGuide());
            // Highlight tonic I with subtle golden rim when no other chord guide is selected
            boolean showGoldRim = isGuideActive || (!piano.hasChordGuide() && idx == 0);
            View keycap = createDiatonicKeycap(dc.roman, dc.symbol, showGoldRim);
            keycap.setOnClickListener(v -> {
                if (selectedDiatonicIndex == idx && piano.hasChordGuide()) {
                    piano.clearChordGuide();
                    activeChordGuideTitle = null;
                    selectedDiatonicIndex = -1;
                    rebuildPracticeStrip();
                    renderIdleHud();
                } else {
                    int[] midis = MusicTheory.buildChordMidis(
                            dc.rootPitchClass, dc.chordDefIndex, 0, piano.getLowestVisibleMidi() + 4);
                    piano.setChordGuideAndPlay(midis, arpeggio);
                    selectedDiatonicIndex = idx;
                    boolean flats = MusicTheory.preferFlatsForRoot(dc.rootPitchClass);
                    String quality = getString(MusicTheory.getChordDef(dc.chordDefIndex).qualityNameResId);
                    activeChordGuideTitle = getString(
                            R.string.hud_chord_guide_format,
                            dc.roman + " " + dc.symbol,
                            quality,
                            MusicTheory.formatChordNotes(midis, flats)
                    );
                    rebuildPracticeStrip();
                    renderIdleHud();
                }
            });
            practiceStripContainer.addView(keycap);
        }

        // Crisp vertical divider between Diatonic Chords and Studio Tools
        View div = new View(this);
        div.setBackgroundColor(ContextCompat.getColor(this, R.color.surfaceStroke));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                Math.max(1, (int) density), (int) (24 * density));
        dlp.setMargins((int) (4 * density), 0, (int) (8 * density), 0);
        div.setLayoutParams(dlp);
        practiceStripContainer.addView(div);

        // 3. Chord Dictionary keycap
        TextView chordDictChip = createToolKeycap(getString(R.string.chip_chords), false, 0, 0);
        chordDictChip.setOnClickListener(v -> dialogs.showChordDictionarySheet(
                this,
                piano,
                new TonalityDialogs.ChordSelectionCallback() {
                    @Override
                    public void onChordHighlighted(String symbol, String quality, int[] midis, boolean arp) {
                        selectedDiatonicIndex = -1;
                        boolean flats = MusicTheory.preferFlatsForRoot(piano.getRootNote());
                        activeChordGuideTitle = getString(
                                R.string.hud_chord_guide_format,
                                symbol,
                                quality,
                                MusicTheory.formatChordNotes(midis, flats)
                        );
                        rebuildPracticeStrip();
                        renderIdleHud();
                    }

                    @Override
                    public void onChordCleared() {
                        selectedDiatonicIndex = -1;
                        activeChordGuideTitle = null;
                        rebuildPracticeStrip();
                        renderIdleHud();
                    }
                }
        ));
        practiceStripContainer.addView(chordDictChip);

        // 4. Metronome keycap
        boolean metroOn = PianoEngine.isMetronomeRunning();
        String metroLabel = metroOn
                ? getString(R.string.chip_metronome_bpm, PianoEngine.getMetronomeBpm())
                : getString(R.string.chip_metronome);
        TextView metroChip = createToolKeycap(
                metroLabel,
                metroOn,
                ContextCompat.getColor(this, R.color.keycapActiveBg),
                ContextCompat.getColor(this, R.color.keycapActiveText)
        );
        if (metroOn) {
            metroChip.setBackgroundResource(R.drawable.bg_chord_keycap_active);
        }
        metroChip.setOnClickListener(v -> dialogs.showMetronomeSheet(this, this::rebuildPracticeStrip));
        practiceStripContainer.addView(metroChip);

        // 5. Ear & Key Quiz keycap
        TextView quizChip = createToolKeycap(getString(R.string.chip_quiz), false, 0, 0);
        quizChip.setOnClickListener(v -> dialogs.showQuizSelectSheet(this, this::startQuizMode));
        practiceStripContainer.addView(quizChip);

        // 6. Melody Recorder keycap
        boolean isRec = melodyRecorder != null && melodyRecorder.isRecording();
        boolean isPlay = melodyRecorder != null && melodyRecorder.isPlaying();
        TextView recChip;
        if (isRec) {
            recChip = createToolKeycap(
                    getString(R.string.chip_recording_live, melodyRecorder.getRecordedNoteCount()),
                    true,
                    ContextCompat.getColor(this, R.color.recordActive),
                    ContextCompat.getColor(this, R.color.white)
            );
        } else if (isPlay) {
            recChip = createToolKeycap(
                    getString(R.string.chip_playing_live),
                    true,
                    ContextCompat.getColor(this, R.color.keycapActiveBg),
                    ContextCompat.getColor(this, R.color.keycapActiveText)
            );
            recChip.setBackgroundResource(R.drawable.bg_chord_keycap_active);
        } else {
            recChip = createToolKeycap(getString(R.string.chip_recorder), false, 0, 0);
        }
        recChip.setOnClickListener(v -> dialogs.showRecorderSheet(this, melodyRecorder, this::rebuildPracticeStrip));
        practiceStripContainer.addView(recChip);

        // 7. Scale Lock quick cycle keycap
        int lockMode = piano.getScaleLockMode();
        String lockLabel;
        if (lockMode == TonalityPianoView.SCALE_LOCK_MUTE) {
            lockLabel = getString(R.string.chip_scale_lock_mute);
        } else if (lockMode == TonalityPianoView.SCALE_LOCK_KEYS_ONLY) {
            lockLabel = getString(R.string.chip_scale_lock_only);
        } else {
            lockLabel = getString(R.string.chip_scale_lock_off);
        }
        boolean lockActive = (lockMode != TonalityPianoView.SCALE_LOCK_OFF);
        TextView lockChip = createToolKeycap(
                lockLabel,
                lockActive,
                ContextCompat.getColor(this, R.color.keycapActiveBg),
                ContextCompat.getColor(this, R.color.keycapActiveText)
        );
        if (lockActive) {
            lockChip.setBackgroundResource(R.drawable.bg_chord_keycap_active);
        }
        lockChip.setOnClickListener(v -> piano.cycleScaleLockMode());
        practiceStripContainer.addView(lockChip);
    }

    private View createDiatonicKeycap(@NonNull String roman, @NonNull String symbol, boolean active) {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout cap = new LinearLayout(this);
        cap.setOrientation(LinearLayout.VERTICAL);
        cap.setGravity(Gravity.CENTER);
        cap.setClickable(true);
        cap.setFocusable(true);
        cap.setBackgroundResource(active ? R.drawable.bg_chord_keycap_active : R.drawable.bg_chord_keycap);
        cap.setMinimumWidth((int) (33 * density));
        int hPad = (int) (5 * density);
        cap.setPadding(hPad, (int) (3 * density), hPad, (int) (3 * density));

        TextView tvRoman = new TextView(this);
        tvRoman.setText(roman);
        tvRoman.setIncludeFontPadding(false);
        tvRoman.setSingleLine(true);
        tvRoman.setGravity(Gravity.CENTER);
        tvRoman.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        tvRoman.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.0f);
        tvRoman.setTextColor(ContextCompat.getColor(
                this, active ? R.color.keycapActiveText : R.color.keycapTextPrimary));

        TextView tvSym = new TextView(this);
        tvSym.setText(symbol);
        tvSym.setIncludeFontPadding(false);
        tvSym.setSingleLine(true);
        tvSym.setGravity(Gravity.CENTER);
        tvSym.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        tvSym.setTextColor(ContextCompat.getColor(
                this, active ? R.color.keycapActiveText : R.color.keycapTextSecondary));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = (int) (1.5f * density);
        tvSym.setLayoutParams(slp);

        cap.addView(tvRoman);
        cap.addView(tvSym);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) (36 * density));
        lp.setMarginEnd((int) (4.5f * density));
        cap.setLayoutParams(lp);
        attachPressSpring(cap);
        return cap;
    }

    private TextView createToolKeycap(@NonNull String text, boolean customColors, int solidBgColor, int textColor) {
        float density = getResources().getDisplayMetrics().density;
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setSingleLine(true);
        btn.setGravity(Gravity.CENTER);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
        int hPad = (int) (12 * density);
        btn.setPadding(hPad, 0, hPad, 0);

        if (customColors) {
            btn.setBackgroundResource(R.drawable.bg_chord_keycap);
            ViewCompat.setBackgroundTintList(btn, ColorStateList.valueOf(solidBgColor));
            btn.setTextColor(textColor);
        } else {
            btn.setBackgroundResource(R.drawable.bg_chord_keycap);
            btn.setTextColor(ContextCompat.getColor(this, R.color.keycapTextPrimary));
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) (36 * density));
        lp.setMarginEnd((int) (5.5f * density));
        btn.setLayoutParams(lp);
        attachPressSpring(btn);
        return btn;
    }

    // --- Quiz Flow ---

    private void startQuizMode(int mode) {
        piano.stopScalePreview();
        piano.clearChordGuide();
        activeChordGuideTitle = null;
        selectedDiatonicIndex = -1;
        if (melodyRecorder != null) {
            melodyRecorder.stopPlayback();
        }
        quizAwaitingNext = false;
        uiHandler.removeCallbacks(quizNextRunnable);
        quizManager.start(mode);
        quizBar.setVisibility(View.VISIBLE);
        syncPracticeStripVisibility();
        advanceQuizQuestion();
    }

    private void stopQuizMode() {
        uiHandler.removeCallbacks(quizNextRunnable);
        quizAwaitingNext = false;
        quizManager.stop();
        quizBar.setVisibility(View.GONE);
        syncPracticeStripVisibility();
        rebuildPracticeStrip();
        renderIdleHud();
    }

    private void advanceQuizQuestion() {
        QuizManager.Question q = quizManager.nextQuestion(
                this,
                piano.getScale(),
                piano.getRootNote(),
                piano.getLowestVisibleMidi(),
                piano.getHighestVisibleMidi()
        );
        quizPromptText.setTextColor(ContextCompat.getColor(this, R.color.colorOnPrimaryContainer));
        quizPromptText.setText(q.promptText);
        quizScoreText.setText(getString(
                R.string.quiz_score_format,
                quizManager.getCorrectCount(),
                quizManager.getTotalCount(),
                quizManager.getStreak()
        ));

        if (q.mode == QuizManager.MODE_FIND_KEY) {
            quizReplayBtn.setVisibility(View.GONE);
            quizOptionsGrid.setVisibility(View.GONE);
        } else {
            quizReplayBtn.setVisibility(View.VISIBLE);
            quizOptionsGrid.setVisibility(View.VISIBLE);
            populateQuizOptionButtons(q);
            replayCurrentQuizQuestion();
        }
    }

    private void populateQuizOptionButtons(@NonNull QuizManager.Question q) {
        quizOptionsGrid.removeAllViews();
        if (q.optionLabels == null) return;
        float density = getResources().getDisplayMetrics().density;
        int m = (int) (3 * density);
        for (int i = 0; i < q.optionLabels.length; i++) {
            final int optIdx = i;
            MaterialButton btn = new MaterialButton(
                    this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(q.optionLabels[i]);
            btn.setAllCaps(false);
            btn.setSingleLine(true);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            btn.setTextColor(ContextCompat.getColor(this, R.color.textPrimary));
            btn.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.surfaceElevated));
            btn.setStrokeColor(ContextCompat.getColorStateList(this, R.color.surfaceStroke));
            btn.setStrokeWidth(Math.max(1, (int) density));
            btn.setCornerRadius((int) (10 * density));
            btn.setInsetTop(0);
            btn.setInsetBottom(0);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = (int) (38 * density);
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(m, m, m, m);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> handleQuizOptionAnswer(optIdx));
            quizOptionsGrid.addView(btn);
        }
    }

    private void replayCurrentQuizQuestion() {
        QuizManager.Question q = quizManager.getCurrentQuestion();
        if (q == null || q.playbackMidis == null || q.playbackMidis.length == 0) return;
        if (q.mode == QuizManager.MODE_EAR_INTERVAL && q.playbackMidis.length == 2) {
            PianoEngine.playNote(q.playbackMidis[0], piano.getConcertA(), true, false, piano.getTimbre(), 0.88f);
            uiHandler.postDelayed(() -> {
                if (quizManager.isActive()) {
                    PianoEngine.playNote(q.playbackMidis[1], piano.getConcertA(), true, false, piano.getTimbre(), 0.88f);
                }
            }, 420L);
        } else {
            for (int i = 0; i < q.playbackMidis.length; i++) {
                final int midi = q.playbackMidis[i];
                uiHandler.postDelayed(() -> {
                    if (quizManager.isActive()) {
                        PianoEngine.playNote(midi, piano.getConcertA(), true, false, piano.getTimbre(), 0.85f);
                    }
                }, i * 35L);
            }
        }
    }

    private void handleQuizKeyAnswer(int midi) {
        QuizManager.Question q = quizManager.getCurrentQuestion();
        if (q == null) return;
        boolean ok = quizManager.submitKeyPress(midi);
        quizAwaitingNext = true;
        piano.flashQuizKey(ok ? midi : q.targetMidi, ok);
        if (ok) {
            quizPromptText.setTextColor(ContextCompat.getColor(this, R.color.quizCorrect));
            quizPromptText.setText(getString(R.string.quiz_feedback_correct, q.answerLabel));
        } else {
            quizPromptText.setTextColor(ContextCompat.getColor(this, R.color.quizWrong));
            quizPromptText.setText(getString(R.string.quiz_feedback_wrong, q.answerLabel));
        }
        quizScoreText.setText(getString(
                R.string.quiz_score_format,
                quizManager.getCorrectCount(),
                quizManager.getTotalCount(),
                quizManager.getStreak()
        ));
        uiHandler.removeCallbacks(quizNextRunnable);
        uiHandler.postDelayed(quizNextRunnable, 950L);
    }

    private void handleQuizOptionAnswer(int optionIndex) {
        if (quizAwaitingNext) return;
        QuizManager.Question q = quizManager.getCurrentQuestion();
        if (q == null) return;
        boolean ok = quizManager.submitOption(optionIndex);
        quizAwaitingNext = true;

        for (int i = 0; i < quizOptionsGrid.getChildCount(); i++) {
            View child = quizOptionsGrid.getChildAt(i);
            if (child instanceof MaterialButton) {
                MaterialButton b = (MaterialButton) child;
                b.setEnabled(false);
                if (i == q.correctOptionIndex) {
                    b.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.quizCorrect));
                    b.setTextColor(ContextCompat.getColor(this, R.color.white));
                } else if (i == optionIndex && !ok) {
                    b.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.quizWrong));
                    b.setTextColor(ContextCompat.getColor(this, R.color.white));
                }
            }
        }

        if (ok) {
            quizPromptText.setTextColor(ContextCompat.getColor(this, R.color.quizCorrect));
            quizPromptText.setText(getString(R.string.quiz_feedback_correct, q.answerLabel));
        } else {
            quizPromptText.setTextColor(ContextCompat.getColor(this, R.color.quizWrong));
            quizPromptText.setText(getString(R.string.quiz_feedback_wrong, q.answerLabel));
        }
        quizScoreText.setText(getString(
                R.string.quiz_score_format,
                quizManager.getCorrectCount(),
                quizManager.getTotalCount(),
                quizManager.getStreak()
        ));
        uiHandler.removeCallbacks(quizNextRunnable);
        uiHandler.postDelayed(quizNextRunnable, 1100L);
    }

    private void syncSustainButton() {
        boolean pedalOn = piano.isSustainPedal();
        sustainButton.setText(pedalOn ? R.string.action_sustain_on : R.string.action_sustain_off);
        if (pedalOn) {
            sustainButton.setBackgroundResource(R.drawable.bg_gold_outlined_pill);
            sustainButton.setTextColor(ContextCompat.getColor(this, R.color.textGold));
        } else {
            sustainButton.setBackgroundResource(R.drawable.bg_dock_keycap);
            sustainButton.setTextColor(ContextCompat.getColor(this, R.color.textSecondary));
        }
    }

    private void syncPlayScaleButton() {
        boolean playing = piano.isScalePreviewRunning();
        playScaleButton.setText(playing ? R.string.action_stop_scale : R.string.action_play_scale);
        Drawable icon = ContextCompat.getDrawable(this, playing ? R.drawable.ic_stop : R.drawable.ic_play_arrow);
        if (icon != null) {
            icon = DrawableCompat.wrap(icon.mutate());
            DrawableCompat.setTint(icon, ContextCompat.getColor(this, R.color.colorOnPrimary));
            int sizePx = Math.round(15f * getResources().getDisplayMetrics().density);
            icon.setBounds(0, 0, sizePx, sizePx);
        }
        playScaleButton.setCompoundDrawablesRelative(icon, null, null, null);
    }

    private void renderIdleHud() {
        int root = piano.getRootNote();
        int scaleIdx = piano.getScale();
        MusicTheory.ScaleDef scaleDef = MusicTheory.getScale(scaleIdx);
        String rangeText = piano.getVisibleRangeText();

        if (activeChordGuideTitle != null && piano.hasChordGuide()) {
            hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.chordGuideAccent));
            hudPrimary.setText(activeChordGuideTitle);
            hudSecondary.setText(rangeText + " · " + getString(R.string.hud_tap_to_play));
            return;
        }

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
            if (!PianoEngine.isPlayableMidi(midi, piano.getTimbre(), piano.isContinuousTone())) {
                hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.colorAccent));
                hudPrimary.setText(R.string.hud_out_of_range);
                hudSecondary.setText(piano.getVisibleRangeText());
                return;
            }
            String note = MusicTheory.midiToNoteName(midi, flats);
            String interval = MusicTheory.intervalName(midi, piano.getRootNote());
            String freq = MusicTheory.formatFrequency(midi, piano.getConcertA());
            hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.textGold));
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
            hudPrimary.setTextColor(ContextCompat.getColor(this, R.color.textGold));
            hudPrimary.setText(getString(R.string.hud_notes_format, noteList.toString()));
            hudSecondary.setText(piano.getVisibleRangeText());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        PianoEngine.onActivityResume();
        rebuildPracticeStrip();
        if (updateRuntime != null) {
            boolean canPrompt = !quizManager.isActive()
                    && !dialogs.hasActiveDialog()
                    && (melodyRecorder == null || (!melodyRecorder.isRecording() && !melodyRecorder.isPlaying()));
            updateRuntime.updateLifecycle(true, canPrompt);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (updateRuntime != null) {
            updateRuntime.updateLifecycle(false, false);
        }
        dismissUpdateDialogSafely();
        uiHandler.removeCallbacks(quizNextRunnable);
        if (melodyRecorder != null) {
            melodyRecorder.stopPlayback();
        }
        if (piano != null) {
            piano.stopScalePreview();
            piano.clearAllPlaybackLights();
            piano.releaseAllKeys();
        }
        PianoEngine.onActivityPause();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        PianoEngine.setOnMetronomeBeatListener(null);
        dismissUpdateDialogSafely();
        if (updateRuntime != null) {
            updateRuntime.dispose();
            updateRuntime = null;
        }
        if (midiInputManager != null) {
            midiInputManager.stop();
        }
        if (melodyRecorder != null) {
            melodyRecorder.stopPlayback();
        }
        dialogs.dismissActive();
        if (piano != null) {
            piano.stopScalePreview();
            piano.clearAllPlaybackLights();
            piano.releaseAllKeys();
        }
        PianoEngine.release();
        super.onDestroy();
    }
}
