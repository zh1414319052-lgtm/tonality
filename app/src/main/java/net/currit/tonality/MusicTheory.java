package net.currit.tonality;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Pure music-theory core for Tonality:
 * - 20 grouped scales (indices 0..13 match upstream preferences)
 * - Safe interval, scale degree & movable/fixed-Do solfege labels
 * - Enharmonic note spelling per key
 * - Multi-touch real-time chord detection (including inversions / slash chords)
 * - Reverse Chord Dictionary (16 chord qualities + inversions)
 * - Automatic Diatonic Chord derivation with Roman numerals
 * - Scale preview MIDI sequence generator
 */
public final class MusicTheory {

    public static final int GROUP_BASIC = 0;
    public static final int GROUP_PENTATONIC_BLUES = 1;
    public static final int GROUP_MODES = 2;
    public static final int GROUP_JAZZ_WORLD = 3;

    public static final int SOLFEGE_OFF = 0;
    public static final int SOLFEGE_MOVABLE_DO = 1;
    public static final int SOLFEGE_FIXED_DO = 2;

    public static final String[] SHARP_NOTE_NAMES = {
            "C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B"
    };

    public static final String[] FLAT_NOTE_NAMES = {
            "C", "D♭", "D", "E♭", "E", "F", "G♭", "G", "A♭", "A", "B♭", "B"
    };

    public static final String[] DUAL_NOTE_NAMES = {
            "C", "C♯/D♭", "D", "D♯/E♭", "E", "F", "F♯/G♭", "G", "G♯/A♭", "A", "A♯/B♭", "B"
    };

    public static final String[] INTERVAL_NAMES = {
            "P1", "m2", "M2", "m3", "M3", "P4", "Tri", "P5", "m6", "M6", "m7", "M7"
    };

    private static final String[] SOLFEGE_SHARP = {
            "Do", "Di", "Re", "Ri", "Mi", "Fa", "Fi", "Sol", "Si", "La", "Li", "Ti"
    };

    private static final String[] SOLFEGE_FLAT = {
            "Do", "Ra", "Re", "Me", "Mi", "Fa", "Se", "Sol", "Le", "La", "Te", "Ti"
    };

    private static final String[] ROMAN_UPPER = {"I", "II", "III", "IV", "V", "VI", "VII"};
    private static final String[] ROMAN_LOWER = {"i", "ii", "iii", "iv", "v", "vi", "vii"};

    public static final class ScaleDef {
        public final int index;
        public final int group;
        @StringRes
        public final int nameResId;
        public final int[] semitones;
        public final String[] degreeLabels;
        public final boolean[] pitchClassMask;

        ScaleDef(int index, int group, @StringRes int nameResId, int[] semitones, String[] degreeLabels) {
            this.index = index;
            this.group = group;
            this.nameResId = nameResId;
            this.semitones = semitones;
            this.degreeLabels = degreeLabels;
            this.pitchClassMask = new boolean[12];
            for (int st : semitones) {
                this.pitchClassMask[floorMod12(st)] = true;
            }
        }

        public boolean containsRelativeSemitone(int relSemitone) {
            return pitchClassMask[floorMod12(relSemitone)];
        }

        @Nullable
        public String degreeLabelForRelativeSemitone(int relSemitone) {
            int m = floorMod12(relSemitone);
            for (int i = 0; i < semitones.length; i++) {
                if (semitones[i] == m) {
                    return i < degreeLabels.length ? degreeLabels[i] : String.valueOf(i + 1);
                }
            }
            return null;
        }
    }

