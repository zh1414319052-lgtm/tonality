package net.currit.tonality;

import org.junit.Test;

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
        // Harmonic minor (index 3): 1, 2, b3, 4, 5, b6, 7 -> [0, 2, 3, 5, 7, 8, 11]
        MusicTheory.ScaleDef harm = MusicTheory.getScale(3);
        assertTrue(harm.containsRelativeSemitone(2));  // Major 2nd (PR #11 fix)
        assertTrue(harm.containsRelativeSemitone(11)); // Raised 7th
        assertFalse(harm.containsRelativeSemitone(10));

        // Melodic minor (index 4): 1, 2, b3, 4, 5, 6, 7 -> [0, 2, 3, 5, 7, 9, 11]
        MusicTheory.ScaleDef mel = MusicTheory.getScale(4);
        assertTrue(mel.containsRelativeSemitone(2));   // Major 2nd (PR #10 fix)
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
