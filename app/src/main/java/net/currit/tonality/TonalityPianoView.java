package net.currit.tonality;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import mn.tck.semitone.PianoEngine;
import mn.tck.semitone.PianoView;

import static android.content.res.Configuration.ORIENTATION_PORTRAIT;

public class TonalityPianoView extends PianoView {

    public interface OnKeyboardConfigChangedListener {
        void onKeyboardConfigChanged();
    }

    public static final int MIN_ROWS = 1;
    public static final int MAX_ROWS = 5;
    public static final int MIN_KEYS = 7;
    public static final int MAX_KEYS = 21;
    public static final int MIN_WHITE_PITCH = 14; // C1 (MIDI 24)
    public static final int MAX_WHITE_PITCH = 56; // C7 (MIDI 96)

    public static final String PREF_SCALE = "scale";
    public static final String PREF_SCALE_ROOT = "scale_root";
    public static final String PREF_LABEL_INTERVALS = "label_intervals";
    public static final String PREF_LABEL_DEGREES = "label_degrees";
    public static final String PREF_ROWS_TOP_DOWN = "rows_top_down";
    public static final String PREF_SUSTAIN_PEDAL = "sustain_pedal";

    public static final int PREF_SCALE_DEFAULT = 1; // Natural Major for welcoming first-run visual clarity, or overridden by saved pref
    public static final int PREF_SCALE_ROOT_DEFAULT = 0; // C
    public static final boolean PREF_LABEL_INTERVALS_DEFAULT = true;
    public static final boolean PREF_LABEL_DEGREES_DEFAULT = false;
    public static final boolean PREF_ROWS_TOP_DOWN_DEFAULT = true;
    public static final boolean PREF_SUSTAIN_PEDAL_DEFAULT = true;

    protected int scale;
    protected int rootNote;
    protected boolean labelIntervals;
    protected boolean labelDegrees;
    protected boolean rowsTopDown;
    protected int uiTheme;

    private final Paint bedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint keyBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whiteKeyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whiteEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whitePressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whiteScalePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whiteScaleEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whiteRootPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint whiteRootEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackKeyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackBevelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackPressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackScalePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackRootPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint previewKeyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outOfRangeWhitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outOfRangeBlackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rootNotePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint intervalWhitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint intervalBlackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint intervalBlackRootPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint degreePillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint degreeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF keyRect = new RectF();
    private final RectF edgeRect = new RectF();
    private final RectF pillRect = new RectF();

    private final float density;
    private int cachedTextWidth = -1;
    private int cachedTextHeight = -1;
    private boolean cachedLandscape = false;
    private float cachedNoteTextSize = 24f;
    private float cachedIntervalTextSize = 16f;
    private float cachedBlackIntervalTextSize = 14f;
    private float cachedDegreeTextSize = 15f;

    private OnKeyboardConfigChangedListener configListener;

    // Scale preview sequencer state
    private final Handler previewHandler = new Handler(Looper.getMainLooper());
    private int[] previewSequence;
    private int previewIndex = -1;
    private int previewActiveMidi = -1;
    private Runnable previewFinishCallback;

    private final Runnable previewStepRunnable = new Runnable() {
        @Override
        public void run() {
            if (previewSequence == null || previewIndex < 0 || previewIndex >= previewSequence.length) {
                finishScalePreview();
                return;
            }
            if (previewActiveMidi >= 0) {
                PianoEngine.stopNote(previewActiveMidi, !sustainPedal || sustain);
            }
            int midi = previewSequence[previewIndex];
            previewActiveMidi = midi;
            PianoEngine.playNote(midi, concert_a, true, false);
            notifyPreviewNote(midi);
            invalidate();

            int delayMs = 260;
            if (previewIndex == previewSequence.length / 2 || previewIndex == previewSequence.length - 1) {
                delayMs = 440;
            }
            previewIndex++;
            if (previewIndex < previewSequence.length) {
                previewHandler.postDelayed(this, delayMs);
            } else {
                previewHandler.postDelayed(TonalityPianoView.this::finishScalePreview, 480);
            }
        }
    };

    public TonalityPianoView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;

        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        String orientation = getOrientationString();
        int defaultKeys = isLandscape() ? 10 : 7;
        int defaultRows = isLandscape() ? 1 : 2;
        rows = clamp(sp.getInt("piano_rows" + orientation, defaultRows), MIN_ROWS, MAX_ROWS);
        keys = clamp(sp.getInt("piano_keys" + orientation, defaultKeys), MIN_KEYS, MAX_KEYS);
        pitch = clamp(sp.getInt("piano_pitch" + orientation, 28), MIN_WHITE_PITCH, MAX_WHITE_PITCH);

