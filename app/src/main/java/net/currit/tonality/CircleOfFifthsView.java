package net.currit.tonality;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

/**
 * Responsive, theme-aware Circle of Fifths root-note selector.
 * Outer ring: Major keys (C, G, D, A, E, B, Gb/F#, Db, Ab, Eb, Bb, F)
 * Inner ring: Relative minor keys (a, e, b, f#, c#, g#, eb/d#, bb, f, c, g, d)
 */
public class CircleOfFifthsView extends View {

    public interface OnRootSelectedListener {
        void onRootSelected(int rootPitchClass);
    }

    private static final String[] MAJOR_LABELS = {
            "C", "G", "D", "A", "E", "B", "G♭/F♯", "D♭", "A♭", "E♭", "B♭", "F"
    };
    private static final int[] MAJOR_PCS = {
            0, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10, 5
    };

    private static final String[] MINOR_LABELS = {
            "a", "e", "b", "f♯", "c♯", "g♯", "d♯/e♭", "b♭", "f", "c", "g", "d"
    };
    private static final int[] MINOR_PCS = {
            9, 4, 11, 6, 1, 8, 3, 10, 5, 0, 7, 2
    };

    private final Paint outerRingBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint separatorBandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerCircleBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerDiscPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedPillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint majorTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint minorTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int selectedRoot = 0;
    private OnRootSelectedListener listener;

    public CircleOfFifthsView(Context context) {
        super(context);
        init(context);
    }

    public CircleOfFifthsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CircleOfFifthsView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        outerRingBgPaint.setStyle(Paint.Style.FILL);
        outerRingBgPaint.setColor(ContextCompat.getColor(context, R.color.surfaceElevated));

        separatorBandPaint.setStyle(Paint.Style.STROKE);
        separatorBandPaint.setColor(ContextCompat.getColor(context, R.color.colorPrimary));

        innerCircleBgPaint.setStyle(Paint.Style.FILL);
        innerCircleBgPaint.setColor(ContextCompat.getColor(context, R.color.surfaceCard));

        centerDiscPaint.setStyle(Paint.Style.FILL);
        centerDiscPaint.setColor(ContextCompat.getColor(context, R.color.colorPrimaryContainer));

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setColor(ContextCompat.getColor(context, R.color.surfaceStroke));
        strokePaint.setStrokeWidth(context.getResources().getDisplayMetrics().density * 1.2f);

        selectedPillPaint.setStyle(Paint.Style.FILL);
        selectedPillPaint.setColor(ContextCompat.getColor(context, R.color.colorPrimary));

