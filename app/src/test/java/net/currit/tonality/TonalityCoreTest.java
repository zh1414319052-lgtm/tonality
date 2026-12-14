package net.currit.tonality;

import org.junit.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TonalityCoreTest {

    @Test
    public void primaryLocaleMapsAllChineseVariantsToSimplifiedChinese() {
        String[] zhTags = {
                "zh", "zh-CN", "zh-TW", "zh-HK", "zh-SG", "zh-MO",
                "zh-Hans", "zh-Hant", "zh-Hant-TW", "zh_CN", "ZH-hk"
        };
        for (String tag : zhTags) {
            Locale resolved = AppLocaleHelper.resolveTargetLocaleFromTag(tag);
            assertEquals("Expected zh-CN for " + tag, Locale.SIMPLIFIED_CHINESE, resolved);
        }
    }

    @Test
    public void primaryLocaleMapsEnglishAndOtherLanguagesToEnglish() {
        String[] nonZhTags = {"en", "en-US", "en-GB", "ja-JP", "ko-KR", "de-DE", "fr-FR", "", null};
        for (String tag : nonZhTags) {
            Locale resolved = AppLocaleHelper.resolveTargetLocaleFromTag(tag);
            assertEquals("Expected en for " + tag, Locale.ENGLISH, resolved);
        }
    }

    @Test
    public void floorMod12NeverReturnsNegative() {
        for (int v = -48; v <= 144; v++) {
            int m = MusicTheory.floorMod12(v);
            assertTrue("Expected 0..11 for " + v + ", got " + m, m >= 0 && m < 12);
        }
        assertEquals("M7", MusicTheory.intervalName(0, 1));
        assertEquals("P1", MusicTheory.intervalName(60, 0));
        assertEquals("Tri", MusicTheory.intervalName(66, 0));
    }

    @Test
    public void upstreamScalesPreserveExactTheoryAndFixes() {
        MusicTheory.ScaleDef harm = MusicTheory.getScale(3);
        assertTrue(harm.containsRelativeSemitone(2));
        assertTrue(harm.containsRelativeSemitone(11));
        assertFalse(harm.containsRelativeSemitone(10));

        MusicTheory.ScaleDef mel = MusicTheory.getScale(4);
        assertTrue(mel.containsRelativeSemitone(2));
        assertTrue(mel.containsRelativeSemitone(9));
        assertTrue(mel.containsRelativeSemitone(11));
    }

    @Test
    public void chordDetectionRecognizesTriadsSeventhsAndInversions() {
        MusicTheory.ChordMatch cMaj = MusicTheory.detectChord(new int[]{60, 64, 67});
        assertNotNull(cMaj);
        assertEquals("C", cMaj.formatSymbol(false));

        MusicTheory.ChordMatch aMin7 = MusicTheory.detectChord(new int[]{57, 60, 64, 67});
        assertNotNull(aMin7);
        assertEquals("Am7", aMin7.formatSymbol(false));

        MusicTheory.ChordMatch cMajFirstInv = MusicTheory.detectChord(new int[]{64, 67, 72});
        assertNotNull(cMajFirstInv);
        assertEquals("C/E", cMajFirstInv.formatSymbol(false));

        assertNull(MusicTheory.detectChord(new int[]{60}));
        assertNull(MusicTheory.detectChord(new int[]{60, 72}));
    }

    @Test
    public void diatonicChordsAndInversionsMatchTheory() {
        List<MusicTheory.DiatonicChord> cMajChords = MusicTheory.getDiatonicChords(1, 0);
        assertEquals(7, cMajChords.size());
        assertEquals("I", cMajChords.get(0).roman);
        assertEquals("C", cMajChords.get(0).symbol);
        assertEquals("ii", cMajChords.get(1).roman);
        assertEquals("Dm", cMajChords.get(1).symbol);
        assertEquals("vi", cMajChords.get(5).roman);
        assertEquals("Am", cMajChords.get(5).symbol);
        assertEquals("vii°", cMajChords.get(6).roman);
        assertEquals("Bdim", cMajChords.get(6).symbol);

        int[] rootPos = MusicTheory.buildChordMidis(0, 0, 0, 60);
        int[] firstInv = MusicTheory.buildChordMidis(0, 0, 1, 60);
        assertEquals(3, rootPos.length);
        assertEquals(0, MusicTheory.floorMod12(rootPos[0]));
        assertEquals(4, MusicTheory.floorMod12(firstInv[0]));
    }

    @Test
    public void solfegeSupportsMovableAndFixedDo() {
        // In G major (root=7), G4 (MIDI 67) is Do in movable-Do, Sol in fixed-Do
        assertEquals("Do", MusicTheory.solfegeName(67, 7, false, MusicTheory.SOLFEGE_MOVABLE_DO));
        assertEquals("Sol", MusicTheory.solfegeName(67, 7, false, MusicTheory.SOLFEGE_FIXED_DO));
    }

    @Test
    public void scalePreviewSequenceStaysWithinPlayableMidiRange() {
        for (int scale = 0; scale < MusicTheory.getScaleCount(); scale++) {
            for (int root = 0; root < 12; root++) {
                int[] seq = MusicTheory.buildScalePreviewMidis(scale, root, 48);
                assertTrue(seq.length >= 3);
                for (int midi : seq) {
                    assertTrue("Out of range midi=" + midi, midi >= 24 && midi <= 108);
                }
            }
        }
    }
}
