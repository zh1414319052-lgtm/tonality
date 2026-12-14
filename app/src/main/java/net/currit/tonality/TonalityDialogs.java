package net.currit.tonality;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.List;

import mn.tck.semitone.PianoEngine;

/**
 * Lifecycle-safe Material bottom sheets and dialogs for Tonality.
 * All sheets dismiss cleanly on Back press, outside tap, and Activity destroy (zero WindowLeaked).
 */
public final class TonalityDialogs {

    public static final String PREF_CIRCLE_OF_FIFTHS = "circleoffifths_selector";
    public static final String PREF_CHORD_ARPEGGIO = "chord_play_arpeggio";
    private static final int[] CONCERT_A_PRESETS = {415, 432, 440, 442, 444};
    private static final int[] TIME_SIG_BEATS = {2, 3, 4, 6};
    private static final String[] TIME_SIG_LABELS = {"2/4", "3/4", "4/4", "6/8"};

    public interface ChordSelectionCallback {
        void onChordHighlighted(String symbol, String quality, int[] midis, boolean arpeggio);
        void onChordCleared();
    }

    public interface QuizStartCallback {
        void onQuizModeSelected(int mode);
    }

    private Dialog activeDialog;
    private View[] activeMetroDots;

    public boolean hasActiveDialog() {
        return activeDialog != null && activeDialog.isShowing();
    }

    public void dismissActive() {
        activeMetroDots = null;
        if (activeDialog != null) {
            try {
                if (activeDialog.isShowing()) {
                    activeDialog.dismiss();
                }
            } catch (Exception ignored) {
            }
            activeDialog = null;
        }
    }

    public void notifyMetronomeBeat(int beatIndex, int beatsPerBar) {
        View[] dots = activeMetroDots;
        if (dots == null || dots.length != beatsPerBar || activeDialog == null || !activeDialog.isShowing()) {
            return;
        }
        Context ctx = dots[0].getContext();
        int accentColor = ContextCompat.getColor(ctx, R.color.colorAccent);
        int activeColor = ContextCompat.getColor(ctx, R.color.colorPrimary);
        int idleColor = ContextCompat.getColor(ctx, R.color.surfaceStroke);
        for (int i = 0; i < dots.length; i++) {
            GradientDrawable bg = (GradientDrawable) dots[i].getBackground();
            if (i == beatIndex) {
                bg.setColor(i == 0 ? accentColor : activeColor);
                dots[i].setScaleX(1.25f);
                dots[i].setScaleY(1.25f);
            } else {
                bg.setColor(idleColor);
                dots[i].setScaleX(1.0f);
                dots[i].setScaleY(1.0f);
            }
        }
    }

