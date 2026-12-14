package net.currit.tonality;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;

/**
 * Lifecycle-safe Material bottom sheets and dialogs for Tonality.
 * All sheets dismiss cleanly on Back press, outside tap, and Activity destroy (zero WindowLeaked).
 */
public final class TonalityDialogs {

    public static final String PREF_CIRCLE_OF_FIFTHS = "circleoffifths_selector";
    private static final int[] CONCERT_A_PRESETS = {415, 432, 440, 442, 444};

    private Dialog activeDialog;

    public void dismissActive() {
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
            MaterialButton btn = new MaterialButton(
                    context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(MusicTheory.DUAL_NOTE_NAMES[i]);
            btn.setAllCaps(false);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            btn.setCornerRadius((int) (12 * density));
            btn.setInsetTop(0);
            btn.setInsetBottom(0);
            if (selected) {
                btn.setBackgroundTintList(ContextCompat.getColorStateList(context, R.color.colorPrimary));
                btn.setTextColor(ContextCompat.getColor(context, R.color.colorOnPrimary));
                btn.setStrokeWidth(0);
            } else {
                btn.setBackgroundTintList(ContextCompat.getColorStateList(context, R.color.surfaceElevated));
                btn.setTextColor(ContextCompat.getColor(context, R.color.textPrimary));
                btn.setStrokeColor(ContextCompat.getColorStateList(context, R.color.surfaceStroke));
                btn.setStrokeWidth((int) density);
            }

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
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textCol.setLayoutParams(tlp);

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

    public void showDisplaySettingsSheet(
            @NonNull Activity activity,
            @NonNull TonalityPianoView piano,
            @NonNull Runnable onThemeChanged,
            @NonNull Runnable onOpenAbout
    ) {
        BottomSheetDialog dialog = createExpandedSheet(activity, R.layout.sheet_display_settings);
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(activity);

        SwitchMaterial swNotes = dialog.findViewById(R.id.opt_label_notes);
        SwitchMaterial swLabelC = dialog.findViewById(R.id.opt_label_c);
        SwitchMaterial swIntervals = dialog.findViewById(R.id.opt_label_intervals);
        SwitchMaterial swDegrees = dialog.findViewById(R.id.opt_label_degrees);
        SwitchMaterial swSustainPedal = dialog.findViewById(R.id.opt_sustain_pedal);
        SwitchMaterial swContinuousTone = dialog.findViewById(R.id.opt_continuous_tone);
        SwitchMaterial swTopDown = dialog.findViewById(R.id.opt_rows_top_down);
        SwitchMaterial swCircle = dialog.findViewById(R.id.opt_circle_of_fifths);
        MaterialButton btnTheme = dialog.findViewById(R.id.opt_button_theme);
        MaterialButton btnConcertA = dialog.findViewById(R.id.opt_button_concert_a);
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
        if (swTopDown != null) {
            swTopDown.setChecked(piano.isRowsTopDown());
            swTopDown.setOnCheckedChangeListener((b, checked) -> {
                if (checked != piano.isRowsTopDown()) piano.toggleRowsTopDown();
            });
        }
        if (swCircle != null) {
            swCircle.setChecked(sp.getBoolean(PREF_CIRCLE_OF_FIFTHS, true));
            swCircle.setOnCheckedChangeListener((b, checked) ->
                    sp.edit().putBoolean(PREF_CIRCLE_OF_FIFTHS, checked).apply());
        }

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
        };
        syncButtons.run();

        if (btnTheme != null) {
            btnTheme.setOnClickListener(v -> {
                String[] themeNames = {
                        activity.getString(R.string.theme_studio_light),
                        activity.getString(R.string.theme_concert_dark),
                        activity.getString(R.string.theme_classic),
                        activity.getString(R.string.theme_minimal)
                };
                int current = TonalityThemeManager.getSavedTheme(activity);
                new MaterialAlertDialogBuilder(activity)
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
                int selected = 2; // 440 Hz
                for (int i = 0; i < CONCERT_A_PRESETS.length; i++) {
                    items[i] = CONCERT_A_PRESETS[i] + " Hz";
                    if (CONCERT_A_PRESETS[i] == piano.getConcertA()) {
                        selected = i;
                    }
                }
                new MaterialAlertDialogBuilder(activity)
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
}
