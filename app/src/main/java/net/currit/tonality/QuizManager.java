package net.currit.tonality;

import android.content.Context;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Pure offline Ear & Key Training Quiz engine:
 * - MODE_FIND_KEY: prompts a target note on the visible keyboard; user presses the key
 * - MODE_EAR_INTERVAL: plays a 2-note interval; user picks from 4 interval options
 * - MODE_EAR_CHORD: plays a chord; user picks from 4 chord-quality options
 */
public final class QuizManager {

    public static final int MODE_FIND_KEY = 0;
    public static final int MODE_EAR_INTERVAL = 1;
    public static final int MODE_EAR_CHORD = 2;

    private static final int[] QUIZ_INTERVALS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
    private static final int[] QUIZ_CHORD_DEFS = {0, 1, 2, 3, 5, 7, 8, 9}; // Maj, Min, dim, aug, sus4, maj7, m7, dom7

    public static final class Question {
        public final int mode;
        public final int[] playbackMidis;
        public final int targetMidi;        // for MODE_FIND_KEY
        public final int correctOptionIndex; // for ear modes
        public final String[] optionLabels;  // 4 choices for ear modes, null for MODE_FIND_KEY
        public final String promptText;
        public final String answerLabel;

        Question(
                int mode,
                int[] playbackMidis,
                int targetMidi,
                int correctOptionIndex,
                String[] optionLabels,
                String promptText,
                String answerLabel
        ) {
            this.mode = mode;
            this.playbackMidis = playbackMidis;
            this.targetMidi = targetMidi;
            this.correctOptionIndex = correctOptionIndex;
            this.optionLabels = optionLabels;
            this.promptText = promptText;
            this.answerLabel = answerLabel;
        }
    }

    private final Random random = new Random();
    private boolean active = false;
    private int mode = MODE_FIND_KEY;
    private int correctCount = 0;
    private int totalCount = 0;
    private int streak = 0;
    private Question currentQuestion;

    public boolean isActive() {
        return active;
    }

    public int getMode() {
        return mode;
    }

