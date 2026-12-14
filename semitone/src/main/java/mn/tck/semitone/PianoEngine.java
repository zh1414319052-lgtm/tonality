/*
 * Semitone - tuner, metronome, and piano for Android
 * Copyright (C) 2019  Andy Tockman <andy@tck.mn>
 * Modified 2026 for Haoke Community Edition of Tonality:
 * Pure-Android AudioTrack + MediaCodec low-latency cached PCM mixer with
 * multi-timbre synthesis (Grand Piano, Electric Piano, Warm Organ, Pluck),
 * touch/MIDI velocity dynamics, and sample-accurate built-in metronome.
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
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaDataSource;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PianoEngine {

    public interface OnMetronomeBeatListener {
        void onMetronomeBeat(int beatIndex, int beatsPerBar);
    }

    private static final String TAG = "TonalityAudio";

    public static final int MIN_SAMPLE_MIDI = 24; // C1
    public static final int MAX_SAMPLE_MIDI = 108; // C8

    public static final int TIMBRE_GRAND_PIANO = 0;
    public static final int TIMBRE_ELECTRIC_PIANO = 1;
    public static final int TIMBRE_WARM_ORGAN = 2;
    public static final int TIMBRE_PLUCK = 3;

    private static final int MAX_VOICES = 24;
    private static final int MIX_CHUNK_FRAMES = 256;
    private static final int IDLE_SILENCE_CHUNKS = 280; // ~1.5s at 48kHz

    private static final Object LIFECYCLE_LOCK = new Object();
    private static final Object VOICES_LOCK = new Object();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static AssetManager appAssets;
    private static int outputSampleRate = 44100;
    private static int refCount = 0;
    private static int resumedCount = 0;
    private static volatile boolean running = false;
    private static volatile boolean paused = true;

    private static Thread mixerThread;
    private static ExecutorService decodeExecutor;

    private static final ConcurrentHashMap<Integer, DecodedSample> SAMPLE_CACHE = new ConcurrentHashMap<>();
    private static final Set<Integer> DECODING_IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final Voice[] VOICES = new Voice[MAX_VOICES];
    private static long voiceSequence = 0L;

    // Sample-accurate built-in metronome state (accessed under VOICES_LOCK)
    private static volatile boolean metronomeRunning = false;
    private static volatile int metronomeBpm = 100;
    private static volatile int metronomeBeatsPerBar = 4;
    private static int metronomeBeatIndex = 0;
    private static long metronomeFramesUntilNext = 0;
    private static int clickFramesRemaining = 0;
    private static double clickPhase = 0.0;
    private static double clickPhaseInc = 0.0;
    private static float clickAmp = 0.0f;
    private static float clickDecay = 0.996f;
    private static volatile OnMetronomeBeatListener metronomeBeatListener;

    private static final class DecodedSample {
        final short[] pcm;
        final int sampleRate;

        DecodedSample(short[] pcm, int sampleRate) {
            this.pcm = pcm;
            this.sampleRate = sampleRate;
        }
    }

    private static final class Voice {
        final long id;
        final int midi;
        final short[] pcm; // null => pure algorithm timbre synth
        final int timbre;
        final double step;
        final boolean continuousTone;
        double pos;
        double phase;
        double phaseInc;
        double envTime;
        float gain;
        volatile boolean releasing;
        float releaseGain;
        float releaseStep;

        Voice(long id, int midi, short[] pcm, double step, float gain) {
            this.id = id;
            this.midi = midi;
            this.pcm = pcm;
            this.timbre = TIMBRE_GRAND_PIANO;
            this.step = step;
            this.continuousTone = false;
            this.pos = 0.0;
            this.gain = gain;
            this.releasing = false;
            this.releaseGain = 1.0f;
            this.releaseStep = 1.0f / (outputSampleRate * 0.16f);
        }

        Voice(long id, int midi, int concertA, int sampleRate, int timbre, boolean continuousTone, float gain) {
            this.id = id;
            this.midi = midi;
            this.pcm = null;
            this.timbre = timbre;
            this.step = 0.0;
            this.continuousTone = continuousTone || timbre == TIMBRE_WARM_ORGAN;
            double freq = concertA * Math.pow(2.0, (midi - 69) / 12.0);
            this.phase = 0.0;
            this.phaseInc = 2.0 * Math.PI * freq / sampleRate;
            this.envTime = 0.0;
            this.gain = gain;
            this.releasing = false;
            this.releaseGain = 1.0f;
            float releaseSec = this.continuousTone ? 0.10f : (timbre == TIMBRE_ELECTRIC_PIANO ? 0.22f : 0.16f);
            this.releaseStep = 1.0f / Math.max(1.0f, sampleRate * releaseSec);
        }
    }

    public static boolean isPlayableSample(int midi) {
        return midi >= MIN_SAMPLE_MIDI && midi <= MAX_SAMPLE_MIDI;
    }

    public static boolean isPlayableMidi(int midi, int timbre, boolean continuousTone) {
        if (midi < 0 || midi > 127) return false;
        if (continuousTone || timbre != TIMBRE_GRAND_PIANO) {
            return midi >= 12 && midi <= 120;
        }
        return isPlayableSample(midi);
    }

    public static boolean create(Context context) {
        return acquire(context);
    }

    public static boolean acquire(Context context) {
        synchronized (LIFECYCLE_LOCK) {
            boolean alreadyRunning = running;
            refCount++;
            if (!running) {
                Context appCtx = context.getApplicationContext();
                appAssets = appCtx.getAssets();
                outputSampleRate = detectOutputSampleRate(appCtx);
                running = true;
                paused = false;

                decodeExecutor = Executors.newFixedThreadPool(2, r -> {
                    Thread t = new Thread(r, "Tonality-SampleDecoder");
                    t.setDaemon(true);
                    t.setPriority(Thread.NORM_PRIORITY - 1);
                    return t;
                });

                mixerThread = new Thread(PianoEngine::runMixerLoop, "Tonality-AudioMixer");
                mixerThread.setDaemon(true);
                mixerThread.start();
            }
            return alreadyRunning;
        }
    }

    public static void destroy() {
        release();
    }

    public static void release() {
        Thread threadToJoin = null;
        ExecutorService execToShutdown = null;
        synchronized (LIFECYCLE_LOCK) {
            if (refCount > 0) {
                refCount--;
            }
            if (refCount > 0 || !running) {
                return;
            }
            running = false;
            paused = true;
            metronomeRunning = false;
            threadToJoin = mixerThread;
            mixerThread = null;
            execToShutdown = decodeExecutor;
            decodeExecutor = null;
        }

        clearAllVoices();
        synchronized (VOICES_LOCK) {
            VOICES_LOCK.notifyAll();
        }
        if (execToShutdown != null) {
            execToShutdown.shutdownNow();
        }
        if (threadToJoin != null) {
            try {
                threadToJoin.join(400);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public static void onActivityResume() {
        synchronized (LIFECYCLE_LOCK) {
            resumedCount++;
            if (running && paused) {
                paused = false;
                synchronized (VOICES_LOCK) {
                    VOICES_LOCK.notifyAll();
                }
            }
        }
    }

    public static void onActivityPause() {
        synchronized (LIFECYCLE_LOCK) {
            if (resumedCount > 0) {
                resumedCount--;
            }
            if (resumedCount == 0) {
                paused = true;
                metronomeRunning = false;
                clearAllVoices();
                synchronized (VOICES_LOCK) {
                    clickFramesRemaining = 0;
                    VOICES_LOCK.notifyAll();
                }
            }
        }
    }

    public static boolean isPaused() {
        return paused;
    }

    public static void pause() {
        onActivityPause();
    }

    public static void resume() {
        onActivityResume();
    }

    // --- Metronome API ---

    public static void setOnMetronomeBeatListener(OnMetronomeBeatListener listener) {
        metronomeBeatListener = listener;
    }

    public static void setMetronomeConfig(int bpm, int beatsPerBar) {
        int safeBpm = Math.max(40, Math.min(220, bpm));
        int safeBeats = (beatsPerBar == 2 || beatsPerBar == 3 || beatsPerBar == 4 || beatsPerBar == 6)
                ? beatsPerBar : 4;
        synchronized (VOICES_LOCK) {
            metronomeBpm = safeBpm;
            metronomeBeatsPerBar = safeBeats;
            if (metronomeBeatIndex >= safeBeats) {
                metronomeBeatIndex = 0;
            }
        }
    }

    public static int getMetronomeBpm() {
        return metronomeBpm;
    }

    public static int getMetronomeBeatsPerBar() {
        return metronomeBeatsPerBar;
    }

    public static boolean isMetronomeRunning() {
        return metronomeRunning;
    }

    public static void startMetronome() {
        if (!running || paused) return;
        synchronized (VOICES_LOCK) {
            metronomeBeatIndex = 0;
            metronomeFramesUntilNext = 0;
            metronomeRunning = true;
            VOICES_LOCK.notifyAll();
        }
    }

    public static void stopMetronome() {
        synchronized (VOICES_LOCK) {
            metronomeRunning = false;
            clickFramesRemaining = 0;
            VOICES_LOCK.notifyAll();
        }
    }

    public static void prewarmRange(int startMidi, int endMidi) {
        int lo = Math.max(MIN_SAMPLE_MIDI, Math.min(startMidi, endMidi));
        int hi = Math.min(MAX_SAMPLE_MIDI, Math.max(startMidi, endMidi));
        for (int m = lo; m <= hi; m++) {
            scheduleDecode(m);
        }
    }

    public static void playNote(int midi, int concertA, boolean sustainPedal, boolean continuousTone) {
        playNote(midi, concertA, sustainPedal, continuousTone, TIMBRE_GRAND_PIANO, 0.88f);
    }

    public static void playNote(
            int midi,
            int concertA,
            boolean sustainPedal,
            boolean continuousTone,
            int timbre,
            float velocity
    ) {
        if (!running || paused) {
            return;
        }
        if (midi < 0 || midi > 127) {
            return;
        }
        int safeConcertA = (concertA >= 380 && concertA <= 500) ? concertA : 440;
        float safeVel = Math.max(0.25f, Math.min(1.0f, velocity));

        Voice newVoice;
        if (continuousTone) {
            newVoice = new Voice(++voiceSequence, midi, safeConcertA, outputSampleRate,
                    TIMBRE_WARM_ORGAN, true, 0.56f * safeVel);
        } else if (timbre == TIMBRE_ELECTRIC_PIANO) {
            newVoice = new Voice(++voiceSequence, midi, safeConcertA, outputSampleRate,
                    TIMBRE_ELECTRIC_PIANO, false, 0.72f * safeVel);
        } else if (timbre == TIMBRE_WARM_ORGAN) {
            newVoice = new Voice(++voiceSequence, midi, safeConcertA, outputSampleRate,
                    TIMBRE_WARM_ORGAN, true, 0.58f * safeVel);
        } else if (timbre == TIMBRE_PLUCK) {
            newVoice = new Voice(++voiceSequence, midi, safeConcertA, outputSampleRate,
                    TIMBRE_PLUCK, false, 0.74f * safeVel);
        } else if (isPlayableSample(midi)) {
            DecodedSample sample = SAMPLE_CACHE.get(midi);
            if (sample != null && sample.pcm.length > 0) {
                double step = ((double) sample.sampleRate / (double) outputSampleRate)
                        * (safeConcertA / 440.0);
                newVoice = new Voice(++voiceSequence, midi, sample.pcm, step, 0.96f * safeVel);
            } else {
                scheduleDecode(midi);
                newVoice = new Voice(++voiceSequence, midi, safeConcertA, outputSampleRate,
                        TIMBRE_GRAND_PIANO, false, 0.66f * safeVel);
            }
        } else {
            return;
        }

        synchronized (VOICES_LOCK) {
            int slot = -1;
            int oldestReleasingSlot = -1;
            long oldestReleasingId = Long.MAX_VALUE;
            int oldestSlot = 0;
            long oldestId = Long.MAX_VALUE;

            for (int i = 0; i < MAX_VOICES; i++) {
                Voice v = VOICES[i];
                if (v == null) {
                    if (slot < 0) slot = i;
                } else {
                    if (v.midi == midi) {
                        v.releasing = true;
                        v.releaseStep = 1.0f / Math.max(1.0f, outputSampleRate * 0.045f);
                    }
                    if (v.releasing && v.id < oldestReleasingId) {
                        oldestReleasingId = v.id;
                        oldestReleasingSlot = i;
                    }
                    if (v.id < oldestId) {
                        oldestId = v.id;
                        oldestSlot = i;
                    }
                }
            }

            if (slot < 0) {
                slot = (oldestReleasingSlot >= 0) ? oldestReleasingSlot : oldestSlot;
            }
            VOICES[slot] = newVoice;
            VOICES_LOCK.notifyAll();
        }
    }

    public static void stopNote(int midi, boolean dampRelease) {
        synchronized (VOICES_LOCK) {
            for (int i = 0; i < MAX_VOICES; i++) {
                Voice v = VOICES[i];
                if (v != null && v.midi == midi) {
                    if (v.continuousTone || dampRelease) {
                        v.releasing = true;
                    }
                }
            }
        }
    }

    public static void stopAllNotes() {
        synchronized (VOICES_LOCK) {
            for (int i = 0; i < MAX_VOICES; i++) {
                Voice v = VOICES[i];
                if (v != null) {
                    v.releasing = true;
                    v.releaseStep = 1.0f / Math.max(1.0f, outputSampleRate * 0.06f);
                }
            }
        }
    }

    // Legacy Semitone API compatibility
    static void play(int pitch, int concertA) {
        playNote(pitch, concertA, false, true, TIMBRE_WARM_ORGAN, 0.85f);
    }

    static void stop(int pitch) {
        stopNote(pitch, true);
    }

    static void playFile(String path, int concertA) {
        int midi = parseMidiFromPath(path);
        if (midi >= 0) {
            playNote(midi, concertA, true, false, TIMBRE_GRAND_PIANO, 0.88f);
        }
    }

    private static int parseMidiFromPath(String path) {
        if (path == null) return -1;
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        String num = (dot > slash) ? path.substring(slash + 1, dot) : path.substring(slash + 1);
        try {
            return Integer.parseInt(num);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static void clearAllVoices() {
        synchronized (VOICES_LOCK) {
            Arrays.fill(VOICES, null);
        }
    }

    private static void scheduleDecode(int midi) {
        if (!isPlayableSample(midi) || SAMPLE_CACHE.containsKey(midi)) {
            return;
        }
        ExecutorService exec = decodeExecutor;
        AssetManager assets = appAssets;
        if (exec == null || exec.isShutdown() || assets == null) {
            return;
        }
        if (!DECODING_IN_FLIGHT.add(midi)) {
            return;
        }
        try {
            exec.execute(() -> {
                try {
                    DecodedSample decoded = decodePianoSample(assets, midi);
                    if (decoded != null) {
                        SAMPLE_CACHE.put(midi, decoded);
                    }
                } finally {
                    DECODING_IN_FLIGHT.remove(midi);
                }
            });
        } catch (RuntimeException ignored) {
            DECODING_IN_FLIGHT.remove(midi);
        }
    }

    private static int detectOutputSampleRate(Context context) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                String sr = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
                if (sr != null) {
                    int parsed = Integer.parseInt(sr);
                    if (parsed >= 22050 && parsed <= 96000) {
                        return parsed;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return 44100;
    }

    private static AudioTrack createAudioTrack(int sampleRate) {
        int minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
        );
        int chunkBytes = MIX_CHUNK_FRAMES * 2;
        int bufferBytes = Math.max(minBufBytes, chunkBytes * 2);

        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                AudioTrack track = new AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(bufferBytes)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                        .build();
                if (track.getState() == AudioTrack.STATE_INITIALIZED) {
                    return track;
                }
                track.release();
            } catch (Exception e) {
                Log.w(TAG, "Low-latency AudioTrack fallback", e);
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                AudioTrack track = new AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(bufferBytes)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                if (track.getState() == AudioTrack.STATE_INITIALIZED) {
                    return track;
                }
                track.release();
            } catch (Exception e) {
                Log.w(TAG, "Standard AudioTrack.Builder fallback", e);
            }
        }

        AudioTrack legacy = new AudioTrack(
                attrs,
                format,
                bufferBytes,
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE
        );
        if (legacy.getState() == AudioTrack.STATE_INITIALIZED) {
            return legacy;
        }
        legacy.release();
        return null;
    }

    private static void runMixerLoop() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        } catch (Throwable ignored) {
        }

        AudioTrack track = createAudioTrack(outputSampleRate);
        if (track == null) {
            Log.e(TAG, "Unable to initialize AudioTrack");
            return;
        }

        short[] outBuf = new short[MIX_CHUNK_FRAMES];
        float[] mixBuf = new float[MIX_CHUNK_FRAMES];
        boolean trackPlaying = false;
        int silentChunks = 0;

        try {
            while (running) {
                if (paused) {
                    if (trackPlaying) {
                        try {
                            track.pause();
                            track.flush();
                        } catch (IllegalStateException ignored) {
                        }
                        trackPlaying = false;
                    }
                    synchronized (VOICES_LOCK) {
                        while (running && paused) {
                            try {
                                VOICES_LOCK.wait(250);
                            } catch (InterruptedException e) {
                                break;
                            }
                        }
                    }
                    silentChunks = 0;
                    continue;
                }

                boolean hasActiveSound = mixChunk(mixBuf);
                if (!hasActiveSound) {
                    if (!trackPlaying) {
                        synchronized (VOICES_LOCK) {
                            while (running && !paused && !hasAnySoundActivityLocked()) {
                                try {
                                    VOICES_LOCK.wait(500);
                                } catch (InterruptedException e) {
                                    break;
                                }
                            }
                        }
                        silentChunks = 0;
                        continue;
                    }
                    silentChunks++;
                    if (silentChunks > IDLE_SILENCE_CHUNKS) {
                        try {
                            track.pause();
                            track.flush();
                        } catch (IllegalStateException ignored) {
                        }
                        trackPlaying = false;
                        silentChunks = 0;
                        continue;
                    }
                    Arrays.fill(outBuf, (short) 0);
                } else {
                    silentChunks = 0;
                    if (!trackPlaying) {
                        try {
                            track.play();
                            trackPlaying = true;
                        } catch (IllegalStateException e) {
                            Log.w(TAG, "AudioTrack.play failed", e);
                            continue;
                        }
                    }
                    for (int i = 0; i < MIX_CHUNK_FRAMES; i++) {
                        float x = mixBuf[i] * 0.72f;
                        float soft = x / (1.0f + Math.abs(x) * 0.35f);
                        if (soft > 1.0f) soft = 1.0f;
                        else if (soft < -1.0f) soft = -1.0f;
                        outBuf[i] = (short) (soft * 32767.0f);
                    }
                }

                int written = track.write(outBuf, 0, MIX_CHUNK_FRAMES);
                if (written < 0) {
                    try {
                        track.release();
                    } catch (Exception ignored) {
                    }
                    trackPlaying = false;
                    if (!running) break;
                    track = createAudioTrack(outputSampleRate);
                    if (track == null) break;
                }
            }
        } finally {
            try {
                if (track != null) {
                    if (trackPlaying) {
                        track.pause();
                        track.flush();
                    }
                    track.release();
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static boolean hasAnySoundActivityLocked() {
        if (metronomeRunning || clickFramesRemaining > 0) return true;
        for (int i = 0; i < MAX_VOICES; i++) {
            if (VOICES[i] != null) return true;
        }
        return false;
    }

    private static boolean mixChunk(float[] mixBuf) {
        Arrays.fill(mixBuf, 0.0f);
        boolean anyActive = false;
        double invSr = 1.0 / outputSampleRate;
        int firedBeat = -1;
        int firedBeatsPerBar = 4;

        synchronized (VOICES_LOCK) {
            // 1. Sample-accurate woodblock metronome
            if (metronomeRunning || clickFramesRemaining > 0) {
                anyActive = true;
                long framesPerBeat = Math.max(4000L, Math.round(outputSampleRate * 60.0 / Math.max(40, metronomeBpm)));
                for (int i = 0; i < MIX_CHUNK_FRAMES; i++) {
                    if (metronomeRunning) {
                        if (metronomeFramesUntilNext <= 0) {
                            int beat = metronomeBeatIndex;
                            int bpb = metronomeBeatsPerBar;
                            boolean accent = (beat == 0);
                            double clickFreq = accent ? 1680.0 : 1120.0;
                            clickPhase = 0.0;
                            clickPhaseInc = 2.0 * Math.PI * clickFreq / outputSampleRate;
                            clickAmp = accent ? 0.85f : 0.52f;
                            clickDecay = (float) Math.exp(-1.0 / (outputSampleRate * 0.011));
                            clickFramesRemaining = Math.max(128, (int) (outputSampleRate * 0.040));

                            firedBeat = beat;
                            firedBeatsPerBar = bpb;
                            metronomeBeatIndex = (beat + 1) % bpb;
                            metronomeFramesUntilNext = framesPerBeat;
                        }
                        metronomeFramesUntilNext--;
                    }

                    if (clickFramesRemaining > 0) {
                        float clickSample = (float) (Math.sin(clickPhase) + 0.35 * Math.sin(2.42 * clickPhase)) * clickAmp;
                        mixBuf[i] += clickSample;
                        clickPhase += clickPhaseInc;
                        clickAmp *= clickDecay;
                        clickFramesRemaining--;
                    }
                }
            }

            // 2. Polyphonic piano & multi-timbre synthesizer voices
            for (int vIdx = 0; vIdx < MAX_VOICES; vIdx++) {
                Voice v = VOICES[vIdx];
                if (v == null) continue;
                anyActive = true;

                if (v.pcm != null) {
                    short[] pcm = v.pcm;
                    int lastIndex = pcm.length - 1;
                    boolean finished = false;
                    for (int i = 0; i < MIX_CHUNK_FRAMES; i++) {
                        int idx = (int) v.pos;
                        if (idx >= lastIndex) {
                            finished = true;
                            break;
                        }
                        float frac = (float) (v.pos - idx);
                        float s0 = pcm[idx] * (1.0f / 32768.0f);
                        float s1 = pcm[idx + 1] * (1.0f / 32768.0f);
                        float sample = (s0 + (s1 - s0) * frac) * v.gain;

                        if (v.releasing) {
                            v.releaseGain -= v.releaseStep;
                            if (v.releaseGain <= 0.0f) {
                                finished = true;
                                break;
                            }
                            sample *= v.releaseGain;
                        }

                        mixBuf[i] += sample;
                        v.pos += v.step;
                    }
                    if (finished) {
                        VOICES[vIdx] = null;
                    }
                } else {
                    boolean finished = false;
                    for (int i = 0; i < MIX_CHUNK_FRAMES; i++) {
                        double t = v.envTime;
                        double ph = v.phase;
                        float wave;
                        float env;

                        if (v.timbre == TIMBRE_ELECTRIC_PIANO) {
                            // Rhodes-like bell tine + warm body + subtle tremolo
                            float attack = t < 0.004 ? (float) (t / 0.004) : 1.0f;
                            float body = (float) Math.exp(-t * 2.1);
                            float tine = (float) Math.exp(-t * 16.0);
                            float trem = 0.92f + 0.08f * (float) Math.sin(2.0 * Math.PI * 4.8 * t);
                            wave = (float) (
                                    0.72 * Math.sin(ph)
                                    + 0.22 * Math.sin(2.0 * ph) * Math.exp(-t * 3.2)
                                    + 0.26 * Math.sin(3.0 * ph) * tine
                                    + 0.12 * Math.sin(7.0 * ph) * tine
                            );
                            env = attack * body * trem;
                            if (!v.releasing && t > 1.9) {
                                finished = true;
                                break;
                            }
                        } else if (v.timbre == TIMBRE_WARM_ORGAN) {
                            // Classic drawbar organ (8' + 4' + 2 2/3' + 2')
                            float attack = t < 0.012 ? (float) (t / 0.012) : 1.0f;
                            wave = (float) (
                                    0.54 * Math.sin(ph)
                                    + 0.24 * Math.sin(2.0 * ph)
                                    + 0.13 * Math.sin(3.0 * ph)
                                    + 0.09 * Math.sin(4.0 * ph)
                            );
                            env = attack * 0.9f;
                        } else if (v.timbre == TIMBRE_PLUCK) {
                            // Bright harp / marimba pluck with rapid upper harmonic damping
                            float attack = t < 0.0025 ? (float) (t / 0.0025) : 1.0f;
                            float d1 = (float) Math.exp(-t * 4.2);
                            float d2 = (float) Math.exp(-t * 9.5);
                            float d3 = (float) Math.exp(-t * 17.0);
                            wave = (float) (
                                    0.64 * Math.sin(ph) * d1
                                    + 0.34 * Math.sin(2.0 * ph) * d2
                                    + 0.20 * Math.sin(3.0 * ph) * d3
                                    + 0.10 * Math.sin(4.0 * ph) * d3
                            );
                            env = attack;
                            if (!v.releasing && t > 0.95) {
                                finished = true;
                                break;
                            }
                        } else {
                            // Warm piano fallback while MP3 decodes
                            float attack = t < 0.006 ? (float) (t / 0.006) : 1.0f;
                            float decay = (float) Math.exp(-t * 3.4);
                            wave = (float) (
                                    0.62 * Math.sin(ph)
                                    + 0.24 * Math.sin(2.0 * ph)
                                    + 0.10 * Math.sin(3.0 * ph)
                                    + 0.04 * Math.sin(4.0 * ph)
                            );
                            env = attack * decay;
                            if (!v.releasing && t > 1.2) {
                                finished = true;
                                break;
                            }
                        }

                        float sample = wave * env * v.gain;
                        if (v.releasing) {
                            v.releaseGain -= v.releaseStep;
                            if (v.releaseGain <= 0.0f) {
                                finished = true;
                                break;
                            }
                            sample *= v.releaseGain;
                        }

                        mixBuf[i] += sample;
                        v.phase += v.phaseInc;
                        if (v.phase > 2.0 * Math.PI) {
                            v.phase -= 2.0 * Math.PI;
                        }
                        v.envTime += invSr;
                    }
                    if (finished) {
                        VOICES[vIdx] = null;
                    }
                }
            }
        }

        if (firedBeat >= 0) {
            final int b = firedBeat;
            final int bpb = firedBeatsPerBar;
            OnMetronomeBeatListener listener = metronomeBeatListener;
            if (listener != null) {
                MAIN_HANDLER.post(() -> listener.onMetronomeBeat(b, bpb));
            }
        }

        return anyActive;
    }

    private static DecodedSample decodePianoSample(AssetManager assets, int midi) {
        String assetPath = "piano/" + midi + ".mp3";
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        AssetFileDescriptor afd = null;
        try {
            try {
                afd = assets.openFd(assetPath);
                extractor.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            } catch (IOException fdErr) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    byte[] bytes = readAllAssetBytes(assets, assetPath);
                    extractor.setDataSource(new ByteArrayMediaDataSource(bytes));
                } else {
                    throw fdErr;
                }
            }

            int trackIndex = -1;
            MediaFormat inputFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i;
                    inputFormat = fmt;
                    break;
                }
            }
            if (trackIndex < 0 || inputFormat == null) {
                return null;
            }

            extractor.selectTrack(trackIndex);
            String mime = inputFormat.getString(MediaFormat.KEY_MIME);
            int sampleRate = inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                    ? inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int channels = inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(inputFormat, null, null, 0);
            codec.start();

            short[] out = new short[Math.max(48000, sampleRate)];
            int outLen = 0;

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            int safetyLoops = 0;

            while (!outputDone && safetyLoops++ < 4000) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(10000);
                    if (inIndex >= 0) {
                        ByteBuffer inBuf = codec.getInputBuffer(inIndex);
                        if (inBuf != null) {
                            inBuf.clear();
                            int read = extractor.readSampleData(inBuf, 0);
                            if (read < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone = true;
                            } else {
                                long pts = extractor.getSampleTime();
                                codec.queueInputBuffer(inIndex, 0, read, Math.max(0L, pts), 0);
                                extractor.advance();
                            }
                        }
                    }
                }

                int outIndex = codec.dequeueOutputBuffer(info, 10000);
                if (outIndex >= 0) {
                    ByteBuffer outBuf = codec.getOutputBuffer(outIndex);
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset);
                        outBuf.limit(info.offset + info.size);
                        ByteBuffer slice = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN);
                        int totalShorts = info.size / 2;
                        int frames = channels > 1 ? totalShorts / channels : totalShorts;
                        if (outLen + frames > out.length) {
                            out = Arrays.copyOf(out, Math.max(out.length * 2, outLen + frames));
                        }
                        if (channels == 2) {
                            for (int f = 0; f < frames; f++) {
                                int left = slice.getShort();
                                int right = slice.getShort();
                                out[outLen++] = (short) ((left + right) >> 1);
                            }
                        } else if (channels > 2) {
                            for (int f = 0; f < frames; f++) {
                                int acc = 0;
                                for (int c = 0; c < channels; c++) {
                                    acc += slice.getShort();
                                }
                                out[outLen++] = (short) (acc / channels);
                            }
                        } else {
                            for (int f = 0; f < frames; f++) {
                                out[outLen++] = slice.getShort();
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFmt = codec.getOutputFormat();
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }
                }
            }

            if (outLen <= 0) {
                return null;
            }

            int trimStart = 0;
            int maxTrim = Math.min(1400, outLen / 4);
            while (trimStart < maxTrim && Math.abs(out[trimStart]) < 110) {
                trimStart++;
            }
            int finalLen = outLen - trimStart;
            short[] trimmed = Arrays.copyOfRange(out, trimStart, outLen);

            int fadeIn = Math.min(88, finalLen / 4);
            for (int i = 0; i < fadeIn; i++) {
                trimmed[i] = (short) (trimmed[i] * ((float) i / fadeIn));
            }
            int fadeOut = Math.min(1100, finalLen / 4);
            for (int i = 0; i < fadeOut; i++) {
                int idx = finalLen - 1 - i;
                trimmed[idx] = (short) (trimmed[idx] * ((float) i / fadeOut));
            }

            return new DecodedSample(trimmed, sampleRate);
        } catch (Exception e) {
            Log.w(TAG, "Failed to decode " + assetPath, e);
            return null;
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Exception ignored) {
                }
                try {
                    codec.release();
                } catch (Exception ignored) {
                }
            }
            try {
                extractor.release();
            } catch (Exception ignored) {
            }
            if (afd != null) {
                try {
                    afd.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static byte[] readAllAssetBytes(AssetManager assets, String path) throws IOException {
        try (InputStream in = assets.open(path);
             ByteArrayOutputStream out = new ByteArrayOutputStream(20480)) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.M)
    private static final class ByteArrayMediaDataSource extends MediaDataSource {
        private final byte[] data;

        ByteArrayMediaDataSource(byte[] data) {
            this.data = data;
        }

        @Override
        public int readAt(long position, byte[] buffer, int offset, int size) {
            if (position < 0 || position >= data.length) {
                return -1;
            }
            int available = (int) Math.min(size, data.length - position);
            System.arraycopy(data, (int) position, buffer, offset, available);
            return available;
        }

        @Override
        public long getSize() {
            return data.length;
        }

        @Override
        public void close() {
        }
    }
}