        uiTheme = TonalityThemeManager.getSavedTheme(context);

        scale = clamp(sp.getInt(PREF_SCALE, PREF_SCALE_DEFAULT), 0, MusicTheory.getScaleCount() - 1);
        rootNote = MusicTheory.floorMod12(sp.getInt(PREF_SCALE_ROOT, PREF_SCALE_ROOT_DEFAULT));
        sustain = sp.getBoolean("sustain", false);
        sustainPedal = sp.getBoolean(PREF_SUSTAIN_PEDAL, PREF_SUSTAIN_PEDAL_DEFAULT);
        labelnotes = sp.getBoolean("labelnotes", true);
        labelc = sp.getBoolean("labelc", true);
        labelIntervals = sp.getBoolean(PREF_LABEL_INTERVALS, PREF_LABEL_INTERVALS_DEFAULT);
        labelDegrees = sp.getBoolean(PREF_LABEL_DEGREES, PREF_LABEL_DEGREES_DEFAULT);
        rowsTopDown = sp.getBoolean(PREF_ROWS_TOP_DOWN, PREF_ROWS_TOP_DOWN_DEFAULT);

        concert_a = 440;
        try {
            concert_a = clamp(Integer.parseInt(sp.getString("concert_a", "440")), 380, 500);
        } catch (NumberFormatException ignored) {
            concert_a = 440;
        }