    private BottomSheetDialog createExpandedSheet(@NonNull Activity activity, int layoutResId) {
        dismissActive();
        BottomSheetDialog dialog = new BottomSheetDialog(activity, R.style.TonalityBottomSheetDialogTheme);
        View content = LayoutInflater.from(activity).inflate(layoutResId, null, false);
        dialog.setContentView(content);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnShowListener(d -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });
        dialog.setOnDismissListener(d -> {
            activeMetroDots = null;
            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });
        activeDialog = dialog;
        return dialog;
    }

    public void showAdjustKeyboardSheet(@NonNull Activity activity, @NonNull TonalityPianoView piano) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_adjust_keyboard);

        TextView rangeBadge = dialog.findViewById(R.id.adjust_range_badge);
        TextView rowsCount = dialog.findViewById(R.id.text_rows_count);
        TextView keysCount = dialog.findViewById(R.id.text_keys_count);
        ImageButton rowsRemove = dialog.findViewById(R.id.rows_remove);
        ImageButton rowsAdd = dialog.findViewById(R.id.rows_add);
        ImageButton keysRemove = dialog.findViewById(R.id.keys_remove);
        ImageButton keysAdd = dialog.findViewById(R.id.keys_add);
        ImageButton octaveDown = dialog.findViewById(R.id.sheet_octave_down);
        ImageButton stepDown = dialog.findViewById(R.id.sheet_step_down);
        ImageButton stepUp = dialog.findViewById(R.id.sheet_step_up);
        ImageButton octaveUp = dialog.findViewById(R.id.sheet_octave_up);
        SwitchMaterial switchTopDown = dialog.findViewById(R.id.switch_rows_top_down);
        MaterialButton resetBtn = dialog.findViewById(R.id.button_reset);
        MaterialButton doneBtn = dialog.findViewById(R.id.button_done);

        Runnable syncUi = () -> {
            if (rangeBadge != null) rangeBadge.setText(piano.getVisibleRangeText());
            if (rowsCount != null) rowsCount.setText(activity.getString(R.string.adjust_rows_value, piano.rows));
            if (keysCount != null) keysCount.setText(activity.getString(R.string.adjust_keys_value, piano.keys));
            if (rowsRemove != null) {
                rowsRemove.setEnabled(piano.rows > TonalityPianoView.MIN_ROWS);
                rowsRemove.setAlpha(rowsRemove.isEnabled() ? 1.0f : 0.35f);
            }
            if (rowsAdd != null) {
                rowsAdd.setEnabled(piano.rows < TonalityPianoView.MAX_ROWS);
                rowsAdd.setAlpha(rowsAdd.isEnabled() ? 1.0f : 0.35f);
            }
            if (keysRemove != null) {
                keysRemove.setEnabled(piano.keys > TonalityPianoView.MIN_KEYS);
                keysRemove.setAlpha(keysRemove.isEnabled() ? 1.0f : 0.35f);
            }
            if (keysAdd != null) {
                keysAdd.setEnabled(piano.keys < TonalityPianoView.MAX_KEYS);
                keysAdd.setAlpha(keysAdd.isEnabled() ? 1.0f : 0.35f);
            }
            boolean canGoLower = piano.pitch > TonalityPianoView.MIN_WHITE_PITCH;
            boolean canGoHigher = piano.pitch < TonalityPianoView.MAX_WHITE_PITCH;
            if (octaveDown != null) {
                octaveDown.setEnabled(canGoLower);
                octaveDown.setAlpha(canGoLower ? 1.0f : 0.35f);
            }
            if (stepDown != null) {
                stepDown.setEnabled(canGoLower);
                stepDown.setAlpha(canGoLower ? 1.0f : 0.35f);
            }
            if (stepUp != null) {
                stepUp.setEnabled(canGoHigher);
                stepUp.setAlpha(canGoHigher ? 1.0f : 0.35f);
            }
            if (octaveUp != null) {
                octaveUp.setEnabled(canGoHigher);
                octaveUp.setAlpha(canGoHigher ? 1.0f : 0.35f);
            }
        };

        if (rowsRemove != null) rowsRemove.setOnClickListener(v -> { piano.removeRow(v); syncUi.run(); });
        if (rowsAdd != null) rowsAdd.setOnClickListener(v -> { piano.addRow(v); syncUi.run(); });
        if (keysRemove != null) keysRemove.setOnClickListener(v -> { piano.removeKey(v); syncUi.run(); });
        if (keysAdd != null) keysAdd.setOnClickListener(v -> { piano.addKey(v); syncUi.run(); });
        if (octaveDown != null) octaveDown.setOnClickListener(v -> { piano.octaveLeft(v); syncUi.run(); });
        if (stepDown != null) stepDown.setOnClickListener(v -> { piano.pitchLeft(v); syncUi.run(); });
        if (stepUp != null) stepUp.setOnClickListener(v -> { piano.pitchRight(v); syncUi.run(); });
        if (octaveUp != null) octaveUp.setOnClickListener(v -> { piano.octaveRight(v); syncUi.run(); });

        if (switchTopDown != null) {
            switchTopDown.setChecked(piano.isRowsTopDown());
            switchTopDown.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked != piano.isRowsTopDown()) {
                    piano.toggleRowsTopDown();
                    syncUi.run();
                }
            });
        }
        if (resetBtn != null) {
            resetBtn.setOnClickListener(v -> {
                piano.resetPiano(v);
                syncUi.run();
            });
        }
        if (doneBtn != null) {
            doneBtn.setOnClickListener(v -> dialog.dismiss());
        }

        syncUi.run();
        dialog.show();
    }

    public void showRootNoteSheet(
            @NonNull Activity activity,
            @NonNull TonalityPianoView piano,
            @NonNull Runnable onRootChanged
    ) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_root_note);

        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(activity);
        final boolean[] useCircle = {sp.getBoolean(PREF_CIRCLE_OF_FIFTHS, true)};

        MaterialButton toggleBtn = dialog.findViewById(R.id.button_toggle_selector_mode);
        View circleContainer = dialog.findViewById(R.id.container_circle);
        CircleOfFifthsView circleView = dialog.findViewById(R.id.circle_of_fifths);
        TextView circleLegend = dialog.findViewById(R.id.circle_legend);
        GridLayout gridContainer = dialog.findViewById(R.id.container_grid);

        if (circleLegend != null) {
            circleLegend.setText(activity.getString(R.string.circle_legend_outer)
                    + " · " + activity.getString(R.string.circle_legend_inner));
        }

        if (circleView != null) {
            circleView.setSelectedRoot(piano.getRootNote());
            circleView.setOnRootSelectedListener(rootPc -> {
                piano.setRoot(rootPc);
                onRootChanged.run();
                dialog.dismiss();
            });
        }

        if (gridContainer != null) {
            populateRootNoteGrid(activity, gridContainer, piano.getRootNote(), rootPc -> {
                piano.setRoot(rootPc);
                onRootChanged.run();
                dialog.dismiss();
            });
        }

        Runnable applyMode = () -> {
            if (circleContainer != null) {
                circleContainer.setVisibility(useCircle[0] ? View.VISIBLE : View.GONE);
            }
            if (gridContainer != null) {
                gridContainer.setVisibility(useCircle[0] ? View.GONE : View.VISIBLE);
            }
            if (toggleBtn != null) {
                toggleBtn.setText(useCircle[0]
                        ? R.string.action_switch_to_list
                        : R.string.action_switch_to_circle);
            }
        };

        if (toggleBtn != null) {
            toggleBtn.setOnClickListener(v -> {
                useCircle[0] = !useCircle[0];
                sp.edit().putBoolean(PREF_CIRCLE_OF_FIFTHS, useCircle[0]).apply();
                applyMode.run();
            });
        }

        applyMode.run();
        dialog.show();
    }

    private void populateRootNoteGrid(
            @NonNull Context context,
            @NonNull GridLayout grid,
            int currentRoot,
            @NonNull CircleOfFifthsView.OnRootSelectedListener onSelected
    ) {
        grid.removeAllViews();
        float density = context.getResources().getDisplayMetrics().density;
        int margin = (int) (4 * density);
        int height = (int) (48 * density);

        for (int i = 0; i < 12; i++) {
            final int pc = i;
            boolean selected = (pc == currentRoot);
            MaterialButton btn = createChoicePillButton(context, MusicTheory.DUAL_NOTE_NAMES[i], selected, 15);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = height;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(margin, margin, margin, margin);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> onSelected.onRootSelected(pc));
            grid.addView(btn);
        }
    }

    public void showScalePickerSheet(
            @NonNull Activity activity,
            @NonNull TonalityPianoView piano,
            @NonNull Runnable onScaleChanged
    ) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_scale_picker);
        LinearLayout container = dialog.findViewById(R.id.scale_list_container);
        if (container == null) {
            dialog.show();
            return;
        }

        int currentScale = piano.getScale();
        int currentRoot = piano.getRootNote();
        float density = activity.getResources().getDisplayMetrics().density;

        int[] groups = {
                MusicTheory.GROUP_BASIC,
                MusicTheory.GROUP_PENTATONIC_BLUES,
                MusicTheory.GROUP_MODES,
                MusicTheory.GROUP_JAZZ_WORLD
        };
        int[] groupTitleRes = {
                R.string.scale_group_basic,
                R.string.scale_group_pentatonic_blues,
                R.string.scale_group_modes,
                R.string.scale_group_jazz_world
        };

        for (int gIdx = 0; gIdx < groups.length; gIdx++) {
            TextView header = new TextView(activity);
            header.setText(groupTitleRes[gIdx]);
            header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            header.setTypeface(Typeface.DEFAULT_BOLD);
            header.setTextColor(ContextCompat.getColor(activity, R.color.colorPrimary));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = (int) ((gIdx == 0 ? 2 : 12) * density);
            hlp.bottomMargin = (int) (4 * density);
            hlp.leftMargin = (int) (6 * density);
            header.setLayoutParams(hlp);
            container.addView(header);

            for (MusicTheory.ScaleDef def : MusicTheory.SCALES) {
                if (def.group != groups[gIdx]) continue;
                boolean selected = (def.index == currentScale);

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight((int) (48 * density));
                int padH = (int) (12 * density);
                int padV = (int) (8 * density);
                row.setPadding(padH, padV, padH, padV);
                row.setBackgroundResource(selected ? R.drawable.bg_pill_primary_soft : R.drawable.bg_pill_surface);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = (int) (6 * density);
                row.setLayoutParams(rlp);

                LinearLayout textCol = new LinearLayout(activity);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView nameTv = new TextView(activity);
                nameTv.setText(def.nameResId);
                nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                nameTv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                nameTv.setTextColor(ContextCompat.getColor(activity,
                        selected ? R.color.colorOnPrimaryContainer : R.color.textPrimary));
                textCol.addView(nameTv);

                String notesPreview = MusicTheory.formatScaleNotes(def.index, currentRoot);
                if (!notesPreview.isEmpty()) {
                    TextView notesTv = new TextView(activity);
                    notesTv.setText(notesPreview);
                    notesTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    notesTv.setTextColor(ContextCompat.getColor(activity, R.color.textSecondary));
                    textCol.addView(notesTv);
                }

                row.addView(textCol);

                if (selected) {
                    TextView checkTv = new TextView(activity);
                    checkTv.setText("✓");
                    checkTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                    checkTv.setTypeface(Typeface.DEFAULT_BOLD);
                    checkTv.setTextColor(ContextCompat.getColor(activity, R.color.colorPrimary));
                    row.addView(checkTv);
                }

                final int pickedScale = def.index;
                row.setOnClickListener(v -> {
                    piano.setScale(pickedScale);
                    onScaleChanged.run();
                    dialog.dismiss();
                });

                container.addView(row);
            }
        }

        dialog.show();
    }

    public void showChordDictionarySheet(
            @NonNull Activity activity,
            @NonNull TonalityPianoView piano,
            @NonNull ChordSelectionCallback callback
    ) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_chord_dictionary);
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(activity);
        float density = activity.getResources().getDisplayMetrics().density;

        final int[] pickedRoot = {piano.getRootNote()};
        final int[] pickedQuality = {0};
        final int[] pickedInv = {0};
        final boolean[] arpeggio = {sp.getBoolean(PREF_CHORD_ARPEGGIO, false)};

        TextView previewNotesTv = dialog.findViewById(R.id.chord_preview_notes);
        LinearLayout rootsRow = dialog.findViewById(R.id.chord_roots_row);
        GridLayout qualitiesGrid = dialog.findViewById(R.id.chord_qualities_grid);
        LinearLayout inversionsRow = dialog.findViewById(R.id.chord_inversions_row);
        MaterialButton modeToggle = dialog.findViewById(R.id.chord_mode_toggle);
        MaterialButton clearBtn = dialog.findViewById(R.id.chord_btn_clear);
        MaterialButton applyBtn = dialog.findViewById(R.id.chord_btn_apply);

        final int[] invLabels = {
                R.string.chord_inv_root,
                R.string.chord_inv_1st,
                R.string.chord_inv_2nd,
                R.string.chord_inv_3rd
        };

        final Runnable[] refreshRef = new Runnable[1];
        refreshRef[0] = () -> {
            MusicTheory.ChordDef cd = MusicTheory.getChordDef(pickedQuality[0]);
            int maxInv = Math.min(3, cd.intervals.length - 1);
            if (pickedInv[0] > maxInv) pickedInv[0] = 0;

            boolean flats = MusicTheory.preferFlatsForRoot(pickedRoot[0]);
            int[] midis = MusicTheory.buildChordMidis(pickedRoot[0], pickedQuality[0], pickedInv[0], piano.getLowestVisibleMidi() + 4);
            if (previewNotesTv != null) {
                previewNotesTv.setText(MusicTheory.formatChordNotes(midis, flats));
            }

            if (rootsRow != null) {
                rootsRow.removeAllViews();
                for (int i = 0; i < 12; i++) {
                    final int pc = i;
                    MaterialButton btn = createChoicePillButton(activity, MusicTheory.pitchClassName(pc, flats), pc == pickedRoot[0], 13);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, (int) (36 * density));
                    lp.setMarginEnd((int) (6 * density));
                    btn.setLayoutParams(lp);
                    btn.setMinWidth((int) (46 * density));
                    btn.setPadding((int) (10 * density), 0, (int) (10 * density), 0);
                    btn.setOnClickListener(v -> {
                        pickedRoot[0] = pc;
                        refreshRef[0].run();
                    });
                    rootsRow.addView(btn);
                }
            }

            if (qualitiesGrid != null) {
                qualitiesGrid.removeAllViews();
                int count = Math.min(16, MusicTheory.CHORD_DEFS.length);
                int m = (int) (3 * density);
                for (int i = 0; i < count; i++) {
                    final int qIdx = i;
                    MusicTheory.ChordDef def = MusicTheory.CHORD_DEFS[i];
                    String label = MusicTheory.pitchClassName(pickedRoot[0], flats) + def.symbolSuffix
                            + " · " + activity.getString(def.qualityNameResId);
                    MaterialButton btn = createChoicePillButton(activity, label, qIdx == pickedQuality[0], 12);
                    GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                    lp.width = 0;
                    lp.height = (int) (40 * density);
                    lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
                    lp.setMargins(m, m, m, m);
                    btn.setLayoutParams(lp);
                    btn.setOnClickListener(v -> {
                        pickedQuality[0] = qIdx;
                        refreshRef[0].run();
                    });
                    qualitiesGrid.addView(btn);
                }
            }

            if (inversionsRow != null) {
                inversionsRow.removeAllViews();
                for (int inv = 0; inv <= maxInv; inv++) {
                    final int iv = inv;
                    MaterialButton btn = createChoicePillButton(activity, activity.getString(invLabels[inv]), iv == pickedInv[0], 12);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (36 * density), 1f);
                    if (inv > 0) lp.setMarginStart((int) (6 * density));
                    btn.setLayoutParams(lp);
                    btn.setOnClickListener(v -> {
                        pickedInv[0] = iv;
                        refreshRef[0].run();
                    });
                    inversionsRow.addView(btn);
                }
            }

            if (modeToggle != null) {
                modeToggle.setText(arpeggio[0] ? R.string.chord_play_arp : R.string.chord_play_block);
            }
        };

        if (modeToggle != null) {
            modeToggle.setOnClickListener(v -> {
                arpeggio[0] = !arpeggio[0];
                sp.edit().putBoolean(PREF_CHORD_ARPEGGIO, arpeggio[0]).apply();
                refreshRef[0].run();
            });
        }

        if (clearBtn != null) {
            clearBtn.setOnClickListener(v -> {
                piano.clearChordGuide();
                callback.onChordCleared();
                dialog.dismiss();
            });
        }

        if (applyBtn != null) {
            applyBtn.setOnClickListener(v -> {
                MusicTheory.ChordDef cd = MusicTheory.getChordDef(pickedQuality[0]);
                boolean flats = MusicTheory.preferFlatsForRoot(pickedRoot[0]);
                int[] midis = MusicTheory.buildChordMidis(
                        pickedRoot[0], pickedQuality[0], pickedInv[0], piano.getLowestVisibleMidi() + 4);
                String symbol = MusicTheory.pitchClassName(pickedRoot[0], flats) + cd.symbolSuffix;
                if (pickedInv[0] > 0 && midis.length > 0) {
                    symbol += "/" + MusicTheory.pitchClassName(midis[0], flats);
                }
                String quality = activity.getString(cd.qualityNameResId);
                piano.setChordGuideAndPlay(midis, arpeggio[0]);
                callback.onChordHighlighted(symbol, quality, midis, arpeggio[0]);
                dialog.dismiss();
            });
        }

        refreshRef[0].run();
        dialog.show();
    }

    public void showMetronomeSheet(
            @NonNull Activity activity,
            @NonNull Runnable onMetronomeStateChanged
    ) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_metronome);
        float density = activity.getResources().getDisplayMetrics().density;

        TextView bpmTv = dialog.findViewById(R.id.metro_bpm_text);
        LinearLayout dotsRow = dialog.findViewById(R.id.metro_beat_dots);
        SeekBar seekBar = dialog.findViewById(R.id.metro_seekbar);
        MaterialButton m5 = dialog.findViewById(R.id.metro_minus_5);
        MaterialButton m1 = dialog.findViewById(R.id.metro_minus_1);
        MaterialButton p1 = dialog.findViewById(R.id.metro_plus_1);
        MaterialButton p5 = dialog.findViewById(R.id.metro_plus_5);
        LinearLayout sigRow = dialog.findViewById(R.id.metro_sig_row);
        MaterialButton tapBtn = dialog.findViewById(R.id.metro_tap_btn);
        MaterialButton startStopBtn = dialog.findViewById(R.id.metro_start_stop_btn);

        final int[] bpm = {PianoEngine.getMetronomeBpm()};
        final int[] beats = {PianoEngine.getMetronomeBeatsPerBar()};
        final long[] tapTimes = new long[5];
        final int[] tapCount = {0};

        final Runnable[] syncRef = new Runnable[1];
        syncRef[0] = () -> {
            bpm[0] = Math.max(40, Math.min(220, bpm[0]));
            PianoEngine.setMetronomeConfig(bpm[0], beats[0]);
            if (bpmTv != null) bpmTv.setText(activity.getString(R.string.metro_bpm_format, bpm[0]));
            if (seekBar != null && seekBar.getProgress() != bpm[0] - 40) {
                seekBar.setProgress(bpm[0] - 40);
            }

            if (dotsRow != null) {
                dotsRow.removeAllViews();
                View[] dots = new View[beats[0]];
                int size = (int) (12 * density);
                int gap = (int) (10 * density);
                for (int i = 0; i < beats[0]; i++) {
                    View dot = new View(activity);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setShape(GradientDrawable.OVAL);
                    gd.setColor(ContextCompat.getColor(activity, R.color.surfaceStroke));
                    dot.setBackground(gd);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
                    if (i > 0) lp.setMarginStart(gap);
                    dot.setLayoutParams(lp);
                    dotsRow.addView(dot);
                    dots[i] = dot;
                }
                activeMetroDots = dots;
            }

            if (sigRow != null) {
                sigRow.removeAllViews();
                for (int i = 0; i < TIME_SIG_BEATS.length; i++) {
                    final int b = TIME_SIG_BEATS[i];
                    MaterialButton btn = createChoicePillButton(activity, TIME_SIG_LABELS[i], b == beats[0], 13);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (40 * density), 1f);
                    if (i > 0) lp.setMarginStart((int) (6 * density));
                    btn.setLayoutParams(lp);
                    btn.setOnClickListener(v -> {
                        beats[0] = b;
                        syncRef[0].run();
                        onMetronomeStateChanged.run();
                    });
                    sigRow.addView(btn);
                }
            }

            if (startStopBtn != null) {
                boolean running = PianoEngine.isMetronomeRunning();
                startStopBtn.setText(running ? R.string.metro_stop : R.string.metro_start);
                startStopBtn.setBackgroundTintList(ContextCompat.getColorStateList(
                        activity, running ? R.color.recordActive : R.color.colorPrimary));
                startStopBtn.setTextColor(ContextCompat.getColor(
                        activity, running ? R.color.white : R.color.colorOnPrimary));
            }
        };

        if (m5 != null) m5.setOnClickListener(v -> { bpm[0] -= 5; syncRef[0].run(); onMetronomeStateChanged.run(); });
        if (m1 != null) m1.setOnClickListener(v -> { bpm[0] -= 1; syncRef[0].run(); onMetronomeStateChanged.run(); });
        if (p1 != null) p1.setOnClickListener(v -> { bpm[0] += 1; syncRef[0].run(); onMetronomeStateChanged.run(); });
        if (p5 != null) p5.setOnClickListener(v -> { bpm[0] += 5; syncRef[0].run(); onMetronomeStateChanged.run(); });

        if (seekBar != null) {
            seekBar.setProgress(bpm[0] - 40);
            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    if (fromUser) {
                        bpm[0] = 40 + progress;
                        PianoEngine.setMetronomeConfig(bpm[0], beats[0]);
                        if (bpmTv != null) bpmTv.setText(activity.getString(R.string.metro_bpm_format, bpm[0]));
                        onMetronomeStateChanged.run();
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar sb) {}
                @Override public void onStopTrackingTouch(SeekBar sb) {}
            });
        }

        if (tapBtn != null) {
            tapBtn.setOnClickListener(v -> {
                long now = SystemClock.elapsedRealtime();
                if (tapCount[0] > 0 && now - tapTimes[tapCount[0] - 1] > 2500L) {
                    tapCount[0] = 0;
                }
                if (tapCount[0] < tapTimes.length) {
                    tapTimes[tapCount[0]++] = now;
                } else {
                    System.arraycopy(tapTimes, 1, tapTimes, 0, tapTimes.length - 1);
                    tapTimes[tapTimes.length - 1] = now;
                }
                if (tapCount[0] >= 2) {
                    long totalDelta = tapTimes[tapCount[0] - 1] - tapTimes[0];
                    double avgMs = totalDelta / (double) (tapCount[0] - 1);
                    if (avgMs > 100.0) {
                        bpm[0] = (int) Math.round(60000.0 / avgMs);
                        syncRef[0].run();
                        onMetronomeStateChanged.run();
                    }
                }
            });
        }

        if (startStopBtn != null) {
            startStopBtn.setOnClickListener(v -> {
                if (PianoEngine.isMetronomeRunning()) {
                    PianoEngine.stopMetronome();
                } else {
                    PianoEngine.setMetronomeConfig(bpm[0], beats[0]);
                    PianoEngine.startMetronome();
                }
                syncRef[0].run();
                onMetronomeStateChanged.run();
            });
        }

        syncRef[0].run();
        dialog.show();
    }

    public void showQuizSelectSheet(@NonNull Activity activity, @NonNull QuizStartCallback callback) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_quiz_select);
        View c1 = dialog.findViewById(R.id.quiz_card_find_key);
        View c2 = dialog.findViewById(R.id.quiz_card_ear_interval);
        View c3 = dialog.findViewById(R.id.quiz_card_ear_chord);
        if (c1 != null) c1.setOnClickListener(v -> { dialog.dismiss(); callback.onQuizModeSelected(QuizManager.MODE_FIND_KEY); });
        if (c2 != null) c2.setOnClickListener(v -> { dialog.dismiss(); callback.onQuizModeSelected(QuizManager.MODE_EAR_INTERVAL); });
        if (c3 != null) c3.setOnClickListener(v -> { dialog.dismiss(); callback.onQuizModeSelected(QuizManager.MODE_EAR_CHORD); });
        dialog.show();
    }

    public void showRecorderSheet(
            @NonNull Activity activity,
            @NonNull MelodyRecorder recorder,
            @NonNull Runnable onRecorderUiChanged
    ) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_recorder);
        float density = activity.getResources().getDisplayMetrics().density;

        MaterialButton actionBtn = dialog.findViewById(R.id.rec_action_btn);
        MaterialButton stopPlayBtn = dialog.findViewById(R.id.rec_stop_play_btn);
        LinearLayout speedRow = dialog.findViewById(R.id.rec_speed_row);
        SwitchMaterial loopSwitch = dialog.findViewById(R.id.rec_switch_loop);
        LinearLayout takesContainer = dialog.findViewById(R.id.rec_takes_container);

        final float[] speeds = {0.5f, 0.75f, 1.0f};
        final String[] speedLabels = {"0.5×", "0.75×", "1.0×"};

        final Runnable[] refreshRef = new Runnable[1];
        refreshRef[0] = () -> {
            if (actionBtn != null) {
                boolean rec = recorder.isRecording();
                actionBtn.setText(rec ? R.string.rec_stop_save : R.string.rec_start);
                actionBtn.setBackgroundTintList(ContextCompat.getColorStateList(
                        activity, rec ? R.color.recordActive : R.color.colorPrimary));
                actionBtn.setTextColor(ContextCompat.getColor(
                        activity, rec ? R.color.white : R.color.colorOnPrimary));
            }
            if (stopPlayBtn != null) {
                stopPlayBtn.setVisibility(recorder.isPlaying() ? View.VISIBLE : View.GONE);
            }
            if (speedRow != null) {
                speedRow.removeAllViews();
                for (int i = 0; i < speeds.length; i++) {
                    final float spVal = speeds[i];
                    boolean sel = Math.abs(recorder.getPlaybackSpeed() - spVal) < 0.01f;
                    MaterialButton btn = createChoicePillButton(activity, speedLabels[i], sel, 12);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            0, (int) (36 * density), 1f);
                    if (i > 0) lp.setMarginStart((int) (6 * density));
                    btn.setMinWidth(0);
                    btn.setPadding((int) (8 * density), 0, (int) (8 * density), 0);
                    btn.setLayoutParams(lp);
                    btn.setOnClickListener(v -> {
                        recorder.setPlaybackSpeed(spVal);
                        refreshRef[0].run();
                    });
                    speedRow.addView(btn);
                }
            }
            if (takesContainer != null) {
                takesContainer.removeAllViews();
                List<MelodyRecorder.SavedTake> takes = recorder.loadSavedTakes();
                if (takes.isEmpty()) {
                    TextView emptyTv = new TextView(activity);
                    emptyTv.setText(R.string.rec_empty);
                    emptyTv.setTextColor(ContextCompat.getColor(activity, R.color.textSecondary));
                    emptyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    emptyTv.setPadding((int) (4 * density), (int) (12 * density), (int) (4 * density), (int) (12 * density));
                    takesContainer.addView(emptyTv);
                } else {
                    for (MelodyRecorder.SavedTake take : takes) {
                        LinearLayout row = new LinearLayout(activity);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setBackgroundResource(R.drawable.bg_pill_surface);
                        int pH = (int) (12 * density);
                        int pV = (int) (8 * density);
                        row.setPadding(pH, pV, pH, pV);
                        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        rlp.bottomMargin = (int) (8 * density);
                        row.setLayoutParams(rlp);

                        LinearLayout col = new LinearLayout(activity);
                        col.setOrientation(LinearLayout.VERTICAL);
                        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                        TextView titleTv = new TextView(activity);
                        titleTv.setText(take.title);
                        titleTv.setTextColor(ContextCompat.getColor(activity, R.color.textPrimary));
                        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
                        col.addView(titleTv);

                        TextView metaTv = new TextView(activity);
                        metaTv.setText(activity.getString(
                                R.string.rec_take_meta_format, take.countNoteOns(), take.durationMs / 1000.0));
                        metaTv.setTextColor(ContextCompat.getColor(activity, R.color.textSecondary));
                        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                        col.addView(metaTv);
                        row.addView(col);

                        MaterialButton playBtn = createChoicePillButton(activity, activity.getString(R.string.rec_play), true, 12);
                        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, (int) (34 * density));
                        plp.setMarginEnd((int) (6 * density));
                        playBtn.setMinWidth((int) (56 * density));
                        playBtn.setPadding((int) (10 * density), 0, (int) (10 * density), 0);
                        playBtn.setLayoutParams(plp);
                        playBtn.setOnClickListener(v -> {
                            recorder.startPlayback(take);
                            onRecorderUiChanged.run();
                            dialog.dismiss();
                        });
                        row.addView(playBtn);

                        MaterialButton delBtn = createChoicePillButton(activity, activity.getString(R.string.rec_delete), false, 12);
                        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, (int) (34 * density));
                        delBtn.setMinWidth((int) (54 * density));
                        delBtn.setPadding((int) (10 * density), 0, (int) (10 * density), 0);
                        delBtn.setLayoutParams(dlp);
                        delBtn.setOnClickListener(v -> {
                            recorder.deleteTake(take.id);
                            refreshRef[0].run();
                            onRecorderUiChanged.run();
                        });
                        row.addView(delBtn);

                        takesContainer.addView(row);
                    }
                }
            }
        };

        if (actionBtn != null) {
            actionBtn.setOnClickListener(v -> {
                if (recorder.isRecording()) {
                    MelodyRecorder.SavedTake saved = recorder.stopRecordingAndSave(
                            activity.getString(R.string.rec_take_prefix));
                    if (saved != null) {
                        Toast.makeText(activity,
                                activity.getString(R.string.rec_saved_toast, saved.countNoteOns()),
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(activity, R.string.rec_empty_toast, Toast.LENGTH_SHORT).show();
                    }
                    refreshRef[0].run();
                    onRecorderUiChanged.run();
                } else {
                    recorder.startRecording();
                    onRecorderUiChanged.run();
                    dialog.dismiss();
                }
            });
        }

        if (stopPlayBtn != null) {
            stopPlayBtn.setOnClickListener(v -> {
                recorder.stopPlayback();
                refreshRef[0].run();
                onRecorderUiChanged.run();
            });
        }

        if (loopSwitch != null) {
            loopSwitch.setChecked(recorder.isLoopEnabled());
            loopSwitch.setOnCheckedChangeListener((b, checked) -> recorder.setLoopEnabled(checked));
        }

        refreshRef[0].run();
        dialog.show();
    }

    public void showDisplaySettingsSheet(
            @NonNull Activity activity,
            @NonNull TonalityPianoView piano,
            @Nullable MidiInputManager midiInputManager,
            @NonNull Runnable onThemeChanged,
            @NonNull Runnable onPracticeStripToggled,
            @NonNull Runnable onOpenAbout
    ) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_display_settings);
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(activity);

        SwitchMaterial swNotes = dialog.findViewById(R.id.opt_label_notes);
        SwitchMaterial swLabelC = dialog.findViewById(R.id.opt_label_c);
        SwitchMaterial swBlackNotes = dialog.findViewById(R.id.opt_label_black_notes);
        SwitchMaterial swIntervals = dialog.findViewById(R.id.opt_label_intervals);
        SwitchMaterial swDegrees = dialog.findViewById(R.id.opt_label_degrees);
        MaterialButton btnSolfege = dialog.findViewById(R.id.opt_button_solfege);

        MaterialButton btnTimbre = dialog.findViewById(R.id.opt_button_timbre);
        MaterialButton btnScaleLock = dialog.findViewById(R.id.opt_button_scale_lock);
        SwitchMaterial swSustainPedal = dialog.findViewById(R.id.opt_sustain_pedal);
        SwitchMaterial swContinuousTone = dialog.findViewById(R.id.opt_continuous_tone);
        SwitchMaterial swVelocity = dialog.findViewById(R.id.opt_velocity_sensitive);
        SwitchMaterial swHaptic = dialog.findViewById(R.id.opt_haptic_feedback);
        SwitchMaterial swTopDown = dialog.findViewById(R.id.opt_rows_top_down);
        SwitchMaterial swPracticeStrip = dialog.findViewById(R.id.opt_show_practice_strip);
        SwitchMaterial swCircle = dialog.findViewById(R.id.opt_circle_of_fifths);

        MaterialButton btnTheme = dialog.findViewById(R.id.opt_button_theme);
        MaterialButton btnConcertA = dialog.findViewById(R.id.opt_button_concert_a);
        TextView midiStatusTv = dialog.findViewById(R.id.opt_midi_status);
        MaterialButton btnAbout = dialog.findViewById(R.id.opt_button_about);

        if (swNotes != null) {
            swNotes.setChecked(piano.isLabelNotes());
            swNotes.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isLabelNotes()) piano.toggleLabelNotes();
                if (swLabelC != null) swLabelC.setEnabled(checked);
            });
        }
        if (swLabelC != null) {
            swLabelC.setChecked(piano.isLabelC());
            swLabelC.setEnabled(piano.isLabelNotes());
            swLabelC.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isLabelC()) piano.toggleLabelC();
            });
        }
        if (swBlackNotes != null) {
            swBlackNotes.setChecked(piano.isLabelBlackNotes());
            swBlackNotes.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isLabelBlackNotes()) piano.toggleLabelBlackNotes();
            });
        }
        if (swIntervals != null) {
            swIntervals.setChecked(piano.isLabelIntervals());
            swIntervals.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isLabelIntervals()) piano.toggleLabelIntervals();
            });
        }
        if (swDegrees != null) {
            swDegrees.setChecked(piano.isLabelDegrees());
            swDegrees.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isLabelDegrees()) piano.toggleLabelDegrees();
            });
        }
        if (swSustainPedal != null) {
            swSustainPedal.setChecked(piano.isSustainPedal());
            swSustainPedal.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isSustainPedal()) piano.toggleSustainPedal();
            });
        }
        if (swContinuousTone != null) {
            swContinuousTone.setChecked(piano.isContinuousTone());
            swContinuousTone.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isContinuousTone()) piano.toggleContinuousTone();
            });
        }
        if (swVelocity != null) {
            swVelocity.setChecked(piano.isVelocitySensitive());
            swVelocity.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isVelocitySensitive()) piano.toggleVelocitySensitive();
            });
        }
        if (swHaptic != null) {
            swHaptic.setChecked(piano.isHapticFeedback());
            swHaptic.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isHapticFeedback()) piano.toggleHapticFeedback();
            });
        }
        if (swTopDown != null) {
            swTopDown.setChecked(piano.isRowsTopDown());
            swTopDown.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isRowsTopDown()) piano.toggleRowsTopDown();
            });
        }
        if (swPracticeStrip != null) {
            swPracticeStrip.setChecked(sp.getBoolean(TonalityPianoView.PREF_SHOW_PRACTICE_STRIP, true));
            swPracticeStrip.setOnCheckedChangeListener((b, checked) -> {
                sp.edit().putBoolean(TonalityPianoView.PREF_SHOW_PRACTICE_STRIP, checked).apply();
                onPracticeStripToggled.run();
            });
        }
        if (swCircle != null) {
            swCircle.setChecked(sp.getBoolean(PREF_CIRCLE_OF_FIFTHS, true));
            swCircle.setOnCheckedChangeListener((b, checked) ->
                    sp.edit().putBoolean(PREF_CIRCLE_OF_FIFTHS, checked).apply());
        }

        final String[] timbreNames = {
                activity.getString(R.string.timbre_grand_piano),
                activity.getString(R.string.timbre_electric_piano),
                activity.getString(R.string.timbre_warm_organ),
                activity.getString(R.string.timbre_pluck)
        };
        final String[] solfegeNames = {
                activity.getString(R.string.solfege_off),
                activity.getString(R.string.solfege_movable),
                activity.getString(R.string.solfege_fixed)
        };
        final String[] lockNames = {
                activity.getString(R.string.scale_lock_off),
                activity.getString(R.string.scale_lock_mute),
                activity.getString(R.string.scale_lock_keys_only)
        };

        Runnable syncButtons = () -> {
            int curTheme = TonalityThemeManager.getSavedTheme(activity);
            if (btnTheme != null) {
                btnTheme.setText(activity.getString(
                        R.string.menu_theme_format,
                        activity.getString(TonalityThemeManager.getThemeNameResId(curTheme))
                ));
            }
            if (btnConcertA != null) {
                btnConcertA.setText(activity.getString(R.string.menu_concert_a_format, piano.getConcertA()));
            }
            if (btnTimbre != null) {
                btnTimbre.setText(activity.getString(R.string.menu_timbre_format, timbreNames[piano.getTimbre()]));
            }
            if (btnSolfege != null) {
                btnSolfege.setText(activity.getString(R.string.menu_solfege_format, solfegeNames[piano.getLabelSolfegeMode()]));
            }
            if (btnScaleLock != null) {
                btnScaleLock.setText(activity.getString(R.string.menu_scale_lock_format, lockNames[piano.getScaleLockMode()]));
            }
        };
        syncButtons.run();

        if (midiStatusTv != null) {
            if (midiInputManager == null || !midiInputManager.isSupported()) {
                midiStatusTv.setText(R.string.midi_status_unsupported);
            } else {
                List<String> names = midiInputManager.getConnectedDeviceNames();
                if (names.isEmpty()) {
                    midiStatusTv.setText(R.string.midi_status_ready);
                } else {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < names.size(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(names.get(i));
                    }
                    midiStatusTv.setText(activity.getString(R.string.midi_status_connected, sb.toString()));
                    midiStatusTv.setTextColor(ContextCompat.getColor(activity, R.color.colorPrimary));
                }
            }
        }

        if (btnSolfege != null) {
            btnSolfege.setOnClickListener(v -> new MaterialAlertDialogBuilder(activity, R.style.TonalityAlertDialogTheme)
                    .setTitle(R.string.title_solfege_select)
                    .setSingleChoiceItems(solfegeNames, piano.getLabelSolfegeMode(), (dlg, which) -> {
                        piano.setLabelSolfegeMode(which);
                        syncButtons.run();
                        dlg.dismiss();
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show());
        }

        if (btnTimbre != null) {
            btnTimbre.setOnClickListener(v -> new MaterialAlertDialogBuilder(activity, R.style.TonalityAlertDialogTheme)
                    .setTitle(R.string.title_timbre_select)
                    .setSingleChoiceItems(timbreNames, piano.getTimbre(), (dlg, which) -> {
                        piano.setTimbre(which);
                        syncButtons.run();
                        dlg.dismiss();
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show());
        }

        if (btnScaleLock != null) {
            btnScaleLock.setOnClickListener(v -> new MaterialAlertDialogBuilder(activity, R.style.TonalityAlertDialogTheme)
                    .setTitle(R.string.title_scale_lock_select)
                    .setSingleChoiceItems(lockNames, piano.getScaleLockMode(), (dlg, which) -> {
                        piano.setScaleLockMode(which);
                        syncButtons.run();
                        dlg.dismiss();
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show());
        }

        if (btnTheme != null) {
            btnTheme.setOnClickListener(v -> {
                String[] themeNames = {
                        activity.getString(R.string.theme_concert_dark),
                        activity.getString(R.string.theme_studio_light),
                        activity.getString(R.string.theme_classic),
                        activity.getString(R.string.theme_minimal)
                };
                int current = TonalityThemeManager.getSavedTheme(activity);
                new MaterialAlertDialogBuilder(activity, R.style.TonalityAlertDialogTheme)
                        .setTitle(R.string.title_theme_select)
                        .setSingleChoiceItems(themeNames, current, (dlg, which) -> {
                            boolean darkChanged = TonalityThemeManager.isDarkTheme(current)
                                    != TonalityThemeManager.isDarkTheme(which);
                            TonalityThemeManager.setSavedTheme(activity, which);
                            piano.applyTheme(which);
                            dlg.dismiss();
                            if (darkChanged) {
                                dialog.dismiss();
                                onThemeChanged.run();
                            } else {
                                syncButtons.run();
                            }
                        })
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            });
        }

        if (btnConcertA != null) {
            btnConcertA.setOnClickListener(v -> {
                String[] items = new String[CONCERT_A_PRESETS.length];
                int selected = 2;
                for (int i = 0; i < CONCERT_A_PRESETS.length; i++) {
                    items[i] = CONCERT_A_PRESETS[i] + " Hz";
                    if (CONCERT_A_PRESETS[i] == piano.getConcertA()) {
                        selected = i;
                    }
                }
                new MaterialAlertDialogBuilder(activity, R.style.TonalityAlertDialogTheme)
                        .setTitle(R.string.title_concert_a)
                        .setSingleChoiceItems(items, selected, (dlg, which) -> {
                            piano.setConcertA(CONCERT_A_PRESETS[which]);
                            syncButtons.run();
                            dlg.dismiss();
                        })
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            });
        }

        if (btnAbout != null) {
            btnAbout.setOnClickListener(v -> {
                dialog.dismiss();
                onOpenAbout.run();
            });
        }

        dialog.show();
    }

    private MaterialButton createChoicePillButton(
            @NonNull Context context,
            @NonNull String label,
            boolean selected,
            int textSizeSp
    ) {
        float density = context.getResources().getDisplayMetrics().density;
        MaterialButton btn = new MaterialButton(
                context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
        btn.setCornerRadius((int) (10 * density));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinWidth(0);
        btn.setMinHeight(0);
        if (selected) {
            btn.setBackgroundTintList(ContextCompat.getColorStateList(context, R.color.colorPrimary));
            btn.setTextColor(ContextCompat.getColor(context, R.color.colorOnPrimary));
            btn.setStrokeWidth(0);
        } else {
            btn.setBackgroundTintList(ContextCompat.getColorStateList(context, R.color.surfaceElevated));
            btn.setTextColor(ContextCompat.getColor(context, R.color.textPrimary));
            btn.setStrokeColor(ContextCompat.getColorStateList(context, R.color.surfaceStroke));
            btn.setStrokeWidth(Math.max(1, (int) density));
        }
        return btn;
    }
}