    public int getCorrectCount() {
        return correctCount;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public int getStreak() {
        return streak;
    }

    public Question getCurrentQuestion() {
        return currentQuestion;
    }

    public void start(int mode) {
        this.mode = mode;
        this.active = true;
        this.correctCount = 0;
        this.totalCount = 0;
        this.streak = 0;
        this.currentQuestion = null;
    }

    public void stop() {
        this.active = false;
        this.currentQuestion = null;
    }

    @NonNull
    public Question nextQuestion(
            @NonNull Context context,
            int scaleIndex,
            int rootNote,
            int minVisibleMidi,
            int maxVisibleMidi
    ) {
        boolean flats = MusicTheory.preferFlatsForRoot(rootNote);
        if (mode == MODE_FIND_KEY) {
            int lo = Math.max(24, minVisibleMidi);
            int hi = Math.min(108, Math.max(lo, maxVisibleMidi));
            List<Integer> candidates = new ArrayList<>();
            MusicTheory.ScaleDef scaleDef = MusicTheory.getScale(scaleIndex);
            boolean useScale = (scaleIndex > 0 && scaleDef.semitones.length > 0);
            for (int m = lo; m <= hi; m++) {
                if (!useScale || scaleDef.containsRelativeSemitone(m - rootNote)) {
                    candidates.add(m);
                }
            }
            if (candidates.isEmpty()) {
                candidates.add(60);
            }
            int target = candidates.get(random.nextInt(candidates.size()));
            if (currentQuestion != null && candidates.size() > 1 && target == currentQuestion.targetMidi) {
                target = candidates.get((candidates.indexOf(target) + 1) % candidates.size());
            }
            String noteName = MusicTheory.midiToNoteName(target, flats);
            String prompt = context.getString(R.string.quiz_prompt_find_key, noteName);
            currentQuestion = new Question(
                    MODE_FIND_KEY,
                    new int[]{target},
                    target,
                    -1,
                    null,
                    prompt,
                    noteName
            );
            return currentQuestion;
        }

        if (mode == MODE_EAR_INTERVAL) {
            int baseMidi = 55 + random.nextInt(14); // G3 .. G#4
            int iv = QUIZ_INTERVALS[random.nextInt(QUIZ_INTERVALS.length)];
            int topMidi = baseMidi + iv;

            List<Integer> pool = new ArrayList<>();
            for (int cand : QUIZ_INTERVALS) {
                if (cand != iv) pool.add(cand);
            }
            Collections.shuffle(pool, random);
            List<Integer> options = new ArrayList<>();
            options.add(iv);
            options.add(pool.get(0));
            options.add(pool.get(1));
            options.add(pool.get(2));
            Collections.shuffle(options, random);

            int correctIdx = options.indexOf(iv);
            String[] labels = new String[4];
            for (int i = 0; i < 4; i++) {
                labels[i] = formatIntervalChoice(context, options.get(i));
            }
            String answer = labels[correctIdx];
            String prompt = context.getString(R.string.quiz_prompt_ear_interval);
            currentQuestion = new Question(
                    MODE_EAR_INTERVAL,
                    new int[]{baseMidi, topMidi},
                    -1,
                    correctIdx,
                    labels,
                    prompt,
                    answer
            );
            return currentQuestion;
        }

        // MODE_EAR_CHORD
        int rootPc = random.nextInt(12);
        int chordDefIdx = QUIZ_CHORD_DEFS[random.nextInt(QUIZ_CHORD_DEFS.length)];
        int[] midis = MusicTheory.buildChordMidis(rootPc, chordDefIdx, 0, 60);

        List<Integer> pool = new ArrayList<>();
        for (int cand : QUIZ_CHORD_DEFS) {
            if (cand != chordDefIdx) pool.add(cand);
        }
        Collections.shuffle(pool, random);
        List<Integer> options = new ArrayList<>();
        options.add(chordDefIdx);
        options.add(pool.get(0));
        options.add(pool.get(1));
        options.add(pool.get(2));
        Collections.shuffle(options, random);

        int correctIdx = options.indexOf(chordDefIdx);
        String[] labels = new String[4];
        for (int i = 0; i < 4; i++) {
            MusicTheory.ChordDef cd = MusicTheory.getChordDef(options.get(i));
            labels[i] = context.getString(cd.qualityNameResId);
        }
        String answer = MusicTheory.pitchClassName(rootPc, MusicTheory.preferFlatsForRoot(rootPc))
                + " " + labels[correctIdx];
        String prompt = context.getString(R.string.quiz_prompt_ear_chord);
        currentQuestion = new Question(
                MODE_EAR_CHORD,
                midis,
                -1,
                correctIdx,
                labels,
                prompt,
                answer
        );
        return currentQuestion;
    }

    public boolean submitKeyPress(int midi) {
        if (!active || currentQuestion == null || currentQuestion.mode != MODE_FIND_KEY) {
            return false;
        }
        totalCount++;
        boolean ok = (midi == currentQuestion.targetMidi);
        if (ok) {
            correctCount++;
            streak++;
        } else {
            streak = 0;
        }
        return ok;
    }

    public boolean submitOption(int optionIndex) {
        if (!active || currentQuestion == null || currentQuestion.mode == MODE_FIND_KEY) {
            return false;
        }
        totalCount++;
        boolean ok = (optionIndex == currentQuestion.correctOptionIndex);
        if (ok) {
            correctCount++;
            streak++;
        } else {
            streak = 0;
        }
        return ok;
    }

    @NonNull
    public static String formatIntervalChoice(@NonNull Context context, int semitones) {
        int m = MusicTheory.floorMod12(semitones);
        String code = MusicTheory.INTERVAL_NAMES[m];
        int resId;
        switch (m) {
            case 1: resId = R.string.iv_name_m2; break;
            case 2: resId = R.string.iv_name_M2; break;
            case 3: resId = R.string.iv_name_m3; break;
            case 4: resId = R.string.iv_name_M3; break;
            case 5: resId = R.string.iv_name_P4; break;
            case 6: resId = R.string.iv_name_Tri; break;
            case 7: resId = R.string.iv_name_P5; break;
            case 8: resId = R.string.iv_name_m6; break;
            case 9: resId = R.string.iv_name_M6; break;
            case 10: resId = R.string.iv_name_m7; break;
            case 11: resId = R.string.iv_name_M7; break;
            case 0:
            default: resId = R.string.iv_name_P1; break;
        }
        return code + " " + context.getString(resId);
    }
}