        setupColors();
        updateParams(false);
    }

    public void setOnKeyboardConfigChangedListener(@Nullable OnKeyboardConfigChangedListener listener) {
        this.configListener = listener;
    }

    public void applyTheme(int theme) {
        this.uiTheme = theme;
        setupColors();
        invalidate();
    }

    protected void setupColors() {
        Context ctx = getContext();

        keyBorderPaint.setStyle(Paint.Style.STROKE);
        keyBorderPaint.setStrokeWidth(Math.max(1f, density));

        notePaint.setTextAlign(Paint.Align.CENTER);
        notePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        rootNotePaint.setTextAlign(Paint.Align.CENTER);
        rootNotePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        intervalWhitePaint.setTextAlign(Paint.Align.CENTER);
        intervalWhitePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        intervalBlackPaint.setTextAlign(Paint.Align.CENTER);
        intervalBlackPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        intervalBlackRootPaint.setTextAlign(Paint.Align.CENTER);
        intervalBlackRootPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        degreeTextPaint.setTextAlign(Paint.Align.CENTER);
        degreeTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        switch (uiTheme) {
            case TonalityThemeManager.THEME_CONCERT_DARK:
                bedPaint.setColor(ContextCompat.getColor(ctx, R.color.darkBedBg));
                keyBorderPaint.setColor(ContextCompat.getColor(ctx, R.color.darkWhiteKeyBorder));
                whiteKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.darkWhiteKey));
                whiteEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.darkWhiteKeyEdge));
                whitePressedPaint.setColor(ContextCompat.getColor(ctx, R.color.darkWhiteKeyPressed));
                whiteScalePaint.setColor(ContextCompat.getColor(ctx, R.color.darkWhiteScale));
                whiteScaleEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.darkWhiteScaleEdge));
                whiteRootPaint.setColor(ContextCompat.getColor(ctx, R.color.darkWhiteRoot));
                whiteRootEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.darkWhiteRootEdge));
                blackKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.darkBlackKey));
                blackBevelPaint.setColor(ContextCompat.getColor(ctx, R.color.darkBlackKeyBevel));
                blackPressedPaint.setColor(ContextCompat.getColor(ctx, R.color.darkBlackKeyPressed));
                blackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.darkBlackScale));
                blackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.darkBlackRoot));
                previewKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.darkPreviewKey));
                outOfRangeWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.darkOutOfRangeWhite));
                outOfRangeBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.darkOutOfRangeBlack));
                notePaint.setColor(ContextCompat.getColor(ctx, R.color.darkNoteText));
                rootNotePaint.setColor(ContextCompat.getColor(ctx, R.color.studioRootNoteText));
                intervalWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.darkIntervalWhite));
                intervalBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.darkIntervalBlack));
                intervalBlackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlackRoot));
                degreePillPaint.setColor(ContextCompat.getColor(ctx, R.color.colorPrimaryDark));
                degreeTextPaint.setColor(ContextCompat.getColor(ctx, R.color.white));
                break;

            case TonalityThemeManager.THEME_CLASSIC:
                bedPaint.setColor(ContextCompat.getColor(ctx, R.color.pianoBedBg));
                keyBorderPaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyBorder));
                whiteKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.classicWhiteKey));
                whiteEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyEdge));
                whitePressedPaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyPressed));
                whiteScalePaint.setColor(ContextCompat.getColor(ctx, R.color.classicWhiteScale));
                whiteScaleEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteScaleEdge));
                whiteRootPaint.setColor(ContextCompat.getColor(ctx, R.color.classicWhiteScaleRoot));
                whiteRootEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteRootEdge));
                blackKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.classicBlackKey));
                blackBevelPaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackKeyBevel));
                blackPressedPaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackKeyPressed));
                blackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.classicBlackScale));
                blackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.classicBlackScaleRoot));
                previewKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.studioPreviewKey));
                outOfRangeWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.studioOutOfRangeWhite));
                outOfRangeBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.studioOutOfRangeBlack));
                notePaint.setColor(ContextCompat.getColor(ctx, R.color.black));
                rootNotePaint.setColor(ContextCompat.getColor(ctx, R.color.studioRootNoteText));
                intervalWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.classicIntervalWhite));
                intervalBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.classicIntervalBlack));
                intervalBlackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlackRoot));
                degreePillPaint.setColor(ContextCompat.getColor(ctx, R.color.studioDegreeBg));
                degreeTextPaint.setColor(ContextCompat.getColor(ctx, R.color.studioDegreeText));
                break;

            case TonalityThemeManager.THEME_MINIMAL:
                bedPaint.setColor(ContextCompat.getColor(ctx, R.color.pianoBedBg));
                keyBorderPaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyBorder));
                whiteKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.minimalWhiteKey));
                whiteEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyEdge));
                whitePressedPaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyPressed));
                whiteScalePaint.setColor(ContextCompat.getColor(ctx, R.color.minimalWhiteScale));
                whiteScaleEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.colorPrimaryContainer));
                whiteRootPaint.setColor(ContextCompat.getColor(ctx, R.color.minimalWhiteRoot));
                whiteRootEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.colorPrimaryDark));
                blackKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.minimalBlackKey));
                blackBevelPaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackKeyBevel));
                blackPressedPaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackKeyPressed));
                blackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.minimalBlackScale));
                blackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.minimalBlackRoot));
                previewKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.colorAccent));
                outOfRangeWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.studioOutOfRangeWhite));
                outOfRangeBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.studioOutOfRangeBlack));
                notePaint.setColor(ContextCompat.getColor(ctx, R.color.studioNoteText));
                rootNotePaint.setColor(ContextCompat.getColor(ctx, R.color.minimalRootText));
                intervalWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.minimalIntervalWhite));
                intervalBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.minimalIntervalBlack));
                intervalBlackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlackRoot));
                degreePillPaint.setColor(ContextCompat.getColor(ctx, R.color.minimalWhiteRoot));
                degreeTextPaint.setColor(ContextCompat.getColor(ctx, R.color.white));
                break;

            case TonalityThemeManager.THEME_STUDIO_LIGHT:
            default:
                bedPaint.setColor(ContextCompat.getColor(ctx, R.color.pianoBedBg));
                keyBorderPaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyBorder));
                whiteKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKey));
                whiteEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyEdge));
                whitePressedPaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteKeyPressed));
                whiteScalePaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteScale));
                whiteScaleEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteScaleEdge));
                whiteRootPaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteRoot));
                whiteRootEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.studioWhiteRootEdge));
                blackKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackKey));
                blackBevelPaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackKeyBevel));
                blackPressedPaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackKeyPressed));
                blackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackScale));
                blackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.studioBlackRoot));
                previewKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.studioPreviewKey));
                outOfRangeWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.studioOutOfRangeWhite));
                outOfRangeBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.studioOutOfRangeBlack));
                notePaint.setColor(ContextCompat.getColor(ctx, R.color.studioNoteText));
                rootNotePaint.setColor(ContextCompat.getColor(ctx, R.color.studioRootNoteText));
                intervalWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalWhite));
                intervalBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlack));
                intervalBlackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlackRoot));
                degreePillPaint.setColor(ContextCompat.getColor(ctx, R.color.studioDegreeBg));
                degreeTextPaint.setColor(ContextCompat.getColor(ctx, R.color.studioDegreeText));
                break;
        }
    }

    private boolean isLandscape() {
        return getContext().getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private String getOrientationString() {
        return getContext().getResources().getConfiguration().orientation == ORIENTATION_PORTRAIT
                ? "_portrait"
                : "_landscape";
    }

    @Override
    public void updateParams(boolean inval) {
        rows = clamp(rows, MIN_ROWS, MAX_ROWS);
        keys = clamp(keys, MIN_KEYS, MAX_KEYS);
        pitch = clamp(pitch, MIN_WHITE_PITCH, MAX_WHITE_PITCH);
        pitches = new int[rows][keys];

        int p = 0;
        for (int i = 0; i < pitch; ++i) {
            p += hasBlackRight(p) ? 2 : 1;
        }
        int minMidi = p;
        int maxMidi = p;
        for (int row = 0; row < rows; ++row) {
            int pitchrow = getPitchRow(row);
            for (int key = 0; key < keys; ++key) {
                pitches[pitchrow][key] = p;
                maxMidi = p;
                p += hasBlackRight(p) ? 2 : 1;
            }
        }

        // Pre-warm audio samples for visible keys first (plus neighboring semitones)
        PianoEngine.prewarmRange(minMidi - 1, maxMidi + 1);
        cachedTextWidth = -1;

        if (inval) {
            String orientation = getOrientationString();
            SharedPreferences.Editor editor =
                    PreferenceManager.getDefaultSharedPreferences(getContext()).edit();
            editor.putInt("piano_rows" + orientation, rows);
            editor.putInt("piano_keys" + orientation, keys);
            editor.putInt("piano_pitch" + orientation, pitch);
            editor.apply();

            invalidate();
        }
        if (configListener != null) {
            configListener.onKeyboardConfigChanged();
        }
    }

    public int getLowestVisibleMidi() {
        if (pitches == null || rows <= 0 || keys <= 0) return 48;
        int firstRow = getPitchRow(0);
        return pitches[firstRow][0];
    }

    public int getHighestVisibleMidi() {
        if (pitches == null || rows <= 0 || keys <= 0) return 71;
        int lastRow = getPitchRow(rows - 1);
        return pitches[lastRow][keys - 1];
    }

    public String getVisibleRangeText() {
        boolean flats = MusicTheory.preferFlatsForRoot(rootNote);
        int lo = getLowestVisibleMidi();
        int hi = getHighestVisibleMidi();
        return getContext().getString(
                R.string.hud_range_format,
                MusicTheory.midiToNoteName(lo, flats),
                MusicTheory.midiToNoteName(hi, flats)
        );
    }

    public void setRoot(int newRoot) {
        setScale(this.scale, MusicTheory.floorMod12(newRoot));
    }

    public void setScale(int newScale) {
        setScale(newScale, this.rootNote);
    }

    public void setScale(int newScale, int newRoot) {
        stopScalePreview();
        scale = clamp(newScale, 0, MusicTheory.getScaleCount() - 1);
        rootNote = MusicTheory.floorMod12(newRoot);

        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(getContext()).edit();
        editor.putInt(PREF_SCALE, scale);
        editor.putInt(PREF_SCALE_ROOT, rootNote);
        editor.apply();

        invalidate();
        if (configListener != null) {
            configListener.onKeyboardConfigChanged();
        }
    }

    public boolean isScalePreviewRunning() {
        return previewSequence != null;
    }

    public void startScalePreview(@Nullable Runnable onFinished) {
        stopScalePreview();
        previewSequence = MusicTheory.buildScalePreviewMidis(scale, rootNote, getLowestVisibleMidi());
        previewIndex = 0;
        previewActiveMidi = -1;
        previewFinishCallback = onFinished;
        previewHandler.post(previewStepRunnable);
    }

    public void stopScalePreview() {
        previewHandler.removeCallbacks(previewStepRunnable);
        if (previewActiveMidi >= 0) {
            PianoEngine.stopNote(previewActiveMidi, true);
            previewActiveMidi = -1;
        }
        boolean wasRunning = previewSequence != null;
        previewSequence = null;
        previewIndex = -1;
        Runnable cb = previewFinishCallback;
        previewFinishCallback = null;
        if (wasRunning) {
            invalidate();
            notifyActiveNotesChanged();
            if (cb != null) cb.run();
        }
    }

    private void finishScalePreview() {
        stopScalePreview();
    }

    private void notifyPreviewNote(int midi) {
        OnActiveNotesChangedListener listener = this.activeNotesListener;
        if (listener != null) {
            listener.onActiveNotesChanged(new int[]{midi}, midi);
        }
    }

    @Override
    protected void onUserTouchStarted() {
        if (isScalePreviewRunning()) {
            stopScalePreview();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopScalePreview();
        super.onDetachedFromWindow();
    }

    private void ensureTextSizes(int width, int height) {
        boolean landscape = isLandscape();
        if (cachedTextWidth == width && cachedTextHeight == height && cachedLandscape == landscape) {
            return;
        }
        cachedTextWidth = width;
        cachedTextHeight = height;
        cachedLandscape = landscape;

        float wKey = width / (float) Math.max(1, keys);
        float hKey = height / (float) Math.max(1, rows);
        float landscapeScale = landscape ? 0.80f : 1.0f;

        float maxNote = Math.min(wKey * 0.42f, hKey * 0.14f) * landscapeScale;
        cachedNoteTextSize = clampFloat(maxNote, 10f * density, 22f * density);

        float maxIv = Math.min(wKey * 0.28f, hKey * 0.095f) * landscapeScale;
        cachedIntervalTextSize = clampFloat(maxIv, 8.5f * density, 14f * density);

        float maxBlackIv = Math.min(wKey * 0.24f, hKey * 0.085f) * landscapeScale;
        cachedBlackIntervalTextSize = clampFloat(maxBlackIv, 8f * density, 12.5f * density);

        float maxDeg = Math.min(wKey * 0.26f, hKey * 0.09f) * landscapeScale;
        cachedDegreeTextSize = clampFloat(maxDeg, 8.5f * density, 13.5f * density);

        notePaint.setTextSize(cachedNoteTextSize);
        rootNotePaint.setTextSize(cachedNoteTextSize);
        intervalWhitePaint.setTextSize(cachedIntervalTextSize);
        intervalBlackPaint.setTextSize(cachedBlackIntervalTextSize);
        intervalBlackRootPaint.setTextSize(cachedBlackIntervalTextSize);
        degreeTextPaint.setTextSize(cachedDegreeTextSize);
    }

    @Override
    protected int getPitch(MotionEvent ev, int pidx) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || pitches == null || rows <= 0 || keys <= 0) {
            return -1;
        }
        float rowHeight = height / (float) rows;
        float keyWidth = width / (float) keys;
        float bWidth = keyWidth * 0.62f;
        float bHeight = (rowHeight - dp(6)) * 0.56f;

        float ex = ev.getX(pidx);
        float ey = ev.getY(pidx);

        int row = clamp((int) (ey / rowHeight), 0, rows - 1);
        int key = clamp((int) (ex / keyWidth), 0, keys - 1);
        int p = pitches[row][key];

        float localY = ey - row * rowHeight;
        if (localY < bHeight) {
            float localX = ex - key * keyWidth;
            if (localX < bWidth * 0.5f && hasBlackLeft(p)) {
                --p;
            } else if (localX > keyWidth - bWidth * 0.5f && hasBlackRight(p)) {
                ++p;
            }
        }
        if (p < 0 || p >= pressed.length) {
            return -1;
        }
        return p;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Intentional: do NOT call super.onDraw(canvas) — avoids 100% double-overdraw!
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || keys <= 0 || rows <= 0 || pitches == null) {
            return;
        }

        ensureTextSizes(width, height);

        float rowGap = rows > 1 ? dp(6) : dp(2);
        float rowHeight = height / (float) rows;
        float keyWidth = width / (float) keys;
        float bWidth = keyWidth * 0.62f;
        float bHeight = (rowHeight - rowGap) * 0.56f;
        float whiteRadius = dp(5);
        float blackRadius = dp(4);
        float edgeDepth = dp(3.5f);
        float keyInset = dp(0.75f);

        // Keep base fields in sync for compatibility
        whiteWidth = Math.max(1, Math.round(keyWidth));
        whiteHeight = Math.max(1, Math.round(rowHeight));
        blackWidth = Math.max(1, Math.round(bWidth));
        blackHeight = Math.max(1, Math.round(bHeight));

        // Fill keybed background
        canvas.drawRect(0, 0, width, height, bedPaint);

        MusicTheory.ScaleDef scaleDef = MusicTheory.getScale(scale);
        boolean scaleActive = scale > 0 && scaleDef.semitones.length > 0;
        boolean preferFlats = MusicTheory.preferFlatsForRoot(rootNote);

        for (int row = 0; row < rows; ++row) {
            int pitchRow = getPitchRow(row);
            float rowTop = pitchRow * rowHeight;
            float rowBottom = (pitchRow + 1) * rowHeight - rowGap;
            float blackBottom = rowTop + bHeight;

            // PASS 1: White keys (edge-to-edge precision, tactile bottom lip, centered labels)
            for (int key = 0; key < keys; ++key) {
                float left = Math.round(key * keyWidth) + keyInset;
                float right = Math.round((key + 1) * keyWidth) - keyInset;
                int p = pitches[pitchRow][key];
                int rel = MusicTheory.floorMod12(p - rootNote);
                boolean inScale = scaleActive && scaleDef.containsRelativeSemitone(rel);
                boolean isRoot = scaleActive && rel == 0;
                boolean isPressed = isPitchPressed(p);
                boolean isPreview = (p == previewActiveMidi);
                boolean playable = PianoEngine.isPlayableSample(p) || sustain;

                Paint fillPaint;
                Paint lipPaint;
                if (!playable) {
                    fillPaint = outOfRangeWhitePaint;
                    lipPaint = outOfRangeWhitePaint;
                } else if (isPreview) {
                    fillPaint = previewKeyPaint;
                    lipPaint = previewKeyPaint;
                } else if (isPressed) {
                    fillPaint = whitePressedPaint;
                    lipPaint = whitePressedPaint;
                } else if (isRoot) {
                    fillPaint = whiteRootPaint;
                    lipPaint = whiteRootEdgePaint;
                } else if (inScale) {
                    fillPaint = whiteScalePaint;
                    lipPaint = whiteScaleEdgePaint;
                } else {
                    fillPaint = whiteKeyPaint;
                    lipPaint = whiteEdgePaint;
                }

                // Bottom tactile key edge (flattens when pressed)
                if (!isPressed && !isPreview && playable) {
                    edgeRect.set(left, rowTop, right, rowBottom);
                    canvas.drawRoundRect(edgeRect, whiteRadius, whiteRadius, lipPaint);
                    keyRect.set(left, rowTop, right, rowBottom - edgeDepth);
                } else {
                    keyRect.set(left, rowTop, right, rowBottom);
                }
                canvas.drawRoundRect(keyRect, whiteRadius, whiteRadius, fillPaint);
                canvas.drawRoundRect(keyRect, whiteRadius, whiteRadius, keyBorderPaint);

                float centerX = (left + right) * 0.5f;
                float lowerAreaTop = blackBottom + dp(4);
                float lowerAreaBottom = rowBottom - (isPressed ? dp(4) : edgeDepth + dp(4));
                float lowerAreaHeight = Math.max(1f, lowerAreaBottom - lowerAreaTop);

                // Optional Scale Degree badge (1..7)
                if (labelDegrees && inScale && playable && lowerAreaHeight > dp(34)) {
                    String deg = scaleDef.degreeLabelForRelativeSemitone(rel);
                    if (deg != null && !deg.isEmpty()) {
                        float degY = lowerAreaTop + cachedDegreeTextSize + dp(2);
                        float pillW = Math.min(keyWidth * 0.58f, Math.max(dp(18), degreeTextPaint.measureText(deg) + dp(8)));
                        float pillH = cachedDegreeTextSize + dp(5);
                        pillRect.set(centerX - pillW * 0.5f, degY - cachedDegreeTextSize * 0.85f - dp(2),
                                centerX + pillW * 0.5f, degY - cachedDegreeTextSize * 0.85f - dp(2) + pillH);
                        canvas.drawRoundRect(pillRect, dp(4), dp(4), degreePillPaint);
                        float textBaseline = pillRect.centerY() - (degreeTextPaint.descent() + degreeTextPaint.ascent()) * 0.5f;
                        canvas.drawText(deg, centerX, textBaseline, degreeTextPaint);
                    }
                }

                // Note name (C4, D4, or C-only)
                boolean showNote = labelnotes && (!labelc || MusicTheory.floorMod12(p) == 0);
                if (showNote) {
                    String noteLabel = MusicTheory.midiToNoteName(p, preferFlats);
                    Paint activeNotePaint = (isPreview || (isRoot && uiTheme == TonalityThemeManager.THEME_MINIMAL))
                            ? rootNotePaint : (isRoot ? rootNotePaint : notePaint);
                    float noteY;
                    if (labelIntervals) {
                        noteY = lowerAreaBottom - cachedIntervalTextSize - dp(7);
                    } else {
                        noteY = lowerAreaBottom - dp(6);
                    }
                    // Prevent colliding with black keys on very short stacked rows
                    noteY = Math.max(lowerAreaTop + cachedNoteTextSize, noteY);
                    canvas.drawText(noteLabel, centerX, noteY, activeNotePaint);
                }

                // Centered interval label (P1, m2, M2, m3...)
                if (labelIntervals) {
                    String ivLabel = MusicTheory.intervalName(p, rootNote);
                    Paint ivPaint = (isPreview || (isRoot && uiTheme == TonalityThemeManager.THEME_MINIMAL))
                            ? intervalBlackPaint : intervalWhitePaint;
                    float ivY = lowerAreaBottom - dp(2);
                    canvas.drawText(ivLabel, centerX, ivY, ivPaint);
                }
            }

            // PASS 2: Complete black keys (eliminates split-half seams and fixes edge & center labels!)
            // Leftmost partial black key if key 0 has a black key to its left
            int firstMidi = pitches[pitchRow][0];
            if (hasBlackLeft(firstMidi)) {
                drawBlackKey(canvas, -bWidth * 0.5f, bWidth * 0.5f, rowTop, blackBottom,
                        blackRadius, firstMidi - 1, scaleDef, scaleActive, true, 0f, width);
            }

            // Full interior black keys centered on each white-key seam
            for (int key = 0; key < keys - 1; ++key) {
                int p = pitches[pitchRow][key];
                if (hasBlackRight(p)) {
                    float seamX = Math.round((key + 1) * keyWidth);
                    drawBlackKey(canvas, seamX - bWidth * 0.5f, seamX + bWidth * 0.5f,
                            rowTop, blackBottom, blackRadius, p + 1, scaleDef, scaleActive, false, 0f, width);
                }
            }

            // Rightmost partial black key if last key has a black key to its right
            int lastMidi = pitches[pitchRow][keys - 1];
            if (hasBlackRight(lastMidi)) {
                drawBlackKey(canvas, width - bWidth * 0.5f, width + bWidth * 0.5f, rowTop, blackBottom,
                        blackRadius, lastMidi + 1, scaleDef, scaleActive, true, 0f, width);
            }
        }
    }

    private void drawBlackKey(
            Canvas canvas,
            float rawLeft,
            float rawRight,
            float top,
            float bottom,
            float radius,
            int midi,
            MusicTheory.ScaleDef scaleDef,
            boolean scaleActive,
            boolean isEdgeHalf,
            float clipLeft,
            float clipRight
    ) {
        int rel = MusicTheory.floorMod12(midi - rootNote);
        boolean inScale = scaleActive && scaleDef.containsRelativeSemitone(rel);
        boolean isRoot = scaleActive && rel == 0;
        boolean isPressed = isPitchPressed(midi);
        boolean isPreview = (midi == previewActiveMidi);
        boolean playable = PianoEngine.isPlayableSample(midi) || sustain;

        Paint fillPaint;
        if (!playable) {
            fillPaint = outOfRangeBlackPaint;
        } else if (isPreview) {
            fillPaint = previewKeyPaint;
        } else if (isPressed) {
            fillPaint = blackPressedPaint;
        } else if (isRoot) {
            fillPaint = blackRootPaint;
        } else if (inScale) {
            fillPaint = blackScalePaint;
        } else {
            fillPaint = blackKeyPaint;
        }

        float drawLeft = Math.max(clipLeft, rawLeft);
        float drawRight = Math.min(clipRight, rawRight);
        if (drawRight <= drawLeft) return;

        // Subtle outer border/shadow frame
        keyRect.set(drawLeft, top, drawRight, bottom);
        canvas.drawRoundRect(keyRect, radius, radius, fillPaint);

        // Subtle inner glossy bevel for tactile depth when unpressed
        if (!isPressed && !isPreview && playable && !isRoot && !inScale) {
            float insetX = dp(2.2f);
            float insetBottom = dp(5f);
            if (drawRight - drawLeft > insetX * 2 + dp(3) && bottom - top > insetBottom + dp(6)) {
                edgeRect.set(drawLeft + insetX, top + dp(1), drawRight - insetX, bottom - insetBottom);
                canvas.drawRoundRect(edgeRect, dp(2), dp(2), blackBevelPaint);
            }
        }

        // Crisp subtle border around highlighted/root black keys
        canvas.drawRoundRect(keyRect, radius, radius, keyBorderPaint);

        // Centered labels on full black keys (skip on cut-in-half outer edge to prevent clipping)
        if (!isEdgeHalf && (drawRight - drawLeft) >= dp(16)) {
            float centerX = (drawLeft + drawRight) * 0.5f;
            Paint textPaint = (isRoot && !isPressed && !isPreview) ? intervalBlackRootPaint : intervalBlackPaint;

            if (labelIntervals) {
                String ivLabel = MusicTheory.intervalName(midi, rootNote);
                canvas.drawText(ivLabel, centerX, bottom - dp(6), textPaint);
            }
            if (labelDegrees && inScale && playable && (bottom - top) > dp(46)) {
                String deg = scaleDef.degreeLabelForRelativeSemitone(rel);
                if (deg != null && !deg.isEmpty()) {
                    float degY = labelIntervals
                            ? (bottom - dp(10) - cachedBlackIntervalTextSize)
                            : (bottom - dp(7));
                    canvas.drawText(deg, centerX, degY, textPaint);
                }
            }
        }
    }

    // --- Layout & Preference Mutators ---

    public void addRow(View v) {
        if (rows < MAX_ROWS) {
            ++rows;
            updateParams(true);
        }
    }

    public void removeRow(View v) {
        if (rows > MIN_ROWS) {
            --rows;
            updateParams(true);
        }
    }

    public void addKey(View v) {
        if (keys < MAX_KEYS) {
            ++keys;
            updateParams(true);
        }
    }

    public void removeKey(View v) {
        if (keys > MIN_KEYS) {
            --keys;
            updateParams(true);
        }
    }

    public void octaveLeft(View v) {
        pitch = Math.max(MIN_WHITE_PITCH, pitch - 7);
        updateParams(true);
    }

    // FIXED upstream reversal: pitchLeft (<) decreases pitch (moves keyboard left / lower)
    public void pitchLeft(View v) {
        if (pitch > MIN_WHITE_PITCH) {
            --pitch;
            updateParams(true);
        }
    }

    // FIXED upstream reversal: pitchRight (>) increases pitch (moves keyboard right / higher)
    public void pitchRight(View v) {
        if (pitch < MAX_WHITE_PITCH) {
            ++pitch;
            updateParams(true);
        }
    }

    public void octaveRight(View v) {
        pitch = Math.min(MAX_WHITE_PITCH, pitch + 7);
        updateParams(true);
    }

    public void resetPiano(View v) {
        rows = isLandscape() ? 1 : 2;
        keys = isLandscape() ? 10 : 7;
        pitch = 28; // C3
        updateParams(true);
    }

    public void toggleLabelNotes() {
        labelnotes = !labelnotes;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean("labelnotes", labelnotes).apply();
        invalidate();
    }

    public void toggleLabelC() {
        labelc = !labelc;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean("labelc", labelc).apply();
        invalidate();
    }

    public void toggleLabelIntervals() {
        labelIntervals = !labelIntervals;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_LABEL_INTERVALS, labelIntervals).apply();
        invalidate();
    }

    public void toggleLabelDegrees() {
        labelDegrees = !labelDegrees;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_LABEL_DEGREES, labelDegrees).apply();
        invalidate();
    }

    public void toggleRowsTopDown() {
        rowsTopDown = !rowsTopDown;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_ROWS_TOP_DOWN, rowsTopDown).apply();
        updateParams(false);
        invalidate();
    }

    public void toggleSustainPedal() {
        sustainPedal = !sustainPedal;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_SUSTAIN_PEDAL, sustainPedal).apply();
        if (configListener != null) configListener.onKeyboardConfigChanged();
    }

    public void toggleContinuousTone() {
        sustain = !sustain;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean("sustain", sustain).apply();
        releaseAllKeys();
        invalidate();
        if (configListener != null) configListener.onKeyboardConfigChanged();
    }

    public void setConcertA(int hz) {
        concert_a = clamp(hz, 380, 500);
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putString("concert_a", String.valueOf(concert_a)).apply();
        if (configListener != null) configListener.onKeyboardConfigChanged();
    }

    public boolean isLabelNotes() { return labelnotes; }
    public boolean isLabelC() { return labelc; }
    public int getScale() { return scale; }
    public int getRootNote() { return rootNote; }
    public boolean isLabelIntervals() { return labelIntervals; }
    public boolean isLabelDegrees() { return labelDegrees; }
    public boolean isRowsTopDown() { return rowsTopDown; }
    public boolean isSustainPedal() { return sustainPedal; }
    public boolean isContinuousTone() { return sustain; }
    public int getConcertA() { return concert_a; }

    private int getPitchRow(int row) {
        return rowsTopDown ? row : (rows - row - 1);
    }

    private float dp(float value) {
        return value * density;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
