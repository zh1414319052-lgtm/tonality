package net.currit.tonality;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Pure local MIDI-event melody & chord draft recorder (zero microphone/storage permissions).
 * Records pressed/released MIDI events and supports 0.5x / 0.75x / 1.0x follow-along playback
 * with synchronized keyboard lighting and loop support.
 */
public final class MelodyRecorder {

    private static final String PREF_SAVED_TAKES = "tonality_melody_takes_v1";
    private static final int MAX_EVENTS_PER_TAKE = 1500;
    private static final int MAX_SAVED_TAKES = 12;

    public interface PlaybackCallback {
        void onPlaybackNoteOn(int midi, float velocity);
        void onPlaybackNoteOff(int midi);
        void onPlaybackStateChanged(boolean playing);
        void onRecordingStateChanged(boolean recording, int noteCount);
    }

    public static final class NoteEvent {
        public final long timeMs;
        public final int midi;
        public final boolean noteOn;
        public final float velocity;

        public NoteEvent(long timeMs, int midi, boolean noteOn, float velocity) {
            this.timeMs = timeMs;
            this.midi = midi;
            this.noteOn = noteOn;
            this.velocity = velocity;
        }
    }

    public static final class SavedTake {
        public final String id;
        public final String title;
        public final long createdAt;
        public final long durationMs;
        public final List<NoteEvent> events;

        public SavedTake(String id, String title, long createdAt, long durationMs, List<NoteEvent> events) {
            this.id = id;
            this.title = title;
            this.createdAt = createdAt;
            this.durationMs = durationMs;
            this.events = events;
        }

        public int countNoteOns() {
            int c = 0;
            for (NoteEvent e : events) {
                if (e.noteOn) c++;
            }
            return c;
        }
    }

    private final Context appContext;
    private final PlaybackCallback callback;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean recording = false;
    private long recordStartRealtimeMs = -1L;
    private final List<NoteEvent> draftEvents = new ArrayList<>();
    private int draftNoteOnCount = 0;

    private boolean playing = false;
    private float playbackSpeed = 1.0f;
    private boolean loopEnabled = false;
    private SavedTake playingTake;
    private final List<Runnable> scheduledRunnables = new ArrayList<>();
    private final Set<Integer> playbackActiveMidis = new HashSet<>();

    public MelodyRecorder(@NonNull Context context, @NonNull PlaybackCallback callback) {
        this.appContext = context.getApplicationContext();
        this.callback = callback;
    }

    public boolean isRecording() {
        return recording;
    }

    public boolean isPlaying() {
        return playing;
    }

    public int getRecordedNoteCount() {
        return draftNoteOnCount;
    }

    public float getPlaybackSpeed() {
        return playbackSpeed;
    }

    public void setPlaybackSpeed(float speed) {
        if (speed == 0.5f || speed == 0.75f || speed == 1.0f) {
            this.playbackSpeed = speed;
        }
    }

    public boolean isLoopEnabled() {
        return loopEnabled;
    }

    public void setLoopEnabled(boolean loopEnabled) {
        this.loopEnabled = loopEnabled;
    }

    public void startRecording() {
        stopPlayback();
        draftEvents.clear();
        draftNoteOnCount = 0;
        recordStartRealtimeMs = -1L;
        recording = true;
        callback.onRecordingStateChanged(true, 0);
    }

    public void recordNoteOn(int midi, float velocity) {
        if (!recording || draftEvents.size() >= MAX_EVENTS_PER_TAKE) return;
        long now = SystemClock.elapsedRealtime();
        if (recordStartRealtimeMs < 0L) {
            recordStartRealtimeMs = now;
        }
        long elapsed = now - recordStartRealtimeMs;
        draftEvents.add(new NoteEvent(elapsed, midi, true, velocity));
        draftNoteOnCount++;
        callback.onRecordingStateChanged(true, draftNoteOnCount);
    }

    public void recordNoteOff(int midi) {
        if (!recording || recordStartRealtimeMs < 0L || draftEvents.size() >= MAX_EVENTS_PER_TAKE) return;
        long elapsed = SystemClock.elapsedRealtime() - recordStartRealtimeMs;
        draftEvents.add(new NoteEvent(elapsed, midi, false, 0f));
    }

    @Nullable
    public SavedTake stopRecordingAndSave(@NonNull String titlePrefix) {
        if (!recording) return null;
        recording = false;
        callback.onRecordingStateChanged(false, draftNoteOnCount);
        if (draftNoteOnCount == 0 || draftEvents.isEmpty()) {
            draftEvents.clear();
            return null;
        }
        long duration = draftEvents.get(draftEvents.size() - 1).timeMs + 350L;
        long nowWall = System.currentTimeMillis();
        String timeTag = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(nowWall));
        SavedTake take = new SavedTake(
                UUID.randomUUID().toString(),
                titlePrefix + " " + timeTag,
                nowWall,
                duration,
                new ArrayList<>(draftEvents)
        );
        draftEvents.clear();
        draftNoteOnCount = 0;

