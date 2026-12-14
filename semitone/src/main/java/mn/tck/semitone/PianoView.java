/*
 * Semitone - tuner, metronome, and piano for Android
 * Copyright (C) 2019  Andy Tockman <andy@tck.mn>
 * Modified 2026 for Haoke Community Edition of Tonality:
 * Multi-touch crash fixes, ACTION_CANCEL safety, velocity-sensitive Y-axis touch,
 * zero-permission haptic feedback, external MIDI note hooks, note event listener,
 * and scale-lock touch filtering.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package mn.tck.semitone;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import java.util.HashMap;

public class PianoView extends View {

    public interface OnActiveNotesChangedListener {
        void onActiveNotesChanged(int[] activeMidis, int lastPlayedMidi);
    }

    public interface OnNoteEventListener {
        void onNotePlayed(int midi, float velocity);
        void onNoteReleased(int midi);
    }

    public int rows, keys, pitch;
    protected int whiteWidth, whiteHeight, blackWidth, blackHeight;
    protected Paint whitePaint, grey1Paint, grey3Paint, grey4Paint, blackPaint;

    protected final int OUTLINE = 2, YPAD = 20;
    final int SAMPLE_RATE = 44100;
    final int MAX_TRACKS = 10;

    protected int[][] pitches;
    protected boolean[] pressed;
    protected int[] activeCounts;
    protected HashMap<Integer, Integer> pointers;

    protected int concert_a;
    protected boolean sustain, labelnotes, labelc;
    protected boolean sustainPedal = true;
    protected int timbre = PianoEngine.TIMBRE_GRAND_PIANO;
    protected boolean velocitySensitive = true;
    protected boolean hapticFeedback = false;

    protected OnActiveNotesChangedListener activeNotesListener;
    protected OnNoteEventListener noteEventListener;
    protected int lastPlayedMidi = -1;

    public PianoView(Context context, AttributeSet attrs) {
        super(context, attrs);

        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        rows = Math.max(1, Math.min(5, sp.getInt("piano_rows", 2)));
        keys = Math.max(7, Math.min(21, sp.getInt("piano_keys", 7)));
        pitch = Math.max(14, Math.min(56, sp.getInt("piano_pitch", 28)));

        pressed = new boolean[300];
        activeCounts = new int[300];
        pointers = new HashMap<>();

        updateParams(false);

        whitePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        whitePaint.setColor(ContextCompat.getColor(getContext(), R.color.white));
        grey1Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        grey1Paint.setColor(ContextCompat.getColor(getContext(), R.color.grey1));
        grey3Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        grey3Paint.setColor(ContextCompat.getColor(getContext(), R.color.grey3));
        grey4Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        grey4Paint.setColor(ContextCompat.getColor(getContext(), R.color.grey4));
        blackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        blackPaint.setColor(ContextCompat.getColor(getContext(), R.color.black));
        blackPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setOnActiveNotesChangedListener(OnActiveNotesChangedListener listener) {
        this.activeNotesListener = listener;
    }

    public void setOnNoteEventListener(OnNoteEventListener listener) {
        this.noteEventListener = listener;
    }

    public void updateParams(boolean inval) {
        pitches = new int[rows][keys];

        int p = 0;
        for (int i = 0; i < pitch; ++i) p += hasBlackRight(p) ? 2 : 1;
        for (int row = 0; row < rows; ++row) {
            for (int key = 0; key < keys; ++key) {
                pitches[row][key] = p;
                p += hasBlackRight(p) ? 2 : 1;
            }
        }

        if (inval) {
            SharedPreferences.Editor editor =
                    PreferenceManager.getDefaultSharedPreferences(getContext()).edit();
            editor.putInt("piano_rows", rows);
            editor.putInt("piano_keys", keys);
            editor.putInt("piano_pitch", pitch);
            editor.apply();

            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth(), height = getHeight();
        if (width <= 0 || height <= 0 || keys <= 0 || rows <= 0 || pitches == null) {
            return;
        }

        whiteWidth = width / keys;
        whiteHeight = height / rows;
        blackWidth = whiteWidth * 2 / 3;
        blackHeight = whiteHeight / 2;
        blackPaint.setTextSize(Util.maxTextSize("G0", Math.max(12, whiteWidth * 2 / 3)));

        for (int row = 0; row < rows; ++row) {
            for (int key = 0; key < keys; ++key) {
                int x = whiteWidth * key, y = whiteHeight * row;
                int p = pitches[row][key];

                canvas.drawRect(x, y, x + whiteWidth, y + whiteHeight - YPAD, grey3Paint);
                canvas.drawRect(x + OUTLINE, y, x + whiteWidth - OUTLINE,
                        y + whiteHeight - OUTLINE * 2 - YPAD,
                        isPitchPressed(p) ? grey4Paint : whitePaint);

                if (labelnotes && (!labelc || p % 12 == 0)) canvas.drawText(
                        Util.notenames[(p + 3) % 12] + (p / 12 - 1),
                        x + whiteWidth / 2f, y + whiteHeight * 4f / 5f, blackPaint);

                if (hasBlackLeft(p)) canvas.drawRect(
                        x, y,
                        x + blackWidth / 2f, y + blackHeight,
                        isPitchPressed(p - 1) ? grey1Paint : blackPaint);
                if (hasBlackRight(p)) canvas.drawRect(
                        x + whiteWidth - blackWidth / 2f, y,
                        x + whiteWidth, y + blackHeight,
                        isPitchPressed(p + 1) ? grey1Paint : blackPaint);
            }
        }
    }

    protected boolean isPitchPressed(int p) {
        return p >= 0 && p < pressed.length && pressed[p];
    }

    protected boolean isKeyTouchAllowed(int midi) {
        return midi >= 0 && midi < pressed.length;
    }

    protected float computeTouchVelocity(MotionEvent ev, int pidx) {
        if (!velocitySensitive || rows <= 0 || getHeight() <= 0) {
            return 0.88f;
        }
        float rowHeight = getHeight() / (float) rows;
        int row = Math.max(0, Math.min((int) (ev.getY(pidx) / rowHeight), rows - 1));
        float normY = Math.max(0f, Math.min(1f, (ev.getY(pidx) - row * rowHeight) / Math.max(1f, rowHeight)));
        return 0.45f + 0.55f * normY;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        ViewParent parent = getParent();
        if (parent != null) {
            parent.requestDisallowInterceptTouchEvent(true);
        }

        if (getWidth() <= 0 || getHeight() <= 0 || pitches == null || rows <= 0 || keys <= 0) {
            return false;
        }

        int np = ev.getPointerCount();
        int pid, p;

        switch (ev.getActionMasked()) {

            case MotionEvent.ACTION_DOWN: {
                onUserTouchStarted();
                pid = ev.getPointerId(0);
                p = getPitch(ev, 0);
                if (p >= 0 && isKeyTouchAllowed(p)) {
                    pointers.put(pid, p);
                    play(p, computeTouchVelocity(ev, 0), true);
                    invalidate();
                }
                return true;
            }

            case MotionEvent.ACTION_POINTER_DOWN: {
                onUserTouchStarted();
                int actionIndex = ev.getActionIndex();
                pid = ev.getPointerId(actionIndex);
                p = getPitch(ev, actionIndex);
                if (p >= 0 && isKeyTouchAllowed(p)) {
                    pointers.put(pid, p);
                    play(p, computeTouchVelocity(ev, actionIndex), true);
                    invalidate();
                }
                return true;
            }

            case MotionEvent.ACTION_MOVE: {
                boolean anyChange = false;
                for (int i = 0; i < np; ++i) {
                    pid = ev.getPointerId(i);
                    p = getPitch(ev, i);
                    boolean allowed = (p >= 0 && isKeyTouchAllowed(p));
                    Integer prev = pointers.get(pid);
                    if (prev == null) {
                        if (allowed) {
                            pointers.put(pid, p);
                            play(p, computeTouchVelocity(ev, i), true);
                            anyChange = true;
                        }
                    } else if (prev != p) {
                        if (allowed) {
                            stop(prev);
                            pointers.put(pid, p);
                            play(p, computeTouchVelocity(ev, i), true);
                            anyChange = true;
                        } else if (p < 0) {
                            stop(prev);
                            pointers.remove(pid);
                            anyChange = true;
                        }
                    }
                }
                if (anyChange) invalidate();
                return true;
            }

            case MotionEvent.ACTION_UP: {
                int actionIndex = ev.getActionIndex();
                Integer removed = pointers.remove(ev.getPointerId(actionIndex));
                if (removed != null) {
                    stop(removed);
                }
                if (!pointers.isEmpty()) {
                    releaseAllKeys();
                } else {
                    invalidate();
                }
                return true;
            }

            case MotionEvent.ACTION_POINTER_UP: {
                int actionIndex = ev.getActionIndex();
                Integer removed = pointers.remove(ev.getPointerId(actionIndex));
                if (removed != null) {
                    stop(removed);
                    invalidate();
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL: {
                releaseAllKeys();
                return true;
            }
        }

        return false;
    }

    public void onExternalMidiNoteOn(int midi, float velocity) {
        if (midi < 0 || midi >= pressed.length) return;
        onUserTouchStarted();
        play(midi, velocity, false);
        invalidate();
    }

    public void onExternalMidiNoteOff(int midi) {
        if (midi < 0 || midi >= pressed.length) return;
        stop(midi);
        invalidate();
    }

    protected void onUserTouchStarted() {
        // Subclasses may cancel preview playback on user touch
    }

    public void releaseAllKeys() {
        boolean hadPressed = !pointers.isEmpty();
        pointers.clear();
        for (int i = 0; i < activeCounts.length; i++) {
            if (activeCounts[i] > 0 || pressed[i]) {
                hadPressed = true;
                activeCounts[i] = 0;
                pressed[i] = false;
                PianoEngine.stopNote(i, !sustainPedal || sustain);
                if (noteEventListener != null) {
                    noteEventListener.onNoteReleased(i);
                }
            }
        }
        if (hadPressed) {
            notifyActiveNotesChanged();
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        releaseAllKeys();
        super.onDetachedFromWindow();
    }

    protected int getPitch(MotionEvent ev, int pidx) {
        if (whiteWidth <= 0 || whiteHeight <= 0 || pitches == null) {
            return -1;
        }
        int row = Math.max(0, Math.min((int) (ev.getY(pidx) / whiteHeight), rows - 1));
        int key = Math.max(0, Math.min((int) (ev.getX(pidx) / whiteWidth), keys - 1));
        int p = pitches[row][key];

        if (ev.getY(pidx) - row * whiteHeight < blackHeight) {
            int x = (int) (ev.getX(pidx) - key * whiteWidth);
            if (x < blackWidth / 2 && hasBlackLeft(p)) {
                --p;
            } else if (x > whiteWidth - blackWidth / 2 && hasBlackRight(p)) {
                ++p;
            }
        }

        if (p < 0 || p >= pressed.length) {
            return -1;
        }
        return p;
    }

    protected void play(int midi) {
        play(midi, 0.88f, false);
    }

    protected void play(int midi, float velocity, boolean triggerHaptic) {
        if (midi < 0 || midi >= pressed.length) return;
        activeCounts[midi]++;
        pressed[midi] = true;
        if (triggerHaptic && hapticFeedback) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        if (PianoEngine.isPlayableMidi(midi, timbre, sustain)) {
            lastPlayedMidi = midi;
            PianoEngine.playNote(midi, concert_a, sustainPedal, sustain, timbre, velocity);
        }
        if (noteEventListener != null) {
            noteEventListener.onNotePlayed(midi, velocity);
        }
        notifyActiveNotesChanged();
    }

    protected void stop(int midi) {
        if (midi < 0 || midi >= pressed.length) return;
        if (activeCounts[midi] > 0) {
            activeCounts[midi]--;
        }
        if (activeCounts[midi] == 0) {
            pressed[midi] = false;
            PianoEngine.stopNote(midi, !sustainPedal || sustain);
            if (noteEventListener != null) {
                noteEventListener.onNoteReleased(midi);
            }
        }
        notifyActiveNotesChanged();
    }

    protected void notifyActiveNotesChanged() {
        OnActiveNotesChangedListener listener = this.activeNotesListener;
        if (listener == null) return;
        int count = 0;
        for (int i = 0; i < pressed.length; i++) {
            if (pressed[i] && i <= 127) count++;
        }
        int[] active = new int[count];
        int idx = 0;
        for (int i = 0; i < pressed.length; i++) {
            if (pressed[i] && i <= 127) {
                active[idx++] = i;
            }
        }
        listener.onActiveNotesChanged(active, lastPlayedMidi);
    }

    protected boolean hasBlackLeft(int p) {
        int m = ((p % 12) + 12) % 12;
        return m != 5 && m != 0;
    }

    protected boolean hasBlackRight(int p) {
        int m = ((p % 12) + 12) % 12;
        return m != 4 && m != 11;
    }
}