        majorTextPaint.setColor(ContextCompat.getColor(context, R.color.textPrimary));
        majorTextPaint.setTextAlign(Paint.Align.CENTER);
        majorTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        minorTextPaint.setColor(ContextCompat.getColor(context, R.color.textSecondary));
        minorTextPaint.setTextAlign(Paint.Align.CENTER);
        minorTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));

        selectedTextPaint.setColor(ContextCompat.getColor(context, R.color.colorOnPrimary));
        selectedTextPaint.setTextAlign(Paint.Align.CENTER);
        selectedTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        centerTextPaint.setColor(ContextCompat.getColor(context, R.color.colorOnPrimaryContainer));
        centerTextPaint.setTextAlign(Paint.Align.CENTER);
        centerTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
    }

    public void setSelectedRoot(int rootPitchClass) {
        this.selectedRoot = MusicTheory.floorMod12(rootPitchClass);
        invalidate();
    }

    public void setOnRootSelectedListener(@Nullable OnRootSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int maxSize = (int) (310f * getResources().getDisplayMetrics().density);
        int w = resolveSize(maxSize, widthMeasureSpec);
        int h = resolveSize(maxSize, heightMeasureSpec);
        int size = Math.min(w, h);
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            size = Math.min(w, maxSize);
        }
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        if (size <= 0) return;

        float cx = getWidth() * 0.5f;
        float cy = getHeight() * 0.5f;
        float maxR = size * 0.48f;
        float bandR = maxR * 0.65f;
        float bandStroke = maxR * 0.08f;
        float outerLabelR = maxR * 0.83f;
        float innerLabelR = maxR * 0.45f;
        float centerR = maxR * 0.24f;

        // Outer major background disc
        canvas.drawCircle(cx, cy, maxR, outerRingBgPaint);
        canvas.drawCircle(cx, cy, maxR, strokePaint);

        // Inner minor background disc
        canvas.drawCircle(cx, cy, bandR, innerCircleBgPaint);

        // Refined champagne-gold / brand ring separating major and relative minor
        separatorBandPaint.setStrokeWidth(maxR * 0.042f);
        canvas.drawCircle(cx, cy, bandR, separatorBandPaint);

        // Center badge showing current root with hairline border
        canvas.drawCircle(cx, cy, centerR, centerDiscPaint);
        canvas.drawCircle(cx, cy, centerR, strokePaint);
        centerTextPaint.setTextSize(maxR * 0.14f);
        String centerLabel = MusicTheory.DUAL_NOTE_NAMES[selectedRoot];
        if (centerLabel.length() > 3) {
            centerTextPaint.setTextSize(maxR * 0.105f);
        }
        drawCenteredText(canvas, centerLabel, cx, cy, centerTextPaint);

        float majorTextSize = maxR * 0.115f;
        float minorTextSize = maxR * 0.098f;
        float majorPillR = maxR * 0.135f;
        float minorPillR = maxR * 0.112f;

        for (int i = 0; i < 12; i++) {
            double angleRad = Math.toRadians(i * 30.0 - 90.0);
            float cos = (float) Math.cos(angleRad);
            float sin = (float) Math.sin(angleRad);

            // Outer major node
            float mx = cx + outerLabelR * cos;
            float my = cy + outerLabelR * sin;
            boolean majSelected = (MAJOR_PCS[i] == selectedRoot);
            if (majSelected) {
                canvas.drawCircle(mx, my, majorPillR, selectedPillPaint);
            }
            Paint mp = majSelected ? selectedTextPaint : majorTextPaint;
            mp.setTextSize(MAJOR_LABELS[i].length() > 3 ? majorTextSize * 0.78f : majorTextSize);
            drawCenteredText(canvas, MAJOR_LABELS[i], mx, my, mp);

            // Inner relative minor node
            float nx = cx + innerLabelR * cos;
            float ny = cy + innerLabelR * sin;
            boolean minSelected = (MINOR_PCS[i] == selectedRoot);
            if (minSelected) {
                canvas.drawCircle(nx, ny, minorPillR, selectedPillPaint);
            }
            Paint np = minSelected ? selectedTextPaint : minorTextPaint;
            np.setTextSize(MINOR_LABELS[i].length() > 3 ? minorTextSize * 0.75f : minorTextSize);
            drawCenteredText(canvas, MINOR_LABELS[i], nx, ny, np);
        }
    }

    private void drawCenteredText(Canvas canvas, String text, float x, float y, Paint paint) {
        float baseline = y - (paint.descent() + paint.ascent()) * 0.5f;
        canvas.drawText(text, x, baseline, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float size = Math.min(getWidth(), getHeight());
            if (size <= 0) return false;
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float maxR = size * 0.48f;
            float dx = event.getX() - cx;
            float dy = event.getY() - cy;
            float dist = (float) Math.hypot(dx, dy);

            if (dist < maxR * 0.24f || dist > maxR * 1.05f) {
                return false;
            }

            double deg = Math.toDegrees(Math.atan2(dy, dx)) + 90.0;
            if (deg < 0) deg += 360.0;
            int sector = ((int) Math.round(deg / 30.0)) % 12;

            int pickedRoot = (dist >= maxR * 0.65f) ? MAJOR_PCS[sector] : MINOR_PCS[sector];
            setSelectedRoot(pickedRoot);
            performClick();
            if (listener != null) {
                listener.onRootSelected(pickedRoot);
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
