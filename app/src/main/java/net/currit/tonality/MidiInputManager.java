package net.currit.tonality;

import android.content.Context;
import android.content.pm.PackageManager;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Zero-permission Android USB OTG / Bluetooth MIDI keyboard receiver (API 23+).
 * Gracefully no-ops on devices without MIDI feature support.
 */
public final class MidiInputManager {

    private static final String TAG = "TonalityMidi";

    public interface Listener {
        void onMidiNoteOn(int midi, float velocity);
        void onMidiNoteOff(int midi);
        void onMidiSustainChanged(boolean sustainDown);
        void onMidiDevicesChanged(@NonNull List<String> connectedDeviceNames);
    }

    private final Context appContext;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean supported = false;
    private boolean started = false;

    private Object impl; // Api23Impl on API 23+

    public MidiInputManager(@NonNull Context context, @NonNull Listener listener) {
        this.appContext = context.getApplicationContext();
        this.listener = listener;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && appContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_MIDI)) {
            supported = true;
            impl = new Api23Impl(appContext, listener, mainHandler);
        }
    }

    public boolean isSupported() {
        return supported;
    }

    public void start() {
        if (!supported || started) return;
        started = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && impl instanceof Api23Impl) {
            ((Api23Impl) impl).start();
        }
    }

    public void stop() {
        if (!started) return;
        started = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && impl instanceof Api23Impl) {
            ((Api23Impl) impl).stop();
        }
    }

    @NonNull
    public List<String> getConnectedDeviceNames() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && impl instanceof Api23Impl) {
            return ((Api23Impl) impl).getConnectedNames();
        }
        return new ArrayList<>();
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private static final class Api23Impl {
        private final MidiManager midiManager;
        private final Listener listener;
        private final Handler mainHandler;
        private final Map<Integer, OpenedDevice> openedDevices = new LinkedHashMap<>();
        private MidiManager.DeviceCallback callback;

        private static final class OpenedDevice {
            final String name;
            final MidiDevice device;
            final List<MidiOutputPort> ports = new ArrayList<>();

            OpenedDevice(String name, MidiDevice device) {
                this.name = name;
                this.device = device;
            }

            void close() {
                for (MidiOutputPort p : ports) {
                    try {
                        p.close();
                    } catch (IOException ignored) {
                    }
                }
                ports.clear();
                try {
                    device.close();
                } catch (IOException ignored) {
                }
            }
        }

        Api23Impl(Context ctx, Listener listener, Handler mainHandler) {
            this.midiManager = (MidiManager) ctx.getSystemService(Context.MIDI_SERVICE);
            this.listener = listener;
            this.mainHandler = mainHandler;
        }

        void start() {
            if (midiManager == null) return;
            callback = new MidiManager.DeviceCallback() {
                @Override
                public void onDeviceAdded(MidiDeviceInfo device) {
                    connectIfInputSource(device);
                }

                @Override
                public void onDeviceRemoved(MidiDeviceInfo device) {
                    disconnectDevice(device.getId());
                }
            };
            try {
                midiManager.registerDeviceCallback(callback, mainHandler);
                //noinspection deprecation
                MidiDeviceInfo[] infos = midiManager.getDevices();
                if (infos != null) {
                    for (MidiDeviceInfo info : infos) {
                        connectIfInputSource(info);
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "MIDI startup failed", e);
            }
        }

        void stop() {
            if (midiManager != null && callback != null) {
                try {
                    midiManager.unregisterDeviceCallback(callback);
                } catch (Exception ignored) {
                }
                callback = null;
            }
            for (OpenedDevice od : openedDevices.values()) {
                od.close();
            }
            openedDevices.clear();
        }

        List<String> getConnectedNames() {
            List<String> names = new ArrayList<>();
            for (OpenedDevice od : openedDevices.values()) {
                names.add(od.name);
            }
            return names;
        }

        private void connectIfInputSource(@Nullable MidiDeviceInfo info) {
            if (midiManager == null || info == null || info.getOutputPortCount() <= 0) return;
            int id = info.getId();
            if (openedDevices.containsKey(id)) return;

            String name = extractDeviceName(info);
            try {
                midiManager.openDevice(info, device -> {
                    if (device == null) return;
                    OpenedDevice opened = new OpenedDevice(name, device);
                    int portCount = info.getOutputPortCount();
                    for (int i = 0; i < portCount; i++) {
                        MidiOutputPort port = device.openOutputPort(i);
                        if (port != null) {
                            port.connect(new MidiMessageParser(listener, mainHandler));
                            opened.ports.add(port);
                        }
                    }
                    if (opened.ports.isEmpty()) {
                        opened.close();
                        return;
                    }
                    openedDevices.put(id, opened);
                    notifyDevicesChanged();
                }, mainHandler);
            } catch (Exception e) {
                Log.w(TAG, "Failed opening MIDI device " + name, e);
            }
        }

        private void disconnectDevice(int id) {
            OpenedDevice removed = openedDevices.remove(id);
            if (removed != null) {
                removed.close();
                notifyDevicesChanged();
            }
        }

        private void notifyDevicesChanged() {
            List<String> snapshot = getConnectedNames();
            mainHandler.post(() -> listener.onMidiDevicesChanged(snapshot));
        }

        private String extractDeviceName(MidiDeviceInfo info) {
            Bundle props = info.getProperties();
            if (props != null) {
                String name = props.getString(MidiDeviceInfo.PROPERTY_NAME);
                if (name != null && !name.trim().isEmpty()) return name.trim();
                String product = props.getString(MidiDeviceInfo.PROPERTY_PRODUCT);
                if (product != null && !product.trim().isEmpty()) return product.trim();
                String mfg = props.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER);
                if (mfg != null && !mfg.trim().isEmpty()) return mfg.trim();
            }
            return "MIDI Device #" + info.getId();
        }
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private static final class MidiMessageParser extends MidiReceiver {
        private final Listener listener;
        private final Handler mainHandler;
        private int runningStatus = 0;

        MidiMessageParser(Listener listener, Handler mainHandler) {
            this.listener = listener;
            this.mainHandler = mainHandler;
        }

        @Override
        public void onSend(byte[] msg, int offset, int count, long timestamp) {
            int i = offset;
            int end = offset + count;
            while (i < end) {
                int b = msg[i] & 0xFF;
                if (b >= 0xF8) {
                    // System real-time single-byte message (clock, active sensing)
                    i++;
                    continue;
                }
                if (b == 0xF0) {
                    // Skip SysEx until 0xF7
                    runningStatus = 0;
                    i++;
                    while (i < end && (msg[i] & 0xFF) != 0xF7) i++;
                    if (i < end) i++;
                    continue;
                }
                if ((b & 0x80) != 0) {
                    runningStatus = b;
                    i++;
                } else if (runningStatus == 0) {
                    i++;
                    continue;
                }

                int cmd = runningStatus & 0xF0;
                if (cmd == 0x90 || cmd == 0x80 || cmd == 0xB0 || cmd == 0xA0 || cmd == 0xE0) {
                    if (i + 1 >= end) break;
                    int d1 = msg[i] & 0x7F;
                    int d2 = msg[i + 1] & 0x7F;
                    i += 2;
                    if (cmd == 0x90) {
                        if (d2 > 0) {
                            float vel = Math.max(0.25f, d2 / 127.0f);
                            mainHandler.post(() -> listener.onMidiNoteOn(d1, vel));
                        } else {
                            mainHandler.post(() -> listener.onMidiNoteOff(d1));
                        }
                    } else if (cmd == 0x80) {
                        mainHandler.post(() -> listener.onMidiNoteOff(d1));
                    } else if (cmd == 0xB0) {
                        if (d1 == 64) {
                            boolean down = d2 >= 64;
                            mainHandler.post(() -> listener.onMidiSustainChanged(down));
                        } else if (d1 == 123 || d1 == 120) {
                            for (int m = 24; m <= 108; m++) {
                                final int note = m;
                                mainHandler.post(() -> listener.onMidiNoteOff(note));
                            }
                        }
                    }
                } else if (cmd == 0xC0 || cmd == 0xD0) {
                    if (i >= end) break;
                    i += 1;
                } else {
                    runningStatus = 0;
                }
            }
        }
    }
}