    public static final ScaleDef[] SCALES = new ScaleDef[]{
            new ScaleDef(0, GROUP_BASIC, R.string.scale_none,
                    new int[]{},
                    new String[]{}),
            new ScaleDef(1, GROUP_BASIC, R.string.scale_natural_major,
                    new int[]{0, 2, 4, 5, 7, 9, 11},
                    new String[]{"1", "2", "3", "4", "5", "6", "7"}),
            new ScaleDef(2, GROUP_BASIC, R.string.scale_natural_minor,
                    new int[]{0, 2, 3, 5, 7, 8, 10},
                    new String[]{"1", "2", "♭3", "4", "5", "♭6", "♭7"}),
            new ScaleDef(3, GROUP_BASIC, R.string.scale_harmonic_minor,
                    new int[]{0, 2, 3, 5, 7, 8, 11},
                    new String[]{"1", "2", "♭3", "4", "5", "♭6", "7"}),
            new ScaleDef(4, GROUP_BASIC, R.string.scale_melodic_minor,
                    new int[]{0, 2, 3, 5, 7, 9, 11},
                    new String[]{"1", "2", "♭3", "4", "5", "6", "7"}),
            new ScaleDef(5, GROUP_PENTATONIC_BLUES, R.string.scale_pentatonic_major,
                    new int[]{0, 2, 4, 7, 9},
                    new String[]{"1", "2", "3", "5", "6"}),
            new ScaleDef(6, GROUP_PENTATONIC_BLUES, R.string.scale_pentatonic_minor,
                    new int[]{0, 3, 5, 7, 10},
                    new String[]{"1", "♭3", "4", "5", "♭7"}),
            new ScaleDef(7, GROUP_MODES, R.string.scale_ionian,
                    new int[]{0, 2, 4, 5, 7, 9, 11},
                    new String[]{"1", "2", "3", "4", "5", "6", "7"}),
            new ScaleDef(8, GROUP_MODES, R.string.scale_dorian,
                    new int[]{0, 2, 3, 5, 7, 9, 10},
                    new String[]{"1", "2", "♭3", "4", "5", "6", "♭7"}),
            new ScaleDef(9, GROUP_MODES, R.string.scale_phrygian,
                    new int[]{0, 1, 3, 5, 7, 8, 10},
                    new String[]{"1", "♭2", "♭3", "4", "5", "♭6", "♭7"}),
            new ScaleDef(10, GROUP_MODES, R.string.scale_lydian,
                    new int[]{0, 2, 4, 6, 7, 9, 11},
                    new String[]{"1", "2", "3", "♯4", "5", "6", "7"}),
            new ScaleDef(11, GROUP_MODES, R.string.scale_mixolydian,
                    new int[]{0, 2, 4, 5, 7, 9, 10},
                    new String[]{"1", "2", "3", "4", "5", "6", "♭7"}),
            new ScaleDef(12, GROUP_MODES, R.string.scale_aeolian,
                    new int[]{0, 2, 3, 5, 7, 8, 10},
                    new String[]{"1", "2", "♭3", "4", "5", "♭6", "♭7"}),
            new ScaleDef(13, GROUP_MODES, R.string.scale_locrian,
                    new int[]{0, 1, 3, 5, 6, 8, 10},
                    new String[]{"1", "♭2", "♭3", "4", "♭5", "♭6", "♭7"}),
            new ScaleDef(14, GROUP_PENTATONIC_BLUES, R.string.scale_blues_major,
                    new int[]{0, 2, 3, 4, 7, 9},
                    new String[]{"1", "2", "♭3", "3", "5", "6"}),
            new ScaleDef(15, GROUP_PENTATONIC_BLUES, R.string.scale_blues_minor,
                    new int[]{0, 3, 5, 6, 7, 10},
                    new String[]{"1", "♭3", "4", "♭5", "5", "♭7"}),
            new ScaleDef(16, GROUP_JAZZ_WORLD, R.string.scale_whole_tone,
                    new int[]{0, 2, 4, 6, 8, 10},
                    new String[]{"1", "2", "3", "♯4", "♯5", "♭7"}),
            new ScaleDef(17, GROUP_JAZZ_WORLD, R.string.scale_diminished_hw,
                    new int[]{0, 1, 3, 4, 6, 7, 9, 10},
                    new String[]{"1", "♭2", "♭3", "3", "♯4", "5", "6", "♭7"}),
            new ScaleDef(18, GROUP_JAZZ_WORLD, R.string.scale_chromatic,
                    new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11},
                    new String[]{"1", "♯1", "2", "♯2", "3", "4", "♯4", "5", "♯5", "6", "♯6", "7"}),
            new ScaleDef(19, GROUP_JAZZ_WORLD, R.string.scale_hirajoshi,
                    new int[]{0, 2, 3, 7, 8},
                    new String[]{"1", "2", "♭3", "5", "♭6"})
    };

    public static final class ChordDef {
        public final int index;
        public final String symbolSuffix;
        @StringRes
        public final int qualityNameResId;
        public final int[] intervals;
        final int bitmask;

        ChordDef(int index, String symbolSuffix, @StringRes int qualityNameResId, int... intervals) {
            this.index = index;
            this.symbolSuffix = symbolSuffix;
            this.qualityNameResId = qualityNameResId;
            this.intervals = intervals;
            int mask = 0;
            for (int iv : intervals) {
                mask |= (1 << floorMod12(iv));
            }
            this.bitmask = mask;
        }
    }

    public static final ChordDef[] CHORD_DEFS = new ChordDef[]{
            new ChordDef(0, "", R.string.chord_major, 0, 4, 7),
            new ChordDef(1, "m", R.string.chord_minor, 0, 3, 7),
            new ChordDef(2, "dim", R.string.chord_dim, 0, 3, 6),
            new ChordDef(3, "aug", R.string.chord_aug, 0, 4, 8),
            new ChordDef(4, "sus2", R.string.chord_sus2, 0, 2, 7),
            new ChordDef(5, "sus4", R.string.chord_sus4, 0, 5, 7),
            new ChordDef(6, "5", R.string.chord_5, 0, 7),
            new ChordDef(7, "maj7", R.string.chord_maj7, 0, 4, 7, 11),
            new ChordDef(8, "m7", R.string.chord_min7, 0, 3, 7, 10),
            new ChordDef(9, "7", R.string.chord_dom7, 0, 4, 7, 10),
            new ChordDef(10, "m7♭5", R.string.chord_m7b5, 0, 3, 6, 10),
            new ChordDef(11, "dim7", R.string.chord_dim7, 0, 3, 6, 9),
            new ChordDef(12, "m(maj7)", R.string.chord_mmaj7, 0, 3, 7, 11),
            new ChordDef(13, "6", R.string.chord_6, 0, 4, 7, 9),
            new ChordDef(14, "m6", R.string.chord_m6, 0, 3, 7, 9),
            new ChordDef(15, "add9", R.string.chord_add9, 0, 4, 7, 14),
            new ChordDef(16, "m(add9)", R.string.chord_madd9, 0, 3, 7, 14),
            new ChordDef(17, "9", R.string.chord_9, 0, 4, 7, 10, 14),
            new ChordDef(18, "maj9", R.string.chord_maj9, 0, 4, 7, 11, 14),
            new ChordDef(19, "m9", R.string.chord_m9, 0, 3, 7, 10, 14)
    };

    public static final class DiatonicChord {
        public final String roman;
        public final int rootPitchClass;
        public final int chordDefIndex;
        public final String symbol;

        DiatonicChord(String roman, int rootPitchClass, int chordDefIndex, String symbol) {
            this.roman = roman;
            this.rootPitchClass = rootPitchClass;
            this.chordDefIndex = chordDefIndex;
            this.symbol = symbol;
        }
    }

    public static final class ChordMatch {
        public final int rootPitchClass;
        public final int bassPitchClass;
        public final String symbolSuffix;
        @StringRes
        public final int qualityNameResId;

        ChordMatch(int rootPitchClass, int bassPitchClass, String symbolSuffix, @StringRes int qualityNameResId) {
            this.rootPitchClass = rootPitchClass;
            this.bassPitchClass = bassPitchClass;
            this.symbolSuffix = symbolSuffix;
            this.qualityNameResId = qualityNameResId;
        }

        @NonNull
        public String formatSymbol(boolean preferFlats) {
            String root = pitchClassName(rootPitchClass, preferFlats);
            String base = root + symbolSuffix;
            if (bassPitchClass != rootPitchClass) {
                return base + "/" + pitchClassName(bassPitchClass, preferFlats);
            }
            return base;
        }

        @NonNull
        public String formatLocalizedQuality(@NonNull Context context) {
            return context.getString(qualityNameResId);
        }
    }

    private MusicTheory() {
    }

    public static int floorMod12(int value) {
        int r = value % 12;
        return r < 0 ? r + 12 : r;
    }

    @NonNull
    public static ScaleDef getScale(int scaleIndex) {
        if (scaleIndex < 0 || scaleIndex >= SCALES.length) {
            return SCALES[0];
        }
        return SCALES[scaleIndex];
    }

    public static int getScaleCount() {
        return SCALES.length;
    }

    @NonNull
    public static ChordDef getChordDef(int index) {
        if (index < 0 || index >= CHORD_DEFS.length) {
            return CHORD_DEFS[0];
        }
        return CHORD_DEFS[index];
    }

    public static boolean preferFlatsForRoot(int rootPitchClass) {
        int r = floorMod12(rootPitchClass);
        return r == 1 || r == 3 || r == 5 || r == 8 || r == 10;
    }

    @NonNull
    public static String pitchClassName(int pitchClass, boolean preferFlats) {
        int pc = floorMod12(pitchClass);
        return preferFlats ? FLAT_NOTE_NAMES[pc] : SHARP_NOTE_NAMES[pc];
    }

    @NonNull
    public static String midiToNoteName(int midi, boolean preferFlats) {
        int pc = floorMod12(midi);
        int octave = Math.floorDiv(midi, 12) - 1;
        return pitchClassName(pc, preferFlats) + octave;
    }

    @NonNull
    public static String intervalName(int midi, int rootPitchClass) {
        return INTERVAL_NAMES[floorMod12(midi - rootPitchClass)];
    }

    @NonNull
    public static String solfegeName(int midi, int rootPitchClass, boolean preferFlats, int solfegeMode) {
        int idx = (solfegeMode == SOLFEGE_MOVABLE_DO)
                ? floorMod12(midi - rootPitchClass)
                : floorMod12(midi);
        return preferFlats ? SOLFEGE_FLAT[idx] : SOLFEGE_SHARP[idx];
    }

    public static double midiToFrequency(int midi, int concertA) {
        int safeA = (concertA >= 380 && concertA <= 500) ? concertA : 440;
        return safeA * Math.pow(2.0, (midi - 69) / 12.0);
    }

    @NonNull
    public static String formatFrequency(int midi, int concertA) {
        return String.format(Locale.US, "%.1f", midiToFrequency(midi, concertA));
    }

    @NonNull
    public static String formatScaleNotes(int scaleIndex, int rootPitchClass) {
        ScaleDef def = getScale(scaleIndex);
        if (def.semitones.length == 0) {
            return "";
        }
        boolean flats = preferFlatsForRoot(rootPitchClass);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < def.semitones.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(pitchClassName(rootPitchClass + def.semitones[i], flats));
        }
        return sb.toString();
    }

    @NonNull
    public static int[] buildChordMidis(int rootPitchClass, int chordDefIndex, int inversion, int preferredAnchorMidi) {
        ChordDef def = getChordDef(chordDefIndex);
        int rootPc = floorMod12(rootPitchClass);
        int anchor = Math.max(48, Math.min(72, preferredAnchorMidi));
        int baseOctave = Math.floorDiv(anchor, 12) * 12;
        int rootMidi = baseOctave + rootPc;
        if (rootMidi < anchor - 4) rootMidi += 12;
        while (rootMidi > 76) rootMidi -= 12;
        while (rootMidi < 40) rootMidi += 12;

        int n = def.intervals.length;
        int[] midis = new int[n];
        for (int i = 0; i < n; i++) {
            midis[i] = rootMidi + def.intervals[i];
        }
        int inv = Math.max(0, Math.min(inversion, n - 1));
        for (int i = 0; i < inv; i++) {
            midis[i] += 12;
        }
        Arrays.sort(midis);
        // Keep top note within playable piano range
        while (midis[midis.length - 1] > 104) {
            for (int i = 0; i < midis.length; i++) midis[i] -= 12;
        }
        return midis;
    }

    @NonNull
    public static String formatChordNotes(@NonNull int[] midis, boolean preferFlats) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < midis.length; i++) {
            if (i > 0) sb.append(" · ");
            sb.append(midiToNoteName(midis[i], preferFlats));
        }
        return sb.toString();
    }

    @NonNull
    public static List<DiatonicChord> getDiatonicChords(int scaleIndex, int rootPitchClass) {
        List<DiatonicChord> out = new ArrayList<>();
        int rootPc = floorMod12(rootPitchClass);
        boolean flats = preferFlatsForRoot(rootPc);
        ScaleDef def = (scaleIndex == 0) ? SCALES[1] : getScale(scaleIndex);

        if (def.semitones.length == 7) {
            for (int d = 0; d < 7; d++) {
                int sRoot = def.semitones[d];
                int sThird = def.semitones[(d + 2) % 7];
                int sFifth = def.semitones[(d + 4) % 7];
                int iv3 = floorMod12(sThird - sRoot);
                int iv5 = floorMod12(sFifth - sRoot);

                int chordDefIdx;
                String roman;
                if (iv3 == 4 && iv5 == 7) {
                    chordDefIdx = 0; // Major
                    roman = ROMAN_UPPER[d];
                } else if (iv3 == 3 && iv5 == 7) {
                    chordDefIdx = 1; // Minor
                    roman = ROMAN_LOWER[d];
                } else if (iv3 == 3 && iv5 == 6) {
                    chordDefIdx = 2; // dim
                    roman = ROMAN_LOWER[d] + "°";
                } else if (iv3 == 4 && iv5 == 8) {
                    chordDefIdx = 3; // aug
                    roman = ROMAN_UPPER[d] + "+";
                } else {
                    chordDefIdx = 6; // power 5
                    roman = ROMAN_UPPER[d];
                }
                int chordRootPc = floorMod12(rootPc + sRoot);
                String symbol = pitchClassName(chordRootPc, flats) + CHORD_DEFS[chordDefIdx].symbolSuffix;
                out.add(new DiatonicChord(roman, chordRootPc, chordDefIdx, symbol));
            }
            return out;
        }

        // For Pentatonic, Blues, Whole Tone, Diminished, Hirajoshi, Chromatic:
        // find triads/power chords whose tones fit inside the active scale
        int[] candidateDefs = {0, 1, 2, 3, 5, 4, 6};
        for (int i = 0; i < def.semitones.length && out.size() < 7; i++) {
            int relRoot = def.semitones[i];
            int matchedDef = -1;
            for (int cIdx : candidateDefs) {
                ChordDef cd = CHORD_DEFS[cIdx];
                boolean fits = true;
                for (int iv : cd.intervals) {
                    if (!def.containsRelativeSemitone(relRoot + iv)) {
                        fits = false;
                        break;
                    }
                }
                if (fits) {
                    matchedDef = cIdx;
                    break;
                }
            }
            if (matchedDef >= 0) {
                int chordRootPc = floorMod12(rootPc + relRoot);
                String deg = i < def.degreeLabels.length ? def.degreeLabels[i] : String.valueOf(i + 1);
                String symbol = pitchClassName(chordRootPc, flats) + CHORD_DEFS[matchedDef].symbolSuffix;
                out.add(new DiatonicChord(deg, chordRootPc, matchedDef, symbol));
            }
        }
        return out;
    }

    @NonNull
    public static int[] buildScalePreviewMidis(int scaleIndex, int rootPitchClass, int preferredStartMidi) {
        ScaleDef def = getScale(scaleIndex);
        int rootPc = floorMod12(rootPitchClass);
        int[] offsets = def.semitones.length > 0
                ? def.semitones
                : new int[]{0, 2, 4, 5, 7, 9, 11};

        int anchor = Math.max(36, Math.min(72, preferredStartMidi));
        int baseOctave = Math.floorDiv(anchor, 12) * 12;
        int startMidi = baseOctave + rootPc;
        if (startMidi < anchor - 3) {
            startMidi += 12;
        }
        while (startMidi + 12 > 96) {
            startMidi -= 12;
        }
        while (startMidi < 36) {
            startMidi += 12;
        }

        int ascLen = offsets.length + 1;
        int[] seq = new int[ascLen * 2 - 1];
        for (int i = 0; i < offsets.length; i++) {
            seq[i] = startMidi + offsets[i];
        }
        seq[offsets.length] = startMidi + 12;
        for (int i = 0; i < offsets.length; i++) {
            seq[ascLen + i] = seq[offsets.length - 1 - i];
        }
        return seq;
    }

    @Nullable
    public static ChordMatch detectChord(@Nullable int[] activeMidis) {
        if (activeMidis == null || activeMidis.length < 2) {
            return null;
        }

        int[] sorted = Arrays.copyOf(activeMidis, activeMidis.length);
        Arrays.sort(sorted);

        int bassPc = floorMod12(sorted[0]);
        int mask = 0;
        List<Integer> uniquePcs = new ArrayList<>();
        for (int m : sorted) {
            int pc = floorMod12(m);
            if ((mask & (1 << pc)) == 0) {
                mask |= (1 << pc);
                uniquePcs.add(pc);
            }
        }
        if (uniquePcs.size() < 2) {
            return null;
        }

        ChordMatch rootPos = matchMaskForRoot(mask, bassPc, bassPc);
        if (rootPos != null) {
            return rootPos;
        }

        if (uniquePcs.size() >= 3) {
            for (int candidateRoot : uniquePcs) {
                if (candidateRoot == bassPc) continue;
                ChordMatch inverted = matchMaskForRoot(mask, candidateRoot, bassPc);
                if (inverted != null) {
                    return inverted;
                }
            }
        }
        return null;
    }

    @Nullable
    private static ChordMatch matchMaskForRoot(int pitchClassMask, int rootPc, int bassPc) {
        int rotated = 0;
        for (int pc = 0; pc < 12; pc++) {
            if ((pitchClassMask & (1 << pc)) != 0) {
                rotated |= (1 << floorMod12(pc - rootPc));
            }
        }
        for (ChordDef t : CHORD_DEFS) {
            if (t.bitmask == rotated) {
                return new ChordMatch(rootPc, bassPc, t.symbolSuffix, t.qualityNameResId);
            }
        }
        return null;
    }
}
