package net.currit.tonality;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    public static final int SCALE_LOCK_OFF = 0;
    public static final int SCALE_LOCK_MUTE = 1;
    public static final int SCALE_LOCK_KEYS_ONLY = 2;

    public static final String PREF_SCALE = "scale";
    public static final String PREF_SCALE_ROOT = "scale_root";
    public static final String PREF_LABEL_INTERVALS = "label_intervals";
    public static final String PREF_LABEL_DEGREES = "label_degrees";
    public static final String PREF_LABEL_SOLFEGE = "label_solfege_mode";
    public static final String PREF_LABEL_BLACK_NOTES = "label_black_notes";
    public static final String PREF_ROWS_TOP_DOWN = "rows_top_down";
    public static final String PREF_SUSTAIN_PEDAL = "sustain_pedal";
    public static final String PREF_SCALE_LOCK = "scale_lock_mode";
    public static final String PREF_TIMBRE = "piano_timbre";
    public static final String PREF_VELOCITY = "velocity_sensitive";
    public static final String PREF_HAPTIC = "haptic_feedback";
    public static final String PREF_SHOW_PRACTICE_STRIP = "show_practice_strip";

    public static final int PREF_SCALE_DEFAULT = 1; // Natural Major
    public static final int PREF_SCALE_ROOT_DEFAULT = 0; // C
    public static final boolean PREF_LABEL_INTERVALS_DEFAULT = true;
    public static final boolean PREF_LABEL_DEGREES_DEFAULT = false;
    public static final int PREF_LABEL_SOLFEGE_DEFAULT = MusicTheory.SOLFEGE_OFF;
    public static final boolean PREF_LABEL_BLACK_NOTES_DEFAULT = false;
    public static final boolean PREF_ROWS_TOP_DOWN_DEFAULT = true;
    public static final boolean PREF_SUSTAIN_PEDAL_DEFAULT = true;

    protected int scale;
    protected int rootNote;
    protected boolean labelIntervals;
    protected boolean labelDegrees;
    protected int labelSolfegeMode;
    protected boolean labelBlackNotes;
    protected boolean rowsTopDown;
    protected int scaleLockMode;
    protected int uiTheme;

    private int[][] scaleOnlyMidis;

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
    private final Paint blackBevelStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackScaleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackPressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackScalePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackRootPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint previewKeyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outOfRangeWhitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outOfRangeBlackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lockedWhitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lockedBlackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chordGuideStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chordGuideDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint quizCorrectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint quizWrongPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // Style A Steinway rosewood & felt paints (shader-backed, zero allocation during onDraw)
    private final Paint woodRailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint woodSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint feltRailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint castShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gradientFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rootNotePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blackNotePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint solfegePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint intervalWhitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint intervalBlackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint intervalBlackScalePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint intervalBlackRootPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint degreePillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint degreeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF keyRect = new RectF();
    private final RectF edgeRect = new RectF();
    private final RectF shadowRect = new RectF();
    private final RectF pillRect = new RectF();

    // Cached per-row geometry and LinearGradient shaders
    private int shaderCacheWidth = -1;
    private int shaderCacheHeight = -1;
    private int shaderCacheRows = -1;
    private int shaderCacheTheme = -1;
    private float[] cachedRowTop = new float[0];
    private float[] cachedRowBottom = new float[0];
    private float[] cachedRailTop = new float[0];
    private float[] cachedRailBottom = new float[0];
    private LinearGradient[] whiteNormalShaders = new LinearGradient[0];
    private LinearGradient[] whiteScaleShaders = new LinearGradient[0];
    private LinearGradient[] whiteRootShaders = new LinearGradient[0];
    private LinearGradient[] blackBodyShaders = new LinearGradient[0];
    private LinearGradient[] blackBevelShaders = new LinearGradient[0];
    private LinearGradient[] blackScaleShaders = new LinearGradient[0];
    private LinearGradient[] blackRootShaders = new LinearGradient[0];
    private LinearGradient[] woodRailShaders = new LinearGradient[0];
    private LinearGradient[] feltRailShaders = new LinearGradient[0];
    private LinearGradient[] topShadowShaders = new LinearGradient[0];

    private final float density;
    private int cachedTextWidth = -1;
    private int cachedTextHeight = -1;
    private boolean cachedLandscape = false;
    private float cachedNoteTextSize = 24f;
    private float cachedIntervalTextSize = 16f;
    private float cachedBlackIntervalTextSize = 14f;
    private float cachedDegreeTextSize = 15f;
    private float cachedSolfegeTextSize = 14f;

    private OnKeyboardConfigChangedListener configListener;

    // Chord guide highlight (exact MIDI notes) & playback/preview active lights
    private final Set<Integer> chordGuideMidis = new HashSet<>();
    private final Set<Integer> playbackLightMidis = new HashSet<>();
    private int quizFlashMidi = -1;
    private boolean quizFlashCorrect = true;

    // Scale preview & chord strum sequencer
    private final Handler previewHandler = new Handler(Looper.getMainLooper());
    private final List<Runnable> chordPlayRunnables = new ArrayList<>();
    private int[] previewSequence;
    private int previewIndex = -1;
    private int previewActiveMidi = -1;
    private Runnable previewFinishCallback;

    private final Runnable quizFlashClearRunnable = () -> {
        quizFlashMidi = -1;
        invalidate();
    };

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
            PianoEngine.playNote(midi, concert_a, true, false, timbre, 0.85f);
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
        timbre = clamp(sp.getInt(PREF_TIMBRE, PianoEngine.TIMBRE_GRAND_PIANO), 0, 3);
        velocitySensitive = sp.getBoolean(PREF_VELOCITY, true);
        hapticFeedback = sp.getBoolean(PREF_HAPTIC, false);
        labelnotes = sp.getBoolean("labelnotes", true);
        labelc = sp.getBoolean("labelc", true);
        labelIntervals = sp.getBoolean(PREF_LABEL_INTERVALS, PREF_LABEL_INTERVALS_DEFAULT);
        labelDegrees = sp.getBoolean(PREF_LABEL_DEGREES, PREF_LABEL_DEGREES_DEFAULT);
        labelSolfegeMode = clamp(sp.getInt(PREF_LABEL_SOLFEGE, PREF_LABEL_SOLFEGE_DEFAULT), 0, 2);
        labelBlackNotes = sp.getBoolean(PREF_LABEL_BLACK_NOTES, PREF_LABEL_BLACK_NOTES_DEFAULT);
        rowsTopDown = sp.getBoolean(PREF_ROWS_TOP_DOWN, PREF_ROWS_TOP_DOWN_DEFAULT);
        scaleLockMode = clamp(sp.getInt(PREF_SCALE_LOCK, SCALE_LOCK_OFF), 0, 2);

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
        shaderCacheTheme = -1;
        setupColors();
        invalidate();
    }

    private boolean isObsidianGoldTheme() {
        return uiTheme == TonalityThemeManager.THEME_OBSIDIAN_GOLD;
    }

    protected void setupColors() {
        Context ctx = getContext();

        keyBorderPaint.setStyle(Paint.Style.STROKE);
        keyBorderPaint.setStrokeWidth(Math.max(1f, density * 0.9f));

        blackBevelStrokePaint.setStyle(Paint.Style.STROKE);
        blackBevelStrokePaint.setStrokeWidth(Math.max(1f, density * 0.75f));
        blackBevelStrokePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianBlackBevelStroke));

        blackScaleStrokePaint.setStyle(Paint.Style.STROKE);
        blackScaleStrokePaint.setStrokeWidth(Math.max(1f, density * 0.9f));
        blackScaleStrokePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianBlackScaleStroke));

        blackShadowPaint.setStyle(Paint.Style.FILL);
        blackShadowPaint.setColor(Color.argb(82, 0, 0, 0));

        woodSheenPaint.setStyle(Paint.Style.FILL);
        woodSheenPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianWoodSheen));
        woodSheenPaint.setAlpha(135);

        chordGuideStrokePaint.setStyle(Paint.Style.STROKE);
        chordGuideStrokePaint.setStrokeWidth(dp(2.6f));
        chordGuideStrokePaint.setColor(ContextCompat.getColor(ctx, R.color.chordGuideAccent));
        chordGuideDotPaint.setStyle(Paint.Style.FILL);
        chordGuideDotPaint.setColor(ContextCompat.getColor(ctx, R.color.chordGuideAccent));

        quizCorrectPaint.setStyle(Paint.Style.FILL);
        quizCorrectPaint.setColor(ContextCompat.getColor(ctx, R.color.quizCorrect));
        quizWrongPaint.setStyle(Paint.Style.FILL);
        quizWrongPaint.setColor(ContextCompat.getColor(ctx, R.color.quizWrong));

        lockedWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.lockedKeyWhite));
        lockedBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.lockedKeyBlack));

        notePaint.setTextAlign(Paint.Align.CENTER);
        notePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        rootNotePaint.setTextAlign(Paint.Align.CENTER);
        rootNotePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        blackNotePaint.setTextAlign(Paint.Align.CENTER);
        blackNotePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        solfegePaint.setTextAlign(Paint.Align.CENTER);
        solfegePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));

        intervalWhitePaint.setTextAlign(Paint.Align.CENTER);
        intervalWhitePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        intervalBlackPaint.setTextAlign(Paint.Align.CENTER);
        intervalBlackPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));

        intervalBlackScalePaint.setTextAlign(Paint.Align.CENTER);
        intervalBlackScalePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        intervalBlackRootPaint.setTextAlign(Paint.Align.CENTER);
        intervalBlackRootPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        degreeTextPaint.setTextAlign(Paint.Align.CENTER);
        degreeTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        switch (uiTheme) {
            case TonalityThemeManager.THEME_OBSIDIAN_GOLD:
                bedPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianBedBg));
                keyBorderPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianKeyBorder));
                whiteKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianWhiteMid));
                whiteEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianWhiteLip));
                whitePressedPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianWhitePressed));
                whiteScalePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianWhiteScaleMid));
                whiteScaleEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianWhiteScaleLip));
                whiteRootPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianWhiteRootMid));
                whiteRootEdgePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianWhiteRootLip));
                blackKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianBlackTop));
                blackBevelPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianBlackBevelTop));
                blackPressedPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianBlackPressed));
                blackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianBlackScaleTop));
                blackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianBlackRootTop));
                previewKeyPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianPreviewKey));
                outOfRangeWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianOutOfRangeWhite));
                outOfRangeBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianOutOfRangeBlack));
                notePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianNoteText));
                rootNotePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianNoteText));
                blackNotePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianIntervalBlack));
                solfegePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianSolfegeText));
                intervalWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianIntervalWhite));
                intervalBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianIntervalBlack));
                intervalBlackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianIntervalBlackScale));
                intervalBlackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianIntervalBlackRoot));
                degreePillPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianDegreeBg));
                degreeTextPaint.setColor(ContextCompat.getColor(ctx, R.color.obsidianDegreeText));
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
                blackNotePaint.setColor(ContextCompat.getColor(ctx, R.color.classicIntervalBlack));
                solfegePaint.setColor(ContextCompat.getColor(ctx, R.color.colorPrimaryDark));
                intervalWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.classicIntervalWhite));
                intervalBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.classicIntervalBlack));
                intervalBlackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.classicIntervalBlack));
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
                blackNotePaint.setColor(ContextCompat.getColor(ctx, R.color.minimalIntervalBlack));
                solfegePaint.setColor(ContextCompat.getColor(ctx, R.color.colorPrimary));
                intervalWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.minimalIntervalWhite));
                intervalBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.minimalIntervalBlack));
                intervalBlackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.minimalIntervalBlack));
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
                blackNotePaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlack));
                solfegePaint.setColor(ContextCompat.getColor(ctx, R.color.colorPrimaryDark));
                intervalWhitePaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalWhite));
                intervalBlackPaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlack));
                intervalBlackScalePaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlack));
                intervalBlackRootPaint.setColor(ContextCompat.getColor(ctx, R.color.studioIntervalBlackRoot));
                degreePillPaint.setColor(ContextCompat.getColor(ctx, R.color.studioDegreeBg));
                degreeTextPaint.setColor(ContextCompat.getColor(ctx, R.color.studioDegreeText));
                break;
        }
    }

    private void ensureRowLayoutAndShaders(int width, int height) {
        if (shaderCacheWidth == width && shaderCacheHeight == height
                && shaderCacheRows == rows && shaderCacheTheme == uiTheme
                && cachedRowTop.length == rows) {
            return;
        }
        shaderCacheWidth = width;
        shaderCacheHeight = height;
        shaderCacheRows = rows;
        shaderCacheTheme = uiTheme;

        cachedRowTop = new float[rows];
        cachedRowBottom = new float[rows];
        cachedRailTop = new float[rows];
        cachedRailBottom = new float[rows];

        boolean obsidian = isObsidianGoldTheme();
        if (obsidian) {
            float topPad = (rows == 1) ? dp(18f) : dp(1f);
            float dividerRailH = (rows == 2) ? dp(24f) : dp(15f);
            float bottomPad = dp(2f);
            float totalRails = (rows == 1) ? topPad : (rows - 1) * dividerRailH;
            float keyRowH = Math.max(dp(40f), (height - totalRails - bottomPad - (rows == 1 ? 0f : topPad)) / rows);

            for (int r = 0; r < rows; r++) {
                if (rows == 1) {
                    cachedRailTop[0] = 0f;
                    cachedRailBottom[0] = topPad;
                    cachedRowTop[0] = topPad;
                    cachedRowBottom[0] = height - bottomPad;
                } else {
                    cachedRailTop[r] = (r == 0) ? 0f : cachedRowBottom[r - 1];
                    cachedRailBottom[r] = (r == 0) ? topPad : cachedRowBottom[r - 1] + dividerRailH;
                    cachedRowTop[r] = cachedRailBottom[r];
                    cachedRowBottom[r] = (r == rows - 1)
                            ? height - bottomPad
                            : cachedRowTop[r] + keyRowH;
                }
            }

            Context ctx = getContext();
            int wTop = ContextCompat.getColor(ctx, R.color.obsidianWhiteTop);
            int wMid = ContextCompat.getColor(ctx, R.color.obsidianWhiteMid);
            int wBot = ContextCompat.getColor(ctx, R.color.obsidianWhiteBottom);
            int wsTop = ContextCompat.getColor(ctx, R.color.obsidianWhiteScaleTop);
            int wsMid = ContextCompat.getColor(ctx, R.color.obsidianWhiteScaleMid);
            int wsBot = ContextCompat.getColor(ctx, R.color.obsidianWhiteScaleBottom);
            int wrTop = ContextCompat.getColor(ctx, R.color.obsidianWhiteRootTop);
            int wrMid = ContextCompat.getColor(ctx, R.color.obsidianWhiteRootMid);
            int wrBot = ContextCompat.getColor(ctx, R.color.obsidianWhiteRootBottom);
            int bTop = ContextCompat.getColor(ctx, R.color.obsidianBlackTop);
            int bBot = ContextCompat.getColor(ctx, R.color.obsidianBlackBottom);
            int bvTop = ContextCompat.getColor(ctx, R.color.obsidianBlackBevelTop);
            int bvBot = ContextCompat.getColor(ctx, R.color.obsidianBlackBevelBottom);
            int bsTop = ContextCompat.getColor(ctx, R.color.obsidianBlackScaleTop);
            int bsBot = ContextCompat.getColor(ctx, R.color.obsidianBlackScaleBottom);
            int brTop = ContextCompat.getColor(ctx, R.color.obsidianBlackRootTop);
            int brBot = ContextCompat.getColor(ctx, R.color.obsidianBlackRootBottom);
            int woodTop = ContextCompat.getColor(ctx, R.color.obsidianWoodTop);
            int woodMid = ContextCompat.getColor(ctx, R.color.obsidianWoodMid);
            int woodBot = ContextCompat.getColor(ctx, R.color.obsidianWoodBottom);
            int feltTop = ContextCompat.getColor(ctx, R.color.obsidianFeltTop);
            int feltMid = ContextCompat.getColor(ctx, R.color.obsidianFeltMid);
            int feltBot = ContextCompat.getColor(ctx, R.color.obsidianFeltBottom);

            whiteNormalShaders = new LinearGradient[rows];
            whiteScaleShaders = new LinearGradient[rows];
            whiteRootShaders = new LinearGradient[rows];
            blackBodyShaders = new LinearGradient[rows];
            blackBevelShaders = new LinearGradient[rows];
            blackScaleShaders = new LinearGradient[rows];
            blackRootShaders = new LinearGradient[rows];
            woodRailShaders = new LinearGradient[rows];
            feltRailShaders = new LinearGradient[rows];
            topShadowShaders = new LinearGradient[rows];

            float[] keyStops = new float[]{0f, 0.14f, 0.86f, 1f};
            for (int r = 0; r < rows; r++) {
                float top = cachedRowTop[r];
                float bottom = cachedRowBottom[r];
                float kH = Math.max(1f, bottom - top);
                float bBottom = top + kH * 0.615f;

                whiteNormalShaders[r] = new LinearGradient(0, top, 0, bottom,
                        new int[]{wTop, wMid, wMid, wBot}, keyStops, Shader.TileMode.CLAMP);
                whiteScaleShaders[r] = new LinearGradient(0, top, 0, bottom,
                        new int[]{wsTop, wsMid, wsMid, wsBot}, keyStops, Shader.TileMode.CLAMP);
                whiteRootShaders[r] = new LinearGradient(0, top, 0, bottom,
                        new int[]{wrTop, wrMid, wrMid, wrBot}, keyStops, Shader.TileMode.CLAMP);
                blackBodyShaders[r] = new LinearGradient(0, top, 0, bBottom,
                        bTop, bBot, Shader.TileMode.CLAMP);
                blackBevelShaders[r] = new LinearGradient(0, top, 0, bBottom - dp(10f),
                        bvTop, bvBot, Shader.TileMode.CLAMP);
                blackScaleShaders[r] = new LinearGradient(0, top, 0, bBottom,
                        bsTop, bsBot, Shader.TileMode.CLAMP);
                blackRootShaders[r] = new LinearGradient(0, top, 0, bBottom,
                        brTop, brBot, Shader.TileMode.CLAMP);

                float railH = cachedRailBottom[r] - cachedRailTop[r];
                float feltH = Math.min(dp(4.5f), railH * 0.24f);
                float woodTopY = cachedRailTop[r];
                float woodBotY = cachedRailBottom[r] - feltH;
                woodRailShaders[r] = new LinearGradient(0, woodTopY, 0, Math.max(woodTopY + 1f, woodBotY),
                        new int[]{Color.rgb(26, 17, 12), woodTop, woodMid, woodBot},
                        new float[]{0f, 0.25f, 0.60f, 1f}, Shader.TileMode.CLAMP);
                feltRailShaders[r] = new LinearGradient(0, woodBotY, 0, Math.max(woodBotY + 1f, cachedRailBottom[r]),
                        new int[]{feltTop, feltMid, feltBot},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
                topShadowShaders[r] = new LinearGradient(0, top, 0, top + dp(10f),
                        Color.argb(72, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP);
            }
        } else {
            float rowGap = rows > 1 ? dp(6f) : dp(2f);
            float rowHeight = height / (float) rows;
            for (int r = 0; r < rows; r++) {
                cachedRailTop[r] = r * rowHeight;
                cachedRailBottom[r] = r * rowHeight;
                cachedRowTop[r] = r * rowHeight;
                cachedRowBottom[r] = (r + 1) * rowHeight - rowGap;
            }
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

    private boolean isScaleOnlyLayoutActive() {
        return scaleLockMode == SCALE_LOCK_KEYS_ONLY
                && scale > 0
                && MusicTheory.getScale(scale).semitones.length > 0;
    }

    @Override
    protected boolean isKeyTouchAllowed(int midi) {
        if (!super.isKeyTouchAllowed(midi)) return false;
        if (scaleLockMode == SCALE_LOCK_MUTE && scale > 0) {
            MusicTheory.ScaleDef def = MusicTheory.getScale(scale);
            if (def.semitones.length > 0) {
                return def.containsRelativeSemitone(midi - rootNote);
            }
        }
        return true;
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

        rebuildScaleOnlyGrid(minMidi);
        int warmMax = maxMidi;
        if (scaleOnlyMidis != null && rows > 0 && keys > 0) {
            int lastScaleRow = getPitchRow(rows - 1);
            warmMax = Math.max(warmMax, scaleOnlyMidis[lastScaleRow][keys - 1]);
        }

        PianoEngine.prewarmRange(minMidi - 1, Math.min(108, warmMax + 1));
        cachedTextWidth = -1;
        shaderCacheRows = -1;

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

    private void rebuildScaleOnlyGrid(int baseMidi) {
        scaleOnlyMidis = new int[rows][keys];
        MusicTheory.ScaleDef def = MusicTheory.getScale(scale);
        if (scale <= 0 || def.semitones.length == 0) {
            for (int r = 0; r < rows; r++) {
                System.arraycopy(pitches[r], 0, scaleOnlyMidis[r], 0, keys);
            }
            return;
        }
        int cur = Math.max(24, baseMidi);
        int anchorOctave = Math.floorDiv(cur, 12) * 12;
        int candidate = anchorOctave + MusicTheory.floorMod12(rootNote);
        if (candidate < cur - 2) candidate += 12;
        while (candidate < 24) candidate += 12;
        cur = candidate;

        for (int row = 0; row < rows; row++) {
            int pitchRow = getPitchRow(row);
            for (int key = 0; key < keys; key++) {
                while (cur < 127 && !def.containsRelativeSemitone(cur - rootNote)) {
                    cur++;
                }
                scaleOnlyMidis[pitchRow][key] = cur;
                cur++;
            }
        }
    }

    public int getLowestVisibleMidi() {
        if (isScaleOnlyLayoutActive() && scaleOnlyMidis != null && rows > 0 && keys > 0) {
            return scaleOnlyMidis[getPitchRow(0)][0];
        }
        if (pitches == null || rows <= 0 || keys <= 0) return 48;
        return pitches[getPitchRow(0)][0];
    }

    public int getHighestVisibleMidi() {
        if (isScaleOnlyLayoutActive() && scaleOnlyMidis != null && rows > 0 && keys > 0) {
            return scaleOnlyMidis[getPitchRow(rows - 1)][keys - 1];
        }
        if (pitches == null || rows <= 0 || keys <= 0) return 71;
        return pitches[getPitchRow(rows - 1)][keys - 1];
    }

    public String getVisibleRangeText() {
        boolean flats = MusicTheory.preferFlatsForRoot(rootNote);
        return getContext().getString(
                R.string.hud_range_format,
                MusicTheory.midiToNoteName(getLowestVisibleMidi(), flats),
                MusicTheory.midiToNoteName(getHighestVisibleMidi(), flats)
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
        clearChordGuide();
        scale = clamp(newScale, 0, MusicTheory.getScaleCount() - 1);
        rootNote = MusicTheory.floorMod12(newRoot);

        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(getContext()).edit();
        editor.putInt(PREF_SCALE, scale);
        editor.putInt(PREF_SCALE_ROOT, rootNote);
        editor.apply();

        updateParams(false);
        invalidate();
        if (configListener != null) {
            configListener.onKeyboardConfigChanged();
        }
    }

    // --- Chord Guide & Strum Playback ---

    public void setChordGuideAndPlay(@Nullable int[] midis, boolean arpeggio) {
        cancelChordPlayback();
        chordGuideMidis.clear();
        if (midis == null || midis.length == 0) {
            invalidate();
            return;
        }
        for (int m : midis) {
            chordGuideMidis.add(m);
        }
        invalidate();

        int stepMs = arpeggio ? 115 : 18;
        for (int i = 0; i < midis.length; i++) {
            final int midi = midis[i];
            Runnable r = () -> {
                playbackLightMidis.add(midi);
                PianoEngine.playNote(midi, concert_a, true, false, timbre, 0.85f);
                invalidate();
            };
            chordPlayRunnables.add(r);
            previewHandler.postDelayed(r, (long) i * stepMs);
        }
        long clearDelay = (long) midis.length * stepMs + 650L;
        Runnable clearLights = () -> {
            for (int m : midis) {
                playbackLightMidis.remove(m);
                PianoEngine.stopNote(m, !sustainPedal || sustain);
            }
            invalidate();
        };
        chordPlayRunnables.add(clearLights);
        previewHandler.postDelayed(clearLights, clearDelay);
    }

    public void clearChordGuide() {
        cancelChordPlayback();
        if (!chordGuideMidis.isEmpty()) {
            chordGuideMidis.clear();
            invalidate();
        }
    }

    public boolean hasChordGuide() {
        return !chordGuideMidis.isEmpty();
    }

    private void cancelChordPlayback() {
        for (Runnable r : chordPlayRunnables) {
            previewHandler.removeCallbacks(r);
        }
        chordPlayRunnables.clear();
    }

    // --- Recorder Follow-Along Lighting & Quiz Flash ---

    public void setPlaybackLight(int midi, boolean on) {
        if (on) {
            playbackLightMidis.add(midi);
        } else {
            playbackLightMidis.remove(midi);
        }
        invalidate();
    }

    public void clearAllPlaybackLights() {
        if (!playbackLightMidis.isEmpty()) {
            playbackLightMidis.clear();
            invalidate();
        }
    }

    public void flashQuizKey(int midi, boolean correct) {
        previewHandler.removeCallbacks(quizFlashClearRunnable);
        quizFlashMidi = midi;
        quizFlashCorrect = correct;
        invalidate();
        previewHandler.postDelayed(quizFlashClearRunnable, 650L);
    }

    // --- Scale Preview Sequencer ---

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
        cancelChordPlayback();
        previewHandler.removeCallbacks(quizFlashClearRunnable);
        clearAllPlaybackLights();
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

        cachedNoteTextSize = clampFloat(Math.min(wKey * 0.40f, hKey * 0.135f) * landscapeScale, 11f * density, 20f * density);
        cachedIntervalTextSize = clampFloat(Math.min(wKey * 0.28f, hKey * 0.095f) * landscapeScale, 9.5f * density, 14f * density);
        cachedBlackIntervalTextSize = clampFloat(Math.min(wKey * 0.23f, hKey * 0.082f) * landscapeScale, 8f * density, 12f * density);
        cachedDegreeTextSize = clampFloat(Math.min(wKey * 0.25f, hKey * 0.085f) * landscapeScale, 8.5f * density, 13f * density);
        cachedSolfegeTextSize = clampFloat(Math.min(wKey * 0.26f, hKey * 0.085f) * landscapeScale, 8.5f * density, 13.5f * density);

        notePaint.setTextSize(cachedNoteTextSize);
        rootNotePaint.setTextSize(cachedNoteTextSize);
        blackNotePaint.setTextSize(cachedBlackIntervalTextSize);
        solfegePaint.setTextSize(cachedSolfegeTextSize);
        intervalWhitePaint.setTextSize(cachedIntervalTextSize);
        intervalBlackPaint.setTextSize(cachedBlackIntervalTextSize);
        intervalBlackScalePaint.setTextSize(cachedBlackIntervalTextSize);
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
        ensureRowLayoutAndShaders(width, height);
        float keyWidth = width / (float) keys;
        float ex = ev.getX(pidx);
        float ey = ev.getY(pidx);

        // Locate visual row matching rendered row bounds
        int visualRow = rows - 1;
        for (int r = 0; r < rows; r++) {
            float midNext = (r < rows - 1)
                    ? (cachedRowBottom[r] + cachedRowTop[r + 1]) * 0.5f
                    : height + 1f;
            if (ey < midNext) {
                visualRow = r;
                break;
            }
        }
        visualRow = clamp(visualRow, 0, rows - 1);
        int key = clamp((int) (ex / keyWidth), 0, keys - 1);

        if (isScaleOnlyLayoutActive() && scaleOnlyMidis != null) {
            int p = scaleOnlyMidis[visualRow][key];
            return (p >= 0 && p < pressed.length) ? p : -1;
        }

        float rowTop = cachedRowTop[visualRow];
        float rowH = Math.max(1f, cachedRowBottom[visualRow] - rowTop);
        float bWidth = keyWidth * (isObsidianGoldTheme() ? 0.59f : 0.62f);
        float bHeight = rowH * (isObsidianGoldTheme() ? 0.615f : 0.56f);
        int p = pitches[visualRow][key];

        float localY = ey - rowTop;
        if (localY >= 0f && localY < bHeight) {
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
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || keys <= 0 || rows <= 0 || pitches == null) {
            return;
        }

        ensureTextSizes(width, height);
        ensureRowLayoutAndShaders(width, height);
        canvas.drawRect(0, 0, width, height, bedPaint);

        if (isScaleOnlyLayoutActive()) {
            drawScaleOnlyKeyboard(canvas, width, height);
        } else {
            drawStandardPianoKeyboard(canvas, width, height);
        }
    }

    private void drawObsidianKeybedRail(Canvas canvas, int visualRow, int width) {
        if (!isObsidianGoldTheme()) return;
        float rTop = cachedRailTop[visualRow];
        float rBottom = cachedRailBottom[visualRow];
        float railH = rBottom - rTop;
        if (railH < dp(6f)) return;

        float feltH = Math.min(dp(4.5f), railH * 0.24f);
        float woodBot = rBottom - feltH;

        woodRailPaint.setShader(woodRailShaders[visualRow]);
        canvas.drawRect(0f, rTop, width, woodBot, woodRailPaint);

        // Subtle horizontal rosewood highlight sheen
        float sheenY = rTop + (woodBot - rTop) * 0.34f;
        canvas.drawRect(0f, sheenY, width, sheenY + dp(1.5f), woodSheenPaint);

        // Concert-hall crimson felt strip
        feltRailPaint.setShader(feltRailShaders[visualRow]);
        canvas.drawRect(0f, woodBot, width, rBottom, feltRailPaint);
    }

    private void drawScaleOnlyKeyboard(Canvas canvas, int width, int height) {
        if (scaleOnlyMidis == null) return;
        boolean obsidian = isObsidianGoldTheme();
        float keyWidth = width / (float) keys;
        float radius = dp(obsidian ? 5.5f : 8f);
        float edgeDepth = dp(obsidian ? 7.5f : 4f);
        float inset = dp(obsidian ? 1.5f : 2f);

        whiteWidth = Math.max(1, Math.round(keyWidth));
        whiteHeight = Math.max(1, Math.round(height / (float) rows));

        MusicTheory.ScaleDef scaleDef = MusicTheory.getScale(scale);
        boolean preferFlats = MusicTheory.preferFlatsForRoot(rootNote);

        for (int row = 0; row < rows; row++) {
            int visualRow = getPitchRow(row);
            drawObsidianKeybedRail(canvas, visualRow, width);
            float rowTop = cachedRowTop[visualRow] + (obsidian ? 0f : dp(2));
            float rowBottom = cachedRowBottom[visualRow];

            for (int key = 0; key < keys; key++) {
                float left = Math.round(key * keyWidth) + inset;
                float right = Math.round((key + 1) * keyWidth) - inset;
                int p = scaleOnlyMidis[visualRow][key];
                int rel = MusicTheory.floorMod12(p - rootNote);
                boolean isRoot = (rel == 0);
                boolean isPressed = isPitchPressed(p);
                boolean isPreview = (p == previewActiveMidi) || playbackLightMidis.contains(p);
                boolean isChordGuide = chordGuideMidis.contains(p);
                boolean playable = PianoEngine.isPlayableMidi(p, timbre, sustain);

                Paint fillPaint;
                Paint lipPaint;
                if (!playable) {
                    fillPaint = outOfRangeWhitePaint;
                    lipPaint = outOfRangeWhitePaint;
                } else if (p == quizFlashMidi) {
                    fillPaint = quizFlashCorrect ? quizCorrectPaint : quizWrongPaint;
                    lipPaint = fillPaint;
                } else if (isPreview) {
                    fillPaint = previewKeyPaint;
                    lipPaint = previewKeyPaint;
                } else if (isPressed) {
                    fillPaint = whitePressedPaint;
                    lipPaint = whitePressedPaint;
                } else if (isRoot) {
                    if (obsidian) {
                        gradientFillPaint.setShader(whiteRootShaders[visualRow]);
                        fillPaint = gradientFillPaint;
                    } else {
                        fillPaint = whiteRootPaint;
                    }
                    lipPaint = whiteRootEdgePaint;
                } else {
                    if (obsidian) {
                        gradientFillPaint.setShader(whiteScaleShaders[visualRow]);
                        fillPaint = gradientFillPaint;
                    } else {
                        fillPaint = whiteScalePaint;
                    }
                    lipPaint = whiteScaleEdgePaint;
                }

                float activeLip = (!isPressed && !isPreview && playable) ? edgeDepth : dp(2f);
                if (activeLip > dp(2.1f)) {
                    edgeRect.set(left, rowTop, right, rowBottom);
                    canvas.drawRoundRect(edgeRect, radius, radius, lipPaint);
                    keyRect.set(left, rowTop, right, rowBottom - activeLip);
                } else {
                    keyRect.set(left, rowTop, right, rowBottom);
                }
                canvas.drawRoundRect(keyRect, radius, radius, fillPaint);
                if (isChordGuide || !obsidian) {
                    canvas.drawRoundRect(keyRect, radius, radius, isChordGuide ? chordGuideStrokePaint : keyBorderPaint);
                }

                float cx = (left + right) * 0.5f;
                if (isChordGuide) {
                    canvas.drawCircle(cx, rowTop + dp(12), dp(4.5f), chordGuideDotPaint);
                }

                if (labelDegrees && playable) {
                    String deg = scaleDef.degreeLabelForRelativeSemitone(rel);
                    if (deg != null) {
                        float pillW = Math.min(keyWidth * 0.55f, Math.max(dp(20), degreeTextPaint.measureText(deg) + dp(10)));
                        float pillH = cachedDegreeTextSize + dp(6);
                        float pillTop = rowTop + (isChordGuide ? dp(22) : dp(10));
                        pillRect.set(cx - pillW * 0.5f, pillTop, cx + pillW * 0.5f, pillTop + pillH);
                        canvas.drawRoundRect(pillRect, dp(5), dp(5), degreePillPaint);
                        float base = pillRect.centerY() - (degreeTextPaint.descent() + degreeTextPaint.ascent()) * 0.5f;
                        canvas.drawText(deg, cx, base, degreeTextPaint);
                    }
                }

                float midY = (rowTop + rowBottom) * 0.54f;
                boolean darkFill = (!obsidian && isPreview) || (p == quizFlashMidi) || (isRoot && uiTheme == TonalityThemeManager.THEME_MINIMAL);
                if (labelnotes) {
                    String noteLabel = MusicTheory.midiToNoteName(p, preferFlats);
                    Paint np = darkFill ? intervalBlackPaint : (isRoot ? rootNotePaint : notePaint);
                    canvas.drawText(noteLabel, cx, midY, np);
                }
                if (labelSolfegeMode != MusicTheory.SOLFEGE_OFF) {
                    String solf = MusicTheory.solfegeName(p, rootNote, preferFlats, labelSolfegeMode);
                    Paint spPaint = darkFill ? intervalBlackPaint : solfegePaint;
                    canvas.drawText(solf, cx, midY + cachedSolfegeTextSize + dp(5), spPaint);
                }
                if (labelIntervals) {
                    String iv = MusicTheory.intervalName(p, rootNote);
                    Paint ip = darkFill ? intervalBlackPaint : intervalWhitePaint;
                    canvas.drawText(iv, cx, rowBottom - activeLip - dp(7), ip);
                }
            }

            if (obsidian) {
                castShadowPaint.setShader(topShadowShaders[visualRow]);
                canvas.drawRect(0f, rowTop, width, rowTop + dp(10f), castShadowPaint);
            }
        }
    }

    private void drawStandardPianoKeyboard(Canvas canvas, int width, int height) {
        boolean obsidian = isObsidianGoldTheme();
        float keyWidth = width / (float) keys;
        float bWidth = keyWidth * (obsidian ? 0.59f : 0.62f);
        float whiteRadius = dp(obsidian ? 5f : 5f);
        float blackRadius = dp(obsidian ? 4.5f : 4f);
        float edgeDepth = dp(obsidian ? 8.5f : 3.5f);
        float keyInset = dp(obsidian ? 1.15f : 0.75f);

        whiteWidth = Math.max(1, Math.round(keyWidth));
        blackWidth = Math.max(1, Math.round(bWidth));

        MusicTheory.ScaleDef scaleDef = MusicTheory.getScale(scale);
        boolean scaleActive = scale > 0 && scaleDef.semitones.length > 0;
        boolean preferFlats = MusicTheory.preferFlatsForRoot(rootNote);
        boolean lockOutOfScale = (scaleLockMode == SCALE_LOCK_MUTE && scaleActive);

        for (int row = 0; row < rows; ++row) {
            int visualRow = getPitchRow(row);
            drawObsidianKeybedRail(canvas, visualRow, width);

            float rowTop = cachedRowTop[visualRow];
            float rowBottom = cachedRowBottom[visualRow];
            float rowH = Math.max(1f, rowBottom - rowTop);
            float bHeight = rowH * (obsidian ? 0.615f : 0.56f);
            float blackBottom = rowTop + bHeight;

            whiteHeight = Math.max(1, Math.round(rowH));
            blackHeight = Math.max(1, Math.round(bHeight));

            // PASS 1: White keys
            for (int key = 0; key < keys; ++key) {
                float left = Math.round(key * keyWidth) + keyInset;
                float right = Math.round((key + 1) * keyWidth) - keyInset;
                int p = pitches[visualRow][key];
                int rel = MusicTheory.floorMod12(p - rootNote);
                boolean inScale = scaleActive && scaleDef.containsRelativeSemitone(rel);
                boolean isRoot = scaleActive && rel == 0;
                boolean isLocked = lockOutOfScale && !inScale;
                boolean isPressed = isPitchPressed(p);
                boolean isPreview = (p == previewActiveMidi) || playbackLightMidis.contains(p);
                boolean isChordGuide = chordGuideMidis.contains(p);
                boolean playable = PianoEngine.isPlayableMidi(p, timbre, sustain);

                Paint fillPaint;
                Paint lipPaint;
                if (!playable) {
                    fillPaint = outOfRangeWhitePaint;
                    lipPaint = outOfRangeWhitePaint;
                } else if (isLocked) {
                    fillPaint = lockedWhitePaint;
                    lipPaint = lockedWhitePaint;
                } else if (p == quizFlashMidi) {
                    fillPaint = quizFlashCorrect ? quizCorrectPaint : quizWrongPaint;
                    lipPaint = fillPaint;
                } else if (isPreview) {
                    fillPaint = previewKeyPaint;
                    lipPaint = previewKeyPaint;
                } else if (isPressed) {
                    fillPaint = whitePressedPaint;
                    lipPaint = obsidian ? whiteRootEdgePaint : whitePressedPaint;
                } else if (isRoot) {
                    if (obsidian) {
                        gradientFillPaint.setShader(whiteRootShaders[visualRow]);
                        fillPaint = gradientFillPaint;
                    } else {
                        fillPaint = whiteRootPaint;
                    }
                    lipPaint = whiteRootEdgePaint;
                } else if (inScale) {
                    if (obsidian) {
                        gradientFillPaint.setShader(whiteScaleShaders[visualRow]);
                        fillPaint = gradientFillPaint;
                    } else {
                        fillPaint = whiteScalePaint;
                    }
                    lipPaint = whiteScaleEdgePaint;
                } else {
                    if (obsidian) {
                        gradientFillPaint.setShader(whiteNormalShaders[visualRow]);
                        fillPaint = gradientFillPaint;
                    } else {
                        fillPaint = whiteKeyPaint;
                    }
                    lipPaint = whiteEdgePaint;
                }

                float activeLip = (!isPressed && !isPreview && playable && !isLocked)
                        ? edgeDepth
                        : (obsidian && isPressed ? dp(3f) : 0f);
                if (activeLip > 0.5f) {
                    edgeRect.set(left, rowTop, right, rowBottom);
                    canvas.drawRoundRect(edgeRect, whiteRadius, whiteRadius, lipPaint);
                    keyRect.set(left, rowTop, right, rowBottom - activeLip);
                } else {
                    keyRect.set(left, rowTop, right, rowBottom);
                }
                canvas.drawRoundRect(keyRect, whiteRadius, whiteRadius, fillPaint);
                if (isChordGuide || !obsidian) {
                    canvas.drawRoundRect(keyRect, whiteRadius, whiteRadius, isChordGuide ? chordGuideStrokePaint : keyBorderPaint);
                }

                float centerX = (left + right) * 0.5f;
                float lowerAreaTop = blackBottom + dp(4);
                float lowerAreaBottom = rowBottom - (activeLip > 0.5f ? activeLip + dp(6) : dp(6));
                float lowerAreaHeight = Math.max(1f, lowerAreaBottom - lowerAreaTop);

                if (isChordGuide) {
                    canvas.drawCircle(centerX, lowerAreaTop + dp(5), dp(4f), chordGuideDotPaint);
                }

                if (isLocked) {
                    continue;
                }

                // Optional Scale Degree pill
                if (labelDegrees && inScale && playable && lowerAreaHeight > dp(34)) {
                    String deg = scaleDef.degreeLabelForRelativeSemitone(rel);
                    if (deg != null && !deg.isEmpty()) {
                        float pillTop = lowerAreaTop + (isChordGuide ? dp(11) : dp(1));
                        float pillW = Math.min(keyWidth * 0.58f, Math.max(dp(18), degreeTextPaint.measureText(deg) + dp(8)));
                        float pillH = cachedDegreeTextSize + dp(5);
                        pillRect.set(centerX - pillW * 0.5f, pillTop, centerX + pillW * 0.5f, pillTop + pillH);
                        canvas.drawRoundRect(pillRect, dp(4), dp(4), degreePillPaint);
                        float textBaseline = pillRect.centerY() - (degreeTextPaint.descent() + degreeTextPaint.ascent()) * 0.5f;
                        canvas.drawText(deg, centerX, textBaseline, degreeTextPaint);
                    }
                }

                boolean darkTextBg = (!obsidian && isPreview)
                        || (p == quizFlashMidi)
                        || (isRoot && uiTheme == TonalityThemeManager.THEME_MINIMAL);

                // Bottom-up stack in lower area: Interval -> Solfege -> Note Name
                float cursorY = lowerAreaBottom - dp(1.5f);

                if (labelIntervals) {
                    String ivLabel = MusicTheory.intervalName(p, rootNote);
                    Paint ivPaint = darkTextBg ? intervalBlackPaint : intervalWhitePaint;
                    canvas.drawText(ivLabel, centerX, cursorY, ivPaint);
                    cursorY -= (cachedIntervalTextSize + dp(6));
                }

                if (labelSolfegeMode != MusicTheory.SOLFEGE_OFF && lowerAreaHeight > dp(28)) {
                    String solf = MusicTheory.solfegeName(p, rootNote, preferFlats, labelSolfegeMode);
                    Paint sPaint = darkTextBg ? intervalBlackPaint : solfegePaint;
                    canvas.drawText(solf, centerX, cursorY, sPaint);
                    cursorY -= (cachedSolfegeTextSize + dp(5));
                }

                boolean showNote = labelnotes && (!labelc || MusicTheory.floorMod12(p) == 0);
                if (showNote) {
                    String noteLabel = MusicTheory.midiToNoteName(p, preferFlats);
                    Paint activeNotePaint = darkTextBg ? intervalBlackPaint : (isRoot ? rootNotePaint : notePaint);
                    float noteY = Math.max(lowerAreaTop + cachedNoteTextSize, cursorY);
                    canvas.drawText(noteLabel, centerX, noteY, activeNotePaint);
                }
            }

            // Soft top cast shadow from keybed rail onto white keys (Style A)
            if (obsidian) {
                castShadowPaint.setShader(topShadowShaders[visualRow]);
                canvas.drawRect(0f, rowTop, width, rowTop + dp(9f), castShadowPaint);
            }

            // PASS 2: Complete black keys (drawn above top shadow so ebony keys sit cleanly on top)
            int firstMidi = pitches[visualRow][0];
            if (hasBlackLeft(firstMidi)) {
                drawBlackKey(canvas, visualRow, -bWidth * 0.5f, bWidth * 0.5f, rowTop, blackBottom,
                        blackRadius, firstMidi - 1, scaleDef, scaleActive, lockOutOfScale, preferFlats, true, 0f, width);
            }

            for (int key = 0; key < keys - 1; ++key) {
                int p = pitches[visualRow][key];
                if (hasBlackRight(p)) {
                    float seamX = Math.round((key + 1) * keyWidth);
                    drawBlackKey(canvas, visualRow, seamX - bWidth * 0.5f, seamX + bWidth * 0.5f,
                            rowTop, blackBottom, blackRadius, p + 1, scaleDef, scaleActive, lockOutOfScale, preferFlats, false, 0f, width);
                }
            }

            int lastMidi = pitches[visualRow][keys - 1];
            if (hasBlackRight(lastMidi)) {
                drawBlackKey(canvas, visualRow, width - bWidth * 0.5f, width + bWidth * 0.5f, rowTop, blackBottom,
                        blackRadius, lastMidi + 1, scaleDef, scaleActive, lockOutOfScale, preferFlats, true, 0f, width);
            }
        }
    }

    private void drawBlackKey(
            Canvas canvas,
            int visualRow,
            float rawLeft,
            float rawRight,
            float top,
            float bottom,
            float radius,
            int midi,
            MusicTheory.ScaleDef scaleDef,
            boolean scaleActive,
            boolean lockOutOfScale,
            boolean preferFlats,
            boolean isEdgeHalf,
            float clipLeft,
            float clipRight
    ) {
        boolean obsidian = isObsidianGoldTheme();
        int rel = MusicTheory.floorMod12(midi - rootNote);
        boolean inScale = scaleActive && scaleDef.containsRelativeSemitone(rel);
        boolean isRoot = scaleActive && rel == 0;
        boolean isLocked = lockOutOfScale && !inScale;
        boolean isPressed = isPitchPressed(midi);
        boolean isPreview = (midi == previewActiveMidi) || playbackLightMidis.contains(midi);
        boolean isChordGuide = chordGuideMidis.contains(midi);
        boolean playable = PianoEngine.isPlayableMidi(midi, timbre, sustain);

        float drawLeft = Math.max(clipLeft, rawLeft);
        float drawRight = Math.min(clipRight, rawRight);
        if (drawRight <= drawLeft) return;

        // Soft cast drop shadow onto adjacent ivory keys in Style A
        if (obsidian && !isPressed) {
            shadowRect.set(drawLeft + dp(1.4f), top + dp(2f), drawRight + dp(2.2f), bottom + dp(3.5f));
            canvas.drawRoundRect(shadowRect, radius, radius, blackShadowPaint);
        }

        Paint fillPaint;
        if (!playable) {
            fillPaint = outOfRangeBlackPaint;
        } else if (isLocked) {
            fillPaint = lockedBlackPaint;
        } else if (midi == quizFlashMidi) {
            fillPaint = quizFlashCorrect ? quizCorrectPaint : quizWrongPaint;
        } else if (isPreview) {
            fillPaint = previewKeyPaint;
        } else if (isPressed) {
            fillPaint = blackPressedPaint;
        } else if (isRoot) {
            if (obsidian) {
                gradientFillPaint.setShader(blackRootShaders[visualRow]);
                fillPaint = gradientFillPaint;
            } else {
                fillPaint = blackRootPaint;
            }
        } else if (inScale) {
            if (obsidian) {
                gradientFillPaint.setShader(blackScaleShaders[visualRow]);
                fillPaint = gradientFillPaint;
            } else {
                fillPaint = blackScalePaint;
            }
        } else {
            if (obsidian) {
                gradientFillPaint.setShader(blackBodyShaders[visualRow]);
                fillPaint = gradientFillPaint;
            } else {
                fillPaint = blackKeyPaint;
            }
        }

        keyRect.set(drawLeft, top, drawRight, bottom);
        canvas.drawRoundRect(keyRect, radius, radius, fillPaint);

        // Raised glossy inner bevel on Style A ebony keys (and classic dark bevel on light themes)
        if (!isPressed && !isPreview && !isLocked && playable && !isRoot && midi != quizFlashMidi) {
            float insetX = dp(obsidian ? 3.2f : 2.2f);
            float insetBottom = dp(obsidian ? 11.5f : 5f);
            if (drawRight - drawLeft > insetX * 2 + dp(3) && bottom - top > insetBottom + dp(8)) {
                edgeRect.set(drawLeft + insetX, top, drawRight - insetX, bottom - insetBottom);
                if (obsidian && !inScale) {
                    gradientFillPaint.setShader(blackBevelShaders[visualRow]);
                    canvas.drawRoundRect(edgeRect, dp(2.8f), dp(2.8f), gradientFillPaint);
                    canvas.drawRoundRect(edgeRect, dp(2.8f), dp(2.8f), blackBevelStrokePaint);
                } else if (obsidian && inScale) {
                    canvas.drawRoundRect(edgeRect, dp(2.8f), dp(2.8f), blackScaleStrokePaint);
                } else if (!inScale) {
                    canvas.drawRoundRect(edgeRect, dp(2f), dp(2f), blackBevelPaint);
                }
            }
        }

        if (isChordGuide || !obsidian) {
            canvas.drawRoundRect(keyRect, radius, radius, isChordGuide ? chordGuideStrokePaint : keyBorderPaint);
        }

        if (!isEdgeHalf && (drawRight - drawLeft) >= dp(16)) {
            float centerX = (drawLeft + drawRight) * 0.5f;
            if (isChordGuide) {
                canvas.drawCircle(centerX, top + dp(10), dp(3.5f), chordGuideDotPaint);
            }
            if (isLocked) return;

            Paint textPaint;
            if ((isRoot || (obsidian && isPreview)) && !isPressed && midi != quizFlashMidi) {
                textPaint = intervalBlackRootPaint;
            } else if (inScale && obsidian) {
                textPaint = intervalBlackScalePaint;
            } else {
                textPaint = intervalBlackPaint;
            }
            float cursorY = bottom - dp(obsidian ? 16f : 6f);

            if (labelIntervals) {
                canvas.drawText(MusicTheory.intervalName(midi, rootNote), centerX, cursorY, textPaint);
                cursorY -= (cachedBlackIntervalTextSize + dp(4.5f));
            }
            if (labelBlackNotes && cursorY > top + cachedBlackIntervalTextSize + dp(8)) {
                String bn = MusicTheory.pitchClassName(midi, preferFlats);
                canvas.drawText(bn, centerX, cursorY, textPaint);
                cursorY -= (cachedBlackIntervalTextSize + dp(4.5f));
            }
            if (labelDegrees && inScale && playable && cursorY > top + cachedBlackIntervalTextSize + dp(8)) {
                String deg = scaleDef.degreeLabelForRelativeSemitone(rel);
                if (deg != null && !deg.isEmpty()) {
                    canvas.drawText(deg, centerX, cursorY, textPaint);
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

    public void pitchLeft(View v) {
        if (pitch > MIN_WHITE_PITCH) {
            --pitch;
            updateParams(true);
        }
    }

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

    public void setLabelSolfegeMode(int mode) {
        labelSolfegeMode = clamp(mode, 0, 2);
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putInt(PREF_LABEL_SOLFEGE, labelSolfegeMode).apply();
        invalidate();
    }

    public void toggleLabelBlackNotes() {
        labelBlackNotes = !labelBlackNotes;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_LABEL_BLACK_NOTES, labelBlackNotes).apply();
        invalidate();
    }

    public void toggleRowsTopDown() {
        rowsTopDown = !rowsTopDown;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_ROWS_TOP_DOWN, rowsTopDown).apply();
        updateParams(false);
        invalidate();
    }

    public void setScaleLockMode(int mode) {
        scaleLockMode = clamp(mode, 0, 2);
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putInt(PREF_SCALE_LOCK, scaleLockMode).apply();
        releaseAllKeys();
        updateParams(false);
        invalidate();
        if (configListener != null) configListener.onKeyboardConfigChanged();
    }

    public void cycleScaleLockMode() {
        setScaleLockMode((scaleLockMode + 1) % 3);
    }

    public void toggleSustainPedal() {
        sustainPedal = !sustainPedal;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_SUSTAIN_PEDAL, sustainPedal).apply();
        if (configListener != null) configListener.onKeyboardConfigChanged();
    }

    public void setSustainPedal(boolean on) {
        if (sustainPedal == on) return;
        sustainPedal = on;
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

    public void setTimbre(int newTimbre) {
        timbre = clamp(newTimbre, 0, 3);
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putInt(PREF_TIMBRE, timbre).apply();
        invalidate();
        if (configListener != null) configListener.onKeyboardConfigChanged();
    }

    public void toggleVelocitySensitive() {
        velocitySensitive = !velocitySensitive;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_VELOCITY, velocitySensitive).apply();
    }

    public void toggleHapticFeedback() {
        hapticFeedback = !hapticFeedback;
        PreferenceManager.getDefaultSharedPreferences(getContext()).edit()
                .putBoolean(PREF_HAPTIC, hapticFeedback).apply();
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
    public int getLabelSolfegeMode() { return labelSolfegeMode; }
    public boolean isLabelBlackNotes() { return labelBlackNotes; }
    public boolean isRowsTopDown() { return rowsTopDown; }
    public int getScaleLockMode() { return scaleLockMode; }
    public boolean isSustainPedal() { return sustainPedal; }
    public boolean isContinuousTone() { return sustain; }
    public int getTimbre() { return timbre; }
    public boolean isVelocitySensitive() { return velocitySensitive; }
    public boolean isHapticFeedback() { return hapticFeedback; }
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