        List<SavedTake> all = loadSavedTakes();
        all.add(0, take);
        while (all.size() > MAX_SAVED_TAKES) {
            all.remove(all.size() - 1);
        }
        persistTakes(all);
        return take;
    }

    public void cancelRecording() {
        if (!recording) return;
        recording = false;
        draftEvents.clear();
        draftNoteOnCount = 0;
        callback.onRecordingStateChanged(false, 0);
    }

    public void startPlayback(@NonNull SavedTake take) {
        if (recording) {
            cancelRecording();
        }
        stopPlayback();
        if (take.events.isEmpty()) return;

        playing = true;
        playingTake = take;
        callback.onPlaybackStateChanged(true);
        scheduleTakeEvents(take);
    }

    private void scheduleTakeEvents(@NonNull SavedTake take) {
        clearScheduledCallbacks();
        float speed = Math.max(0.25f, playbackSpeed);
        long maxScheduledMs = 0L;

        for (NoteEvent ev : take.events) {
            long delay = Math.round(ev.timeMs / speed);
            if (delay > maxScheduledMs) maxScheduledMs = delay;
            Runnable r = () -> {
                if (!playing) return;
                if (ev.noteOn) {
                    playbackActiveMidis.add(ev.midi);
                    callback.onPlaybackNoteOn(ev.midi, ev.velocity);
                } else {
                    playbackActiveMidis.remove(ev.midi);
                    callback.onPlaybackNoteOff(ev.midi);
                }
            };
            scheduledRunnables.add(r);
            handler.postDelayed(r, delay);
        }

        long endDelay = maxScheduledMs + Math.round(450f / speed);
        Runnable finishRunnable = () -> {
            if (!playing) return;
            releaseAllPlaybackNotes();
            if (loopEnabled && playingTake != null) {
                scheduleTakeEvents(playingTake);
            } else {
                playing = false;
                playingTake = null;
                callback.onPlaybackStateChanged(false);
            }
        };
        scheduledRunnables.add(finishRunnable);
        handler.postDelayed(finishRunnable, endDelay);
    }

    public void stopPlayback() {
        boolean wasPlaying = playing;
        playing = false;
        playingTake = null;
        clearScheduledCallbacks();
        releaseAllPlaybackNotes();
        if (wasPlaying) {
            callback.onPlaybackStateChanged(false);
        }
    }

    private void clearScheduledCallbacks() {
        for (Runnable r : scheduledRunnables) {
            handler.removeCallbacks(r);
        }
        scheduledRunnables.clear();
    }

    private void releaseAllPlaybackNotes() {
        if (playbackActiveMidis.isEmpty()) return;
        for (int midi : new ArrayList<>(playbackActiveMidis)) {
            callback.onPlaybackNoteOff(midi);
        }
        playbackActiveMidis.clear();
    }

    @NonNull
    public List<SavedTake> loadSavedTakes() {
        List<SavedTake> list = new ArrayList<>();
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(appContext);
        String raw = sp.getString(PREF_SAVED_TAKES, null);
        if (raw == null || raw.isEmpty()) return list;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                JSONArray evArr = o.getJSONArray("events");
                List<NoteEvent> events = new ArrayList<>(evArr.length());
                for (int j = 0; j < evArr.length(); j++) {
                    JSONArray item = evArr.getJSONArray(j);
                    events.add(new NoteEvent(
                            item.getLong(0),
                            item.getInt(1),
                            item.getInt(2) == 1,
                            (float) item.optDouble(3, 0.85)
                    ));
                }
                list.add(new SavedTake(
                        o.getString("id"),
                        o.getString("title"),
                        o.optLong("createdAt", 0L),
                        o.optLong("durationMs", 0L),
                        events
                ));
            }
        } catch (JSONException ignored) {
        }
        return list;
    }

    public void deleteTake(@NonNull String takeId) {
        if (playingTake != null && takeId.equals(playingTake.id)) {
            stopPlayback();
        }
        List<SavedTake> all = loadSavedTakes();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (takeId.equals(all.get(i).id)) {
                all.remove(i);
            }
        }
        persistTakes(all);
    }

    private void persistTakes(@NonNull List<SavedTake> takes) {
        JSONArray arr = new JSONArray();
        try {
            for (SavedTake take : takes) {
                JSONObject o = new JSONObject();
                o.put("id", take.id);
                o.put("title", take.title);
                o.put("createdAt", take.createdAt);
                o.put("durationMs", take.durationMs);
                JSONArray evArr = new JSONArray();
                for (NoteEvent ev : take.events) {
                    JSONArray item = new JSONArray();
                    item.put(ev.timeMs);
                    item.put(ev.midi);
                    item.put(ev.noteOn ? 1 : 0);
                    item.put(Math.round(ev.velocity * 100.0) / 100.0);
                    evArr.put(item);
                }
                o.put("events", evArr);
                arr.put(o);
            }
        } catch (JSONException ignored) {
        }
        PreferenceManager.getDefaultSharedPreferences(appContext)
                .edit()
                .putString(PREF_SAVED_TAKES, arr.toString())
                .apply();
    }
}
